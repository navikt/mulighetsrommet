package no.nav.mulighetsrommet.api.gjennomforing.service

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.serialization.json.Json
import no.nav.mulighetsrommet.api.ApplicationConfigTest
import no.nav.mulighetsrommet.api.contracts.gjennomforing.TiltaksgjennomforingV2Dto
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingAvtaleStatus
import no.nav.mulighetsrommet.api.domain.testing.fixture.ArrangorFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.TiltakstypeFixtures
import no.nav.mulighetsrommet.api.fixtures.MulighetsrommetTestDomain
import no.nav.mulighetsrommet.database.kotest.extensions.ApiDatabaseTestListener
import no.nav.mulighetsrommet.model.GjennomforingOppstartstype
import no.nav.mulighetsrommet.model.GjennomforingPameldingType
import no.nav.mulighetsrommet.model.GjennomforingStatusType
import no.nav.mulighetsrommet.model.Organisasjonsnummer
import no.nav.mulighetsrommet.model.Tiltakskode
import no.nav.mulighetsrommet.model.Tiltaksnummer
import java.time.LocalDate
import java.util.UUID

class GjennomforingArenaServiceTest : FunSpec({
    val database = extension(ApiDatabaseTestListener())
    val service by lazy { GjennomforingArenaService(database.api) }
    val opprett = OpprettGjennomforingArena(
        id = UUID.randomUUID(),
        tiltakskode = Tiltakskode.INDIVIDUELL_JOBBSTOTTE,
        arrangorId = ArrangorFixtures.underenhet1.id,
        navn = "IPS",
        startDato = LocalDate.of(2025, 1, 1),
        sluttDato = LocalDate.of(2026, 1, 1),
        status = GjennomforingStatusType.GJENNOMFORES,
        deltidsprosent = 100.0,
        antallPlasser = 10,
        arenaTiltaksnummer = Tiltaksnummer("2025#1"),
        arenaAnsvarligEnhet = "0400",
        oppstart = GjennomforingOppstartstype.LOPENDE,
        pameldingType = GjennomforingPameldingType.TRENGER_GODKJENNING,
    )

    beforeEach {
        MulighetsrommetTestDomain(tiltakstyper = listOf(TiltakstypeFixtures.IPS)).initialize(database.api)
    }

    afterEach {
        database.truncateAll()
    }

    test("oppretter Arena-gjennomføring for tiltak i egen regi og publiserer til Kafka") {
        service.upsert(opprett)

        val gjennomforing = service.get(opprett.id)
        gjennomforing.tiltakstype.tiltakskode shouldBe Tiltakskode.INDIVIDUELL_JOBBSTOTTE
        gjennomforing.arrangor.organisasjonsnummer shouldBe Organisasjonsnummer("976663934")
        gjennomforing.navn shouldBe "IPS"
        gjennomforing.startDato shouldBe LocalDate.of(2025, 1, 1)
        gjennomforing.sluttDato shouldBe LocalDate.of(2026, 1, 1)
        gjennomforing.status shouldBe GjennomforingAvtaleStatus.Gjennomfores
        gjennomforing.deltidsprosent shouldBe 100.0
        gjennomforing.antallPlasser shouldBe 10
        gjennomforing.oppstart shouldBe GjennomforingOppstartstype.LOPENDE
        gjennomforing.pameldingType shouldBe GjennomforingPameldingType.TRENGER_GODKJENNING
        gjennomforing.arena?.tiltaksnummer shouldBe Tiltaksnummer("2025#1")
        gjennomforing.arena?.ansvarligNavEnhet shouldBe "0400"

        val record = database.run { queries.kafkaProducerRecord.getRecords(10) }.shouldHaveSize(1).single()
        record.topic shouldBe ApplicationConfigTest.kafka.topics.sisteTiltaksgjennomforingerV2Topic
        record.key.decodeToString() shouldBe opprett.id.toString()
        val published = Json.decodeFromString<TiltaksgjennomforingV2Dto>(record.value.decodeToString())
            .shouldBeInstanceOf<TiltaksgjennomforingV2Dto.Gruppe>()
        published.id shouldBe opprett.id
        published.tiltakskode shouldBe Tiltakskode.INDIVIDUELL_JOBBSTOTTE
        published.navn shouldBe "IPS"
    }

    test("oppdaterer eksisterende Arena-gjennomføring og publiserer endringene") {
        service.upsert(opprett)

        service.upsert(
            opprett.copy(
                navn = "Oppdatert IPS",
                startDato = LocalDate.of(2025, 2, 1),
                sluttDato = LocalDate.of(2025, 12, 31),
                status = GjennomforingStatusType.AVSLUTTET,
                deltidsprosent = 50.0,
                antallPlasser = 5,
                arenaTiltaksnummer = Tiltaksnummer("2025#2"),
                arenaAnsvarligEnhet = "0300",
            ),
        )

        val gjennomforing = service.get(opprett.id)
        gjennomforing.tiltakstype.tiltakskode shouldBe Tiltakskode.INDIVIDUELL_JOBBSTOTTE
        gjennomforing.arrangor.organisasjonsnummer shouldBe Organisasjonsnummer("976663934")
        gjennomforing.navn shouldBe "Oppdatert IPS"
        gjennomforing.startDato shouldBe LocalDate.of(2025, 2, 1)
        gjennomforing.sluttDato shouldBe LocalDate.of(2025, 12, 31)
        gjennomforing.status shouldBe GjennomforingAvtaleStatus.Avsluttet
        gjennomforing.deltidsprosent shouldBe 50.0
        gjennomforing.antallPlasser shouldBe 5
        gjennomforing.arena?.tiltaksnummer shouldBe Tiltaksnummer("2025#2")
        gjennomforing.arena?.ansvarligNavEnhet shouldBe "0300"
        database.run { queries.kafkaProducerRecord.getRecords(10) }.shouldHaveSize(2)
    }

    test("endrer ikke gjennomføringen eller publiserer til Kafka når data er uendret") {
        service.upsert(opprett)
        val previous = service.get(opprett.id)

        service.upsert(opprett)

        service.get(opprett.id) shouldBe previous
        database.run { queries.kafkaProducerRecord.getRecords(10) }.shouldHaveSize(1)
    }
})
