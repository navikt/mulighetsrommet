package no.nav.mulighetsrommet.api.domain.navenhet

interface NorgEnhetRepository {
    fun save(navEnhet: NorgEnhet)
}
