package no.nav.mulighetsrommet.admin.gjennomforing

import no.nav.mulighetsrommet.api.contracts.HendelseAgent
import no.nav.mulighetsrommet.api.contracts.gjennomforing.EnkeltplassHendelseV1
import no.nav.mulighetsrommet.api.domain.tiltak.Prismodell
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.Totrinnskontroll
import no.nav.mulighetsrommet.model.Agent
import no.nav.mulighetsrommet.model.Arena
import no.nav.mulighetsrommet.model.Arrangor
import no.nav.mulighetsrommet.model.NavIdent
import no.nav.mulighetsrommet.model.Tiltaksadministrasjon

internal fun Totrinnskontroll.toInnsendtHendelsePayload(prismodell: Prismodell) = EnkeltplassHendelseV1.PrisinformasjonTilBehandlingPayload(
    totrinnskontrollId = id,
    prisinformasjon = prismodell.toEnkeltplassPrisinformasjon(),
    behandletAv = behandling.utfortAv.toHendelseAgent(),
    behandletBegrunnelse = behandling.begrunnelse,
)

internal fun Totrinnskontroll.toBesluttetHendelsePayload(prismodell: Prismodell): EnkeltplassHendelseV1.PrisinformasjonBesluttetPayload {
    val beslutning = requireNotNull(beslutning)
    return EnkeltplassHendelseV1.PrisinformasjonBesluttetPayload(
        totrinnskontrollId = id,
        prisinformasjon = prismodell.toEnkeltplassPrisinformasjon(),
        behandletAv = behandling.utfortAv.toHendelseAgent(),
        behandletBegrunnelse = behandling.begrunnelse,
        besluttetAv = beslutning.utfortAv.toHendelseAgent(),
        besluttetBegrunnelse = beslutning.begrunnelse,
    )
}

private fun Agent.toHendelseAgent(): HendelseAgent = when (this) {
    is NavIdent -> HendelseAgent.NavAnsatt(this)

    Arena,
    Tiltaksadministrasjon,
    -> HendelseAgent.System(toString())

    Arrangor -> error("Arrangør kan ikke være agent i enkeltplasshendelser")
}
