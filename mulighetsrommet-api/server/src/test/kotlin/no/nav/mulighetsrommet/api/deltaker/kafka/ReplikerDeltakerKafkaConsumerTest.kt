package no.nav.mulighetsrommet.api.deltaker.kafka

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.should
import io.kotest.matchers.shouldBe
import io.mockk.clearAllMocks
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import no.nav.mulighetsrommet.admin.deltaker.ReplikerDeltakerUseCase
import no.nav.mulighetsrommet.api.deltaker.kafka.AmtDeltakerEksternV1DtoFixtures.createAmtDeltakerDto
import no.nav.mulighetsrommet.api.deltaker.kafka.AmtDeltakerEksternV1DtoFixtures.createAmtDeltakerStatusDto
import no.nav.mulighetsrommet.api.domain.deltaker.Deltaker
import no.nav.mulighetsrommet.api.domain.testing.fixture.AvtaleFixtures
import no.nav.mulighetsrommet.api.fixtures.MulighetsrommetTestDomain
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures.AFT1
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures.EnkelAmo
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures.Oppfolging1
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures.VTA1
import no.nav.mulighetsrommet.api.utbetaling.service.GenererUtbetalingService
import no.nav.mulighetsrommet.database.kotest.extensions.ApiDatabaseTestListener
import no.nav.mulighetsrommet.model.DeltakerStatus
import no.nav.mulighetsrommet.model.DeltakerStatusType
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

class ReplikerDeltakerKafkaConsumerTest : FunSpec({
    val database = extension(ApiDatabaseTestListener())

    fun createConsumer(
        oppdaterUtbetaling: GenererUtbetalingService = mockk(relaxed = true),
    ): ReplikerDeltakerKafkaConsumer {
        return ReplikerDeltakerKafkaConsumer(
            replikerDeltaker = ReplikerDeltakerUseCase(database.admin),
            genererUtbetalingService = oppdaterUtbetaling,
        )
    }

    context("konsumering av deltakere") {
        val opprettetTidspunkt = LocalDateTime.of(2023, 3, 1, 0, 0, 0)
        val opprettetInstant = opprettetTidspunkt.tilNorskInstant()

        val amtDeltaker1 = createAmtDeltakerDto(
            gjennomforingId = Oppfolging1.id,
            status = DeltakerStatusType.VENTER_PA_OPPSTART,
            personIdent = "12345678910",
            endretTidspunkt = opprettetTidspunkt,
        )

        val amtDeltaker2 = createAmtDeltakerDto(
            gjennomforingId = Oppfolging1.id,
            status = DeltakerStatusType.VENTER_PA_OPPSTART,
            personIdent = "12345678911",
            endretTidspunkt = opprettetTidspunkt,
        )

        val domain = MulighetsrommetTestDomain(
            avtaler = listOf(AvtaleFixtures.oppfolging, AvtaleFixtures.AFT, AvtaleFixtures.VTA),
            gjennomforinger = listOf(Oppfolging1, AFT1, VTA1, EnkelAmo),
        )

        beforeEach {
            domain.initialize(database.api)
        }

        afterEach {
            database.truncateAll()
        }

        test("lagrer deltakere fra topic") {
            val deltakerConsumer = createConsumer()

            deltakerConsumer.consume(amtDeltaker1.id, Json.encodeToJsonElement(amtDeltaker1))
            deltakerConsumer.consume(amtDeltaker2.id, Json.encodeToJsonElement(amtDeltaker2))

            database.run {
                repository.deltaker.getByGjennomforing(Oppfolging1.id).shouldContainExactlyInAnyOrder(
                    Deltaker.opprett(
                        id = amtDeltaker1.id,
                        gjennomforingId = Oppfolging1.id,
                        startDato = null,
                        sluttDato = null,
                        status = DeltakerStatus(
                            type = DeltakerStatusType.VENTER_PA_OPPSTART,
                            aarsak = null,
                            opprettetTidspunkt = opprettetInstant,
                        ),
                        registrertTidspunkt = opprettetInstant,
                        endretTidspunkt = opprettetInstant,
                        deltakelsesmengder = listOf(),
                        innholdAnnet = "Prisinformasjon",
                        navVeileder = null,
                    ),
                    Deltaker.opprett(
                        id = amtDeltaker2.id,
                        gjennomforingId = Oppfolging1.id,
                        startDato = null,
                        sluttDato = null,
                        status = DeltakerStatus(
                            type = DeltakerStatusType.VENTER_PA_OPPSTART,
                            aarsak = null,
                            opprettetTidspunkt = opprettetInstant,
                        ),
                        registrertTidspunkt = opprettetInstant,
                        endretTidspunkt = opprettetInstant,
                        deltakelsesmengder = listOf(),
                        innholdAnnet = "Prisinformasjon",
                        navVeileder = null,
                    ),
                )
            }
        }

        test("lagrer deltakere for enkeltplass-tiltak") {
            val deltakerConsumer = createConsumer()

            deltakerConsumer.consume(
                amtDeltaker1.id,
                Json.encodeToJsonElement(amtDeltaker1.copy(gjennomforingId = EnkelAmo.id)),
            )

            database.run {
                repository.deltaker.getByGjennomforing(EnkelAmo.id).shouldHaveSize(1).first().should {
                    it.id shouldBe amtDeltaker1.id
                    it.gjennomforingId shouldBe EnkelAmo.id
                }
            }
        }

        test("lagrer gjeldende deltakelsesmengde") {
            val consumer = createConsumer()
            val deltaker = amtDeltaker1.copy(deltakelsesprosent = 62.5f, dagerPerUke = 2.5f)

            consumer.consume(deltaker.id, Json.encodeToJsonElement(deltaker))

            database.run {
                val lagret = repository.deltaker.get(deltaker.id).shouldNotBeNull()
                lagret.deltakelsesprosent shouldBe 62.5f
                lagret.dagerPerUke shouldBe 2.5f
            }

            consumer.consume(
                deltaker.id,
                Json.encodeToJsonElement(deltaker.copy(deltakelsesprosent = null, dagerPerUke = null)),
            )

            database.run {
                val lagret = repository.deltaker.get(deltaker.id).shouldNotBeNull()
                lagret.deltakelsesprosent shouldBe null
                lagret.dagerPerUke shouldBe null
            }
        }

        test("leser eldre meldinger uten gjeldende deltakelsesmengde") {
            val payload = JsonObject(
                Json.encodeToJsonElement(amtDeltaker1).jsonObject - setOf("deltakelsesprosent", "dagerPerUke"),
            )

            createConsumer().consume(amtDeltaker1.id, payload)

            database.run {
                val lagret = repository.deltaker.get(amtDeltaker1.id).shouldNotBeNull()
                lagret.deltakelsesprosent shouldBe null
                lagret.dagerPerUke shouldBe null
            }
        }

        test("sletter deltakere ved tombstone-meldinger") {
            database.run {
                repository.deltaker.save(amtDeltaker1.toDeltaker())
            }

            val deltakerConsumer = createConsumer()
            deltakerConsumer.consume(amtDeltaker1.id, JsonNull)

            database.run {
                repository.deltaker.getByGjennomforing(EnkelAmo.id).shouldBeEmpty()
            }
        }

        test("sletter deltakere med status FEILREGISTRERT") {
            database.run {
                repository.deltaker.save(amtDeltaker1.toDeltaker())
            }

            val deltakerConsumer = createConsumer()
            val feilregistrertDeltaker1 = amtDeltaker1.copy(
                status = createAmtDeltakerStatusDto(DeltakerStatusType.FEILREGISTRERT),
            )
            deltakerConsumer.consume(feilregistrertDeltaker1.id, Json.encodeToJsonElement(feilregistrertDeltaker1))

            database.run {
                repository.deltaker.getByGjennomforing(EnkelAmo.id).shouldBeEmpty()
            }
        }

        test("overskriver ikke deltakelser når tidspunkt for endring er eldre enn det som er lagret i databasen") {
            val deltakerConsumer = createConsumer()

            val id = UUID.randomUUID()

            val deltarTidspunkt = LocalDateTime.of(2023, 2, 1, 0, 0, 0)
            val amtDeltakerDeltar = createAmtDeltakerDto(
                id = id,
                gjennomforingId = AFT1.id,
                personIdent = "12345678910",
                status = DeltakerStatusType.DELTAR,
                endretTidspunkt = deltarTidspunkt,
            )

            val avbruttTidspunkt = LocalDateTime.of(2023, 3, 1, 0, 0, 0)
            val avbruttInstant = avbruttTidspunkt.tilNorskInstant()
            val amtDeltakerAvbrutt = createAmtDeltakerDto(
                id = id,
                gjennomforingId = AFT1.id,
                personIdent = "12345678910",
                status = DeltakerStatusType.AVBRUTT,
                endretTidspunkt = avbruttTidspunkt,
            )

            deltakerConsumer.consume(id, Json.encodeToJsonElement(amtDeltakerAvbrutt))

            database.run {
                repository.deltaker.get(id).shouldNotBeNull().should {
                    it.status.type shouldBe DeltakerStatusType.AVBRUTT
                    it.endretTidspunkt shouldBe avbruttInstant
                }
            }

            deltakerConsumer.consume(id, Json.encodeToJsonElement(amtDeltakerDeltar))

            database.run {
                repository.deltaker.get(id).shouldNotBeNull().should {
                    it.status.type shouldBe DeltakerStatusType.AVBRUTT
                    it.endretTidspunkt shouldBe Instant.parse("2023-02-28T23:00:00Z")
                }
            }
        }

        test("overskriver deltakelser når tidspunkt for endring (avkortet til mikrosekunder) er det samme som det som er lagret i databasen") {
            val deltakerConsumer = createConsumer()

            val id = UUID.randomUUID()

            val tidspunktKafka = LocalDateTime.parse("2023-03-01T00:00:00.123456789")
            val tidspunktDatabase = Instant.parse("2023-02-28T23:00:00.123456Z")

            val amtDeltakerDeltar = createAmtDeltakerDto(
                id = id,
                gjennomforingId = AFT1.id,
                personIdent = "12345678910",
                status = DeltakerStatusType.DELTAR,
                endretTidspunkt = tidspunktKafka,
            )

            val amtDeltakerAvbrutt = createAmtDeltakerDto(
                id = id,
                gjennomforingId = AFT1.id,
                personIdent = "12345678910",
                status = DeltakerStatusType.AVBRUTT,
                endretTidspunkt = tidspunktKafka,
            )

            deltakerConsumer.consume(id, Json.encodeToJsonElement(amtDeltakerDeltar))

            database.run {
                repository.deltaker.get(id).shouldNotBeNull().should {
                    it.status.type shouldBe DeltakerStatusType.DELTAR
                    it.endretTidspunkt shouldBe tidspunktDatabase
                }
            }

            deltakerConsumer.consume(id, Json.encodeToJsonElement(amtDeltakerAvbrutt))

            database.run {
                repository.deltaker.get(id).shouldNotBeNull().should {
                    it.status.type shouldBe DeltakerStatusType.AVBRUTT
                    it.endretTidspunkt shouldBe tidspunktDatabase
                }
            }
        }
    }

    context("deltakelser for utbetaling") {
        val oppdaterUtbetaling: GenererUtbetalingService = mockk()

        val opprettetTidspunkt = LocalDateTime.of(2023, 3, 1, 0, 0, 0)
        val amtDeltaker1 = createAmtDeltakerDto(
            gjennomforingId = AFT1.id,
            status = DeltakerStatusType.DELTAR,
            personIdent = "12345678910",
            endretTidspunkt = opprettetTidspunkt,
        )

        val domain = MulighetsrommetTestDomain(
            avtaler = listOf(AvtaleFixtures.AFT),
            gjennomforinger = listOf(AFT1),
        )

        beforeEach {
            domain.initialize(database.api)

            coEvery { oppdaterUtbetaling.skedulerOppdaterUtbetalingerForGjennomforing(any(), any()) } returns Unit
        }

        afterEach {
            database.truncateAll()

            clearAllMocks()
        }

        test("trigger at utbetaling for aktuell gjennomføring beregnes på nytt") {
            val deltakerConsumer = createConsumer(oppdaterUtbetaling = oppdaterUtbetaling)

            deltakerConsumer.consume(amtDeltaker1.id, Json.encodeToJsonElement(amtDeltaker1))

            coVerify(exactly = 1) {
                oppdaterUtbetaling.skedulerOppdaterUtbetalingerForGjennomforing(AFT1.id, any())
            }
        }

        test("trigger at utbetaling for aktuell gjennomføring beregnes på nytt ved feilregistrert deltaker") {
            val deltakerConsumer = createConsumer(oppdaterUtbetaling = oppdaterUtbetaling)

            val feilregistrert = amtDeltaker1.copy(
                status = createAmtDeltakerStatusDto(DeltakerStatusType.FEILREGISTRERT),
            )
            deltakerConsumer.consume(feilregistrert.id, Json.encodeToJsonElement(feilregistrert))

            coVerify(exactly = 1) {
                oppdaterUtbetaling.skedulerOppdaterUtbetalingerForGjennomforing(AFT1.id, any())
            }
        }

        test("trigger at utbetaling for aktuell gjennomføring beregnes på nytt ved ikke aktuell deltaker") {
            val deltakerConsumer = createConsumer(oppdaterUtbetaling = oppdaterUtbetaling)

            val ikkeAktuell = amtDeltaker1.copy(
                status = createAmtDeltakerStatusDto(DeltakerStatusType.IKKE_AKTUELL),
            )
            deltakerConsumer.consume(ikkeAktuell.id, Json.encodeToJsonElement(ikkeAktuell))

            coVerify(exactly = 1) {
                oppdaterUtbetaling.skedulerOppdaterUtbetalingerForGjennomforing(AFT1.id, any())
            }
        }

        test("trigger ikke ny beregning når deltaker er uendret") {
            database.run {
                repository.deltaker.save(amtDeltaker1.toDeltaker())
            }

            val deltakerConsumer = createConsumer(oppdaterUtbetaling = oppdaterUtbetaling)

            deltakerConsumer.consume(amtDeltaker1.id, Json.encodeToJsonElement(amtDeltaker1))

            coVerify(exactly = 0) {
                oppdaterUtbetaling.skedulerOppdaterUtbetalingerForGjennomforing(any(), any())
            }
        }
    }
})
