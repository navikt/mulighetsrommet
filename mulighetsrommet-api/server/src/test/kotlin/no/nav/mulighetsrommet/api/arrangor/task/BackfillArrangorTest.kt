package no.nav.mulighetsrommet.api.arrangor.task

import arrow.core.left
import arrow.core.right
import com.github.kagkarlsson.scheduler.ScheduledExecutionsFilter
import com.github.kagkarlsson.scheduler.testhelper.ManualScheduler
import com.github.kagkarlsson.scheduler.testhelper.SettableClock
import com.github.kagkarlsson.scheduler.testhelper.TestHelper
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import no.nav.mulighetsrommet.admin.arrangor.SyncArrangor
import no.nav.mulighetsrommet.admin.arrangor.SyncArrangorError
import no.nav.mulighetsrommet.admin.arrangor.SyncArrangorUseCase
import no.nav.mulighetsrommet.admin.enhetsregister.EnhetsregisterError
import no.nav.mulighetsrommet.api.domain.testing.fixture.ArrangorFixtures
import no.nav.mulighetsrommet.api.fixtures.MulighetsrommetTestDomain
import no.nav.mulighetsrommet.database.kotest.extensions.ApiDatabaseTestListener
import no.nav.mulighetsrommet.tasks.DbSchedulerKotlinSerializer
import java.time.Instant

class BackfillArrangorTest : FunSpec({
    val database = extension(ApiDatabaseTestListener())
    val hovedenhet = ArrangorFixtures.hovedenhet
    val sisteIForsteBatch = ArrangorFixtures.underenhet2
    val sisteArrangor = ArrangorFixtures.underenhet1
    val domain = MulighetsrommetTestDomain(arrangorer = listOf(hovedenhet, sisteIForsteBatch, sisteArrangor))
    val startTime = Instant.parse("2026-12-16T10:00:00Z")

    lateinit var syncArrangor: SyncArrangorUseCase
    lateinit var backfill: BackfillArrangor
    lateinit var scheduler: ManualScheduler

    fun scheduledTasks() = scheduler.getScheduledExecutionsForTask(
        backfill.task.name,
        BackfillArrangor.Input::class.java,
        ScheduledExecutionsFilter.all(),
    )

    beforeEach {
        domain.initialize(database.api)
        syncArrangor = mockk {
            coEvery { execute(any<SyncArrangor>()) } returns hovedenhet.right()
        }
        backfill = BackfillArrangor(database.api, syncArrangor, batchSize = 2)
        scheduler = TestHelper.createManualScheduler(database.api.getDatasource(), backfill.task)
            .apply {
                clock(SettableClock())
                serializer(DbSchedulerKotlinSerializer())
            }
            .build()
        scheduler.setTime(startTime)
        backfill.schedule(startTime)
    }

    afterEach {
        scheduler.stop()
        database.truncateAll()
    }

    test("synkroniserer en batch om gangen") {
        val sisteSync = SyncArrangor(sisteArrangor.organisasjonsnummer)

        scheduler.runAnyDueExecutions()

        scheduledTasks().single().data?.sistBehandlet shouldBe sisteIForsteBatch.organisasjonsnummer
        coVerify(exactly = 0) { syncArrangor.execute(sisteSync) }

        scheduler.runAnyDueExecutions()

        scheduledTasks().shouldBeEmpty()
        coVerify(exactly = 1) {
            syncArrangor.execute(SyncArrangor(hovedenhet.organisasjonsnummer))
            syncArrangor.execute(SyncArrangor(sisteIForsteBatch.organisasjonsnummer))
            syncArrangor.execute(sisteSync)
        }
    }

    test("starter batchen om igjen ved feil og beholder sist behandlet organisasjonsnummer") {
        val sisteSync = SyncArrangor(sisteArrangor.organisasjonsnummer)
        coEvery { syncArrangor.execute(sisteSync) } returnsMany listOf(
            SyncArrangorError.Enhetsregister(EnhetsregisterError.Feil).left(),
            sisteArrangor.right(),
        )

        scheduler.runAnyDueExecutions()
        scheduler.runAnyDueExecutions()

        val feiletOppgave = scheduledTasks().single()
        feiletOppgave.data?.sistBehandlet shouldBe sisteIForsteBatch.organisasjonsnummer
        feiletOppgave.consecutiveFailures shouldBe 1

        scheduler.setTime(feiletOppgave.executionTime)
        scheduler.runAnyDueExecutions()

        scheduledTasks().shouldBeEmpty()
        coVerify(exactly = 2) { syncArrangor.execute(sisteSync) }
    }
})
