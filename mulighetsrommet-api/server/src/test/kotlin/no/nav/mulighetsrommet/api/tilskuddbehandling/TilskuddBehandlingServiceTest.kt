package no.nav.mulighetsrommet.api.tilskuddbehandling

import arrow.core.nel
import io.kotest.assertions.arrow.core.shouldBeLeft
import io.kotest.assertions.arrow.core.shouldBeRight
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.should
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeTypeOf
import io.mockk.coEvery
import io.mockk.mockk
import no.nav.mulighetsrommet.admin.arrangor.BetalingsinformasjonQuery
import no.nav.mulighetsrommet.admin.totrinnskontroll.TotrinnskontrollDto
import no.nav.mulighetsrommet.api.domain.arrangor.Betalingsinformasjon
import no.nav.mulighetsrommet.api.domain.navansatt.NavAnsattRolle
import no.nav.mulighetsrommet.api.domain.navansatt.Rolle
import no.nav.mulighetsrommet.api.domain.opplaring.Opplaeringtilskudd
import no.nav.mulighetsrommet.api.domain.testing.fixture.AvtaleFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.DeltakerFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavAnsattFixture
import no.nav.mulighetsrommet.api.fixtures.MulighetsrommetTestDomain
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures
import no.nav.mulighetsrommet.api.tilsagn.model.GyldigTilsagnPeriode
import no.nav.mulighetsrommet.api.tilskuddbehandling.db.TilskuddBehandlingStatus
import no.nav.mulighetsrommet.api.tilskuddbehandling.db.TilskuddMottakerType
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.ArrangorReferanseType
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.TilskuddBehandlingHandling
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.TilskuddBehandlingRequest
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.TilskuddBehandlingStatusAarsak
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.TilskuddVedtakRequest
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.VedtakResultat
import no.nav.mulighetsrommet.api.utbetaling.api.ValutaBelopRequest
import no.nav.mulighetsrommet.database.kotest.extensions.ApiDatabaseTestListener
import no.nav.mulighetsrommet.model.GjennomforingStatusType
import no.nav.mulighetsrommet.model.NavEnhetNummer
import no.nav.mulighetsrommet.model.Periode
import no.nav.mulighetsrommet.model.Tiltakskode
import no.nav.mulighetsrommet.model.Valuta
import no.nav.mulighetsrommet.validation.FieldError
import java.time.LocalDate
import java.util.UUID

class TilskuddBehandlingServiceTest : FunSpec({
    val database = extension(ApiDatabaseTestListener())

    val ansatt1 = NavAnsattFixture.DonaldDuck.navIdent
    val ansatt2 = NavAnsattFixture.MikkeMus.navIdent

    beforeEach {
        MulighetsrommetTestDomain(
            ansatte = listOf(
                NavAnsattFixture.DonaldDuck.medRoller(
                    setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS)),
                ),
                NavAnsattFixture.MikkeMus.medRoller(
                    setOf(
                        NavAnsattRolle.kontorspesifikk(
                            Rolle.OKONOMI_BESLUTTER_ENKELTPLASS,
                            setOf(NavEnhetNummer("0502")),
                        ),
                    ),
                ),
            ),
            avtaler = listOf(AvtaleFixtures.AFT),
            gjennomforinger = listOf(GjennomforingDboFixtures.AFT1),
            deltakere = listOf(
                DeltakerFixtures.createDeltaker(
                    id = UUID.randomUUID(),
                    gjennomforingId = GjennomforingDboFixtures.AFT1.id,
                ),
            ),
        ).initialize(database.api)
    }

    afterEach {
        database.truncateAll()
    }

    val request = TilskuddBehandlingRequest(
        id = UUID.randomUUID(),
        gjennomforingId = GjennomforingDboFixtures.AFT1.id,
        tilskuddVedtak = listOf(
            TilskuddVedtakRequest(
                id = UUID.randomUUID(),
                tilskuddId = UUID.randomUUID(),
                tilskuddOpplaeringType = Opplaeringtilskudd.Kode.SKOLEPENGER,
                soknadJournalpostId = "12345",
                soknadDato = LocalDate.of(2024, 1, 15),
                soknadBelop = ValutaBelopRequest(
                    belop = 12,
                    valuta = Valuta.SEK,
                ),
                vedtakResultat = VedtakResultat.INNVILGELSE,
                kommentarVedtaksbrev = null,
                utbetalingMottaker = TilskuddMottakerType.ARRANGOR,
                arrangorReferanse = ArrangorReferanseType.KID,
                kidNummer = "116",
                fakturanummer = null,
                brukerUtbetalingType = null,
                belop = 100,
                periodeStart = "2026-01-01",
                periodeSlutt = "2026-07-01",
                kostnadssted = NavEnhetNummer("0502"),
                kommentarIntern = "kommentar intern",
            ),
        ),
    )

    fun createService(
        arrangorBetalingsinformasjon: Betalingsinformasjon? = mockk(relaxed = true),
    ): TilskuddBehandlingService {
        val betalingsinformasjon = mockk<BetalingsinformasjonQuery>()
        coEvery { betalingsinformasjon.execute(any()) } returns arrangorBetalingsinformasjon
        return TilskuddBehandlingService(
            gyldigTilsagnPeriode = GyldigTilsagnPeriode(
                Tiltakskode.entries.associateWith {
                    Periode(LocalDate.of(2025, 1, 1), LocalDate.of(2027, 1, 1))
                },
            ),
            db = database.api,
            journalforVedtaksbrev = mockk(relaxed = true),
            pdf = mockk(relaxed = true),
            journalpostValidator = gyldigJournalpostValidator(),
            personaliaService = mockk(relaxed = true),
            betalingsinformasjon = betalingsinformasjon,
        )
    }

    test("tilskuddsbehandling krever besluttertilgang ved alle tilskuddenes kostnadssteder") {
        val service = createService()
        service.upsert(request, ansatt1).shouldBeRight()

        val detaljer = service.getDetaljerDto(request.id, ansatt2)!!

        val behandling = detaljer.behandling
        service.handlinger(behandling, ansatt2, detaljer.opprettelse) shouldContain TilskuddBehandlingHandling.GODKJENN

        val tilskudd = behandling.tilskuddVedtak.single()
        val toKostnadssteder = behandling.copy(
            tilskuddVedtak = listOf(
                tilskudd,
                tilskudd.copy(
                    id = UUID.randomUUID(),
                    kostnadssted = tilskudd.kostnadssted.copy(enhetsnummer = NavEnhetNummer("0301")),
                ),
            ),
        )
        service.handlinger(
            toKostnadssteder,
            ansatt2,
            detaljer.opprettelse,
        ) shouldNotContain TilskuddBehandlingHandling.GODKJENN
    }

    context("validering av journalpost") {
        test("upsert feiler når journalpost ikke er gyldig") {
            val service = createService()

            service.upsert(
                request.copy(tilskuddVedtak = request.tilskuddVedtak.first().copy(soknadJournalpostId = "asdf").nel()),
                ansatt1,
            ).shouldBeLeft().should {
                it shouldHaveSize 1
                it.first().pointer shouldBe "/tilskuddVedtak/0/soknadJournalpostId"
            }
        }
    }

    context("status som sperrer ny økonomi") {
        test("upsert sperres for ikke aktuell enkeltplass med deltaker") {
            val enkeltplass = GjennomforingDboFixtures.EnkelAmo.copy(
                startDato = LocalDate.of(2026, 1, 1),
                sluttDato = LocalDate.of(2026, 12, 31),
                status = GjennomforingStatusType.ENKELTPLASS_IKKE_AKTUELL,
            )
            val deltaker = DeltakerFixtures.createDeltaker(
                id = UUID.randomUUID(),
                gjennomforingId = enkeltplass.id,
            )
            MulighetsrommetTestDomain(
                gjennomforinger = listOf(enkeltplass),
                deltakere = listOf(deltaker),
            ).initialize(database.api)

            createService().upsert(request.copy(gjennomforingId = enkeltplass.id), ansatt1)
                .shouldBeLeft() shouldBe listOf(
                FieldError.of(
                    "Kan ikke opprette tilskuddsbehandling fordi deltakelsen har status IkkeAktuell",
                ),
            )
        }
    }

    context("validering av betalingsinformasjon") {
        test("upsert feiler når utbetaling går til arrangør uten betalingsinformasjon") {
            val service = createService(arrangorBetalingsinformasjon = null)

            service.upsert(request, ansatt1).shouldBeLeft().should {
                it shouldHaveSize 1
                it.first().pointer shouldBe "/tilskuddVedtak/0/utbetalingMottaker"
                it.first().detail shouldBe "Betalingsinformasjon for arrangøren må være registrert"
            }
        }
    }

    context("godkjenn og returner") {
        test("kan ikke godkjenne sin egen behandling") {
            val service = createService()

            service.upsert(request, ansatt1).shouldBeRight()

            service.godkjenn(request.id, ansatt1).shouldBeLeft().shouldHaveSize(1).first().should {
                it.detail shouldBe "Du kan ikke beslutte noe du selv har behandlet"
            }
        }

        test("annen ansatt kan godkjenne behandling") {
            val service = createService()

            service.upsert(request, ansatt1).shouldBeRight()

            service.godkjenn(request.id, ansatt2).shouldBeRight()

            val detaljer = service.getDetaljerDto(request.id, ansatt1)
            detaljer?.behandling?.status?.type shouldBe TilskuddBehandlingStatus.FERDIG_BEHANDLET
        }

        test("happy case returner") {
            val service = createService()

            service.upsert(request, ansatt1).shouldBeRight()

            service.returner(
                request.id,
                ansatt2,
                listOf(TilskuddBehandlingStatusAarsak.FEIL_VEDTAKSRESULTAT, TilskuddBehandlingStatusAarsak.ANNET),
                begrunnelse = "fordi",
            ).shouldBeRight()

            service.getDetaljerDto(
                request.id,
                ansatt1,
            )?.opprettelse.shouldBeTypeOf<TotrinnskontrollDto.Besluttet>() should {
                it.beslutning.utfall shouldBe TotrinnskontrollDto.Utfall.RETURNERT
                it.beslutning.aarsaker shouldBe listOf(
                    TilskuddBehandlingStatusAarsak.FEIL_VEDTAKSRESULTAT.name,
                    TilskuddBehandlingStatusAarsak.ANNET.name,
                )
                it.beslutning.begrunnelse shouldBe "fordi"
                it.beslutning.utfortAv.navn shouldBe "Mikke Mus"
            }
        }
    }
})
