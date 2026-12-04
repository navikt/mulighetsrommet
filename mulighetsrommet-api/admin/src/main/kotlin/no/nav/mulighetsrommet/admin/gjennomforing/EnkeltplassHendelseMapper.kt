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

internal fun Totrinnskontroll.toInnsendtHendelsePayload(prismodell: Prismodell) = EnkeltplassHendelseV1.PrisinformasjonTilBehandling.Payload(
    totrinnskontrollId = id,
    prisinformasjon = prismodell.toEnkeltplassPrisinformasjon(),
    behandletAv = behandling.utfortAv.toNavIdent(),
    behandletBegrunnelse = behandling.begrunnelse,
)

internal fun Totrinnskontroll.toBesluttetHendelsePayload(prismodell: Prismodell): EnkeltplassHendelseV1.PrisinformasjonBesluttetPayload {
    val beslutning = requireNotNull(beslutning)
    return EnkeltplassHendelseV1.PrisinformasjonBesluttetPayload(
        totrinnskontrollId = id,
        prisinformasjon = prismodell.toEnkeltplassPrisinformasjon(),
        behandletAv = behandling.utfortAv.toNavIdent(),
        behandletBegrunnelse = behandling.begrunnelse,
        besluttetAv = beslutning.utfortAv.toNavIdent(),
        besluttetBegrunnelse = beslutning.begrunnelse,
    )
}

internal fun Totrinnskontroll.toReturnertHendelsePayload(prismodell: Prismodell): EnkeltplassHendelseV1.PrisinformasjonReturnert.Payload {
    val beslutning = requireNotNull(beslutning)
    return EnkeltplassHendelseV1.PrisinformasjonReturnert.Payload(
        totrinnskontrollId = id,
        prisinformasjon = prismodell.toEnkeltplassPrisinformasjon(),
        behandletAv = behandling.utfortAv.toNavIdent(),
        behandletBegrunnelse = behandling.begrunnelse,
        besluttetAv = beslutning.utfortAv.toHendelseAgent(),
        besluttetBegrunnelse = beslutning.begrunnelse,
    )
}

internal fun Totrinnskontroll.toOpprettetHendelsePayload(prismodell: Prismodell): EnkeltplassHendelseV1.PrisinformasjonOpprettet.Payload {
    return EnkeltplassHendelseV1.PrisinformasjonOpprettet.Payload(
        totrinnskontrollId = id,
        prisinformasjon = prismodell.toEnkeltplassPrisinformasjon(),
        opprettetAv = behandling.utfortAv.toNavIdent(),
        opprettetBegrunnelse = behandling.begrunnelse,
    )
}

private fun Agent.toNavIdent(): NavIdent {
    check(this is NavIdent) { "Agent $this er ikke en Nav-ansatt" }
    return this
}

private fun Agent.toHendelseAgent(): HendelseAgent = when (this) {
    is NavIdent -> HendelseAgent.NavAnsatt(this)

    Tiltaksadministrasjon -> HendelseAgent.System("Tiltaksadministrasjon")

    Arena,
    Arrangor,
    -> error("Agent $this er ikke støttet for enkeltplasshendelser")
}
