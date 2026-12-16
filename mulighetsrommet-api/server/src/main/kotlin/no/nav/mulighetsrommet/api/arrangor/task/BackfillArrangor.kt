package no.nav.mulighetsrommet.api.arrangor.task

import com.github.kagkarlsson.scheduler.SchedulerClient
import com.github.kagkarlsson.scheduler.task.CompletionHandler
import com.github.kagkarlsson.scheduler.task.CompletionHandler.OnCompleteRemove
import com.github.kagkarlsson.scheduler.task.FailureHandler
import com.github.kagkarlsson.scheduler.task.helper.Tasks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotliquery.queryOf
import no.nav.mulighetsrommet.admin.arrangor.SyncArrangor
import no.nav.mulighetsrommet.admin.arrangor.SyncArrangorError
import no.nav.mulighetsrommet.admin.arrangor.SyncArrangorUseCase
import no.nav.mulighetsrommet.admin.enhetsregister.EnhetsregisterError
import no.nav.mulighetsrommet.api.ApiDatabase
import no.nav.mulighetsrommet.model.Organisasjonsnummer
import no.nav.mulighetsrommet.tasks.DbSchedulerKotlinSerializer
import org.intellij.lang.annotations.Language
import org.slf4j.LoggerFactory
import java.time.Duration.ofMinutes
import java.time.Instant

class BackfillArrangor(
    private val db: ApiDatabase,
    private val syncArrangor: SyncArrangorUseCase,
    private val batchSize: Int = 1000,
    private val workerCount: Int = 10,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    init {
        require(batchSize > 0)
        require(workerCount > 0)
    }

    @Serializable
    data class Input(val sistBehandlet: Organisasjonsnummer? = null)

    val task = Tasks
        .custom(javaClass.simpleName, Input::class.java)
        .onFailure(FailureHandler.ExponentialBackoffFailureHandler(ofMinutes(1)))
        .execute { instance, _ ->
            val next = runBlocking { executeBatch(instance.data) }
            if (next == null) {
                logger.info("Ferdig med å synkronisere arrangører")
                OnCompleteRemove()
            } else {
                CompletionHandler { complete, operations ->
                    operations.reschedule(complete, complete.timeDone, next)
                }
            }
        }

    private val client = SchedulerClient.Builder
        .create(db.getDatasource(), task)
        .serializer(DbSchedulerKotlinSerializer())
        .build()

    fun schedule(startTime: Instant = Instant.now()): String {
        val id = task.name
        client.scheduleIfNotExists(task.instance(id, Input()), startTime)
        return id
    }

    private suspend fun executeBatch(input: Input): Input? {
        val batch = getNorskeOrganisasjonsnumre(input.sistBehandlet)
        if (batch.isEmpty()) {
            return null
        }

        coroutineScope {
            val organisasjonsnumre = Channel<Organisasjonsnummer>()
            launch {
                batch.forEach { organisasjonsnumre.send(it) }
                organisasjonsnumre.close()
            }
            repeat(minOf(workerCount, batch.size)) {
                launch(Dispatchers.IO) {
                    for (orgnr in organisasjonsnumre) {
                        synkroniser(orgnr)
                    }
                }
            }
        }

        val sistBehandlet = batch.last()
        logger.info("Behandlet ${batch.size} arrangører, sistBehandlet=$sistBehandlet")
        return Input(sistBehandlet).takeIf { batch.size == batchSize }
    }

    private fun getNorskeOrganisasjonsnumre(etter: Organisasjonsnummer?): List<Organisasjonsnummer> = db.session {
        @Language("PostgreSQL")
        val query = """
            select organisasjonsnummer
            from arrangor
            where arrangor_type in ('NORSK_HOVEDENHET', 'NORSK_UNDERENHET')
              and organisasjonsnummer > coalesce(:etter::text, '')
            order by organisasjonsnummer
            limit :limit
        """.trimIndent()
        val params = mapOf("etter" to etter?.value, "limit" to batchSize)
        session.list(queryOf(query, params)) { Organisasjonsnummer(it.string("organisasjonsnummer")) }
    }

    private suspend fun synkroniser(orgnr: Organisasjonsnummer) {
        syncArrangor.execute(SyncArrangor(orgnr)).onLeft { error ->
            when (error) {
                is SyncArrangorError.FjernetAvJuridiskeArsaker -> Unit

                is SyncArrangorError.Enhetsregister -> when (error.error) {
                    EnhetsregisterError.IkkeFunnet -> logger.warn("Fant ikke virksomhet med orgnr=$orgnr")
                    else -> error("Kunne ikke synkronisere arrangør med organisasjonsnummer=$orgnr: ${error.error}")
                }
            }
        }
    }
}
