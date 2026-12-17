package no.nav.mulighetsrommet.admin.gjennomforing

import io.kotest.assertions.arrow.core.shouldBeLeft
import io.kotest.assertions.arrow.core.shouldBeRight
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.should
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.kotest.matchers.types.shouldBeTypeOf
import io.mockk.mockk
import kotlinx.serialization.json.Json
import no.nav.mulighetsrommet.admin.aarsakerbegrunnelse.AarsakerOgBegrunnelseRequest
import no.nav.mulighetsrommet.admin.avtale.AmoKategoriseringRequest
import no.nav.mulighetsrommet.admin.endringshistorikk.EndringshistorikkType
import no.nav.mulighetsrommet.api.contracts.gjennomforing.TiltaksgjennomforingV2Dto
import no.nav.mulighetsrommet.api.domain.arrangor.ArrangorKontaktperson
import no.nav.mulighetsrommet.api.domain.gjennomforing.Artskontokode
import no.nav.mulighetsrommet.api.domain.gjennomforing.AvbrytGjennomforingAarsak
import no.nav.mulighetsrommet.api.domain.gjennomforing.Gjennomforing
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingAvtaleDetaljer
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingAvtaleStatus
import no.nav.mulighetsrommet.api.domain.navansatt.NavAnsattRolle
import no.nav.mulighetsrommet.api.domain.navansatt.Rolle
import no.nav.mulighetsrommet.api.domain.opplaring.Kurstype
import no.nav.mulighetsrommet.api.domain.opplaring.OpplaringKategorisering
import no.nav.mulighetsrommet.api.domain.testing.fixture.ArrangorFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.AvtaleFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.KurstypeFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavAnsattFixture
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures.Gjovik
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures.Innlandet
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures.Oslo
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures.Sagene
import no.nav.mulighetsrommet.api.persistence.AdminTestDomain
import no.nav.mulighetsrommet.api.persistence.SqlAdminDatabaseTestListener
import no.nav.mulighetsrommet.api.persistence.SqlQueryContext
import no.nav.mulighetsrommet.api.persistence.outboxConfig
import no.nav.mulighetsrommet.model.GjennomforingStatusType
import no.nav.mulighetsrommet.model.NavEnhetNummer
import no.nav.mulighetsrommet.model.NavIdent
import no.nav.mulighetsrommet.model.Periode
import no.nav.mulighetsrommet.model.Tiltakskode
import no.nav.mulighetsrommet.model.Tiltaksnummer
import no.nav.mulighetsrommet.validation.FieldError
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID
import no.nav.mulighetsrommet.admin.testing.GjennomforingFixtures as GjennomforingRequestFixtures
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures as GjennomforingFixtures

class GjennomforingAvtaleServiceTest : FunSpec({
    val database = extension(SqlAdminDatabaseTestListener())

    fun createService(): GjennomforingAvtaleService = GjennomforingAvtaleService(
        db = database.admin,
        navAnsattService = mockk(relaxed = true),
    )

    val domain = AdminTestDomain(
        navEnheter = listOf(Innlandet, Oslo, Sagene, Gjovik),
        arrangorer = listOf(
            ArrangorFixtures.hovedenhet,
            ArrangorFixtures.underenhet1,
            ArrangorFixtures.underenhet2,
        ),
        avtaler = listOf(AvtaleFixtures.oppfolging),
    ) {
        val admin = setOf(NavAnsattRolle.generell(Rolle.TILTAKSGJENNOMFORINGER_SKRIV))
        navAnsatt.save(NavAnsattFixture.DonaldDuck.medRoller(admin))
        navAnsatt.save(NavAnsattFixture.MikkeMus.medRoller(admin))
    }

    beforeEach {
        database.run { domain.initialize() }
    }

    afterEach {
        database.truncateAll()
    }

    val bertilNavIdent = NavIdent("B123456")

    listOf(false, true).forEach { finnesINorg ->
        test("avviser utilgjengelig eller ukjent ansvarlig enhet ved oppretting: finnesINorg=$finnesINorg") {
            val nummer = NavEnhetNummer("8888")
            if (finnesINorg) database.run { norgEnhet.save(Gjovik.copy(enhetsnummer = nummer)) }
            val request = GjennomforingRequestFixtures.createGjennomforingRequest(AvtaleFixtures.oppfolging, ansvarligEnhet = nummer)

            createService().create(request, bertilNavIdent).shouldBeLeft().single().pointer shouldBe "/ansvarligEnhet"
            database.run { repository.gjennomforing.getGjennomforing(request.id).shouldBeNull() }
        }
    }

    test("en utilgjengelig enhet på avtalen kan ikke arves av gjennomføringen") {
        val nummer = NavEnhetNummer("8888")
        val avtale = AvtaleFixtures.oppfolging.copy(
            veilederinfo = AvtaleFixtures.oppfolging.veilederinfo.copy(navEnheter = setOf(Innlandet.enhetsnummer, nummer)),
        )
        database.run {
            norgEnhet.save(Gjovik.copy(enhetsnummer = nummer))
            repository.avtale.save(avtale)
        }
        val request = GjennomforingRequestFixtures.createGjennomforingRequest(avtale, navKontorer = setOf(nummer))
        createService().create(request, bertilNavIdent).shouldBeLeft().single().pointer shouldBe "/veilederinformasjon/navKontorer"
    }

    test("detaljredigering validerer ikke kontorvalgene fra veilederinformasjonen") {
        val service = createService()
        val request = GjennomforingRequestFixtures.createGjennomforingRequest(AvtaleFixtures.oppfolging)
        service.create(request, bertilNavIdent).shouldBeRight()
        val nummer = NavEnhetNummer("8888")
        database.run {
            norgEnhet.save(Gjovik.copy(enhetsnummer = nummer))
            gjennomforing.setNavEnheter(request.id, setOf(Innlandet.enhetsnummer, nummer))
        }

        service.updateDetaljer(request.id, request.detaljer, bertilNavIdent).shouldBeRight()
        val ugyldig = request.veilederinformasjon.copy(navKontorer = setOf(nummer))
        service.updateVeilederinfo(request.id, ugyldig, bertilNavIdent).shouldBeLeft()
        service.updateVeilederinfo(request.id, request.veilederinformasjon, bertilNavIdent).shouldBeRight()
        service.updateDetaljer(request.id, request.detaljer, bertilNavIdent).shouldBeRight()
    }

    test("veilederinformasjon kan lagres før utilgjengelig ansvarlig enhet erstattes") {
        val service = createService()
        val request = GjennomforingRequestFixtures.createGjennomforingRequest(AvtaleFixtures.oppfolging)
        val nummer = NavEnhetNummer("8888")
        database.run {
            norgEnhet.save(Gjovik.copy(enhetsnummer = nummer))
            gjennomforing.upsert(GjennomforingFixtures.Oppfolging1.copy(id = request.id, ansvarligEnhet = nummer))
        }

        service.updateDetaljer(request.id, request.detaljer.copy(ansvarligEnhet = nummer), bertilNavIdent).shouldBeLeft()
            .single().pointer shouldBe "/ansvarligEnhet"
        service.updateVeilederinfo(request.id, request.veilederinformasjon, bertilNavIdent).shouldBeRight()
        service.updateDetaljer(request.id, request.detaljer, bertilNavIdent).shouldBeRight()
    }

    listOf(false, true).forEach { ansvarligEnhetForst ->
        test("utilgjengelig ansvarlig enhet og kontor kan rettes i begge rekkefølger: ansvarligEnhetForst=$ansvarligEnhetForst") {
            val service = createService()
            val request = GjennomforingRequestFixtures.createGjennomforingRequest(AvtaleFixtures.oppfolging)
            val nummer = NavEnhetNummer("8888")
            database.run {
                norgEnhet.save(Gjovik.copy(enhetsnummer = nummer))
                gjennomforing.upsert(GjennomforingFixtures.Oppfolging1.copy(id = request.id, ansvarligEnhet = nummer))
                gjennomforing.setNavEnheter(request.id, setOf(Innlandet.enhetsnummer, nummer))
            }
            service.updateDetaljer(request.id, request.detaljer.copy(ansvarligEnhet = nummer), bertilNavIdent).shouldBeLeft()
            service.updateVeilederinfo(request.id, request.veilederinformasjon.copy(navKontorer = setOf(nummer)), bertilNavIdent).shouldBeLeft()

            if (ansvarligEnhetForst) {
                service.updateDetaljer(request.id, request.detaljer, bertilNavIdent).shouldBeRight()
                service.updateVeilederinfo(request.id, request.veilederinformasjon, bertilNavIdent).shouldBeRight()
            } else {
                service.updateVeilederinfo(request.id, request.veilederinformasjon, bertilNavIdent).shouldBeRight()
                service.updateDetaljer(request.id, request.detaljer, bertilNavIdent).shouldBeRight()
            }
        }
    }

    context("valideringsfeil ved opprettelse av gjennomføring") {
        test("får ikke opprettet gjennomføring som allerede er avsluttet") {
            val gjennomforing = GjennomforingRequestFixtures.createGjennomforingRequest(
                AvtaleFixtures.oppfolging,
                startDato = LocalDate.of(2023, 1, 1),
                sluttDato = LocalDate.of(2023, 1, 1),
            )

            val service = createService()

            service.create(gjennomforing, bertilNavIdent, today = LocalDate.of(2023, 1, 2))
                .shouldBeLeft().shouldContainAll(
                    listOf(FieldError("/navn", "Du kan ikke opprette en gjennomføring med status Avsluttet")),
                )
        }
    }

    context("opprettelse av gjennomføring") {
        val service = createService()

        val request = GjennomforingRequestFixtures.createGjennomforingRequest(AvtaleFixtures.oppfolging)

        test("setter artskontokode ved opprettelse") {
            val avtale = AvtaleFixtures.oppfolging.copy(
                id = UUID.randomUUID(),
                tiltakskode = Tiltakskode.NORSKOPPLAERING_GRUNNLEGGENDE_FERDIGHETER_FOV,
                opplaring = OpplaringKategorisering(kurstype = KurstypeFixtures.norskopplaering.id),
            )
            database.run {
                repository.avtale.save(avtale)
            }
            val request = GjennomforingRequestFixtures.createGjennomforingRequest(avtale)
            val gjennomforingRequest = request.copy(
                detaljer = request.detaljer.copy(
                    amoKategorisering = AmoKategoriseringRequest(kurstype = Kurstype.Kode.NORSKOPPLAERING),
                ),
            )

            service.create(gjennomforingRequest, bertilNavIdent).shouldBeRight()
                .artskontokode shouldBe Artskontokode.NORSKOPPLAERING_GRUNNLEGGENDE_FERDIGHETER_FOV
        }

        test("oppretting av gjennomføring blir lagret som et utgående kafka-record") {
            service.create(request, bertilNavIdent).shouldBeRight()

            database.run {
                getGjennomforingKafkaRecords().shouldHaveSize(1).first().id shouldBe request.id
            }
        }

        test("navn på tiltak og arrangør blir tilgjengelig via fritekstsøk") {
            val gjennomforing = request.copy(detaljer = request.detaljer.copy(navn = "Veldig rart navn"))

            service.create(gjennomforing, bertilNavIdent).shouldBeRight()

            database.run {
                this.gjennomforing.getAll(search = "merkelig").items.shouldBeEmpty()
                this.gjennomforing.getAll(search = "rart").items.shouldHaveSize(1)
                this.gjennomforing.getAll(search = ArrangorFixtures.hovedenhet.navn).items.shouldBeEmpty()
                this.gjennomforing.getAll(search = ArrangorFixtures.underenhet1.navn).items.shouldHaveSize(1)
            }
        }

        test("løpenummer og tiltaksnummer fra Arena blir tilgjengelig via fritekstsøk") {
            val gjennomforing = service.create(request, bertilNavIdent).shouldBeRight()

            database.run {
                this.gjennomforing.getAll(
                    search = "1234",
                ).items.shouldBeEmpty()
                this.gjennomforing.getAll(
                    search = gjennomforing.lopenummer.value,
                ).items.shouldHaveSize(1)
                this.gjennomforing.getAll(
                    search = gjennomforing.lopenummer.aar.toString(),
                ).items.shouldHaveSize(1)
                this.gjennomforing.getAll(
                    search = gjennomforing.lopenummer.lopenummer.toString(),
                ).items.shouldHaveSize(1)
            }

            service.updateArenaData(gjennomforing.id, Gjennomforing.ArenaData(Tiltaksnummer("2025#123"), null))

            database.run {
                this.gjennomforing.getAll(
                    search = "2025#123",
                ).items.shouldHaveSize(1)
                this.gjennomforing.getAll(
                    search = "2025",
                ).items.shouldHaveSize(1)
                this.gjennomforing.getAll(
                    search = "123",
                ).items.shouldHaveSize(1)
            }
        }

        test("avviser Nav-enheter som ikke er en del av avtalen") {
            val gjennomforing = request.copy(
                veilederinformasjon = request.veilederinformasjon.copy(
                    navRegioner = setOf(Innlandet.enhetsnummer),
                    navKontorer = setOf(Gjovik.enhetsnummer, Sagene.enhetsnummer),
                ),
            )
            createService().create(gjennomforing, bertilNavIdent).shouldBeLeft() shouldContainExactly listOf(
                FieldError("/veilederinformasjon/navKontorer", "En eller flere Nav-enheter er ikke tilgjengelige i Modia"),
            )
        }
    }

    context("oppdatere detaljer for gjennomføring") {
        val service = createService()

        val createRequest = GjennomforingRequestFixtures.createGjennomforingRequest(AvtaleFixtures.oppfolging)

        test("oppdaterer navn og publiserer til kafka") {
            service.create(createRequest, bertilNavIdent).shouldBeRight()

            val detaljerRequest = createRequest.detaljer.copy(navn = "Oppdatert navn")

            val updated = service.updateDetaljer(createRequest.id, detaljerRequest, bertilNavIdent).shouldBeRight()
            updated.navn shouldBe "Oppdatert navn"

            database.run {
                getGjennomforingKafkaRecords().shouldHaveSize(2)
            }
        }

        test("gir feil hvis gjennomføringen ikke finnes") {
            service.updateDetaljer(createRequest.id, createRequest.detaljer.copy(navn = "Test"), bertilNavIdent)
                .shouldBeLeft().shouldContainAll(
                    listOf(FieldError.of("Gjennomføringen finnes ikke")),
                )
        }
    }

    context("oppdatere veilederinformasjon for gjennomføring") {
        val service = createService()

        val createRequest = GjennomforingRequestFixtures.createGjennomforingRequest(
            AvtaleFixtures.oppfolging,
            navRegioner = setOf(Innlandet.enhetsnummer),
            navKontorer = setOf(Gjovik.enhetsnummer),
        )

        test("oppdaterer navEnheter og beskrivelse og publiserer til kafka") {
            service.create(createRequest, bertilNavIdent).shouldBeRight()

            val veilederinfoRequest = GjennomforingVeilederinfoRequest(
                navRegioner = setOf(Innlandet.enhetsnummer),
                navKontorer = setOf(Gjovik.enhetsnummer),
                navAndreEnheter = setOf(),
                beskrivelse = "Ny beskrivelse",
                faneinnhold = null,
                kontaktpersoner = emptySet(),
            )

            service.updateVeilederinfo(createRequest.id, veilederinfoRequest, bertilNavIdent).shouldBeRight()

            database.run {
                val detaljer = gjennomforing.getGjennomforingAvtaleDetaljerOrError(createRequest.id)
                detaljer.beskrivelse shouldBe "Ny beskrivelse"
                detaljer.kontorstruktur.shouldHaveSize(1)
            }

            database.run {
                getGjennomforingKafkaRecords().shouldHaveSize(2)
            }
        }

        test("gir valideringsfeil hvis navEnhet ikke tilhører avtalen") {
            service.create(createRequest, bertilNavIdent).shouldBeRight()

            val veilederinfoRequest = GjennomforingVeilederinfoRequest(
                navRegioner = setOf(NavEnhetNummer("0000")),
                navKontorer = setOf(),
                navAndreEnheter = setOf(),
                beskrivelse = null,
                faneinnhold = null,
                kontaktpersoner = emptySet(),
            )

            service.updateVeilederinfo(createRequest.id, veilederinfoRequest, bertilNavIdent)
                .shouldBeLeft()
        }

        test("gir feil hvis gjennomføringen ikke finnes") {
            val veilederinfoRequest = GjennomforingVeilederinfoRequest(
                navRegioner = setOf(Innlandet.enhetsnummer),
                navKontorer = setOf(),
                navAndreEnheter = setOf(),
                beskrivelse = null,
                faneinnhold = null,
                kontaktpersoner = emptySet(),
            )

            service.updateVeilederinfo(createRequest.id, veilederinfoRequest, bertilNavIdent)
                .shouldBeLeft().shouldContainAll(
                    listOf(FieldError.of("Gjennomføringen finnes ikke")),
                )
        }
    }

    context("estimert ventetid") {
        val service = createService()

        val createRequest = GjennomforingRequestFixtures.createGjennomforingRequest(AvtaleFixtures.oppfolging)

        test("legge til og fjerne estimert ventetid ") {
            service.create(createRequest, bertilNavIdent).shouldBeRight()

            service.setEstimertVentetid(
                createRequest.id,
                GjennomforingAvtaleDetaljer.EstimertVentetid(3, "maned"),
                bertilNavIdent,
            )

            database.run {
                gjennomforing.getGjennomforingAvtaleDetaljerOrError(createRequest.id).should {
                    it.estimertVentetid shouldBe GjennomforingAvtaleDetaljer.EstimertVentetid(3, "maned")
                    service.setEstimertVentetid(createRequest.id, null, bertilNavIdent)
                }
            }

            service.setEstimertVentetid(createRequest.id, null, bertilNavIdent)

            database.run {
                gjennomforing.getGjennomforingAvtaleDetaljerOrError(createRequest.id).should {
                    it.estimertVentetid.shouldBeNull()
                }
            }
        }
    }

    context("avbryte gjennomføring") {
        val service = createService()

        val feilregistrering = AarsakerOgBegrunnelseRequest(
            aarsaker = listOf(AvbrytGjennomforingAarsak.FEILREGISTRERING),
            begrunnelse = null,
        )

        test("blir valideringsfeil hvis gjennomføringen er avsluttet") {
            val gjennomforing = GjennomforingFixtures.Oppfolging1.copy(
                status = GjennomforingStatusType.AVSLUTTET,
            )

            AdminTestDomain(
                gjennomforinger = listOf(gjennomforing),
            ).let { domain -> database.run { domain.initialize() } }

            service.avbrytGjennomforing(
                gjennomforing.id,
                sluttDato = LocalDate.now(),
                aarsakerOgBegrunnelse = feilregistrering,
                avbruttAv = bertilNavIdent,
            ).shouldBeLeft(
                listOf(FieldError.of("Gjennomføringen er allerede avsluttet")),
            )
        }

        test("blir valideringsfeil hvis gjennomføringen allerede er avbrutt") {
            val gjennomforing = GjennomforingFixtures.Oppfolging1.copy(
                status = GjennomforingStatusType.AVBRUTT,
            )

            AdminTestDomain(
                gjennomforinger = listOf(gjennomforing),
            ).let { domain -> database.run { domain.initialize() } }

            service.avbrytGjennomforing(
                gjennomforing.id,
                sluttDato = LocalDate.now(),
                aarsakerOgBegrunnelse = feilregistrering,
                avbruttAv = bertilNavIdent,
            ).shouldBeLeft(
                listOf(FieldError.of("Gjennomføringen er allerede avbrutt")),
            )
        }

        test("blir valideringsfeil hvis gjennomføringen forsøkes avbrytes etter at sluttdato er passert") {
            val gjennomforing = GjennomforingFixtures.Oppfolging1.copy(
                startDato = LocalDate.of(2023, 7, 1),
                sluttDato = LocalDate.of(2023, 7, 1),
                status = GjennomforingStatusType.AVSLUTTET,
            )

            AdminTestDomain(
                gjennomforinger = listOf(gjennomforing),
            ).let { domain -> database.run { domain.initialize() } }

            service.avbrytGjennomforing(
                gjennomforing.id,
                sluttDato = LocalDate.of(2023, 7, 2),
                aarsakerOgBegrunnelse = feilregistrering,
                avbruttAv = bertilNavIdent,
            ).shouldBeLeft(
                listOf(FieldError.of("Gjennomføringen er allerede avsluttet")),
            )
        }

        test("stenger gjennomføring, publiserer til kafka og skriver til endringshistorikken når gjennomføring avbrytes") {
            val gjennomforing = GjennomforingFixtures.Oppfolging1.copy(
                startDato = LocalDate.of(2023, 7, 1),
                sluttDato = null,
            )

            AdminTestDomain(
                gjennomforinger = listOf(gjennomforing),
            ).let { domain -> database.run { domain.initialize() } }

            service.avbrytGjennomforing(
                gjennomforing.id,
                sluttDato = LocalDate.of(2023, 7, 1),
                aarsakerOgBegrunnelse = feilregistrering,
                avbruttAv = bertilNavIdent,
            ).shouldBeRight().should {
                it.status.shouldBeTypeOf<GjennomforingAvtaleStatus.Avbrutt>()
                it.apentForPamelding shouldBe false
            }

            database.run {
                this.gjennomforing.getGjennomforingAvtaleDetaljerOrError(gjennomforing.id).publisert.shouldBe(false)

                getGjennomforingKafkaRecords().shouldHaveSize(1).should { (first) ->
                    first.id shouldBe gjennomforing.id
                    first.apentForPamelding shouldBe false
                }

                getEndringshistorikkOperations(gjennomforing.id) shouldBe listOf("Gjennomføringen ble avbrutt")
            }
        }

        test("blir valideringsfeil hvis ny sluttdato ikke er før eksisterende sluttdato") {
            val gjennomforing = GjennomforingFixtures.Oppfolging1.copy(
                startDato = LocalDate.of(2023, 7, 1),
                sluttDato = LocalDate.of(2023, 8, 1),
                status = GjennomforingStatusType.GJENNOMFORES,
            )

            AdminTestDomain(
                gjennomforinger = listOf(gjennomforing),
            ).let { domain -> database.run { domain.initialize() } }

            service.avbrytGjennomforing(
                gjennomforing.id,
                sluttDato = LocalDate.of(2023, 8, 1),
                aarsakerOgBegrunnelse = feilregistrering,
                avbruttAv = bertilNavIdent,
            ).shouldBeLeft(
                listOf(FieldError.of("Ny sluttdato må være før gjeldende sluttdato")),
            )
        }

        test("stenger gjennomføring og får status avlyst når gjennomføring avbrytes før start") {
            val gjennomforing = GjennomforingFixtures.Oppfolging1.copy(
                startDato = LocalDate.of(2023, 7, 1),
                sluttDato = null,
            )

            AdminTestDomain(
                gjennomforinger = listOf(gjennomforing),
            ).let { domain -> database.run { domain.initialize() } }

            service.avbrytGjennomforing(
                gjennomforing.id,
                sluttDato = LocalDate.of(2023, 6, 1),
                aarsakerOgBegrunnelse = feilregistrering,
                avbruttAv = bertilNavIdent,
            ).shouldBeRight().should {
                it.status.shouldBeTypeOf<GjennomforingAvtaleStatus.Avlyst>()
                it.apentForPamelding shouldBe false
            }

            database.run {
                this.gjennomforing.getGjennomforingAvtaleDetaljerOrError(gjennomforing.id).publisert.shouldBe(false)
            }
        }
    }

    context("avslutte gjennomføring") {
        val service = createService()

        test("blir valideringsfeil hvis gjennomføringen ikke er aktiv") {
            val gjennomforing = GjennomforingFixtures.Oppfolging1.copy(
                status = GjennomforingStatusType.AVSLUTTET,
            )

            AdminTestDomain(
                gjennomforinger = listOf(gjennomforing),
            ).let { domain -> database.run { domain.initialize() } }

            service.avsluttGjennomforing(gjennomforing.id, LocalDateTime.now(), bertilNavIdent).shouldBeLeft(
                listOf(FieldError.of("Gjennomføringen må være aktiv for å kunne avsluttes")),
            )
        }

        test("blir valideringsfeil hvis gjennomføringen forsøkes avsluttes før sluttdato") {
            val gjennomforing = GjennomforingFixtures.Oppfolging1.copy(
                startDato = LocalDate.of(2023, 7, 1),
                sluttDato = LocalDate.of(2023, 7, 1),
                status = GjennomforingStatusType.GJENNOMFORES,
            )

            AdminTestDomain(
                gjennomforinger = listOf(gjennomforing),
            ).let { domain -> database.run { domain.initialize() } }

            service.avsluttGjennomforing(
                gjennomforing.id,
                LocalDate.of(2023, 7, 1).atStartOfDay(),
                bertilNavIdent,
            ).shouldBeLeft(
                listOf(FieldError.of("Gjennomføringen kan ikke avsluttes før sluttdato")),
            )
        }

        test("stenger gjennomføring, publiserer til kafka og skriver til endringshistorikken når gjennomføring avsluttes") {
            val gjennomforing = GjennomforingFixtures.Oppfolging1.copy(
                startDato = LocalDate.of(2023, 7, 1),
                sluttDato = LocalDate.of(2023, 7, 1),
            )

            AdminTestDomain(
                gjennomforinger = listOf(gjennomforing),
            ).let { domain -> database.run { domain.initialize() } }

            service.avsluttGjennomforing(
                gjennomforing.id,
                LocalDate.of(2023, 7, 2).atStartOfDay(),
                bertilNavIdent,
            ).shouldBeRight().should {
                it.status shouldBe GjennomforingAvtaleStatus.Avsluttet
                it.apentForPamelding shouldBe false
            }

            database.run {
                this.gjennomforing.getGjennomforingAvtaleDetaljerOrError(gjennomforing.id).publisert.shouldBe(false)

                getGjennomforingKafkaRecords().shouldHaveSize(1).should { (first) ->
                    first.id shouldBe gjennomforing.id
                    first.status shouldBe TiltaksgjennomforingV2Dto.Status.AVSLUTTET
                }

                getEndringshistorikkOperations(gjennomforing.id) shouldBe listOf("Gjennomføringen ble avsluttet")
            }
        }
    }

    context("oppdatere Arena-data") {
        val service = createService()

        test("oppdaterer tiltaksnummer første gang og logger med riktig operasjonstekst") {
            val gjennomforing = GjennomforingFixtures.Oppfolging1

            AdminTestDomain(
                gjennomforinger = listOf(gjennomforing),
            ).let { domain -> database.run { domain.initialize() } }

            val arenaData = Gjennomforing.ArenaData(Tiltaksnummer("2025#111"), "1000")

            service.updateArenaData(gjennomforing.id, arenaData).arena shouldBe arenaData

            database.run {
                getEndringshistorikkOperations(gjennomforing.id) shouldBe listOf(
                    "Oppdatert med tiltaksnummer fra Arena",
                )
            }
        }

        test("endrer eksisterende Arena-data og logger med riktig operasjonstekst") {
            val gjennomforing = GjennomforingFixtures.Oppfolging1

            AdminTestDomain(
                gjennomforinger = listOf(gjennomforing),
            ).let { domain -> database.run { domain.initialize() } }

            service.updateArenaData(gjennomforing.id, Gjennomforing.ArenaData(Tiltaksnummer("2025#111"), "1000"))

            val nyArenaData = Gjennomforing.ArenaData(Tiltaksnummer("2025#111"), "2000")
            service.updateArenaData(gjennomforing.id, nyArenaData).arena shouldBe nyArenaData

            database.run {
                getEndringshistorikkOperations(gjennomforing.id) shouldBe listOf(
                    "Endret i Arena",
                    "Oppdatert med tiltaksnummer fra Arena",
                )
            }
        }

        test("gjør ingenting og publiserer ikke til kafka når Arena-data er uendret") {
            val gjennomforing = GjennomforingFixtures.Oppfolging1

            AdminTestDomain(
                gjennomforinger = listOf(gjennomforing),
            ).let { domain -> database.run { domain.initialize() } }

            val arenaData = Gjennomforing.ArenaData(Tiltaksnummer("2025#111"), "1000")
            service.updateArenaData(gjennomforing.id, arenaData)

            service.updateArenaData(gjennomforing.id, arenaData).arena shouldBe arenaData

            database.run {
                getGjennomforingKafkaRecords().shouldHaveSize(1)
                getEndringshistorikkOperations(gjennomforing.id).shouldHaveSize(1)
            }
        }
    }

    context("gjenåpne gjennomføring") {
        val service = createService()

        test("gir feil dersom gjennomføringen ikke er avsluttet") {
            val gjennomforing = GjennomforingFixtures.Oppfolging1.copy(
                status = GjennomforingStatusType.GJENNOMFORES,
            )

            AdminTestDomain(
                gjennomforinger = listOf(gjennomforing),
            ).let { domain -> database.run { domain.initialize() } }

            service.gjenapneGjennomforing(
                gjennomforing.id,
                nySluttDato = LocalDate.now().plusDays(30),
                navIdent = bertilNavIdent,
            ).shouldBeLeft().shouldContainAll(
                listOf(FieldError.of("Gjennomføringen må være avsluttet for å kunne gjenåpnes")),
            )
        }

        test("gir feil dersom ny sluttdato er i fortiden") {
            val gjennomforing = GjennomforingFixtures.Oppfolging1.copy(
                startDato = LocalDate.of(2023, 7, 1),
                sluttDato = LocalDate.of(2023, 7, 1),
                status = GjennomforingStatusType.AVSLUTTET,
            )

            AdminTestDomain(
                gjennomforinger = listOf(gjennomforing),
            ).let { domain -> database.run { domain.initialize() } }

            service.gjenapneGjennomforing(
                gjennomforing.id,
                nySluttDato = LocalDate.of(2024, 5, 31),
                navIdent = bertilNavIdent,
                today = LocalDate.of(2024, 6, 1),
            ).shouldBeLeft().shouldContainAll(
                listOf(FieldError.of("Ny sluttdato må være i dag eller i fremtiden")),
            )
        }

        test("gjenåpner gjennomføring, oppdaterer sluttdato, publiserer til kafka og skriver til endringshistorikken") {
            val gjennomforing = GjennomforingFixtures.Oppfolging1.copy(
                startDato = LocalDate.of(2023, 7, 1),
                sluttDato = LocalDate.of(2023, 7, 1),
                status = GjennomforingStatusType.AVSLUTTET,
            )

            AdminTestDomain(
                gjennomforinger = listOf(gjennomforing),
            ).let { domain -> database.run { domain.initialize() } }

            val nySluttDato = LocalDate.of(2024, 12, 31)
            service.gjenapneGjennomforing(
                gjennomforing.id,
                nySluttDato = nySluttDato,
                navIdent = bertilNavIdent,
                today = LocalDate.of(2024, 6, 1),
            ).shouldBeRight().should {
                it.status shouldBe GjennomforingAvtaleStatus.Gjennomfores
                it.sluttDato shouldBe nySluttDato
            }

            database.run {
                getGjennomforingKafkaRecords().shouldHaveSize(1).first().id shouldBe gjennomforing.id
                getEndringshistorikkOperations(gjennomforing.id) shouldBe listOf("Gjennomføringen ble gjenåpnet")
            }
        }
    }

    context("administratorer") {
        val service = createService()

        test("gyldig administrator blir satt") {
            val request = GjennomforingRequestFixtures.createGjennomforingRequest(
                AvtaleFixtures.oppfolging,
                administratorer = setOf(NavAnsattFixture.DonaldDuck.navIdent),
            )

            service.create(request, bertilNavIdent).shouldBeRight()

            database.run {
                this.gjennomforing.getAdministratorer(request.id).orEmpty()
                    .map { it.navIdent } shouldBe listOf(NavAnsattFixture.DonaldDuck.navIdent)
            }
        }

        test("administrator uten TILTAKSGJENNOMFORINGER_SKRIV-rolle filtreres vekk") {
            AdminTestDomain(
                ansatte = listOf(NavAnsattFixture.FetterAnton),
            ).let { domain -> database.run { domain.initialize() } }

            val request = GjennomforingRequestFixtures.createGjennomforingRequest(
                AvtaleFixtures.oppfolging,
                administratorer = setOf(NavAnsattFixture.FetterAnton.navIdent),
            )

            service.create(request, bertilNavIdent).shouldBeRight()

            database.run {
                this.gjennomforing.getAdministratorer(request.id).orEmpty().shouldBeEmpty()
            }
        }

        test("ingen notifikasjon hvis ny administrator er den samme som oppretter") {
            val navIdent = NavAnsattFixture.DonaldDuck.navIdent
            val request = GjennomforingRequestFixtures.createGjennomforingRequest(
                AvtaleFixtures.oppfolging,
                administratorer = setOf(navIdent),
            )

            service.create(request, navIdent).shouldBeRight()

            database.run {
                notifications.getAll().shouldBeEmpty()
            }
        }

        test("bare nye administratorer får notifikasjon ved oppdatering") {
            val identAnsatt1 = NavAnsattFixture.DonaldDuck.navIdent
            val identAnsatt2 = NavAnsattFixture.MikkeMus.navIdent
            val request = GjennomforingRequestFixtures.createGjennomforingRequest(
                AvtaleFixtures.oppfolging,
                administratorer = setOf(identAnsatt1),
            )

            service.create(request, identAnsatt1).shouldBeRight()

            service.updateDetaljer(
                request.id,
                request.detaljer.copy(administratorer = setOf(identAnsatt1, identAnsatt2)),
                identAnsatt1,
            ).shouldBeRight()

            database.run {
                notifications.getAll().shouldHaveSize(1).should { (first) ->
                    first.user shouldBe identAnsatt2
                }
            }
        }
    }

    context("publisering") {
        val service = createService()

        test("setPublisert oppdaterer status uten å publisere til kafka") {
            val gjennomforing = GjennomforingFixtures.Oppfolging1

            AdminTestDomain(
                gjennomforinger = listOf(gjennomforing),
            ).let { domain -> database.run { domain.initialize() } }

            service.setPublisert(gjennomforing.id, publisert = true, navIdent = bertilNavIdent)

            database.run {
                this.gjennomforing.getGjennomforingAvtaleDetaljerOrError(gjennomforing.id).publisert shouldBe true
                getGjennomforingKafkaRecords().shouldBeEmpty()
                getEndringshistorikkOperations(gjennomforing.id) shouldBe listOf("Tiltak publisert")
            }
        }

        test("setApentForPamelding oppdaterer status og publiserer til kafka") {
            val gjennomforing = GjennomforingFixtures.Oppfolging1

            AdminTestDomain(
                gjennomforinger = listOf(gjennomforing),
            ).let { domain -> database.run { domain.initialize() } }

            service.setApentForPamelding(gjennomforing.id, apentForPamelding = false, agent = bertilNavIdent)

            database.run {
                getGjennomforingKafkaRecords().shouldHaveSize(1).first().apentForPamelding shouldBe false
            }
        }
    }

    context("stengt hos arrangør") {
        val service = createService()

        test("registrerer periode stengt hos arrangør og publiserer til kafka") {
            val gjennomforing = GjennomforingFixtures.Oppfolging1

            AdminTestDomain(
                gjennomforinger = listOf(gjennomforing),
            ).let { domain -> database.run { domain.initialize() } }

            val periode = Periode(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 1, 15))

            service.setStengtHosArrangor(
                gjennomforing.id,
                periode,
                "Ferie",
                bertilNavIdent,
            ).shouldBeRight().stengt.shouldHaveSize(1).first().should {
                it.start shouldBe periode.start
                it.slutt shouldBe periode.getLastInclusiveDate()
                it.beskrivelse shouldBe "Ferie"
            }

            database.run {
                getGjennomforingKafkaRecords().shouldHaveSize(1)
            }
        }

        test("gir valideringsfeil hvis perioden overlapper en eksisterende periode") {
            val gjennomforing = GjennomforingFixtures.Oppfolging1

            AdminTestDomain(
                gjennomforinger = listOf(gjennomforing),
            ).let { domain -> database.run { domain.initialize() } }

            service.setStengtHosArrangor(
                gjennomforing.id,
                Periode(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 1, 15)),
                "Ferie",
                bertilNavIdent,
            ).shouldBeRight()

            service.setStengtHosArrangor(
                gjennomforing.id,
                Periode(LocalDate.of(2025, 1, 10), LocalDate.of(2025, 1, 20)),
                "Overlappende ferie",
                bertilNavIdent,
            ).shouldBeLeft().shouldContainExactly(
                FieldError("/periodeStart", "Perioden kan ikke overlappe med andre perioder"),
            )
        }

        test("fjerner periode stengt hos arrangør og publiserer til kafka") {
            val gjennomforing = GjennomforingFixtures.Oppfolging1

            AdminTestDomain(
                gjennomforinger = listOf(gjennomforing),
            ).let { domain -> database.run { domain.initialize() } }

            val periode = Periode(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 1, 15))
            val created =
                service.setStengtHosArrangor(gjennomforing.id, periode, "Ferie", bertilNavIdent).shouldBeRight()
            val periodeId = created.stengt.shouldHaveSize(1).first().id

            service.deleteStengtHosArrangor(gjennomforing.id, periodeId, bertilNavIdent).stengt.shouldBeEmpty()

            database.run {
                getGjennomforingKafkaRecords().shouldHaveSize(2)
            }
        }
    }

    context("frikoble kontaktperson fra gjennomføring") {
        val service = createService()

        test("fjerner kontaktperson fra gjennomføringens detaljer") {
            val kontaktperson = ArrangorKontaktperson(
                id = UUID.randomUUID(),
                arrangorId = ArrangorFixtures.underenhet1.id,
                navn = "Navn Navnesen",
                beskrivelse = null,
                telefon = null,
                epost = "navn@example.com",
                ansvarligFor = listOf(),
            )

            AdminTestDomain(
                arrangorer = listOf(
                    ArrangorFixtures.hovedenhet,
                    ArrangorFixtures.underenhet1.registrerKontaktpersoner(listOf(kontaktperson)),
                    ArrangorFixtures.underenhet2,
                ),
            ).let { domain -> database.run { domain.initialize() } }

            val request = GjennomforingRequestFixtures.createGjennomforingRequest(AvtaleFixtures.oppfolging).let {
                it.copy(detaljer = it.detaljer.copy(arrangorKontaktpersoner = setOf(kontaktperson.id)))
            }
            service.create(request, bertilNavIdent).shouldBeRight()

            database.run {
                this.gjennomforing.getGjennomforingAvtaleDetaljerOrError(request.id)
                    .arrangorKontaktpersoner.shouldHaveSize(1)
            }

            service.frikobleKontaktpersonFraGjennomforing(kontaktperson.id, request.id, bertilNavIdent)

            database.run {
                this.gjennomforing.getGjennomforingAvtaleDetaljerOrError(request.id)
                    .arrangorKontaktpersoner.shouldBeEmpty()
            }
        }
    }

    context("tilgjengelig for arrangør") {
        test("dato for tilgjengelig for arrangør blir publisert til kafka") {
            val tilgjengeligForArrangorDato = LocalDate.now().plusDays(1)
            val startDato = LocalDate.now().plusWeeks(1)

            val gjennomforing = GjennomforingFixtures.Oppfolging1.copy(startDato = startDato)

            AdminTestDomain(
                gjennomforinger = listOf(gjennomforing),
            ).let { domain -> database.run { domain.initialize() } }

            val service = createService()

            service.setTilgjengeligForArrangorDato(
                id = gjennomforing.id,
                tilgjengeligForArrangorDato = tilgjengeligForArrangorDato,
                navIdent = bertilNavIdent,
            ).shouldBeRight()

            database.run {
                getGjennomforingKafkaRecords().shouldHaveSize(1).should { (first) ->
                    first.tilgjengeligForArrangorFraOgMedDato shouldBe tilgjengeligForArrangorDato
                }
            }
        }

        test("gir valideringsfeil hvis dato ikke er satt") {
            val gjennomforing = GjennomforingFixtures.Oppfolging1.copy(startDato = LocalDate.now().plusWeeks(1))

            AdminTestDomain(
                gjennomforinger = listOf(gjennomforing),
            ).let { domain -> database.run { domain.initialize() } }

            createService().setTilgjengeligForArrangorDato(
                id = gjennomforing.id,
                tilgjengeligForArrangorDato = null,
                navIdent = bertilNavIdent,
            ).shouldBeLeft(
                listOf(FieldError("/tilgjengeligForArrangorDato", "Dato må være satt")),
            )
        }

        test("gir valideringsfeil hvis dato er i fortiden") {
            val gjennomforing = GjennomforingFixtures.Oppfolging1.copy(startDato = LocalDate.now().plusWeeks(1))

            AdminTestDomain(
                gjennomforinger = listOf(gjennomforing),
            ).let { domain -> database.run { domain.initialize() } }

            createService().setTilgjengeligForArrangorDato(
                id = gjennomforing.id,
                tilgjengeligForArrangorDato = LocalDate.now().minusDays(1),
                navIdent = bertilNavIdent,
            ).shouldBeLeft(
                listOf(FieldError("/tilgjengeligForArrangorDato", "Du må velge en dato som er etter dagens dato")),
            )
        }

        test("gir valideringsfeil hvis dato er etter oppstartsdato") {
            val startDato = LocalDate.now().plusWeeks(1)
            val gjennomforing = GjennomforingFixtures.Oppfolging1.copy(startDato = startDato)

            AdminTestDomain(
                gjennomforinger = listOf(gjennomforing),
            ).let { domain -> database.run { domain.initialize() } }

            createService().setTilgjengeligForArrangorDato(
                id = gjennomforing.id,
                tilgjengeligForArrangorDato = startDato.plusDays(1),
                navIdent = bertilNavIdent,
            ).shouldBeLeft(
                listOf(
                    FieldError(
                        "/tilgjengeligForArrangorDato",
                        "Du må velge en dato som er før gjennomføringens oppstartsdato",
                    ),
                ),
            )
        }
    }
})

private fun SqlQueryContext.getGjennomforingKafkaRecords(): List<TiltaksgjennomforingV2Dto.Gruppe> {
    return kafkaProducerRecord.getRecords(100, listOf(outboxConfig.sisteTiltaksgjennomforingerV2)).map {
        Json.decodeFromString<TiltaksgjennomforingV2Dto>(it.value.decodeToString()).shouldBeInstanceOf()
    }
}

private fun SqlQueryContext.getEndringshistorikkOperations(gjennomforingId: UUID): List<String> {
    return endringshistorikk.getEndringshistorikk(EndringshistorikkType.GJENNOMFORING, gjennomforingId)
        .shouldNotBeNull().entries.map { it.operation }
}
