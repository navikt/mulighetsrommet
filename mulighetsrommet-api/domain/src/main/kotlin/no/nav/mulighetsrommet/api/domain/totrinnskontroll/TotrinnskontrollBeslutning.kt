package no.nav.mulighetsrommet.api.domain.totrinnskontroll

import no.nav.mulighetsrommet.model.NavIdent
import java.util.UUID

data class TotrinnskontrollBeslutning(
    val id: UUID,
    val besluttetAv: NavIdent,
    val begrunnelse: String? = null,
)
