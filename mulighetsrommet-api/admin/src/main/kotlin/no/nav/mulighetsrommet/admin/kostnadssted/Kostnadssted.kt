package no.nav.mulighetsrommet.admin.kostnadssted

import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhet
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhetEgenskap
import no.nav.mulighetsrommet.model.NavEnhetNummer

data class Kostnadssted(
    val enhetsnummer: NavEnhetNummer,
    val navn: String,
    val region: Region,
) {
    data class Region(
        val enhetsnummer: NavEnhetNummer,
        val navn: String,
    )

    companion object {
        /**
         * Kostnadssteder er enheter med egenskapen [NavEnhetEgenskap.KOSTNADSSTED]. Regionen er den overordnede
         * enheten, eller enheten selv når den ikke har en overordnet enhet. Enheter der den overordnede enheten
         * mangler i kodeverket, utelates.
         */
        fun fromNavEnheter(
            enheter: List<NavEnhet>,
            regioner: Collection<NavEnhetNummer> = emptyList(),
        ): List<Kostnadssted> {
            val enheterByNummer = enheter.associateBy { it.enhetsnummer }
            return enheter
                .filter { NavEnhetEgenskap.KOSTNADSSTED in it.egenskaper }
                .mapNotNull { enhet ->
                    val region = enheterByNummer[enhet.overordnetEnhet ?: enhet.enhetsnummer]
                        ?: return@mapNotNull null
                    if (regioner.isNotEmpty() && region.enhetsnummer !in regioner) return@mapNotNull null
                    Kostnadssted(
                        enhetsnummer = enhet.enhetsnummer,
                        navn = enhet.navn,
                        region = Region(enhetsnummer = region.enhetsnummer, navn = region.navn),
                    )
                }
        }
    }
}
