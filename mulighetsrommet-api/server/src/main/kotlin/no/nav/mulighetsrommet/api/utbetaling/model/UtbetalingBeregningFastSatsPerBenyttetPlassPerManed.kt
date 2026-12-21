package no.nav.mulighetsrommet.api.utbetaling.model

import kotlinx.serialization.Serializable
import no.nav.mulighetsrommet.api.domain.deltaker.Deltaker
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingAvtale
import no.nav.mulighetsrommet.api.domain.tiltak.PrismodellType
import no.nav.mulighetsrommet.api.utbetaling.model.Tilskuddstype
import no.nav.mulighetsrommet.model.Periode
import no.nav.mulighetsrommet.model.ValutaBelop

@Serializable
data class UtbetalingBeregningFastSatsPerBenyttetPlassPerManed(
    override val input: Input,
    override val output: Output,
) : UtbetalingBeregning() {

    @Serializable
    data class Input(
        val satser: Set<SatsPeriode>,
        val stengt: Set<StengtPeriode>,
        val deltakelser: Set<DeltakelseDeltakelsesprosentPerioder>,
    ) : UtbetalingBeregningInput() {
        override fun deltakelser() = deltakelser
    }

    @Serializable
    data class Output(
        override val pris: ValutaBelop,
        val deltakelser: Set<UtbetalingBeregningOutputDeltakelse>,
    ) : UtbetalingBeregningOutput() {
        override fun deltakelser() = deltakelser
    }
}

object FastSatsPerTiltaksplassPerManedBeregning :
    SystemgenerertPrismodell.FraDeltakelser<UtbetalingBeregningFastSatsPerBenyttetPlassPerManed> {

    override val type = PrismodellType.FAST_SATS_PER_BENYTTET_PLASS_PER_MANED
    override val tilskuddstype = Tilskuddstype.TILTAK_DRIFTSTILSKUDD

    override fun beregn(
        gjennomforing: GjennomforingAvtale,
        periode: Periode,
        deltakere: List<Deltaker>,
    ): UtbetalingBeregningFastSatsPerBenyttetPlassPerManed {
        val satser = UtbetalingInputHelper.resolveAvtalteSatser(gjennomforing, periode)
        val stengt = UtbetalingInputHelper.resolveStengtHosArrangor(periode, gjennomforing.stengt)
        val deltakelser = resolveDeltakelserPerioderMedDeltakelsesmengder(deltakere, periode)
        val input = UtbetalingBeregningFastSatsPerBenyttetPlassPerManed.Input(satser, stengt, deltakelser)

        val manedsverk = deltakelser
            .map { deltakelse ->
                UtbetalingBeregningHelpers.calculateDeltakelseManedsverkForDeltakelsesprosent(
                    gjennomforing.tiltakstype.tiltakskode,
                    deltakelse,
                    satser,
                    stengt.map { it.periode },
                )
            }
            .toSet()
        val belop = UtbetalingBeregningHelpers.calculateBelopForDeltakelser(gjennomforing.prismodell.valuta, manedsverk)
        val output = UtbetalingBeregningFastSatsPerBenyttetPlassPerManed.Output(belop, manedsverk)

        return UtbetalingBeregningFastSatsPerBenyttetPlassPerManed(input, output)
    }

    private fun resolveDeltakelserPerioderMedDeltakelsesmengder(
        deltakere: List<Deltaker>,
        periode: Periode,
    ): Set<DeltakelseDeltakelsesprosentPerioder> {
        return deltakere
            .mapNotNull { deltaker ->
                (val deltakelseId, val deltakelsePeriode = periode) = UtbetalingInputHelper.toDeltakelsePeriode(deltaker, periode)
                    ?: return@mapNotNull null

                val perioder = deltaker.deltakelsesmengder.windowed(2, partialWindows = true).mapNotNull { window ->
                    val mengde = window[0]
                    val gyldigTil = window.getOrNull(1)?.gyldigFra ?: deltakelsePeriode.slutt

                    val deltakelsesprosent = requireNotNull(mengde.deltakelsesprosent) {
                        "Deltakelsesprosent mangler for deltaker med id=$deltakelseId"
                    }
                    Periode.of(mengde.gyldigFra, gyldigTil)?.intersect(periode)?.let { overlappingPeriode ->
                        DeltakelsesprosentPeriode(
                            periode = overlappingPeriode,
                            deltakelsesprosent = deltakelsesprosent.toDouble(),
                        )
                    }
                }
                check(perioder.isNotEmpty()) {
                    "Deltaker id=$deltakelseId er relevant for utbetaling, men mangler deltakelsesmengder innenfor perioden=$periode"
                }

                DeltakelseDeltakelsesprosentPerioder(deltakelseId, perioder)
            }
            .toSet()
    }
}
