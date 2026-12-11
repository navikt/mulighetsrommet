@file:UseSerializers(UUIDSerializer::class)

package no.nav.mulighetsrommet.api.gjennomforing.task

import com.github.kagkarlsson.scheduler.SchedulerClient
import com.github.kagkarlsson.scheduler.task.CompletionHandler
import com.github.kagkarlsson.scheduler.task.CompletionHandler.OnCompleteRemove
import com.github.kagkarlsson.scheduler.task.helper.Tasks
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.json.Json
import kotliquery.queryOf
import no.nav.common.kafka.producer.KafkaProducerClient
import no.nav.mulighetsrommet.admin.gjennomforing.GjennomforingDetaljerService
import no.nav.mulighetsrommet.api.ApiDatabase
import no.nav.mulighetsrommet.api.contracts.gjennomforing.TiltaksgjennomforingV2Dto
import no.nav.mulighetsrommet.model.Tiltakskode
import no.nav.mulighetsrommet.serializers.UUIDSerializer
import no.nav.mulighetsrommet.tasks.DbSchedulerKotlinSerializer
import org.apache.kafka.clients.producer.ProducerRecord
import org.intellij.lang.annotations.Language
import org.slf4j.LoggerFactory
import java.time.Instant
import java.util.UUID

class InitialLoadGjennomforinger(
    private val config: Config,
    private val db: ApiDatabase,
    private val gjennomforinger: GjennomforingDetaljerService,
    private val kafkaProducerClient: KafkaProducerClient<ByteArray, ByteArray?>,
) {
    data class Config(
        val gjennomforinvV2Topic: String,
        val batchSize: Int = 5000,
        val workerCount: Int = 4,
    ) {
        init {
            require(batchSize > 0)
            require(workerCount > 0)
        }
    }

    private val logger = LoggerFactory.getLogger(javaClass)

    @Serializable
    sealed interface Input {
        @Serializable
        @SerialName("ByIds")
        data class ByIds(val ids: List<UUID>) : Input

        @Serializable
        @SerialName("ByTiltakskode")
        data class ByTiltakskode(val tiltakskode: Tiltakskode, val lastProcessedId: UUID? = null) : Input

        @Serializable
        @SerialName("ByAvtale")
        data class ByAvtale(val avtaleId: UUID) : Input
    }

    val task = Tasks
        .custom(javaClass.simpleName, Input::class.java)
        .execute { instance, _ ->
            val input = instance.data

            logger.info("Relaster gjennomføringer på topic input=$input")

            val nextInput = executeBatch(input)
            if (nextInput == null) {
                OnCompleteRemove()
            } else {
                CompletionHandler { complete, operations ->
                    operations.reschedule(complete, complete.timeDone, nextInput)
                }
            }
        }

    private val client = SchedulerClient.Builder
        .create(db.getDatasource(), task)
        .serializer(DbSchedulerKotlinSerializer())
        .build()

    fun schedule(input: Input, id: UUID = UUID.randomUUID(), startTime: Instant = Instant.now()): UUID {
        val instance = task.instance(id.toString(), input)
        client.scheduleIfNotExists(instance, startTime)
        return id
    }

    private fun executeBatch(input: Input): Input? = when (input) {
        is Input.ByIds -> {
            publishBatch(input.ids.take(config.batchSize))
            input.ids.drop(config.batchSize).takeIf { it.isNotEmpty() }?.let { input.copy(ids = it) }
        }

        is Input.ByTiltakskode -> {
            initialLoadByTiltakskode(input.tiltakskode, input.lastProcessedId)?.let { input.copy(lastProcessedId = it) }
        }

        is Input.ByAvtale -> {
            val ids = db.session {
                queries.gjennomforing.getByAvtale(input.avtaleId).map { it.id }
            }
            executeBatch(Input.ByIds(ids))
        }
    }

    private fun initialLoadByTiltakskode(
        tiltakskode: Tiltakskode,
        lastProcessedId: UUID?,
    ): UUID? {
        val ids = getIdsByTiltakskode(tiltakskode, lastProcessedId)
        publishBatch(ids)
        logger.info("Gjennomføringer relastet på topic, tiltakskode=$tiltakskode, antall=${ids.size}")
        return if (ids.size < config.batchSize) null else ids.last()
    }

    private fun publishBatch(ids: List<UUID>) {
        val pending = runBlocking {
            mapConcurrent(ids, config.workerCount, Dispatchers.IO) { id ->
                val dto = gjennomforinger.getTiltaksgjennomforingV2Dto(id)
                if (dto == null) {
                    logger.warn("Ingen gjennomføring med id=$id")
                    null
                } else {
                    kafkaProducerClient.send(toRecord(dto))
                }
            }.filterNotNull()
        }
        pending.forEach { it.get() }
    }

    private fun getIdsByTiltakskode(tiltakskode: Tiltakskode, lastProcessedId: UUID?): List<UUID> {
        val tiltakstypeId = db.session { queries.tiltakstype.getByTiltakskode(tiltakskode).id }
        return db.session {
            @Language("PostgreSQL")
            val query = """
                select id
                from gjennomforing
                where tiltakstype_id = :tiltakstype_id::uuid
                    and (:after_id::uuid is null or id > :after_id::uuid)
                order by id
                limit :limit
            """.trimIndent()
            val params = mapOf(
                "tiltakstype_id" to tiltakstypeId,
                "after_id" to lastProcessedId,
                "limit" to config.batchSize,
            )
            session.list(queryOf(query, params)) { it.uuid("id") }
        }
    }

    private fun toRecord(gjennomforingV2: TiltaksgjennomforingV2Dto): ProducerRecord<ByteArray, ByteArray?> = ProducerRecord(
        config.gjennomforinvV2Topic,
        gjennomforingV2.id.toString().toByteArray(),
        Json.encodeToString(gjennomforingV2).toByteArray(),
    )
}

/** Results are returned in unspecified order. */
private suspend fun <T, R> mapConcurrent(
    items: Iterable<T>,
    workerCount: Int,
    dispatcher: CoroutineDispatcher,
    transform: suspend (T) -> R,
): List<R> = coroutineScope {
    require(workerCount > 0)
    val channel = Channel<T>(workerCount)
    launch {
        items.forEach { channel.send(it) }
        channel.close()
    }

    List(workerCount) {
        async(dispatcher) {
            buildList {
                for (item in channel) {
                    add(transform(item))
                }
            }
        }
    }.awaitAll().flatten()
}
