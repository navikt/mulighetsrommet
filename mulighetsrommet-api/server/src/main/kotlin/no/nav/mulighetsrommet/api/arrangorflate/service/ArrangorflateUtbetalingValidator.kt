package no.nav.mulighetsrommet.api.arrangorflate.service

import arrow.core.Either
import no.nav.mulighetsrommet.api.arrangorflate.api.OpprettKravUtbetalingRequest
import no.nav.mulighetsrommet.api.arrangorflate.api.PeriodeType
import no.nav.mulighetsrommet.api.arrangorflate.model.ArrangorflateOpprettUtbetaling
import no.nav.mulighetsrommet.api.domain.tiltak.PrismodellType
import no.nav.mulighetsrommet.api.tilsagn.model.GyldigTilsagnPeriode
import no.nav.mulighetsrommet.model.Kid
import no.nav.mulighetsrommet.model.Periode
import no.nav.mulighetsrommet.model.Tiltakskode
import no.nav.mulighetsrommet.model.Valuta
import no.nav.mulighetsrommet.model.withValuta
import no.nav.mulighetsrommet.validation.FieldError
import no.nav.mulighetsrommet.validation.validation
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.UUID

object ArrangorflateUtbetalingValidator {
    const val MIN_ANTALL_VEDLEGG_OPPRETT_KRAV = 1

    fun maksUtbetalingsPeriodeSluttDato(
        prismodell: PrismodellType,
        periode: Periode?,
        today: LocalDate = LocalDate.now(),
    ): LocalDate {
        val opprettKravPeriodeSluttDato = periode?.slutt ?: invalidGjennomforingOpprettKrav(prismodell)

        return when (prismodell) {
            PrismodellType.FAST_SATS_PER_BENYTTET_PLASS_PER_MANED,
            -> minOf(today, opprettKravPeriodeSluttDato)

            PrismodellType.AVTALT_PRIS_PER_TIME_OPPFOLGING_PER_DELTAKER,
            -> minOf(today.withDayOfMonth(1), opprettKravPeriodeSluttDato)

            PrismodellType.ANNEN_AVTALT_PRIS,
            PrismodellType.TILSAGN_PER_DELTAKER,
            -> opprettKravPeriodeSluttDato

            PrismodellType.FAST_SATS_PER_AVTALT_PLASS_PER_MANED,
            PrismodellType.AVTALT_PRIS_PER_BENYTTET_PLASS_PER_UKE,
            PrismodellType.AVTALT_PRIS_PER_BENYTTET_PLASS_PER_MANED,
            PrismodellType.AVTALT_PRIS_PER_BENYTTET_PLASS_PER_HELE_UKE,
            PrismodellType.TILSKUDD_TIL_OPPLAERING,
            PrismodellType.INGEN_KOSTNADER,
            PrismodellType.ANSKAFFET_ENKELTPLASS,
            -> invalidGjennomforingOpprettKrav(prismodell)
        }
    }

    @Throws(IllegalArgumentException::class)
    private fun invalidGjennomforingOpprettKrav(prismodell: PrismodellType): Nothing {
        throw IllegalArgumentException("Kan ikke opprette utbetalingskrav for $prismodell")
    }

    data class ValidateOpprettUtbetalingContext(
        val gjennomforingId: UUID,
        val tiltakskode: Tiltakskode,
        val prismodell: PrismodellType,
        val valuta: Valuta,
        val gyldigTilsagnPeriode: GyldigTilsagnPeriode,
        val tilsagnIds: Set<UUID>,
        val harTilsagnMedDeltakere: Boolean,
        val velgTilsagnEnabled: Boolean,
    )

    fun validateOpprettKravArrangorflate(
        ctx: ValidateOpprettUtbetalingContext,
        request: OpprettKravUtbetalingRequest,
    ): Either<List<FieldError>, ArrangorflateOpprettUtbetaling> = validation {
        validate(!ctx.velgTilsagnEnabled || !ctx.harTilsagnMedDeltakere || request.valgteTilsagn.isNotEmpty()) {
            FieldError.of(
                "Du må velge minst ett tilsagn",
                OpprettKravUtbetalingRequest::valgteTilsagn,
            )
        }
        validate(request.valgteTilsagn.all { it in ctx.tilsagnIds }) {
            FieldError.of(
                "Du kan bare velge tilsagn som hører til denne gjennomføringen",
                OpprettKravUtbetalingRequest::valgteTilsagn,
            )
        }
        val start = try {
            LocalDate.parse(request.periodeStart)
        } catch (_: DateTimeParseException) {
            null
        }
        validateNotNull(start) {
            FieldError.of(
                "Dato må være på formatet 'yyyy-mm-dd'",
                OpprettKravUtbetalingRequest::periodeStart,
            )
        }
        val slutt = try {
            LocalDate.parse(request.periodeSlutt)
        } catch (_: DateTimeParseException) {
            null
        }
        validateNotNull(slutt) {
            FieldError.of(
                "Dato må være på formatet 'yyyy-mm-dd'",
                OpprettKravUtbetalingRequest::periodeSlutt,
            )
        }
        requireValid(start != null && slutt != null)

        validate(start.isBefore(slutt)) {
            FieldError.of(
                "Periodeslutt må være etter periodestart",
                OpprettKravUtbetalingRequest::periodeStart,
            )
        }

        val maksSluttdato = maksUtbetalingsPeriodeSluttDato(
            prismodell = ctx.prismodell,
            periode = ctx.gyldigTilsagnPeriode.forTiltakskode(ctx.tiltakskode),
        )
        validate(!slutt.isAfter(maksSluttdato)) {
            FieldError.of(
                "Du kan ikke sende inn for valgt periode før perioden er passert",
                OpprettKravUtbetalingRequest::periodeSlutt,
            )
        }

        validate(request.belop > 0) {
            FieldError.of("Beløp må være positivt", OpprettKravUtbetalingRequest::belop)
        }
        validate(request.vedlegg.size >= MIN_ANTALL_VEDLEGG_OPPRETT_KRAV) {
            FieldError.of("Du må legge ved vedlegg", OpprettKravUtbetalingRequest::vedlegg)
        }
        requireValid(request.kidNummer == null || Kid.parse(request.kidNummer) != null) {
            FieldError.of(
                "Ugyldig kid",
                OpprettKravUtbetalingRequest::kidNummer,
            )
        }

        val periode = when (request.periodeType) {
            PeriodeType.Inklusiv -> Periode.fromInclusiveDates(
                LocalDate.parse(request.periodeStart),
                LocalDate.parse(request.periodeSlutt),
            )

            PeriodeType.Eksklusiv -> Periode(
                LocalDate.parse(request.periodeStart),
                LocalDate.parse(request.periodeSlutt),
            )
        }
        ArrangorflateOpprettUtbetaling(
            id = request.id,
            gjennomforingId = ctx.gjennomforingId,
            periode = periode,
            pris = request.belop.withValuta(ctx.valuta),
            kidNummer = request.kidNummer?.let { Kid.parseOrThrow(it) },
            vedlegg = request.vedlegg,
            valgteTilsagn = request.valgteTilsagn.toSet(),
        )
    }
}
