package no.nav.mulighetsrommet.api.arrangorflate.service

import no.nav.mulighetsrommet.api.QueryContext
import no.nav.mulighetsrommet.api.arrangorflate.dto.ArrangorflateTilsagnDto
import no.nav.mulighetsrommet.api.arrangorflate.model.ArrangorflateUtbetaling
import java.util.UUID

internal sealed interface DeltakerOppslag {
    data object Ingen : DeltakerOppslag
    data class MedDeltakere(val hent: suspend (List<UUID>) -> List<ArrangorflatePersonalia>) : DeltakerOppslag
}

internal suspend fun QueryContext.getValgteTilsagnTilUtbetaling(
    utbetaling: ArrangorflateUtbetaling,
    deltakerOppslag: DeltakerOppslag,
): List<ArrangorflateTilsagnDto> {
    val valgteTilsagn = utbetaling.innsending?.valgteTilsagn
    if (valgteTilsagn.isNullOrEmpty()) return emptyList()

    return queries.tilsagn.getAll(
        gjennomforingId = utbetaling.gjennomforing.id,
        valgteTilsagn = valgteTilsagn,
    ).map { tilsagn ->
        val deltakere = when (deltakerOppslag) {
            DeltakerOppslag.Ingen -> emptyList()
            is DeltakerOppslag.MedDeltakere -> deltakerOppslag.hent(tilsagn.deltakere.map { it.deltakerId })
        }
        ArrangorflateTilsagnDto.from(tilsagn, deltakere)
    }
}
