package no.nav.mulighetsrommet.api.arrangorflate.dto

import io.github.smiley4.schemakenerator.core.annotations.Optional
import kotlinx.serialization.Serializable
import no.nav.mulighetsrommet.model.DataDetails
import no.nav.mulighetsrommet.model.DataDrivenTableDto

@Serializable
data class UtbetalingsdetaljerDto(
    val arrangorNavn: String,
    val tiltakstypeNavn: String,
    val innsending: DataDetails,
    val utbetaling: DataDetails,
    val satsDetaljer: List<DataDetails>,
    val betalingsinformasjon: DataDetails,
    val status: DataDetails,
    val avbrytelse: DataDetails?,
    val tilsagnHeader: String,
    val tilsagn: List<DataDetails>,
    @Optional
    val valgteTilsagn: DataDrivenTableDto? = null,
)
