package no.nav.mulighetsrommet.api.domain.navenhet

import kotlinx.serialization.Serializable
import no.nav.mulighetsrommet.model.NavEnhetNummer

@Serializable
data class NavEnhet(
    val enhetsnummer: NavEnhetNummer,
    val navn: String,
    val overordnetEnhet: NavEnhetNummer?,
    val egenskaper: Set<NavEnhetEgenskap>,
    val utilgjengelig: Boolean,
) {
    init {
        require(enhetsnummer != overordnetEnhet)
        require(enhetsnummer != INTERN_GRUPPE || (egenskaper.isEmpty() && overordnetEnhet == null))
    }

    companion object {
        val INTERN_GRUPPE = NavEnhetNummer("9999")
    }
}

@Serializable
enum class NavEnhetEgenskap {
    TILGJENGELIG_I_MODIA,
    KOSTNADSSTED,
    GEOGRAFISK_ENHET,
}
