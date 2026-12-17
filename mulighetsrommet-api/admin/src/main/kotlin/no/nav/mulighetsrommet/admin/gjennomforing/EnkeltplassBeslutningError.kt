package no.nav.mulighetsrommet.admin.gjennomforing

import no.nav.mulighetsrommet.admin.totrinnskontroll.toFieldErrors
import no.nav.mulighetsrommet.api.domain.gjennomforing.EnkeltplassError
import no.nav.mulighetsrommet.validation.FieldError

sealed interface EnkeltplassBeslutningError {
    data class ManglerTilgang(val message: String) : EnkeltplassBeslutningError
    data class Valideringsfeil(val errors: List<FieldError>) : EnkeltplassBeslutningError
    data class ForslagTrukketTilbake(val detail: String) : EnkeltplassBeslutningError
}

private const val FORSLAG_TRUKKET_TILBAKE = "Nav-veileder har trukket tilbake forslaget. Det kan ikke lenger godkjennes."

internal fun EnkeltplassError.toBeslutningError(): EnkeltplassBeslutningError = when (this) {
    EnkeltplassError.ForslagTrukketTilbake -> EnkeltplassBeslutningError.ForslagTrukketTilbake(FORSLAG_TRUKKET_TILBAKE)
    else -> EnkeltplassBeslutningError.Valideringsfeil(toFieldErrors())
}

internal fun EnkeltplassError.toFieldErrors(): List<FieldError> = when (this) {
    EnkeltplassError.OkonomiIkkeSendtTilGodkjenning -> listOf(
        FieldError.of("Økonomi har ikke blitt sendt til godkjenning"),
    )

    EnkeltplassError.OkonomiAlleredeSendtTilGodkjenning -> listOf(
        FieldError.of("Økonomi er allerede sendt til godkjenning"),
    )

    EnkeltplassError.GrunnlagEndret -> listOf(
        FieldError.of("Grunnlaget har endret seg siden det ble hentet. Forsøk igjen."),
    )

    EnkeltplassError.ForslagTrukketTilbake -> listOf(FieldError.of(FORSLAG_TRUKKET_TILBAKE))

    is EnkeltplassError.Totrinnskontroll -> error.toFieldErrors()
}
