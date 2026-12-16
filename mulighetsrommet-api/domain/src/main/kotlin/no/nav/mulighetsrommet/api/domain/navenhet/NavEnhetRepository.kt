package no.nav.mulighetsrommet.api.domain.navenhet

import no.nav.mulighetsrommet.model.NavEnhetNummer

interface NavEnhetRepository {
    fun getAll(): List<NavEnhet>

    fun get(enhetsnummer: NavEnhetNummer): NavEnhet? = getAll().find { it.enhetsnummer == enhetsnummer }

    fun getModiaDto(enhetsnummer: NavEnhetNummer): NavEnhetDto? {
        return get(enhetsnummer)?.takeIf { !it.utilgjengelig && NavEnhetEgenskap.TILGJENGELIG_I_MODIA in it.egenskaper }?.toDto()
    }
}
