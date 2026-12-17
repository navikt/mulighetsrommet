package no.nav.mulighetsrommet.api.persistence.navenhet

import no.nav.mulighetsrommet.api.domain.navenhet.NorgEnhet
import no.nav.mulighetsrommet.api.domain.navenhet.NorgEnhetRepository
import no.nav.mulighetsrommet.database.Database

class SqlNorgEnhetRepository(private val db: Database) : NorgEnhetRepository {
    override fun save(navEnhet: NorgEnhet) {
        db.session { NorgEnhetQueries(it).save(navEnhet) }
    }
}
