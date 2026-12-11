package no.nav.mulighetsrommet.admin.gjennomforing

import no.nav.mulighetsrommet.admin.totrinnskontroll.toFieldErrors
import no.nav.mulighetsrommet.api.domain.gjennomforing.EnkeltplassError
import no.nav.mulighetsrommet.validation.FieldError

sealed interface EnkeltplassBeslutningError {
    data class ManglerTilgang(val message: String) : EnkeltplassBeslutningError
    data class Valideringsfeil(val errors: List<FieldError>) : EnkeltplassBeslutningError
    data class ForslagTrukketTilbake(val detail: String) : EnkeltplassBeslutningError
}

internal fun EnkeltplassError.toBeslutningError(): EnkeltplassBeslutningError = when (this) {
    EnkeltplassError.OkonomiIkkeSendtTilGodkjenning -> EnkeltplassBeslutningError.Valideringsfeil(
        listOf(FieldError.of("Økonomi har ikke blitt sendt til godkjenning")),
    )

    EnkeltplassError.GrunnlagEndret -> EnkeltplassBeslutningError.Valideringsfeil(
        listOf(FieldError.of("Grunnlaget har endret seg siden det ble hentet. Forsøk igjen.")),
    )

    EnkeltplassError.ForslagTrukketTilbake -> EnkeltplassBeslutningError.ForslagTrukketTilbake(
        "Nav-veileder har trukket tilbake forslaget. Det kan ikke lenger godkjennes.",
    )

    is EnkeltplassError.Totrinnskontroll -> EnkeltplassBeslutningError.Valideringsfeil(error.toFieldErrors())
}
