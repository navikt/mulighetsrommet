package no.nav.mulighetsrommet.api.arrangorflate.dto

import kotlinx.serialization.Serializable
import no.nav.mulighetsrommet.model.NavEnhetNummer

@Serializable
data class ArrangorflateNavEnhetDto(
    val navn: String,
    val enhetsnummer: NavEnhetNummer,
)
