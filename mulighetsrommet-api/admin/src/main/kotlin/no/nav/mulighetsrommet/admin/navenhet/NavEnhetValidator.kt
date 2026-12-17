package no.nav.mulighetsrommet.admin.navenhet

import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhetRepository
import no.nav.mulighetsrommet.model.NavEnhetNummer
import no.nav.mulighetsrommet.validation.FieldError
import no.nav.mulighetsrommet.validation.Validated
import no.nav.mulighetsrommet.validation.validation

fun NavEnhetRepository.validateTilgjengeligeEnheter(enhetsnumre: Collection<NavEnhetNummer>, path: String): Validated<Unit> = validation {
    val tilgjengeligeEnheter = getAll().mapTo(mutableSetOf()) { it.enhetsnummer }
    validate(tilgjengeligeEnheter.containsAll(enhetsnumre)) {
        FieldError(path, "En eller flere Nav-enheter er utilgjengelige. Fjern eller erstatt dem før du lagrer.")
    }
}
