package no.nav.mulighetsrommet.api.arenaadapter

import io.kotest.assertions.throwables.shouldThrowExactly
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.should
import io.kotest.matchers.shouldBe
import io.mockk.mockk
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import no.nav.mulighetsrommet.admin.arrangor.SyncArrangorUseCase
import no.nav.mulighetsrommet.admin.endringshistorikk.EndringshistorikkType
import no.nav.mulighetsrommet.admin.gjennomforing.GjennomforingAvtaleService
import no.nav.mulighetsrommet.admin.gjennomforing.GjennomforingEnkeltplassService
import no.nav.mulighetsrommet.admin.tiltak.TiltakstypeService
import no.nav.mulighetsrommet.api.ApplicationConfigTest
import no.nav.mulighetsrommet.api.contracts.gjennomforing.TiltaksgjennomforingV2Dto
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingAvtaleStatus
import no.nav.mulighetsrommet.api.domain.testing.fixture.ArrangorFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.AvtaleFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.TiltakstypeFixtures
import no.nav.mulighetsrommet.api.domain.tiltak.TiltakstypeFeature
import no.nav.mulighetsrommet.api.fixtures.MulighetsrommetTestDomain
import no.nav.mulighetsrommet.api.gjennomforing.service.GjennomforingArenaService
import no.nav.mulighetsrommet.api.gjennomforing.service.PersonaliaServicePort
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures
import no.nav.mulighetsrommet.api.utbetaling.service.PersonaliaService
import no.nav.mulighetsrommet.arena.ArenaGjennomforingDbo
import no.nav.mulighetsrommet.arena.Avslutningsstatus
import no.nav.mulighetsrommet.database.kotest.extensions.ApiDatabaseTestListener
import no.nav.mulighetsrommet.model.Arena
import no.nav.mulighetsrommet.model.Organisasjonsnummer
import no.nav.mulighetsrommet.model.Tiltakskode
import no.nav.mulighetsrommet.model.Tiltaksnummer
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

class ArenaAdapterServiceTest : FunSpec({
    val database = extension(ApiDatabaseTestListener())

    fun createArenaAdapterService(
        personaliaService: PersonaliaService = mockk(),
        features: Map<Tiltakskode, Set<TiltakstypeFeature>> = mapOf(),
    ): ArenaAdapterService {
        val tiltakstypeService = TiltakstypeService(
            TiltakstypeService.Config(features),
            database.admin,
        )
        return ArenaAdapterService(
            db = database.api,
            arrangor = SyncArrangorUseCase(database.admin, mockk()),
            tiltakstypeService = tiltakstypeService,
            gjennomforingEnkeltplassService = GjennomforingEnkeltplassService(
                database.admin,
                PersonaliaServicePort(personaliaService),
                tiltakstypeService,
            ),
            gjennomforingAvtaleService = GjennomforingAvtaleService(
                db = database.admin,
                navAnsattService = mockk(),
            ),
            gjennomforingArenaService = GjennomforingArenaService(
                database.api,
            ),
        )
    }

    context("tiltak i egen regi") {
        val gjennomforing = ArenaGjennomforingDbo(
            id = UUID.randomUUID(),
            sanityId = null,
            navn = "IPS",
            arenaKode = TiltakstypeFixtures.IPS.arenakode!!,
            tiltaksnummer = "2020#12345",
            arrangorOrganisasjonsnummer = "976663934",
            startDato = LocalDate.now(),
            sluttDato = LocalDate.now().plusYears(1),
            arenaAnsvarligEnhet = "0400",
            avslutningsstatus = Avslutningsstatus.IKKE_AVSLUTTET,
            apentForPamelding = true,
            antallPlasser = 10,
            avtaleId = null,
            deltidsprosent = 100.0,
        )

        beforeEach {
            MulighetsrommetTestDomain(
                navEnheter = listOf(NavEnhetFixtures.Innlandet, NavEnhetFixtures.Gjovik),
                tiltakstyper = listOf(TiltakstypeFixtures.IPS),
            ).initialize(database.api)
        }

        afterEach {
            database.truncateAll()
        }

        test("should not upsert egen regi-tiltak") {
            val service = createArenaAdapterService()

            service.upsertTiltaksgjennomforing(gjennomforing)

            database.run {
                queries.gjennomforing.getAll().items.shouldBeEmpty()
            }
        }

        test("should save egen regi-tiltak as tiltak_beskrivelse") {
            val service = createArenaAdapterService()

            service.upsertTiltaksgjennomforing(gjennomforing)

            database.run {
                queries.tiltakBeskrivelse.get(gjennomforing.id).shouldNotBeNull().should {
                    it.id shouldBe gjennomforing.id
                    it.navn shouldBe gjennomforing.navn
                    it.tiltaksnummer shouldBe gjennomforing.tiltaksnummer
                    it.publisert shouldBe false
                }
            }
        }

        test("should delete egen regi-tiltak from sanity") {
            val service = createArenaAdapterService()

            service.upsertTiltaksgjennomforing(gjennomforing)

            database.run {
                queries.tiltakBeskrivelse.get(gjennomforing.id).shouldNotBeNull()
            }

            service.deleteTiltakBeskrivelse(gjennomforing.id)

            database.run {
                queries.tiltakBeskrivelse.get(gjennomforing.id).shouldBeNull()
            }
        }

        test("should not publish egen regi-tiltak to kafka") {
            val service = createArenaAdapterService()

            service.upsertTiltaksgjennomforing(gjennomforing)

            database.run {
                queries.kafkaProducerRecord.getRecords(10).shouldHaveSize(0)
            }
        }
    }

    context("gruppetiltak") {
        afterEach {
            database.truncateAll()
        }

        test("opprettes ikke når tiltakstype ikke er migrert") {
            MulighetsrommetTestDomain(
                navEnheter = listOf(NavEnhetFixtures.Innlandet, NavEnhetFixtures.Gjovik),
                tiltakstyper = listOf(TiltakstypeFixtures.Oppfolging),
                avtaler = listOf(AvtaleFixtures.oppfolging),
            ).initialize(database.api)

            val service = createArenaAdapterService(
                features = mapOf(Tiltakskode.OPPFOLGING to setOf()),
            )

            val arenaGjennomforing = ArenaGjennomforingDbo(
                id = UUID.randomUUID(),
                navn = "Oppfølging",
                sanityId = null,
                arenaKode = TiltakstypeFixtures.Oppfolging.arenakode!!,
                tiltaksnummer = "2020#12345",
                arrangorOrganisasjonsnummer = "976663934",
                startDato = LocalDate.now(),
                sluttDato = LocalDate.now().plusYears(1),
                arenaAnsvarligEnhet = "0400",
                avslutningsstatus = Avslutningsstatus.IKKE_AVSLUTTET,
                apentForPamelding = true,
                antallPlasser = 10,
                avtaleId = null,
                deltidsprosent = 100.0,
            )

            val exception = shouldThrowExactly<IllegalArgumentException> {
                service.upsertTiltaksgjennomforing(arenaGjennomforing)
            }
            exception.message shouldBe "Forventet ikke å motta nye gjennomføringer for tiltakskode=INDOPPFAG fordi alle gruppetiltak skal være migrert"
        }

        test("oppdaterer arena-felter når tiltakstype er migrert") {
            val gjennomforing1 = GjennomforingDboFixtures.Oppfolging1.copy(
                startDato = LocalDate.now(),
                sluttDato = LocalDate.now().plusDays(1),
            )

            MulighetsrommetTestDomain(
                navEnheter = listOf(
                    NavEnhetFixtures.Innlandet,
                    NavEnhetFixtures.Gjovik,
                    NavEnhetFixtures.Oslo,
                    NavEnhetFixtures.TiltakOslo,
                ),
                arrangorer = listOf(
                    ArrangorFixtures.hovedenhet,
                    ArrangorFixtures.underenhet1,
                    ArrangorFixtures.underenhet2,
                ),
                tiltakstyper = listOf(TiltakstypeFixtures.Oppfolging),
                avtaler = listOf(AvtaleFixtures.oppfolging),
                gjennomforinger = listOf(gjennomforing1),
            ).initialize(database.api)

            val arenaDbo = ArenaGjennomforingDbo(
                id = gjennomforing1.id,
                sanityId = null,
                navn = "Endet navn",
                arenaKode = TiltakstypeFixtures.Oppfolging.arenakode!!,
                tiltaksnummer = "2024#2024",
                arrangorOrganisasjonsnummer = ArrangorFixtures.underenhet2.organisasjonsnummer.value,
                startDato = LocalDate.of(2024, 1, 1),
                sluttDato = LocalDate.of(2024, 1, 1),
                arenaAnsvarligEnhet = NavEnhetFixtures.TiltakOslo.enhetsnummer.value,
                avslutningsstatus = Avslutningsstatus.AVSLUTTET,
                apentForPamelding = false,
                antallPlasser = 100,
                avtaleId = null,
                deltidsprosent = 1.0,
            )

            val service = createArenaAdapterService(
                features = mapOf(Tiltakskode.OPPFOLGING to setOf(TiltakstypeFeature.MIGRERT)),
            )

            service.upsertTiltaksgjennomforing(arenaDbo)

            database.run {
                queries.gjennomforing.getGjennomforingAvtaleOrError(gjennomforing1.id).should {
                    it.arena?.tiltaksnummer shouldBe Tiltaksnummer("2024#2024")
                    it.arena?.ansvarligNavEnhet shouldBe "0387"
                    it.status shouldBe GjennomforingAvtaleStatus.Gjennomfores
                    it.avtaleId shouldBe gjennomforing1.avtaleId
                    it.navn shouldBe gjennomforing1.navn
                    it.arrangor.organisasjonsnummer shouldBe ArrangorFixtures.underenhet1.organisasjonsnummer
                    it.startDato shouldBe gjennomforing1.startDato
                    it.sluttDato shouldBe gjennomforing1.sluttDato
                    it.antallPlasser shouldBe gjennomforing1.antallPlasser
                    it.oppstart shouldBe gjennomforing1.oppstart
                    it.deltidsprosent shouldBe gjennomforing1.deltidsprosent
                }
            }
        }

        test("skal publisere til kafka når det er endringer fra Arena") {
            val gjennomforing1 = GjennomforingDboFixtures.Oppfolging1

            MulighetsrommetTestDomain(
                navEnheter = listOf(NavEnhetFixtures.Innlandet, NavEnhetFixtures.Gjovik),
                arrangorer = listOf(ArrangorFixtures.hovedenhet, ArrangorFixtures.underenhet1),
                tiltakstyper = listOf(TiltakstypeFixtures.Oppfolging),
                avtaler = listOf(AvtaleFixtures.oppfolging),
                gjennomforinger = listOf(gjennomforing1),
            ).initialize(database.api)

            val service = createArenaAdapterService(
                features = mapOf(Tiltakskode.OPPFOLGING to setOf(TiltakstypeFeature.MIGRERT)),
            )

            val arenaGjennomforing = ArenaGjennomforingDbo(
                id = gjennomforing1.id,
                navn = "Oppfølging",
                sanityId = null,
                arenaKode = TiltakstypeFixtures.Oppfolging.arenakode!!,
                tiltaksnummer = "2021#12345",
                arrangorOrganisasjonsnummer = "976663934",
                startDato = LocalDate.now(),
                sluttDato = LocalDate.now().plusYears(1),
                arenaAnsvarligEnhet = "0400",
                avslutningsstatus = Avslutningsstatus.IKKE_AVSLUTTET,
                apentForPamelding = true,
                antallPlasser = 10,
                avtaleId = null,
                deltidsprosent = 100.0,
            )

            service.upsertTiltaksgjennomforing(arenaGjennomforing)

            database.run {
                queries.kafkaProducerRecord.getRecords(10).shouldHaveSize(1).should { (first) ->
                    first.topic shouldBe ApplicationConfigTest.kafka.topics.sisteTiltaksgjennomforingerV2Topic
                    first.key shouldBe gjennomforing1.id.toString().toByteArray()
                    Json.decodeFromString<TiltaksgjennomforingV2Dto>(first.value.decodeToString()).id shouldBe gjennomforing1.id
                }
            }

            // Ny upsert med samme payload
            service.upsertTiltaksgjennomforing(arenaGjennomforing)

            // Verifiser at ny upsert ikke produserer meldinger når payload er den samme
            database.run {
                queries.kafkaProducerRecord.getRecords(10).shouldHaveSize(1)
            }
        }
    }

    context("enkeltplasser") {
        beforeEach {
            MulighetsrommetTestDomain(
                navEnheter = listOf(NavEnhetFixtures.Innlandet, NavEnhetFixtures.Gjovik, NavEnhetFixtures.Oslo),
                tiltakstyper = listOf(TiltakstypeFixtures.EnkelAmo),
            ).initialize(database.api)
        }

        afterEach {
            database.truncateAll()
        }

        val arenaGjennomforing = ArenaGjennomforingDbo(
            id = UUID.randomUUID(),
            navn = "En enkeltplass",
            sanityId = null,
            arenaKode = TiltakstypeFixtures.EnkelAmo.arenakode!!,
            tiltaksnummer = "2025#1",
            arrangorOrganisasjonsnummer = "976663934",
            startDato = LocalDate.now(),
            sluttDato = null,
            arenaAnsvarligEnhet = "0400",
            avslutningsstatus = Avslutningsstatus.IKKE_AVSLUTTET,
            apentForPamelding = true,
            antallPlasser = 1,
            avtaleId = null,
            deltidsprosent = 100.0,
        )

        test("oppretter enkeltplass som Arena-gjennomføring") {
            val service = createArenaAdapterService()

            service.upsertTiltaksgjennomforing(
                arenaGjennomforing.copy(
                    startDato = LocalDate.of(2023, 1, 1),
                    sluttDato = LocalDate.of(2024, 1, 1),
                    avslutningsstatus = Avslutningsstatus.AVSLUTTET,
                ),
            )

            database.run {
                queries.gjennomforing.getGjennomforingArenaOrError(arenaGjennomforing.id).should {
                    it.tiltakstype.id shouldBe TiltakstypeFixtures.EnkelAmo.id
                    it.arrangor.organisasjonsnummer shouldBe Organisasjonsnummer("976663934")
                    it.navn shouldBe "En enkeltplass"
                    it.status shouldBe GjennomforingAvtaleStatus.Avsluttet
                }
            }
        }

        test("skal publisere til kafka kun når det er endringer fra Arena") {
            val service = createArenaAdapterService()

            service.upsertTiltaksgjennomforing(arenaGjennomforing)

            database.run {
                val record = queries.kafkaProducerRecord.getRecords(10).shouldHaveSize(1).first()
                record.topic shouldBe ApplicationConfigTest.kafka.topics.sisteTiltaksgjennomforingerV2Topic
                record.key shouldBe arenaGjennomforing.id.toString().toByteArray()

                val decoded = Json.decodeFromString<TiltaksgjennomforingV2Dto>(record.value.decodeToString())
                decoded.id shouldBe arenaGjennomforing.id
                decoded.tiltakskode shouldBe Tiltakskode.ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING
                decoded.arrangor.organisasjonsnummer shouldBe Organisasjonsnummer("976663934")
            }

            // Ny upsert med samme payload
            service.upsertTiltaksgjennomforing(arenaGjennomforing)

            // Verifiser at ny upsert ikke produserer meldinger når payload er den samme
            database.run {
                queries.kafkaProducerRecord.getRecords(10).shouldHaveSize(1)
            }

            // Ny upsert med ny data
            service.upsertTiltaksgjennomforing(arenaGjennomforing.copy(navn = "Nytt navn"))

            // Verifiser at upsert med ny data produserer meldinger
            database.run {
                queries.kafkaProducerRecord.getRecords(10).shouldHaveSize(2)
            }
        }

        test("tillater ikke opprettelse fra Arena når tiltakstype er migrert") {
            val service = createArenaAdapterService(
                features = mapOf(
                    Tiltakskode.ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING to setOf(TiltakstypeFeature.MIGRERT),
                ),
            )

            val exception = shouldThrowExactly<IllegalStateException> {
                service.upsertTiltaksgjennomforing(arenaGjennomforing)
            }
            exception.message shouldBe "Tiltakstype tiltakskode=ENKELAMO er migrert, men gjennomføring fra Arena er ukjent"
        }

        test("oppdaterer bare arenadata når tiltakstype er migrert") {
            val gjennomforing = GjennomforingDboFixtures.EnkelAmo.copy(
                id = arenaGjennomforing.id,
                navn = "Gammelt navn",
            )
            MulighetsrommetTestDomain(
                gjennomforinger = listOf(gjennomforing),
            ).initialize(database.api)

            val service = createArenaAdapterService(
                features = mapOf(
                    Tiltakskode.ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING to setOf(TiltakstypeFeature.MIGRERT),
                ),
            )

            service.upsertTiltaksgjennomforing(arenaGjennomforing)

            database.run {
                queries.gjennomforing.getGjennomforingEnkeltplassOrError(arenaGjennomforing.id).should {
                    it.navn shouldBe "Gammelt navn"
                    it.arena?.tiltaksnummer shouldBe Tiltaksnummer("2025#1")
                    it.arena?.ansvarligNavEnhet shouldBe "0400"
                }
            }
        }
    }

    context("removeTiltaksgjennomforing") {
        val arenaEnkelAmo = GjennomforingDboFixtures.ArenaEnkelAmo
        val arenaArbeidsrettetRehabilitering = GjennomforingDboFixtures.ArenaArbeidsrettetRehabilitering

        beforeEach {
            MulighetsrommetTestDomain(
                gjennomforinger = listOf(arenaEnkelAmo, arenaArbeidsrettetRehabilitering),
            ).initialize(database.api)
        }

        afterEach {
            database.truncateAll()
        }

        test("sletter enkeltplass Arena-gjennomforing fra databasen og publiserer tombstone til kafka") {
            val service = createArenaAdapterService()
            database.run {
                queries.endringshistorikk.logEndring(
                    type = EndringshistorikkType.GJENNOMFORING,
                    operation = "TEST",
                    agent = Arena,
                    documentId = arenaEnkelAmo.id,
                    timestamp = LocalDateTime.now(),
                ) { JsonNull }
            }
            service.removeTiltaksgjennomforing(arenaEnkelAmo.id)

            database.run {
                queries.gjennomforing.getGjennomforing(arenaEnkelAmo.id).shouldBeNull()
                queries.endringshistorikk.getEndringshistorikk(
                    EndringshistorikkType.GJENNOMFORING,
                    arenaEnkelAmo.id,
                ).entries.shouldBeEmpty()

                val record = queries.kafkaProducerRecord.getRecords(10).shouldHaveSize(1).first()
                record.topic shouldBe ApplicationConfigTest.kafka.topics.sisteTiltaksgjennomforingerV2Topic
                record.key.decodeToString() shouldBe arenaEnkelAmo.id.toString()
                record.value.shouldBeNull()
            }
        }

        test("kaster feil og sletter ikke gjennomforing som ikke er enkeltplass Arena-tiltak") {
            val service = createArenaAdapterService()

            shouldThrowExactly<IllegalArgumentException> {
                service.removeTiltaksgjennomforing(arenaArbeidsrettetRehabilitering.id)
            }

            database.run {
                queries.gjennomforing.getGjennomforing(arenaArbeidsrettetRehabilitering.id).shouldNotBeNull()
            }
        }
    }
})
