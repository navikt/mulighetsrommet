package no.nav.mulighetsrommet.api.domain.gjennomforing

import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollError

sealed interface EnkeltplassError {
    data object OkonomiIkkeSendtTilGodkjenning : EnkeltplassError
    data object OkonomiAlleredeSendtTilGodkjenning : EnkeltplassError
    data object GrunnlagEndret : EnkeltplassError
    data object ForslagTrukketTilbake : EnkeltplassError
    data class Totrinnskontroll(val error: TotrinnskontrollError) : EnkeltplassError
}
