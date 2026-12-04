package no.nav.mulighetsrommet.api.utbetaling.model

import no.nav.mulighetsrommet.model.ValutaBelop
import java.util.UUID

data class OpprettUtbetalingLinjer(
    val utbetalingId: UUID,
    val linjer: List<OpprettUtbetalingLinje>,
    val kommentarTilArrangor: String? = null,
    val innsendteTilsagnIder: Set<UUID> = linjer.map { it.tilsagnId }.toSet(),
)

data class OpprettUtbetalingLinje(
    val id: UUID,
    val tilsagnId: UUID,
    val pris: ValutaBelop,
    val gjorOppTilsagn: Boolean,
)
