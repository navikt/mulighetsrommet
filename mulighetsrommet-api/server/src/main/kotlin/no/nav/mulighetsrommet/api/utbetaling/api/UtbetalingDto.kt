package no.nav.mulighetsrommet.api.utbetaling.api

import kotlinx.serialization.Serializable
import no.nav.mulighetsrommet.admin.totrinnskontroll.TotrinnskontrollDto
import no.nav.mulighetsrommet.api.domain.arrangor.Betalingsinformasjon
import no.nav.mulighetsrommet.api.utbetaling.model.Tilskuddstype
import no.nav.mulighetsrommet.api.utbetaling.model.Utbetaling
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingLinje
import no.nav.mulighetsrommet.api.utils.DatoUtils.tilNorskDato
import no.nav.mulighetsrommet.model.JournalpostId
import no.nav.mulighetsrommet.model.Periode
import no.nav.mulighetsrommet.model.ValutaBelop
import no.nav.mulighetsrommet.serializers.LocalDateSerializer
import no.nav.mulighetsrommet.serializers.UUIDSerializer
import java.time.LocalDate
import java.util.UUID

@Serializable
data class UtbetalingDto(
    @Serializable(with = UUIDSerializer::class)
    val id: UUID,
    @Serializable(with = UUIDSerializer::class)
    val gjennomforingId: UUID,
    val type: UtbetalingTypeDto,
    val status: UtbetalingStatusDto,
    val periode: Periode,
    val beregning: ValutaBelop,
    val utbetalt: ValutaBelop?,
    @Serializable(with = LocalDateSerializer::class)
    val innsendtAvArrangorDato: LocalDate?,
    @Serializable(with = LocalDateSerializer::class)
    val utbetalesTidligstDato: LocalDate?,
    val betalingsinformasjon: Betalingsinformasjon?,
    val kommentar: String?,
    val kommentarTilArrangor: String? = null,
    val korreksjon: Korreksjon?,
    val begrunnelseMindreBetalt: String?,
    val avbruttBegrunnelse: String?,
    val journalpostId: JournalpostId?,
    val tilskuddstype: Tilskuddstype,
    val avbrytelse: TotrinnskontrollDto?,
    val blokkeringer: Set<Utbetaling.Blokkering>,
) {
    @Serializable
    data class Korreksjon(
        @Serializable(with = UUIDSerializer::class)
        val opprinneligUtbetaling: UUID,
        val begrunnelse: String,
    )

    companion object {
        fun fromUtbetaling(
            utbetaling: Utbetaling,
            linjer: List<UtbetalingLinje>,
            avbrytelse: TotrinnskontrollDto?,
        ): UtbetalingDto {
            return UtbetalingDto(
                id = utbetaling.id,
                gjennomforingId = utbetaling.gjennomforing.id,
                status = UtbetalingStatusDto.fromUtbetalingStatus(
                    utbetalingStatus = utbetaling.status,
                    blokkeringer = utbetaling.blokkeringer,
                    avbrytelse = utbetaling.avbrytelse?.totrinnskontroll,
                ),
                periode = utbetaling.periode,
                beregning = utbetaling.beregning.output.pris,
                utbetalt = getUtbetaltBelop(utbetaling, linjer),
                innsendtAvArrangorDato = utbetaling.innsending?.tidspunkt?.toLocalDate(),
                utbetalesTidligstDato = utbetaling.utbetalesTidligstTidspunkt?.tilNorskDato(),
                betalingsinformasjon = utbetaling.betalingsinformasjon,
                kommentar = utbetaling.kommentar,
                kommentarTilArrangor = utbetaling.kommentarTilArrangor,
                korreksjon = utbetaling.korreksjon?.let { Korreksjon(it.gjelderUtbetalingId, it.begrunnelse) },
                begrunnelseMindreBetalt = utbetaling.begrunnelseMindreBetalt,
                journalpostId = utbetaling.journalpostId,
                tilskuddstype = utbetaling.tilskuddstype,
                type = UtbetalingType.from(utbetaling).toDto(),
                avbruttBegrunnelse = utbetaling.avbruttBegrunnelse,
                avbrytelse = avbrytelse,
                blokkeringer = utbetaling.blokkeringer,
            )
        }
    }
}

private fun getUtbetaltBelop(
    utbetaling: Utbetaling,
    linjer: List<UtbetalingLinje>,
): ValutaBelop? = if (utbetaling.erFerdigBehandlet()) {
    linjer.fold(ValutaBelop(0, utbetaling.valuta)) { sum, linje -> sum + linje.pris }
} else {
    null
}
