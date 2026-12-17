package no.nav.mulighetsrommet.api.domain.navenhet

import kotlinx.serialization.Serializable
import no.nav.mulighetsrommet.model.NavEnhetNummer

@Serializable
data class Kontorstruktur(
    val region: Region,
    val kontorer: List<Kontor>,
) {
    @Serializable
    data class Region(
        val navn: String,
        val enhetsnummer: NavEnhetNummer,
        val egenskaper: Set<NavEnhetEgenskap> = emptySet(),
        val utilgjengelig: Boolean = false,
    )

    @Serializable
    data class Kontor(
        val navn: String,
        val enhetsnummer: NavEnhetNummer,
        val type: Kontortype,
        val egenskaper: Set<NavEnhetEgenskap>,
        val utilgjengelig: Boolean = false,
    )

    enum class Kontortype {
        LOKAL,
        SPESIALENHET,
    }

    companion object {
        fun fromNavEnheter(navEnheter: List<NavEnhetDto>): List<Kontorstruktur> {
            val unikeEnheter = navEnheter.distinct()
            val enheterByEnhetsnummer = unikeEnheter.associateBy { it.enhetsnummer }
            val enheterByOverordnetEnhet = unikeEnheter.groupBy { it.overordnetEnhet }

            val regioner = enheterByOverordnetEnhet[null].orEmpty()
                .filter { (it.utilgjengelig || it.egenskaper.contains(NavEnhetEgenskap.GEOGRAFISK_ENHET)) && it.enhetsnummer !in enheterByOverordnetEnhet.keys }
                .map { Kontorstruktur(region = Region(it.navn, it.enhetsnummer, it.egenskaper, it.utilgjengelig), kontorer = emptyList()) }

            val kontorstrukturer = enheterByOverordnetEnhet.entries.mapNotNull { (overordnetEnhet, enheter) ->
                val region = enheterByEnhetsnummer[overordnetEnhet]?.let { Region(it.navn, it.enhetsnummer, it.egenskaper, it.utilgjengelig) }
                region?.let {
                    val kontorer = enheter.toSet().map { enhet ->
                        val type = if (enhet.egenskaper.contains(NavEnhetEgenskap.GEOGRAFISK_ENHET)) {
                            Kontortype.LOKAL
                        } else {
                            Kontortype.SPESIALENHET
                        }
                        Kontor(enhet.navn, enhet.enhetsnummer, type, enhet.egenskaper, enhet.utilgjengelig)
                    }
                    Kontorstruktur(
                        region = region,
                        kontorer = kontorer.sortedWith(compareBy<Kontor> { it.type }.thenBy { it.navn }),
                    )
                }
            }

            return (kontorstrukturer + regioner).sortedBy { it.region.navn }
        }
    }
}

fun List<NavEnhetDto>.medOverordnedeEnheter(heleKodeverket: List<NavEnhetDto>): List<NavEnhetDto> {
    val kodeverkByEnhetsnummer = heleKodeverket.associateBy { it.enhetsnummer }
    val valgteEnheter = map { kodeverkByEnhetsnummer[it.enhetsnummer] ?: it }.distinct()
    val overordnedeEnheter = valgteEnheter.mapNotNull { valgt ->
        valgt.overordnetEnhet?.let(kodeverkByEnhetsnummer::get)
    }
    return (valgteEnheter + overordnedeEnheter).distinct()
}
