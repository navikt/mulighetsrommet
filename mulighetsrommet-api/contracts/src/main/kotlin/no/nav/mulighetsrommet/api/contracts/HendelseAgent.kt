package no.nav.mulighetsrommet.api.contracts

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import no.nav.mulighetsrommet.model.NavIdent

@Serializable
sealed interface HendelseAgent {
    @Serializable
    @SerialName("NAV_ANSATT")
    data class NavAnsatt(val navIdent: NavIdent) : HendelseAgent

    @Serializable
    @SerialName("SYSTEM")
    data class System(val system: String) : HendelseAgent
}
