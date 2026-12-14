package no.nav.mulighetsrommet.api.gjennomforing.task

import com.github.kagkarlsson.scheduler.ScheduledExecution
import com.github.kagkarlsson.scheduler.ScheduledExecutionsFilter
import com.github.kagkarlsson.scheduler.task.TaskInstance
import com.github.kagkarlsson.scheduler.testhelper.ManualScheduler
import com.github.kagkarlsson.scheduler.testhelper.SettableClock
import com.github.kagkarlsson.scheduler.testhelper.TestHelper
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.spyk
import io.mockk.verify
import no.nav.common.kafka.producer.KafkaProducerClient
import no.nav.mulighetsrommet.admin.gjennomforing.GjennomforingDetaljerService
import no.nav.mulighetsrommet.admin.tiltak.TiltakstypeService
import no.nav.mulighetsrommet.api.domain.testing.fixture.ArrangorFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.AvtaleFixtures
import no.nav.mulighetsrommet.api.fixtures.MulighetsrommetTestDomain
import no.nav.mulighetsrommet.api.gjennomforing.task.InitialLoadGjennomforinger.Input
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures
import no.nav.mulighetsrommet.database.kotest.extensions.ApiDatabaseTestListener
import no.nav.mulighetsrommet.model.Tiltakskode
import no.nav.mulighetsrommet.tasks.DbSchedulerKotlinSerializer
import org.apache.kafka.clients.producer.RecordMetadata
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit

class InitialLoadGjennomforingerTest : FunSpec({
    val database = extension(ApiDatabaseTestListener())

    val arenaEnkelAmo = GjennomforingDboFixtures.ArenaEnkelAmo.copy(
        id = UUID.fromString("70000000-0000-0000-0000-000000000001"),
    )
    val enkelAmo = GjennomforingDboFixtures.EnkelAmo.copy(
        id = UUID.fromString("80000000-0000-0000-0000-000000000002"),
    )
    val domain = MulighetsrommetTestDomain(
        arrangorer = listOf(ArrangorFixtures.hovedenhet, ArrangorFixtures.underenhet1),
        avtaler = listOf(AvtaleFixtures.oppfolging),
        gjennomforinger = listOf(GjennomforingDboFixtures.Oppfolging1, arenaEnkelAmo, enkelAmo),
    )

    beforeSpec {
        domain.initialize(database.api)
    }

    val gjennomforinvV2Topic = "topic-v2"
    val startTime = Instant.parse("2026-12-01T10:00:00Z")
    val schedulers = mutableListOf<ManualScheduler>()

    afterEach {
        schedulers.forEach { scheduler ->
            scheduler.getScheduledExecutionsForTask(
                InitialLoadGjennomforinger::class.java.simpleName,
                Input::class.java,
            ).forEach { scheduler.cancel(it.taskInstance) }
            scheduler.stop()
        }
        schedulers.clear()
    }

    fun createTask(
        database: ApiDatabaseTestListener,
        producerClient: KafkaProducerClient<ByteArray, ByteArray?>,
        batchSize: Int = 5000,
        gjennomforinger: GjennomforingDetaljerService = GjennomforingDetaljerService(
            database.admin,
            TiltakstypeService(db = database.admin),
            mockk(),
            mockk(),
            mockk(),
            mockk(),
        ),
    ): InitialLoadGjennomforinger = InitialLoadGjennomforinger(
        InitialLoadGjennomforinger.Config(gjennomforinvV2Topic, batchSize),
        database.api,
        gjennomforinger,
        producerClient,
    )

    fun createProducer(): KafkaProducerClient<ByteArray, ByteArray?> = mockk {
        every { send(any()) } returns CompletableFuture.completedFuture(mockk<RecordMetadata>())
    }

    fun createScheduler(task: InitialLoadGjennomforinger): ManualScheduler {
        val builder = TestHelper.createManualScheduler(database.api.getDatasource(), task.task)
        builder.clock(SettableClock())
        builder.serializer(DbSchedulerKotlinSerializer())
        return builder.build().apply {
            setTime(startTime)
            schedulers.add(this)
        }
    }

    fun scheduleExecution(
        task: InitialLoadGjennomforinger,
        input: Input,
    ): TaskInstance<Input> {
        val id = task.schedule(input, startTime = startTime)
        return task.task.instance(id.toString(), input)
    }

    fun savedExecution(
        scheduler: ManualScheduler,
        instance: TaskInstance<Input>,
    ): ScheduledExecution<Input> {
        return scheduler.getScheduledExecutionsForTask(
            instance.taskName,
            Input::class.java,
            ScheduledExecutionsFilter.all(),
        ).single { it.taskInstance.id == instance.id }
    }

    context("Input.ByIds") {
        test("publiserer bare gjennomføringene med de angitte id-ene") {
            val producerClient = createProducer()
            val task = createTask(database, producerClient)
            val scheduler = createScheduler(task)
            val instance = scheduleExecution(
                task,
                Input.ByIds(listOf(arenaEnkelAmo.id, enkelAmo.id)),
            )

            scheduler.runAnyDueExecutions()

            scheduler.getScheduledExecution(instance).isPresent shouldBe false
            verify(exactly = 2) { producerClient.send(any()) }
            verify(exactly = 1) {
                producerClient.send(match { it.key().decodeToString() == arenaEnkelAmo.id.toString() })
            }
            verify(exactly = 1) {
                producerClient.send(match { it.key().decodeToString() == enkelAmo.id.toString() })
            }
        }
    }

    context("Input.ByAvtale") {
        test("publiserer bare gjennomføringene som tilhører valgt avtale") {
            val producerClient = createProducer()
            val task = createTask(database, producerClient)
            val scheduler = createScheduler(task)
            val instance = scheduleExecution(
                task,
                Input.ByAvtale(AvtaleFixtures.oppfolging.id),
            )

            scheduler.runAnyDueExecutions()

            scheduler.getScheduledExecution(instance).isPresent shouldBe false
            verify(exactly = 1) {
                producerClient.send(
                    match {
                        it.key().decodeToString() == GjennomforingDboFixtures.Oppfolging1.id.toString()
                    },
                )
            }
        }
    }

    context("Input.ByTiltakskode") {
        test("publiserer gjennomføringene for valgt tiltakskode og fullfører siste ufullstendige side") {
            val producerClient = createProducer()

            val task = createTask(database, producerClient)
            val scheduler = createScheduler(task)
            val enkeltplass =
                scheduleExecution(task, Input.ByTiltakskode(Tiltakskode.ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING))

            scheduler.runAnyDueExecutions()

            scheduler.getScheduledExecution(enkeltplass).isPresent shouldBe false
            verify(exactly = 2) { producerClient.send(any()) }
            verify(exactly = 1) {
                producerClient.send(match { it.key().decodeToString() == arenaEnkelAmo.id.toString() })
            }
            verify(exactly = 1) {
                producerClient.send(match { it.key().decodeToString() == enkelAmo.id.toString() })
            }

            val oppfolging = scheduleExecution(task, Input.ByTiltakskode(Tiltakskode.OPPFOLGING))
            scheduler.runAnyDueExecutions()

            scheduler.getScheduledExecution(oppfolging).isPresent shouldBe false
            verify(exactly = 3) { producerClient.send(any()) }
            verify(exactly = 1) {
                producerClient.send(
                    match {
                        it.key().decodeToString() == GjennomforingDboFixtures.Oppfolging1.id.toString()
                    },
                )
            }
        }

        test("beholder markøren ved feil under innlasting og publiserer hele siden på nytt") {
            val gjennomforinger = spyk(
                GjennomforingDetaljerService(
                    database.admin,
                    TiltakstypeService(db = database.admin),
                    mockk(),
                    mockk(),
                    mockk(),
                    mockk(),
                ),
            )
            val published = CountDownLatch(1)
            every { gjennomforinger.getTiltaksgjennomforingV2Dto(enkelAmo.id) } answers {
                published.await(10, TimeUnit.SECONDS) shouldBe true
                throw IllegalStateException("Kunne ikke laste gjennomføring")
            }
            val producerClient = createProducer()
            every { producerClient.send(match { it.key().decodeToString() == arenaEnkelAmo.id.toString() }) } answers {
                published.countDown()
                CompletableFuture.completedFuture(mockk<RecordMetadata>())
            }
            val task = createTask(database, producerClient, batchSize = 2, gjennomforinger = gjennomforinger)
            val scheduler = createScheduler(task)
            val input = Input.ByTiltakskode(Tiltakskode.ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING)
            val instance = scheduleExecution(task, input)

            scheduler.runAnyDueExecutions()

            val failed = savedExecution(scheduler, instance)
            failed.data shouldBe input
            failed.consecutiveFailures shouldBe 1
            verify(exactly = 1) { producerClient.send(any()) }

            every { gjennomforinger.getTiltaksgjennomforingV2Dto(enkelAmo.id) } answers { callOriginal() }
            scheduler.setTime(failed.executionTime)
            scheduler.runAnyDueExecutions()

            savedExecution(scheduler, instance).data shouldBe input.copy(lastProcessedId = enkelAmo.id)
            savedExecution(scheduler, instance).consecutiveFailures shouldBe 0
            verify(exactly = 2) {
                producerClient.send(match { it.key().decodeToString() == arenaEnkelAmo.id.toString() })
            }
            verify(exactly = 1) {
                producerClient.send(match { it.key().decodeToString() == enkelAmo.id.toString() })
            }
        }

        test("publiserer hele siden før bekreftelser avventes og oppdaterer markøren først når alle meldinger er bekreftet") {
            val producerClient = createProducer()
            val task = createTask(database, producerClient, batchSize = 2)
            val scheduler = createScheduler(task)
            val input = Input.ByTiltakskode(Tiltakskode.ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING)
            val instance = scheduleExecution(task, input)
            val first = mockk<Future<RecordMetadata>>()
            val second = mockk<Future<RecordMetadata>>()
            every {
                producerClient.send(
                    match {
                        it.key().decodeToString() == arenaEnkelAmo.id.toString()
                    },
                )
            } returns first
            every { producerClient.send(match { it.key().decodeToString() == enkelAmo.id.toString() }) } returns second
            every { first.get() } answers {
                verify(exactly = 2) { producerClient.send(any()) }
                savedExecution(scheduler, instance).data shouldBe input
                mockk()
            }
            every { second.get() } answers {
                verify(exactly = 2) { producerClient.send(any()) }
                savedExecution(scheduler, instance).data shouldBe input
                mockk()
            }

            scheduler.runAnyDueExecutions()

            savedExecution(scheduler, instance).data shouldBe input.copy(lastProcessedId = enkelAmo.id)
            savedExecution(scheduler, instance).executionTime shouldBe Instant.parse("2026-12-01T10:00:00Z")
            savedExecution(scheduler, instance).isPicked shouldBe false
            verify(exactly = 1) { first.get() }
            verify(exactly = 1) { second.get() }

            scheduler.runAnyDueExecutions()

            scheduler.getScheduledExecution(instance).isPresent shouldBe false
            verify(exactly = 2) { producerClient.send(any()) }
        }

        test("gjenopptar fra siste bekreftede side etter omstart uten å publisere den på nytt") {
            val producerClient = createProducer()
            val task = createTask(database, producerClient, batchSize = 1)
            val scheduler = createScheduler(task)
            val input = Input.ByTiltakskode(Tiltakskode.ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING)
            val instance = scheduleExecution(task, input)
            val failed = CompletableFuture.failedFuture<RecordMetadata>(IllegalStateException("Kafka utilgjengelig"))
            every { producerClient.send(match { it.key().decodeToString() == enkelAmo.id.toString() }) } answers {
                savedExecution(scheduler, instance).data shouldBe input.copy(lastProcessedId = arenaEnkelAmo.id)
                failed
            }

            scheduler.runAnyDueExecutions()

            savedExecution(scheduler, instance).data shouldBe input.copy(lastProcessedId = arenaEnkelAmo.id)
            verify(exactly = 1) { producerClient.send(any()) }

            scheduler.runAnyDueExecutions()

            val failedExecution = savedExecution(scheduler, instance)
            failedExecution.data shouldBe input.copy(lastProcessedId = arenaEnkelAmo.id)
            failedExecution.consecutiveFailures shouldBe 1

            val restartedProducer = createProducer()
            val restartedTask = createTask(database, restartedProducer, batchSize = 1)
            val restartedScheduler = createScheduler(restartedTask)
            restartedScheduler.setTime(failedExecution.executionTime)
            restartedScheduler.runAnyDueExecutions()

            savedExecution(restartedScheduler, instance).data shouldBe input.copy(lastProcessedId = enkelAmo.id)
            savedExecution(restartedScheduler, instance).consecutiveFailures shouldBe 0
            verify(exactly = 1) {
                restartedProducer.send(match { it.key().decodeToString() == enkelAmo.id.toString() })
            }
            verify(exactly = 0) {
                restartedProducer.send(match { it.key().decodeToString() == arenaEnkelAmo.id.toString() })
            }

            restartedScheduler.runAnyDueExecutions()

            restartedScheduler.getScheduledExecution(instance).isPresent shouldBe false
        }

        test("fullfører ikke en ufullstendig siste side når en Kafka-publisering feiler") {
            val producerClient = createProducer()
            val task = createTask(database, producerClient, batchSize = 3)
            val scheduler = createScheduler(task)
            val input = Input.ByTiltakskode(Tiltakskode.ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING)
            val instance = scheduleExecution(task, input)
            every { producerClient.send(match { it.key().decodeToString() == enkelAmo.id.toString() }) } returns
                CompletableFuture.failedFuture(IllegalStateException("Kafka utilgjengelig"))

            scheduler.runAnyDueExecutions()

            savedExecution(scheduler, instance).data shouldBe input
            savedExecution(scheduler, instance).consecutiveFailures shouldBe 1
            verify(exactly = 2) { producerClient.send(any()) }
        }

        test("publiserer bare gjennomføringer etter markøren selv om markørens id ikke finnes") {
            val producerClient = createProducer()
            val task = createTask(database, producerClient, batchSize = 1)
            val scheduler = createScheduler(task)
            val input = Input.ByTiltakskode(
                Tiltakskode.ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING,
                lastProcessedId = UUID.fromString("78000000-0000-0000-0000-000000000000"),
            )
            val instance = scheduleExecution(task, input)

            scheduler.runAnyDueExecutions()

            savedExecution(scheduler, instance).data shouldBe input.copy(lastProcessedId = enkelAmo.id)

            scheduler.runAnyDueExecutions()

            scheduler.getScheduledExecution(instance).isPresent shouldBe false
            verify(exactly = 1) { producerClient.send(any()) }
            verify(exactly = 1) {
                producerClient.send(match { it.key().decodeToString() == enkelAmo.id.toString() })
            }
        }
    }
})
