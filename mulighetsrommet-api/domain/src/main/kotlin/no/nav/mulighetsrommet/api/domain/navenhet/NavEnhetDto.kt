package no.nav.mulighetsrommet.api.domain.navenhet

import kotlinx.serialization.Serializable
import no.nav.mulighetsrommet.model.NavEnhetNummer

@Serializable
data class NavEnhetDto(
    val navn: String,
    val enhetsnummer: NavEnhetNummer,
    val overordnetEnhet: NavEnhetNummer?,
    val egenskaper: Set<NavEnhetEgenskap>,
    val utilgjengelig: Boolean = false,
)

fun NavEnhet.toDto(): NavEnhetDto {
    return NavEnhetDto(
        navn = navn,
        enhetsnummer = enhetsnummer,
        overordnetEnhet = overordnetEnhet,
        egenskaper = egenskaper,
        utilgjengelig = utilgjengelig,
    )
}
