package no.nav.mulighetsrommet.api.tilskuddbehandling

import arrow.core.left
import arrow.core.right
import io.kotest.assertions.arrow.core.shouldBeLeft
import io.kotest.assertions.arrow.core.shouldBeRight
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import no.nav.mulighetsrommet.admin.journalpost.FormatJournalpostValidator
import no.nav.mulighetsrommet.admin.journalpost.ForventetBruker
import no.nav.mulighetsrommet.admin.journalpost.JournalpostValidator
import no.nav.mulighetsrommet.api.domain.arrangor.Betalingsinformasjon
import no.nav.mulighetsrommet.api.domain.gjennomforing.Gjennomforing
import no.nav.mulighetsrommet.api.domain.opplaring.Opplaeringtilskudd
import no.nav.mulighetsrommet.api.tilskuddbehandling.db.BrukerUtbetalingType
import no.nav.mulighetsrommet.api.tilskuddbehandling.db.TilskuddBehandlingStatus
import no.nav.mulighetsrommet.api.tilskuddbehandling.db.TilskuddBehandlingType
import no.nav.mulighetsrommet.api.tilskuddbehandling.db.TilskuddMottakerType
import no.nav.mulighetsrommet.api.tilskuddbehandling.db.TilskuddVedtak
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.ArrangorReferanse
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.ArrangorReferanseType
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.TilskuddBehandling
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.TilskuddBehandlingRequest
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.TilskuddMottaker
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.TilskuddVedtakRequest
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.VedtakResultat
import no.nav.mulighetsrommet.api.utbetaling.api.ValutaBelopRequest
import no.nav.mulighetsrommet.model.Fakturanummer
import no.nav.mulighetsrommet.model.JournalpostId
import no.nav.mulighetsrommet.model.Kid
import no.nav.mulighetsrommet.model.NavEnhetNummer
import no.nav.mulighetsrommet.model.NorskIdent
import no.nav.mulighetsrommet.model.Organisasjonsnummer
import no.nav.mulighetsrommet.model.Periode
import no.nav.mulighetsrommet.model.Valuta
import no.nav.mulighetsrommet.model.ValutaBelop
import no.nav.mulighetsrommet.tokenprovider.AccessType
import no.nav.mulighetsrommet.validation.FieldError
import no.nav.mulighetsrommet.validation.Validated
import java.time.LocalDate
import java.util.UUID

class TilskuddBehandlingValidatorTest : FunSpec({
    val periodeStart = LocalDate.of(2026, 1, 1)
    val periodeSlutt = LocalDate.of(2026, 7, 1)
    val gjennomforingSluttDato = LocalDate.of(2026, 12, 31)
    val gyldigTilsagnPeriode = Periode.fromInclusiveDates(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31))
    val behandlendeEnhet = NavEnhetNummer("0502")
    val arrangorBetalingsinformasjon = mockk<Betalingsinformasjon>(relaxed = true)
    val tiltakstypeNavn = "Norskopplæring, grunnleggende ferdigheter og FOV"

    fun createGjennomforing(sluttDato: LocalDate? = gjennomforingSluttDato): Gjennomforing = mockk<Gjennomforing>().also { gjennomforing ->
        every { gjennomforing.sluttDato } returns sluttDato
        every { gjennomforing.tiltakstype.navn } returns tiltakstypeNavn
        every { gjennomforing.arrangor.slettet } returns false
    }

    fun createCtx(
        gjennomforing: Gjennomforing = createGjennomforing(),
        betalingsinformasjonArrangor: Betalingsinformasjon? = arrangorBetalingsinformasjon,
        journalpostValidator: (String, Int) -> Validated<JournalpostId> = { journalpostId, _ -> JournalpostId(journalpostId).right() },
        tilsagnPeriode: Periode? = gyldigTilsagnPeriode,
    ) = TilskuddBehandlingValidator.Ctx(
        gjennomforing = gjennomforing,
        betalingsinformasjonArrangor = betalingsinformasjonArrangor,
        journalpostValidator = journalpostValidator,
        gyldigTilsagnPeriode = tilsagnPeriode,
    )

    fun validTilskuddVedtakRequest() = TilskuddVedtakRequest(
        id = UUID.randomUUID(),
        tilskuddId = UUID.randomUUID(),
        tilskuddOpplaeringType = Opplaeringtilskudd.Kode.SKOLEPENGER,
        soknadJournalpostId = "12345",
        soknadDato = LocalDate.of(2024, 1, 15),
        soknadBelop = ValutaBelopRequest(belop = 1200, valuta = Valuta.SEK),
        vedtakResultat = VedtakResultat.INNVILGELSE,
        kommentarVedtaksbrev = "Vedtakskommentar",
        utbetalingMottaker = TilskuddMottakerType.ARRANGOR,
        arrangorReferanse = ArrangorReferanseType.KID,
        kidNummer = "116",
        fakturanummer = null,
        brukerUtbetalingType = null,
        belop = 2000,
        periodeStart = periodeStart.toString(),
        periodeSlutt = periodeSlutt.toString(),
        kostnadssted = behandlendeEnhet,
        kommentarIntern = "Intern kommentar",
    )

    fun createRequest(vararg tilskuddVedtak: TilskuddVedtakRequest) = TilskuddBehandlingRequest(
        id = UUID.randomUUID(),
        gjennomforingId = UUID.randomUUID(),
        tilskuddVedtak = tilskuddVedtak.toList(),
    )

    test("avviser behandling uten vedtak") {
        TilskuddBehandlingValidator.validate(
            request = createRequest(),
            behandlendeEnhet = behandlendeEnhet,
            ctx = createCtx(),
        ).shouldBeLeft() shouldBe listOf(FieldError("/tilskuddVedtak", "Du må legge til minst ett vedtak"))
    }

    test("avviser dupliserte vedtaks-ID-er") {
        val vedtak = validTilskuddVedtakRequest()
        TilskuddBehandlingValidator.validate(
            request = createRequest(vedtak, vedtak),
            behandlendeEnhet = behandlendeEnhet,
            ctx = createCtx(),
        ).shouldBeLeft() shouldBe listOf(FieldError("/tilskuddVedtak", "Samme vedtak kan ikke legges til flere ganger"))
    }

    test("validerer og mapper en gyldig tilskuddsbehandling") {
        val request = createRequest(validTilskuddVedtakRequest())

        TilskuddBehandlingValidator.validate(
            request = request,
            behandlendeEnhet = behandlendeEnhet,
            ctx = createCtx(),
        ) shouldBeRight TilskuddBehandling(
            id = request.id,
            gjennomforingId = request.gjennomforingId,
            tilskudd = listOf(
                TilskuddVedtak(
                    id = request.tilskuddVedtak.single().id,
                    tilskuddId = request.tilskuddVedtak.single().tilskuddId,
                    tilskuddOpplaeringType = Opplaeringtilskudd.Kode.SKOLEPENGER,
                    soknadJournalpostId = JournalpostId("12345"),
                    soknadDato = LocalDate.of(2024, 1, 15),
                    soknadBelop = ValutaBelop(1200, Valuta.NOK),
                    periode = Periode.fromInclusiveDates(periodeStart, periodeSlutt),
                    kostnadssted = behandlendeEnhet,
                    vedtakResultat = VedtakResultat.INNVILGELSE,
                    utbetalingMottaker = TilskuddMottaker.Arrangor(referanse = ArrangorReferanse.Kid(Kid.parseOrThrow("116"))),
                    utbetalingBelop = ValutaBelop(2000, Valuta.NOK),
                    kommentarIntern = "Intern kommentar",
                    kommentarVedtaksbrev = "Vedtakskommentar",
                ),
            ),
            status = TilskuddBehandlingStatus.TIL_GODKJENNING,
            type = TilskuddBehandlingType.REGISTRERING,
            behandlendeEnhet = behandlendeEnhet,
        )
    }

    test("avslag trenger ikke beløp til utbetaling") {
        val request = validTilskuddVedtakRequest().copy(
            vedtakResultat = VedtakResultat.AVSLAG,
            belop = null,
        )

        val result = TilskuddBehandlingValidator.validateTilskuddRequest(
            req = request,
            index = 0,
            ctx = createCtx(),
        ).shouldBeRight()

        result.vedtakResultat shouldBe VedtakResultat.AVSLAG
        result.utbetalingBelop shouldBe null
    }

    test("samler feltfeil for ugyldig tilskuddsrequest") {
        val request = validTilskuddVedtakRequest().copy(
            tilskuddOpplaeringType = null,
            soknadJournalpostId = null,
            soknadDato = null,
            soknadBelop = ValutaBelopRequest(belop = 0, valuta = Valuta.NOK),
            kommentarVedtaksbrev = "x".repeat(501),
            utbetalingMottaker = null,
            kidNummer = "ugyldig",
            belop = 0,
            periodeStart = "ugyldig dato",
            periodeSlutt = "ugyldig dato",
            kostnadssted = null,
        )

        TilskuddBehandlingValidator.validateTilskuddRequest(
            req = request,
            index = 2,
            ctx = createCtx(betalingsinformasjonArrangor = null),
        ).shouldBeLeft()
            .shouldContainExactlyInAnyOrder(
                FieldError("/tilskuddVedtak/2/kostnadssted", "Kostnadssted er påkrevd"),
                FieldError("/tilskuddVedtak/2/periodeStart", "Periodestart er påkrevd"),
                FieldError("/tilskuddVedtak/2/periodeSlutt", "Periodeslutt er påkrevd"),
                FieldError("/tilskuddVedtak/2/soknadDato", "Søknadsdato er påkrevd"),
                FieldError("/tilskuddVedtak/2/soknadJournalpostId", "JournalpostId er påkrevd"),
                FieldError("/tilskuddVedtak/2/tilskuddOpplaeringType", "Du må velge en tilskuddstype"),
                FieldError("/tilskuddVedtak/2/utbetalingMottaker", "Du må velge en mottaker"),
                FieldError(
                    "/tilskuddVedtak/2/kommentarVedtaksbrev",
                    "Kommentar kan ikke inneholde mer enn 500 tegn",
                ),
                FieldError("/tilskuddVedtak/2/soknadBelop/belop", "Beløp fra faktura må være positivt"),
                FieldError("/tilskuddVedtak/2/belop", "Beløp til utbetaling må være positivt"),
            )
    }

    test("avviser søknadsdato frem i tid") {
        val request = validTilskuddVedtakRequest().copy(soknadDato = LocalDate.now().plusDays(1))

        TilskuddBehandlingValidator.validateTilskuddRequest(
            req = request,
            index = 0,
            ctx = createCtx(
                journalpostValidator = { journalpostId, _ -> JournalpostId(journalpostId).right() },
            ),
        ) shouldBeLeft listOf(
            FieldError("/tilskuddVedtak/0/soknadDato", "Søknadsdato kan ikke være frem i tid"),
        )
    }

    test("krever vedtaksresultat") {
        val request = validTilskuddVedtakRequest().copy(vedtakResultat = null)

        TilskuddBehandlingValidator.validateTilskuddRequest(
            req = request,
            index = 0,
            ctx = createCtx(),
        ) shouldBeLeft listOf(
            FieldError("/tilskuddVedtak/0/vedtakResultat", "Du må velge et resultat"),
        )
    }

    test("krever betalingsinformasjon når utbetaling går til arrangør") {
        val request = validTilskuddVedtakRequest()

        TilskuddBehandlingValidator.validateTilskuddRequest(
            req = request,
            index = 0,
            ctx = createCtx(betalingsinformasjonArrangor = null),
        ) shouldBeLeft listOf(
            FieldError("/tilskuddVedtak/0/utbetalingMottaker", "Betalingsinformasjon for arrangøren må være registrert"),
        )
    }

    context("ArrangorReferanse") {
        test("validert KID-nummer når referansen er valgt") {
            val request = validTilskuddVedtakRequest().copy(
                arrangorReferanse = ArrangorReferanseType.KID,
                kidNummer = "116",
                fakturanummer = null,
            )

            val result = TilskuddBehandlingValidator.validateTilskuddRequest(
                req = request,
                index = 0,
                ctx = createCtx(),
            ).shouldBeRight()

            result.utbetalingMottaker shouldBe TilskuddMottaker.Arrangor(ArrangorReferanse.Kid(Kid.parseOrThrow("116")))
        }

        test("validert fakturanummer når referansen er valgt") {
            val request = validTilskuddVedtakRequest().copy(
                arrangorReferanse = ArrangorReferanseType.FAKTURANUMMER,
                kidNummer = null,
                fakturanummer = "123456",
            )

            val result = TilskuddBehandlingValidator.validateTilskuddRequest(
                req = request,
                index = 0,
                ctx = createCtx(),
            ).shouldBeRight()

            result.utbetalingMottaker shouldBe TilskuddMottaker.Arrangor(ArrangorReferanse.Fakturanummer(Fakturanummer.parseOrThrow("123456")))
        }

        test("krever KID hvis valgt som referanse, selvom fakturanummer er oppgitt") {
            val request = validTilskuddVedtakRequest().copy(
                arrangorReferanse = ArrangorReferanseType.KID,
                kidNummer = null,
                fakturanummer = "123456",
            )

            TilskuddBehandlingValidator.validateTilskuddRequest(
                req = request,
                index = 2,
                ctx = createCtx(),
            ).shouldBeLeft().shouldContainExactlyInAnyOrder(
                FieldError("/tilskuddVedtak/2/kidNummer", "Du må oppgi et KID-nummer"),
                FieldError("/tilskuddVedtak/2/kidNummer", "Ugyldig KID"),
            )
        }

        test("krever fakturanummer hvis valgt som referanse, selvom kid er oppgitt") {
            val request = validTilskuddVedtakRequest().copy(
                arrangorReferanse = ArrangorReferanseType.FAKTURANUMMER,
                kidNummer = "116",
                fakturanummer = null,
            )

            TilskuddBehandlingValidator.validateTilskuddRequest(
                req = request,
                index = 2,
                ctx = createCtx(),
            ).shouldBeLeft().shouldContainExactlyInAnyOrder(
                FieldError("/tilskuddVedtak/2/fakturanummer", "Du må oppgi et fakturanummer"),
                FieldError("/tilskuddVedtak/2/fakturanummer", "Ugyldig fakturanummer"),
            )
        }

        listOf("", " ", "ugyldig").forEach { nummer ->
            test("avviser ugyldig KID med verdi '$nummer'") {
                val request = validTilskuddVedtakRequest().copy(
                    arrangorReferanse = ArrangorReferanseType.KID,
                    kidNummer = nummer,
                    fakturanummer = null,
                )

                TilskuddBehandlingValidator.validateTilskuddRequest(
                    req = request,
                    index = 1,
                    ctx = createCtx(),
                ) shouldBeLeft listOf(FieldError("/tilskuddVedtak/1/kidNummer", "Ugyldig KID"))
            }

            test("avviser ugyldig fakturanummer med verdi '$nummer'") {
                val request = validTilskuddVedtakRequest().copy(
                    arrangorReferanse = ArrangorReferanseType.FAKTURANUMMER,
                    kidNummer = null,
                    fakturanummer = nummer,
                )

                TilskuddBehandlingValidator.validateTilskuddRequest(
                    req = request,
                    index = 1,
                    ctx = createCtx(),
                ) shouldBeLeft listOf(FieldError("/tilskuddVedtak/1/fakturanummer", "Ugyldig fakturanummer"))
            }
        }

        test("krever valg av KID eller fakturanummer når mottaker er arrangør") {
            val request = validTilskuddVedtakRequest().copy(
                arrangorReferanse = null,
                kidNummer = null,
                fakturanummer = null,
            )

            TilskuddBehandlingValidator.validateTilskuddRequest(
                req = request,
                index = 0,
                ctx = createCtx(),
            ) shouldBeLeft listOf(
                FieldError("/tilskuddVedtak/0/arrangorReferanse", "Du må velge KID eller fakturanummer"),
            )
        }
    }

    BrukerUtbetalingType.entries.forEach { brukerUtbetalingType ->
        test("setter type utbetaling til $brukerUtbetalingType når mottaker er bruker") {
            val request = validTilskuddVedtakRequest().copy(
                utbetalingMottaker = TilskuddMottakerType.BRUKER,
                brukerUtbetalingType = brukerUtbetalingType,
                arrangorReferanse = null,
                kidNummer = null,
                fakturanummer = null,
            )

            val result = TilskuddBehandlingValidator.validateTilskuddRequest(
                req = request,
                index = 0,
                ctx = createCtx(betalingsinformasjonArrangor = null),
            ).shouldBeRight()

            result.utbetalingMottaker shouldBe TilskuddMottaker.Bruker(brukerUtbetalingType)
        }
    }

    test("krever valg om type utbetaling når mottaker er bruker") {
        val request = validTilskuddVedtakRequest().copy(
            utbetalingMottaker = TilskuddMottakerType.BRUKER,
            brukerUtbetalingType = null,
        )

        TilskuddBehandlingValidator.validateTilskuddRequest(
            req = request,
            index = 1,
            ctx = createCtx(betalingsinformasjonArrangor = null),
        ) shouldBeLeft listOf(
            FieldError("/tilskuddVedtak/1/brukerUtbetalingType", "Du må velge forskudd eller refusjon"),
        )
    }

    test("ignorerer forskuddsutbetalingTilBruker når mottaker er arrangør") {
        val request = validTilskuddVedtakRequest().copy(brukerUtbetalingType = BrukerUtbetalingType.FORSKUDD)

        val result = TilskuddBehandlingValidator.validateTilskuddRequest(
            req = request,
            index = 0,
            ctx = createCtx(),
        ).shouldBeRight()

        result.utbetalingMottaker shouldBe TilskuddMottaker.Arrangor(ArrangorReferanse.Kid(Kid.parse("116")!!))
    }

    test("validerer periodens rekkefølge og grensen for gjennomføringen") {
        val request = validTilskuddVedtakRequest().copy(
            periodeStart = "2026-08-01",
            periodeSlutt = "2026-07-01",
        )

        TilskuddBehandlingValidator.validateTilskuddRequest(
            req = request,
            index = 1,
            ctx = createCtx(gjennomforing = createGjennomforing(LocalDate.of(2026, 6, 30))),
        ).shouldBeLeft()
            .shouldContainExactlyInAnyOrder(
                FieldError("/tilskuddVedtak/1/periodeStart", "Periodestart må være før sluttdato"),
                FieldError(
                    "/tilskuddVedtak/1/periodeSlutt",
                    "Periodeslutt kan ikke være etter gjennomføringsperioden",
                ),
            )
    }

    test("feil fra et tilskudd bruker indeksen til elementet i behandlingen") {
        val request = createRequest(
            validTilskuddVedtakRequest(),
            validTilskuddVedtakRequest().copy(kostnadssted = null),
        )

        TilskuddBehandlingValidator.validate(
            request = request,
            behandlendeEnhet = behandlendeEnhet,
            ctx = createCtx(),
        ) shouldBeLeft listOf(
            FieldError("/tilskuddVedtak/1/kostnadssted", "Kostnadssted er påkrevd"),
        )
    }

    listOf(2026, 2027).forEach { aar ->
        test("godtar hele $aar når perioden er innenfor tilsagnsperioden") {
            val request = validTilskuddVedtakRequest().copy(
                periodeStart = "$aar-01-01",
                periodeSlutt = "$aar-12-31",
            )
            val ctx = createCtx(
                gjennomforing = createGjennomforing(sluttDato = null),
                tilsagnPeriode = Periode.fromInclusiveDates(LocalDate.of(aar, 1, 1), LocalDate.of(aar, 12, 31)),
            )

            val result = TilskuddBehandlingValidator.validateTilskuddRequest(request, 0, ctx).shouldBeRight()

            result.periode.start shouldBe LocalDate.of(aar, 1, 1)
            result.periode.getLastInclusiveDate() shouldBe LocalDate.of(aar, 12, 31)
        }
    }

    listOf(2025, 2028).forEach { aar ->
        test("avviser både periodestart og periodeslutt i $aar") {
            val request = validTilskuddVedtakRequest().copy(
                periodeStart = "$aar-01-01",
                periodeSlutt = "$aar-12-31",
            )
            val ctx = createCtx(
                gjennomforing = createGjennomforing(sluttDato = null),
                tilsagnPeriode = Periode.fromInclusiveDates(LocalDate.of(2025, 1, 1), LocalDate.of(2028, 12, 31)),
            )

            TilskuddBehandlingValidator.validateTilskuddRequest(request, 2, ctx).shouldBeLeft()
                .shouldContainExactlyInAnyOrder(
                    FieldError("/tilskuddVedtak/2/periodeStart", "Periodestart må være i 2026 eller 2027"),
                    FieldError("/tilskuddVedtak/2/periodeSlutt", "Periodeslutt må være i 2026 eller 2027"),
                )
        }
    }

    test("avviser periodestart før 2026 selv om periodeslutt er i 2026") {
        val request = validTilskuddVedtakRequest().copy(
            periodeStart = "2025-12-31",
            periodeSlutt = "2026-01-01",
        )
        val ctx = createCtx(
            tilsagnPeriode = Periode.fromInclusiveDates(LocalDate.of(2025, 1, 1), LocalDate.of(2026, 12, 31)),
        )

        TilskuddBehandlingValidator.validateTilskuddRequest(request, 1, ctx).shouldBeLeft()
            .shouldContainExactlyInAnyOrder(
                FieldError("/tilskuddVedtak/1/periodeStart", "Periodestart må være i 2026 eller 2027"),
                FieldError("/tilskuddVedtak/1/periodeSlutt", "Periode kan ikke strekke seg over årsskiftet"),
            )
    }

    test("avviser periodeslutt etter 2027 selv om periodestart er i 2027") {
        val request = validTilskuddVedtakRequest().copy(
            periodeStart = "2027-12-31",
            periodeSlutt = "2028-01-01",
        )
        val ctx = createCtx(
            gjennomforing = createGjennomforing(sluttDato = null),
            tilsagnPeriode = Periode.fromInclusiveDates(LocalDate.of(2027, 1, 1), LocalDate.of(2028, 12, 31)),
        )

        TilskuddBehandlingValidator.validateTilskuddRequest(request, 1, ctx).shouldBeLeft()
            .shouldContainExactlyInAnyOrder(
                FieldError("/tilskuddVedtak/1/periodeSlutt", "Periodeslutt må være i 2026 eller 2027"),
                FieldError("/tilskuddVedtak/1/periodeSlutt", "Periode kan ikke strekke seg over årsskiftet"),
            )
    }

    test("avviser innvilgelse til arrangør når tiltakstypen ikke støtter tilsagn") {
        TilskuddBehandlingValidator.validateTilskuddRequest(
            req = validTilskuddVedtakRequest(),
            index = 2,
            ctx = createCtx(tilsagnPeriode = null),
        ) shouldBeLeft listOf(
            FieldError(
                "/tilskuddVedtak/2/periodeStart",
                "Tilsagn for tiltakstype $tiltakstypeNavn er ikke støttet enda",
            ),
        )
    }

    test("avviser innvilgelse til arrangør når startdato er før gyldig tilsagnsperiode") {
        val ctx = createCtx(
            tilsagnPeriode = Periode.fromInclusiveDates(LocalDate.of(2026, 1, 2), LocalDate.of(2026, 12, 31)),
        )

        TilskuddBehandlingValidator.validateTilskuddRequest(validTilskuddVedtakRequest(), 2, ctx) shouldBeLeft listOf(
            FieldError(
                "/tilskuddVedtak/2/periodeStart",
                "Minimum startdato for tilsagn til $tiltakstypeNavn er 02.01.2026",
            ),
        )
    }

    test("avviser innvilgelse til arrangør når sluttdato er etter gyldig tilsagnsperiode") {
        val request = validTilskuddVedtakRequest().copy(
            periodeStart = "2026-01-01",
            periodeSlutt = "2026-07-01",
        )
        val validPeriode = Periode.fromInclusiveDates(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 6, 30))

        TilskuddBehandlingValidator.validateTilskuddRequest(
            req = request,
            index = 0,
            ctx = createCtx(
                gjennomforing = createGjennomforing(sluttDato = LocalDate.of(2027, 1, 1)),
                tilsagnPeriode = validPeriode,
            ),
        ).shouldBeLeft()
            .shouldContainExactlyInAnyOrder(
                FieldError(
                    "/tilskuddVedtak/0/periodeSlutt",
                    "Maksimum sluttdato for tilsagn til $tiltakstypeNavn er 30.06.2026",
                ),
            )
    }

    test("avviser periode som går over årsskiftet") {
        val request = validTilskuddVedtakRequest().copy(
            periodeStart = "2026-12-31",
            periodeSlutt = "2027-01-01",
        )
        val validPeriode = Periode.fromInclusiveDates(LocalDate.of(2026, 1, 1), LocalDate.of(2027, 12, 31))

        TilskuddBehandlingValidator.validateTilskuddRequest(
            req = request,
            index = 0,
            createCtx(gjennomforing = createGjennomforing(sluttDato = LocalDate.of(2028, 1, 1)), tilsagnPeriode = validPeriode),
        ).shouldBeLeft()
            .shouldContainExactlyInAnyOrder(
                FieldError("/tilskuddVedtak/0/periodeSlutt", "Periode kan ikke strekke seg over årsskiftet"),
            )
    }

    test("avviser innvilgelse til slettet arrangør") {
        val gjennomforing = createGjennomforing().also { g ->
            every { g.arrangor.slettet } returns true
        }

        TilskuddBehandlingValidator.validateTilskuddRequest(
            req = validTilskuddVedtakRequest(),
            index = 0,
            createCtx(gjennomforing = gjennomforing),
        ).shouldBeLeft()
            .shouldContainExactlyInAnyOrder(
                FieldError(
                    "/tilskuddVedtak/0/utbetalingMottaker",
                    "Tilskudd kan ikke opprettes fordi arrangøren er slettet i Brreg",
                ),
            )
    }

    test("avslag utløser ikke tilsagnsperiodevalidering") {
        val request = validTilskuddVedtakRequest().copy(
            vedtakResultat = VedtakResultat.AVSLAG,
            belop = null,
        )
        val validPeriode = Periode.fromInclusiveDates(LocalDate.of(2026, 2, 1), LocalDate.of(2026, 6, 30))

        TilskuddBehandlingValidator.validateTilskuddRequest(
            req = request,
            index = 0,
            createCtx(tilsagnPeriode = validPeriode),
        ).shouldBeRight()
    }

    test("avslag krever ikke at tiltakstypen støtter tilsagn") {
        val request = validTilskuddVedtakRequest().copy(
            vedtakResultat = VedtakResultat.AVSLAG,
            belop = null,
        )

        TilskuddBehandlingValidator.validateTilskuddRequest(
            req = request,
            index = 0,
            ctx = createCtx(tilsagnPeriode = null),
        ).shouldBeRight()
    }

    BrukerUtbetalingType.entries.forEach { brukerUtbetalingType ->
        test("$brukerUtbetalingType til bruker tillater periode utenfor tilsagnsperioden") {
            val request = validTilskuddVedtakRequest().copy(
                utbetalingMottaker = TilskuddMottakerType.BRUKER,
                brukerUtbetalingType = brukerUtbetalingType,
            )
            val ctx = createCtx(
                betalingsinformasjonArrangor = null,
                tilsagnPeriode = Periode.fromInclusiveDates(LocalDate.of(2026, 2, 1), LocalDate.of(2026, 6, 30)),
            )

            val result = TilskuddBehandlingValidator.validateTilskuddRequest(request, 0, ctx).shouldBeRight()

            result.utbetalingMottaker shouldBe TilskuddMottaker.Bruker(brukerUtbetalingType)
            result.periode.start shouldBe LocalDate.of(2026, 1, 1)
            result.periode.getLastInclusiveDate() shouldBe LocalDate.of(2026, 7, 1)
        }

        test("$brukerUtbetalingType til bruker krever ikke at tiltakstypen støtter tilsagn") {
            val request = validTilskuddVedtakRequest().copy(
                utbetalingMottaker = TilskuddMottakerType.BRUKER,
                brukerUtbetalingType = brukerUtbetalingType,
            )

            TilskuddBehandlingValidator.validateTilskuddRequest(
                req = request,
                index = 0,
                ctx = createCtx(betalingsinformasjonArrangor = null, tilsagnPeriode = null),
            ).shouldBeRight()
        }
    }

    test("samler feltfeil fra flere tilskudd i saksopplysningene") {
        val request = createRequest(
            validTilskuddVedtakRequest().copy(kostnadssted = null),
            validTilskuddVedtakRequest().copy(soknadDato = null),
        )

        TilskuddBehandlingValidator.validateSaksopplysninger(
            request = request,
            ctx = createCtx(),
        ).shouldBeLeft()
            .shouldContainExactlyInAnyOrder(
                FieldError("/tilskuddVedtak/0/kostnadssted", "Kostnadssted er påkrevd"),
                FieldError("/tilskuddVedtak/1/soknadDato", "Søknadsdato er påkrevd"),
            )
    }

    test("journalpostvalidator uten oppslag godtar kun journalpost-id med tall") {
        val validate = TilskuddBehandlingValidator.createJournalpostValidator(
            forventetBruker = forventetBruker(),
            journalpostValidator = FormatJournalpostValidator,
        )

        validate("12345", 3) shouldBeRight JournalpostId("12345")
        validate("abc", 3) shouldBeLeft listOf(
            FieldError(
                "/tilskuddVedtak/3/soknadJournalpostId",
                "Feil format på Journalpost-ID: abc",
            ),
        )
    }

    test("journalpostvalidator bruker M2M og returnerer journalposten ved gyldig oppslag") {
        val forventetBruker = forventetBruker()
        val journalpostValidator = mockk<JournalpostValidator>()
        coEvery {
            journalpostValidator.validerJournalpost("12345", forventetBruker, AccessType.M2M)
        } returns JournalpostId("12345").right()

        val validate = TilskuddBehandlingValidator.createJournalpostValidator(
            forventetBruker = forventetBruker,
            journalpostValidator = journalpostValidator,
        )

        validate("12345", 3) shouldBeRight JournalpostId("12345")
        coVerify(exactly = 1) {
            journalpostValidator.validerJournalpost("12345", forventetBruker, AccessType.M2M)
        }
    }

    test("journalpostvalidator oversetter valideringsfeil til feltfeil") {
        val journalpostValidator = mockk<JournalpostValidator>()
        val feil = listOf(
            JournalpostValidator.JournalpostValideringError.NotFound to "Fant ingen journalpost med id 12345",
            JournalpostValidator.JournalpostValideringError.SafError to "Klarte ikke å slå opp journalpost",
            JournalpostValidator.JournalpostValideringError.FeilFormat to "Feil format på Journalpost-ID: 12345",
            JournalpostValidator.JournalpostValideringError.TilhorerVirksomhet to "Journalposten tilhører en virksomhet",
            JournalpostValidator.JournalpostValideringError.TilhorerPerson to "Journalposten tilhører en person",
            JournalpostValidator.JournalpostValideringError.TilhorerAnnenPerson to
                "Journalposten tilhører en annen person enn deltakeren",
            JournalpostValidator.JournalpostValideringError.TilhorerAnnenVirksomhet to
                "Journalposten tilhører en annen virksomhet",
            JournalpostValidator.JournalpostValideringError.KunneIkkeVeksleAktoerId to
                "Kunne ikke slå opp person i PDL for å verifisere journalposten",
            JournalpostValidator.JournalpostValideringError.IngenTilknytning to
                "Journalposten var ikke tilknyttet en bruker eller virksomhet",
        )

        feil.forEach { [valideringsfeil, forventetDetalj] ->
            coEvery {
                journalpostValidator.validerJournalpost(any(), any(), any())
            } returns valideringsfeil.left()

            TilskuddBehandlingValidator.createJournalpostValidator(
                forventetBruker = forventetBruker(),
                journalpostValidator = journalpostValidator,
            )("12345", 4) shouldBeLeft listOf(
                FieldError("/tilskuddVedtak/4/soknadJournalpostId", forventetDetalj),
            )
        }
    }
})

private fun forventetBruker() = ForventetBruker.PersonEllerBedrift(
    norskIdent = NorskIdent("01010112345"),
    organisasjonsnummer = Organisasjonsnummer("889640782"),
)
