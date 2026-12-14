package no.nav.mulighetsrommet.api.domain.totrinnskontroll

import no.nav.mulighetsrommet.model.NavIdent
import java.util.UUID

data class TotrinnskontrollBehandling(
    val id: UUID,
    val behandletAv: NavIdent,
    val begrunnelse: String? = null,
)
