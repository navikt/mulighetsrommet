package no.nav.mulighetsrommet.admin.navenhet

import no.nav.mulighetsrommet.admin.AdminDatabase
import no.nav.mulighetsrommet.api.domain.navenhet.Kontorstruktur
import no.nav.mulighetsrommet.api.domain.navenhet.toDto

class KontorstrukturQuery(
    private val db: AdminDatabase,
) {
    fun execute(): List<Kontorstruktur> = db.session {
        val navEnheter = repository.navEnhet.getAll()
        val enheter = navEnheter.map { it.toDto() }

        Kontorstruktur.fromNavEnheter(enheter)
    }
}
