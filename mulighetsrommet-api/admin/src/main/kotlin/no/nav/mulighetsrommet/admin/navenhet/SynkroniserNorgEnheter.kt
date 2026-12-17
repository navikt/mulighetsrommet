package no.nav.mulighetsrommet.admin.navenhet

import no.nav.mulighetsrommet.admin.AdminDatabase
import no.nav.mulighetsrommet.api.domain.navenhet.NorgEnhet

data class SynkroniserNorgEnheterCommand(
    val enheter: List<NorgEnhet>,
)

class SynkroniserNorgEnheterUseCase(
    private val db: AdminDatabase,
) {
    fun execute(command: SynkroniserNorgEnheterCommand): List<NorgEnhet> = db.transaction {
        command.enheter.map { enhet ->
            repository.norgEnhet.save(enhet)
            enhet
        }
    }
}
