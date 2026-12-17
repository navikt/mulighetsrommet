package no.nav.mulighetsrommet.api.domain.testing.repository

import no.nav.mulighetsrommet.api.domain.navenhet.NorgEnhet
import no.nav.mulighetsrommet.api.domain.navenhet.NorgEnhetRepository
import no.nav.mulighetsrommet.model.NavEnhetNummer

class FakeNorgEnhetRepository : NorgEnhetRepository {
    private val store = mutableMapOf<NavEnhetNummer, NorgEnhet>()

    override fun save(navEnhet: NorgEnhet) {
        store[navEnhet.enhetsnummer] = navEnhet
    }
}
