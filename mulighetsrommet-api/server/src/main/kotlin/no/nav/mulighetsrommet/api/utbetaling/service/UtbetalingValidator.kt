package no.nav.mulighetsrommet.api.utbetaling.service

import arrow.core.Either
import arrow.core.nel
import arrow.core.right
import kotlinx.coroutines.runBlocking
import no.nav.mulighetsrommet.admin.journalpost.ForventetBruker
import no.nav.mulighetsrommet.admin.journalpost.JournalpostValidator
import no.nav.mulighetsrommet.admin.journalpost.JournalpostValidator.JournalpostValideringError
import no.nav.mulighetsrommet.api.domain.arrangor.Arrangor
import no.nav.mulighetsrommet.api.domain.arrangor.Betalingsreferanse
import no.nav.mulighetsrommet.api.tilsagn.model.Tilsagn
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnStatus
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.ArrangorReferanseType
import no.nav.mulighetsrommet.api.utbetaling.api.UtbetalingRequest
import no.nav.mulighetsrommet.api.utbetaling.api.ValutaBelopRequest
import no.nav.mulighetsrommet.api.utbetaling.model.OpprettUtbetalingLinjer
import no.nav.mulighetsrommet.api.utbetaling.model.Tilskuddstype
import no.nav.mulighetsrommet.api.utbetaling.model.UpsertUtbetaling
import no.nav.mulighetsrommet.api.utbetaling.model.Utbetaling
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningFri
import no.nav.mulighetsrommet.model.Fakturanummer
import no.nav.mulighetsrommet.model.GjennomforingOppstartstype
import no.nav.mulighetsrommet.model.JournalpostId
import no.nav.mulighetsrommet.model.Kid
import no.nav.mulighetsrommet.model.Periode
import no.nav.mulighetsrommet.model.ValutaBelop
import no.nav.mulighetsrommet.model.withValuta
import no.nav.mulighetsrommet.tokenprovider.AccessType
import no.nav.mulighetsrommet.validation.FieldError
import no.nav.mulighetsrommet.validation.Validated
import no.nav.mulighetsrommet.validation.validation
import java.time.LocalDate
import java.util.UUID

/**
 * Slår opp journalposten og sjekker at den tilhører [ForventetBruker].
 */
typealias JournalpostOppslag =
    suspend (JournalpostId, ForventetBruker) -> Either<JournalpostValideringError, JournalpostId>

object UtbetalingValidator {
    const val MIN_ANTALL_VEDLEGG_OPPRETT_KRAV = 1

    data class Ctx(
        val arrangor: Arrangor?,
        val korrigertUtbetalingFinnes: Boolean,
        val journalpostValidator: (String) -> Validated<JournalpostId>,
        val gjennomforingOppstartsType: GjennomforingOppstartstype,
        val today: LocalDate = LocalDate.now(),
    )

    fun validateUpsertUtbetaling(
        request: UtbetalingRequest,
        ctx: Ctx,
    ): Validated<UpsertUtbetaling> = validation {
        val today = ctx.today
        validateNotNull(request.periodeStart) {
            FieldError.of("Periodestart må være satt", UtbetalingRequest::periodeStart)
        }
        validateNotNull(request.periodeSlutt) {
            FieldError.of("Periodeslutt må være satt", UtbetalingRequest::periodeSlutt)
        }
        validate(request.pris?.belop != null && request.pris.belop >= 1) {
            FieldError.of("Beløp må være positivt", UtbetalingRequest::pris, ValutaBelopRequest::belop)
        }

        val referanseValidering = validerMottakerReferanse(request, ctx.gjennomforingOppstartsType)

        when (request.korrigererUtbetaling) {
            null -> if (ctx.arrangor is Arrangor.Norsk) {
                validateNotNull(request.utbetalingsDato) {
                    FieldError.of("Utbetalingsdato er påkrevd", UtbetalingRequest::utbetalingsDato)
                }
            }

            else -> validate(ctx.korrigertUtbetalingFinnes) {
                FieldError.of("Utbetaling som skal korrigeres eksisterer ikke")
            }
        }

        val sisteGyldigeUtbetalingsDato = today.plusMonths(3)
        val utbetalingsDato = when (request.korrigererUtbetaling) {
            null -> {
                request.utbetalingsDato?.let { utbetalingsDato ->
                    validate(
                        !utbetalingsDato.isBefore(today) &&
                            !utbetalingsDato.isAfter(sisteGyldigeUtbetalingsDato),
                    ) {
                        FieldError.of(
                            "Utbetalingsdato må være mellom i dag og 3 måneder frem i tid",
                            UtbetalingRequest::utbetalingsDato,
                        )
                    }
                    utbetalingsDato
                }
            }

            else -> null
        }

        val kommentar = request.kommentar?.trim()?.takeIf { it.isNotEmpty() }?.also { value ->
            validate(value.length >= 10) {
                FieldError.of("Kommentar må være minst 10 tegn", UtbetalingRequest::kommentar)
            }

            validate(value.length <= 250) {
                FieldError.of("Kommentar kan ikke være mer enn 250 tegn", UtbetalingRequest::kommentar)
            }
        }

        val journalpostValidering = if (ctx.arrangor is Arrangor.Norsk && request.korrigererUtbetaling == null) {
            requireNotNull(request.journalpostId) {
                FieldError.of("Journalpost-ID er påkrevd", UtbetalingRequest::journalpostId)
            }
            ctx.journalpostValidator(request.journalpostId)
        } else {
            null.right()
        }

        val korreksjonBegrunnelse = when (request.korrigererUtbetaling) {
            null -> null

            else -> request.korreksjonBegrunnelse?.trim().also { value ->
                val length = value.orEmpty().length
                validate(length >= 10) {
                    FieldError.of(
                        "Begrunnelse for korreksjon må være minst 10 tegn",
                        UtbetalingRequest::korreksjonBegrunnelse,
                    )
                }

                validate(length <= 250) {
                    FieldError.of(
                        "Begrunnelse for korreksjon kan ikke være mer enn 250 tegn",
                        UtbetalingRequest::korreksjonBegrunnelse,
                    )
                }
            }
        }

        val (referanse, journalpostId) =
            Either.zipOrAccumulate(
                { first, second -> first + second },
                referanseValidering,
                journalpostValidering,
            )
                { referanse, journalpostId ->
                    referanse to journalpostId
                }.bind()

        requireValid(requireNotNull(request.periodeStart) <= requireNotNull(request.periodeSlutt)) {
            FieldError.of("Periodeslutt må være etter periodestart", UtbetalingRequest::periodeSlutt)
        }
        val periode = Periode.fromInclusiveDates(request.periodeStart, request.periodeSlutt)

        val beregning = requireNotNull(request.pris).let { (belop, valuta) ->
            UtbetalingBeregningFri.from(ValutaBelop(requireNotNull(belop), requireNotNull(valuta)))
        }

        if (request.korrigererUtbetaling != null) {
            UpsertUtbetaling.Korreksjon(
                tilskuddstype = Tilskuddstype.TILTAK_DRIFTSTILSKUDD,
                id = request.id,
                periode = periode,
                beregning = beregning,
                referanse = referanse,
                korreksjonGjelderUtbetalingId = request.korrigererUtbetaling,
                korreksjonBegrunnelse = requireNotNull(korreksjonBegrunnelse),
                kommentar = kommentar,
            )
        } else {
            UpsertUtbetaling.Anskaffelse(
                id = request.id,
                gjennomforingId = request.gjennomforingId,
                periode = periode,
                journalpostId = journalpostId,
                beregning = beregning,
                referanse = referanse,
                kommentar = kommentar,
                utbetalingsDato = utbetalingsDato,
                tilskuddstype = Tilskuddstype.TILTAK_DRIFTSTILSKUDD,
            )
        }
    }

    data class SendTilGodkjenningCtx(
        val utbetaling: Utbetaling,
        val tilsagnByLinjeId: Map<UUID, Tilsagn>,
        /** Utbetalingen hver linje i requesten allerede tilhører. Mangler for nye linjer. */
        val eksisterendeUtbetalingIdByLinjeId: Map<UUID, UUID>,
    )

    fun validerSendTilGodkjenning(
        opprett: OpprettUtbetalingLinjer,
        ctx: SendTilGodkjenningCtx,
    ): Validated<Unit> = validation {
        val utbetaling = ctx.utbetaling
        validate(utbetaling.erTilBehandling()) {
            FieldError.of("Utbetaling kan bare endres når den er til behandling")
        }

        val totalBelopUtbetales = opprett.linjer.sumOf { it.pris.belop }.withValuta(utbetaling.valuta)
        validate(totalBelopUtbetales.belop > 0) {
            FieldError.of("Totalt beløp må være større enn 0")
        }
        validate(totalBelopUtbetales <= utbetaling.beregning.output.pris) {
            FieldError.of("Kan ikke utbetale mer enn innsendt beløp")
        }
        val harRedusertBelop = totalBelopUtbetales < utbetaling.beregning.output.pris
        val tilsagnSomUtbetales = opprett.linjer.map { linje -> linje.tilsagnId }.toSet()
        val harUtelattArrangorvalgteTilsagn = utbetaling.innsending?.valgteTilsagn.orEmpty()
            .any { it !in tilsagnSomUtbetales }
        if ((harRedusertBelop || harUtelattArrangorvalgteTilsagn) && opprett.kommentarAvvik.isNullOrBlank()) {
            error {
                FieldError(
                    "/kommentarAvvik",
                    "Skriv en kommentar som forklarer avviket",
                )
            }
        }

        opprett.linjer.forEachIndexed { index, linje ->
            val tilsagn = ctx.tilsagnByLinjeId.getValue(linje.id)
            validate(tilsagn.gjennomforing.id == utbetaling.gjennomforing.id) {
                FieldError("/utbetalingLinjer/$index/tilsagnId", "Tilsagnet tilhører en annen gjennomføring")
            }
            val eksisterendeUtbetalingId = ctx.eksisterendeUtbetalingIdByLinjeId[linje.id]
            validate(eksisterendeUtbetalingId == null || eksisterendeUtbetalingId == utbetaling.id) {
                FieldError("/utbetalingLinjer/$index/id", "Utbetalingslinjen tilhører en annen utbetaling")
            }
            validate(linje.pris <= tilsagn.gjenstaendeBelop()) {
                FieldError(
                    "/utbetalingLinjer/$index/tilsagnId",
                    "Beløp overstiger gjenstående beløp på tilsagn. For å utbetale hele beløpet må dere først opprette og godkjenne et ekstratilsagn",
                )
            }
            validate(tilsagn.status == TilsagnStatus.GODKJENT) {
                FieldError(
                    "/utbetalingLinjer/$index/tilsagnId",
                    "Tilsagnet har status ${tilsagn.status.beskrivelse} og kan ikke benyttes, linjen må fjernes",
                )
            }
        }
    }

    fun createJournalpostValidator(
        forventetBruker: ForventetBruker,
        journalpostValidator: JournalpostValidator,
    ): (String) -> Validated<JournalpostId> {
        val journalpostValidatorFunc: (String) -> Validated<JournalpostId> = { journalpostId: String ->
            runBlocking {
                journalpostValidator.validerJournalpost(
                    journalpostId = journalpostId,
                    forventetBruker = forventetBruker,
                    accessType = AccessType.M2M,
                )
                    .mapLeft {
                        FieldError.of(
                            detail = it.melding(journalpostId),
                            UtbetalingRequest::journalpostId,
                        ).nel()
                    }
            }
        }
        return journalpostValidatorFunc
    }

    private fun validerMottakerReferanse(
        request: UtbetalingRequest,
        gjennomforingOppstartsType: GjennomforingOppstartstype,
    ): Validated<Betalingsreferanse?> = validation {
        val erEnkeltplass = gjennomforingOppstartsType == GjennomforingOppstartstype.ENKELTPLASS
        val referanse = when (request.referanse) {
            ArrangorReferanseType.KID ->
                if (request.kidNummer.isNullOrBlank() && erEnkeltplass) {
                    error {
                        FieldError.of(
                            "Du må oppgi et KID-nummer",
                            UtbetalingRequest::kidNummer,
                        )
                    }
                    null
                } else {
                    request.kidNummer?.let { kidNummer ->
                        val kid = Kid.parse(kidNummer)?.let { kid ->
                            Betalingsreferanse.KidNummer(kid)
                        }
                        requireNotNull(kid) {
                            FieldError.of(
                                "Ugyldig KID",
                                UtbetalingRequest::kidNummer,
                            )
                        }
                    }
                }

            ArrangorReferanseType.FAKTURANUMMER -> if (request.fakturanummer.isNullOrBlank() && erEnkeltplass) {
                error {
                    FieldError.of(
                        "Du må oppgi et fakturanummer",
                        UtbetalingRequest::fakturanummer,
                    )
                }
                null
            } else {
                request.fakturanummer?.let { fakturanummer ->
                    val fakturanummer = Fakturanummer.parse(fakturanummer)?.let { faktura ->
                        Betalingsreferanse.MeldingTilMottaker(faktura.value)
                    }
                    requireNotNull(fakturanummer) {
                        FieldError.of(
                            "Ugyldig fakturanummer",
                            UtbetalingRequest::fakturanummer,
                        )
                    }
                }
            }

            null -> {
                if (erEnkeltplass) {
                    error {
                        FieldError.of(
                            "Betalingsinformasjon må legges til av arrangør",
                            UtbetalingRequest::referanse,
                        )
                    }
                }
                null
            }
        }
        referanse
    }
}
