package no.nav.mulighetsrommet.api.veilederflate

import kotlinx.serialization.Serializable
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhet
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhetEgenskap
import no.nav.mulighetsrommet.model.NavEnhetNummer

@Serializable
data class NavEnhetDto(
    val navn: String,
    val enhetsnummer: NavEnhetNummer,
    val overordnetEnhet: NavEnhetNummer?,
    val egenskaper: Set<NavEnhetEgenskap>,
)

fun NavEnhet.toDto(): NavEnhetDto {
    return NavEnhetDto(
        navn = navn,
        enhetsnummer = enhetsnummer,
        overordnetEnhet = overordnetEnhet,
        egenskaper = egenskaper,
    )
}
