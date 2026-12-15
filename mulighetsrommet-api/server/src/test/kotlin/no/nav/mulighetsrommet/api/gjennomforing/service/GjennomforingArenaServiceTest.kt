package no.nav.mulighetsrommet.api.gjennomforing.service

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.data.forAll
import io.kotest.data.row
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeTypeOf
import kotlinx.serialization.json.Json
import kotliquery.queryOf
import no.nav.mulighetsrommet.admin.tiltak.TiltakstypeService
import no.nav.mulighetsrommet.api.ApplicationConfigTest
import no.nav.mulighetsrommet.api.contracts.gjennomforing.TiltaksgjennomforingV2Dto
import no.nav.mulighetsrommet.api.domain.deltaker.Deltakelsesmengde
import no.nav.mulighetsrommet.api.domain.gjennomforing.Gjennomforing
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingAvtaleStatus
import no.nav.mulighetsrommet.api.domain.testing.fixture.AvtaleFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.DeltakerFixtures
import no.nav.mulighetsrommet.api.domain.tiltak.TiltakstypeFeature
import no.nav.mulighetsrommet.api.fixtures.MulighetsrommetTestDomain
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures.ArenaArbeidsrettetRehabilitering
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures.ArenaEnkelAmo
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures.EnkelAmo
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures.GruppeAmo1
import no.nav.mulighetsrommet.database.kotest.extensions.ApiDatabaseTestListener
import no.nav.mulighetsrommet.model.DeltakerStatusType
import no.nav.mulighetsrommet.model.GjennomforingStatusType
import no.nav.mulighetsrommet.model.Tiltakskode
import no.nav.mulighetsrommet.model.Tiltaksnummer
import java.sql.SQLException
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

class GjennomforingArenaServiceTest : FunSpec({
    val database = extension(ApiDatabaseTestListener())
    val tidspunkt = Instant.parse("2026-12-01T12:00:00.123456Z")
    val deltakerId = UUID.randomUUID()

    fun createDeltaker(
        id: UUID = deltakerId,
        gjennomforingId: UUID = ArenaEnkelAmo.id,
        startDato: LocalDate? = LocalDate.of(2026, 12, 1),
        sluttDato: LocalDate? = LocalDate.of(2027, 6, 1),
        endretTidspunkt: Instant = tidspunkt,
        deltakelsesprosent: Float? = 62.5f,
        deltakelsesmengder: List<Deltakelsesmengde> = emptyList(),
    ) = DeltakerFixtures.createDeltaker(
        id = id,
        gjennomforingId = gjennomforingId,
        startDato = startDato,
        sluttDato = sluttDato,
        endretTidspunkt = endretTidspunkt,
        deltakelsesprosent = deltakelsesprosent,
        dagerPerUke = 2.5f,
        deltakelsesmengder = deltakelsesmengder,
    )

    val deltaker = createDeltaker()

    fun createService(migrert: Boolean = true): GjennomforingArenaService {
        val features = if (migrert) {
            mapOf(
                Tiltakskode.ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING to setOf(TiltakstypeFeature.MIGRERT),
                Tiltakskode.ARBEIDSRETTET_REHABILITERING to setOf(TiltakstypeFeature.MIGRERT),
            )
        } else {
            emptyMap()
        }
        return GjennomforingArenaService(
            database.api,
            TiltakstypeService(TiltakstypeService.Config(features), database.admin),
        )
    }

    fun publiserteGjennomforinger(): List<TiltaksgjennomforingV2Dto.Enkeltplass> = database.run {
        val topic = ApplicationConfigTest.kafka.topics.sisteTiltaksgjennomforingerV2Topic
        queries.kafkaProducerRecord.getRecords(100, listOf(topic)).map { record ->
            val gjennomforing = Json.decodeFromString<TiltaksgjennomforingV2Dto>(record.value.decodeToString())
                .shouldBeTypeOf<TiltaksgjennomforingV2Dto.Enkeltplass>()
            record.key.decodeToString() shouldBe gjennomforing.id.toString()
            gjennomforing
        }
    }

    afterEach {
        database.truncateAll()
    }

    context("oppdaterArenadata") {
        val arenadata = Gjennomforing.ArenaData(Tiltaksnummer("2026#123"), "0400")

        test("oppdaterer Arena-data og publiserer bare når de endres") {
            MulighetsrommetTestDomain(gjennomforinger = listOf(ArenaEnkelAmo)).initialize(database.api)
            val service = createService()

            val oppdatert = service.oppdaterArenadata(ArenaEnkelAmo.id, arenadata)
            oppdatert.arena shouldBe arenadata

            service.oppdaterArenadata(ArenaEnkelAmo.id, arenadata)

            publiserteGjennomforinger().single().id shouldBe ArenaEnkelAmo.id
        }

        test("avviser oppdatering når gjennomføringen ikke finnes") {
            val id = UUID.fromString("735d7544-56de-4080-bcad-aa773beb893a")
            val service = createService()

            shouldThrow<IllegalStateException> {
                service.oppdaterArenadata(id, arenadata)
            }.message shouldBe "Gjennomføring med id $id finnes ikke"

            database.run { queries.gjennomforing.getGjennomforing(id) } shouldBe null
            publiserteGjennomforinger().shouldBeEmpty()
        }

        test("endrer ikke AVTALE eller ENKELTPLASS til ARENA") {
            MulighetsrommetTestDomain(
                avtaler = listOf(AvtaleFixtures.gruppeAmo),
                gjennomforinger = listOf(GruppeAmo1, EnkelAmo),
            ).initialize(database.api)
            val service = createService()

            forAll(row(GruppeAmo1.id), row(EnkelAmo.id)) { id ->
                val original = database.run { queries.gjennomforing.getGjennomforing(id) }.shouldNotBeNull()

                shouldThrow<IllegalStateException> {
                    service.oppdaterArenadata(id, arenadata)
                }.message shouldBe "Gjennomføring med id $id er ikke av type GjennomforingArena"

                database.run { queries.gjennomforing.getGjennomforing(id) } shouldBe original
            }

            publiserteGjennomforinger().shouldBeEmpty()
        }
    }

    context("oppdaterFraDeltaker") {
        beforeEach {
            MulighetsrommetTestDomain(
                gjennomforinger = listOf(ArenaEnkelAmo, ArenaArbeidsrettetRehabilitering, EnkelAmo),
            ).initialize(database.api)
        }

        test("oppdaterer status, datoer og gjeldende deltidsprosent uten å endre andre felt") {
            val service = createService()
            val previous = service.get(ArenaEnkelAmo.id)
            val historikk = listOf(
                Deltakelsesmengde(LocalDate.of(2027, 1, 1), 90f, 5f, tidspunkt),
            )

            service.oppdaterFraDeltaker(createDeltaker(deltakelsesmengder = historikk))

            val current = service.get(ArenaEnkelAmo.id)
            current.status shouldBe GjennomforingAvtaleStatus.Gjennomfores
            current.startDato shouldBe LocalDate.of(2026, 12, 1)
            current.sluttDato shouldBe LocalDate.of(2027, 6, 1)
            current.deltidsprosent shouldBe 62.5
            current.arena shouldBe previous.arena
            current.lopenummer shouldBe previous.lopenummer
            current.navn shouldBe previous.navn

            val publisert = publiserteGjennomforinger().single()
            publisert.id shouldBe ArenaEnkelAmo.id
            publisert.status shouldBe TiltaksgjennomforingV2Dto.Status.GJENNOMFORES
        }

        test("fjerner manglende datoer og bruker 100 prosent uten gjeldende mengde") {
            val service = createService()
            service.oppdaterFraDeltaker(
                createDeltaker(startDato = null, sluttDato = null, deltakelsesprosent = null),
            )

            val current = service.get(ArenaEnkelAmo.id)
            current.startDato shouldBe null
            current.sluttDato shouldBe null
            current.deltidsprosent shouldBe 100.0

            database.run {
                queries.gjennomforing.getAll().items.single { it.id == ArenaEnkelAmo.id }.startDato shouldBe null
            }
        }

        test("mapper gyldige deltakerstatuser for enkeltplass til gjennomføringens generelle status") {
            forAll(
                row(DeltakerStatusType.UTKAST_TIL_PAMELDING, GjennomforingStatusType.GJENNOMFORES),
                row(DeltakerStatusType.SOKT_INN, GjennomforingStatusType.GJENNOMFORES),
                row(DeltakerStatusType.VENTER_PA_OPPSTART, GjennomforingStatusType.GJENNOMFORES),
                row(DeltakerStatusType.DELTAR, GjennomforingStatusType.GJENNOMFORES),
                row(DeltakerStatusType.FULLFORT, GjennomforingStatusType.AVSLUTTET),
                row(DeltakerStatusType.AVBRUTT, GjennomforingStatusType.AVBRUTT),
                row(DeltakerStatusType.IKKE_AKTUELL, GjennomforingStatusType.AVLYST),
                row(DeltakerStatusType.AVBRUTT_UTKAST, GjennomforingStatusType.AVBRUTT),
                row(DeltakerStatusType.FEILREGISTRERT, GjennomforingStatusType.AVBRUTT),
            ) { status, expected ->
                val service = createService()
                service.oppdaterFraDeltaker(deltaker.registrerStatus(status, endretTidspunkt = tidspunkt))
                service.get(ArenaEnkelAmo.id).status.type shouldBe expected
            }
        }

        test("avviser ugyldige deltakerstatuser for enkeltplass uten å endre gjennomføringen") {
            val service = createService()
            val original = service.get(ArenaEnkelAmo.id)

            forAll(
                row(DeltakerStatusType.KLADD),
                row(DeltakerStatusType.PABEGYNT_REGISTRERING),
                row(DeltakerStatusType.VURDERES),
                row(DeltakerStatusType.VENTELISTE),
                row(DeltakerStatusType.HAR_SLUTTET),
            ) { status ->
                shouldThrow<IllegalStateException> {
                    service.oppdaterFraDeltaker(deltaker.registrerStatus(status, endretTidspunkt = tidspunkt))
                }.message shouldBe "Forventet ikke deltaker med status $status for enkeltplasser"

                service.get(ArenaEnkelAmo.id) shouldBe original
                publiserteGjennomforinger().shouldBeEmpty()
            }
        }

        test("publiserer ikke duplikater, men godtar rettelser med samme normaliserte tidspunkt") {
            database.run { repository.deltaker.save(deltaker) }

            val service = createService()
            service.oppdaterFraDeltaker(deltaker)
            service.oppdaterFraDeltaker(deltaker)
            publiserteGjennomforinger().shouldHaveSize(1)

            service.oppdaterFraDeltaker(
                createDeltaker(
                    deltakelsesprosent = 75f,
                    endretTidspunkt = Instant.parse("2026-12-01T12:00:00.123456999Z"),
                ),
            )

            service.get(ArenaEnkelAmo.id).deltidsprosent shouldBe 75.0
            publiserteGjennomforinger().shouldHaveSize(2)
        }

        test("ignorerer hendelse som er eldre enn lagret deltaker") {
            database.run {
                repository.deltaker.save(createDeltaker(endretTidspunkt = Instant.parse("2026-12-02T12:00:00Z")))
            }
            val service = createService()
            service.oppdaterFraDeltaker(deltaker)

            service.get(ArenaEnkelAmo.id).status shouldBe GjennomforingAvtaleStatus.Avsluttet
            publiserteGjennomforinger().shouldBeEmpty()
        }

        test("lar gjennomføringen stå uendret ved melding om en annen deltaker") {
            database.run { repository.deltaker.save(deltaker) }
            val annen = createDeltaker(id = UUID.randomUUID())
            val service = createService()

            service.oppdaterFraDeltaker(annen)

            service.get(ArenaEnkelAmo.id).status shouldBe GjennomforingAvtaleStatus.Avsluttet
            publiserteGjennomforinger().shouldBeEmpty()
        }

        test("lar gjennomføringen stå uendret ved flere lagrede deltakere") {
            database.run {
                repository.deltaker.save(deltaker)
                repository.deltaker.save(createDeltaker(id = UUID.randomUUID(), deltakelsesprosent = 80f))
            }
            val service = createService()
            val previous = service.get(ArenaEnkelAmo.id)

            service.oppdaterFraDeltaker(deltaker)

            service.get(ArenaEnkelAmo.id) shouldBe previous
            publiserteGjennomforinger().shouldBeEmpty()
        }

        test("fjerner datoer og deltidsprosent når deltakeren er feilregistrert") {
            val service = createService()
            service.oppdaterFraDeltaker(deltaker)

            service.oppdaterFraDeltaker(
                deltaker.registrerStatus(
                    DeltakerStatusType.FEILREGISTRERT,
                    endretTidspunkt = Instant.parse("2026-12-02T12:00:00Z"),
                ),
            )

            val current = service.get(ArenaEnkelAmo.id)
            current.status.type shouldBe GjennomforingStatusType.AVBRUTT
            current.startDato shouldBe null
            current.sluttDato shouldBe null
            current.deltidsprosent shouldBe 100.0
            publiserteGjennomforinger().last().status shouldBe TiltaksgjennomforingV2Dto.Status.AVBRUTT
        }

        test("godtar lagret erstatter og ignorerer feilregistrering av tidligere deltaker") {
            val service = createService()
            service.oppdaterFraDeltaker(deltaker)

            val erstatter = createDeltaker(id = UUID.randomUUID(), deltakelsesprosent = 80f)
            database.run { repository.deltaker.save(erstatter) }
            service.oppdaterFraDeltaker(
                deltaker.registrerStatus(
                    DeltakerStatusType.FEILREGISTRERT,
                    endretTidspunkt = tidspunkt,
                ),
            )
            service.get(ArenaEnkelAmo.id).deltidsprosent shouldBe 62.5
            service.oppdaterFraDeltaker(erstatter)

            service.oppdaterFraDeltaker(
                deltaker.registrerStatus(
                    DeltakerStatusType.FEILREGISTRERT,
                    endretTidspunkt = Instant.parse("2026-12-03T12:00:00Z"),
                ),
            )

            val current = service.get(ArenaEnkelAmo.id)
            current.status shouldBe GjennomforingAvtaleStatus.Gjennomfores
            current.startDato shouldBe LocalDate.of(2026, 12, 1)
            current.sluttDato shouldBe LocalDate.of(2027, 6, 1)
            current.deltidsprosent shouldBe 80.0
            publiserteGjennomforinger().shouldHaveSize(2)
        }

        test("ruller tilbake oppdateringen når outbox feiler") {
            val service = createService()
            database.run {
                session.execute(queryOf("alter table kafka_producer_record add constraint avvis_test_insert check (false) not valid"))
            }
            try {
                shouldThrow<SQLException> { service.oppdaterFraDeltaker(deltaker) }
                    .message.shouldNotBeNull().shouldContain("avvis_test_insert")
            } finally {
                database.run {
                    session.execute(queryOf("alter table kafka_producer_record drop constraint avvis_test_insert"))
                }
            }

            val current = service.get(ArenaEnkelAmo.id)
            current.status shouldBe GjennomforingAvtaleStatus.Avsluttet
            current.startDato shouldBe LocalDate.of(2025, 1, 1)
            current.deltidsprosent shouldBe 100.0
            publiserteGjennomforinger().shouldBeEmpty()
        }

        test("oppdaterer ikke Arena-felter før tiltakstypen er migrert") {
            val service = createService(migrert = false)
            service.oppdaterFraDeltaker(deltaker)

            service.get(ArenaEnkelAmo.id).status shouldBe GjennomforingAvtaleStatus.Avsluttet
            publiserteGjennomforinger().shouldBeEmpty()
        }

        test("oppdaterer ikke Arena-gjennomføring med løpende oppstart") {
            createService().oppdaterFraDeltaker(createDeltaker(gjennomforingId = ArenaArbeidsrettetRehabilitering.id))

            publiserteGjennomforinger().shouldBeEmpty()
        }

        test("oppdaterer ikke gjennomføring som allerede er migrert til ENKELTPLASS") {
            createService().oppdaterFraDeltaker(createDeltaker(gjennomforingId = EnkelAmo.id))

            database.run {
                queries.gjennomforing.getGjennomforingEnkeltplassOrError(EnkelAmo.id).shouldNotBeNull()
            }
            publiserteGjennomforinger().shouldBeEmpty()
        }
    }
})
