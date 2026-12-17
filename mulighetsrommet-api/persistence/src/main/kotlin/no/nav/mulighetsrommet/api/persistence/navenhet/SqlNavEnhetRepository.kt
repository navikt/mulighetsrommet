package no.nav.mulighetsrommet.api.persistence.navenhet

import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhet
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhetRepository
import no.nav.mulighetsrommet.database.Database

class SqlNavEnhetRepository(private val db: Database) : NavEnhetRepository {
    override fun getAll(): List<NavEnhet> = db.session { NavEnhetQueries(it).getAll() }
}
