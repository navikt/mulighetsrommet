package no.nav.mulighetsrommet.api.utbetaling.api

import kotlinx.serialization.Serializable
import no.nav.mulighetsrommet.admin.totrinnskontroll.TotrinnskontrollDto
import no.nav.mulighetsrommet.api.domain.arrangor.Betalingsinformasjon
import no.nav.mulighetsrommet.api.utbetaling.model.Tilskuddstype
import no.nav.mulighetsrommet.api.utbetaling.model.Utbetaling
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
    val kommentarAvvik: String? = null,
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
}
