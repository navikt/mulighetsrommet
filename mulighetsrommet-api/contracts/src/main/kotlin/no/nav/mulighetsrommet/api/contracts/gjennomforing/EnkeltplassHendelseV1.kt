@file:UseSerializers(UUIDSerializer::class, InstantSerializer::class)

package no.nav.mulighetsrommet.api.contracts.gjennomforing

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import no.nav.mulighetsrommet.api.contracts.HendelseAgent
import no.nav.mulighetsrommet.api.contracts.gjennomforing.TiltaksgjennomforingV2Dto.EnkeltplassPrisinformasjon
import no.nav.mulighetsrommet.serializers.InstantSerializer
import no.nav.mulighetsrommet.serializers.UUIDSerializer
import java.time.Instant
import java.util.UUID

@Serializable
sealed class EnkeltplassHendelseV1 {
    abstract val hendelseId: UUID
    abstract val gjennomforingId: UUID
    abstract val tidspunkt: Instant

    @Serializable
    @SerialName("PrisinformasjonTilBehandling")
    data class PrisinformasjonTilBehandling(
        override val hendelseId: UUID,
        override val gjennomforingId: UUID,
        override val tidspunkt: Instant,
        val payload: PrisinformasjonTilBehandlingPayload,
    ) : EnkeltplassHendelseV1()

    @Serializable
    @SerialName("PrisinformasjonGodkjent")
    data class PrisinformasjonGodkjent(
        override val hendelseId: UUID,
        override val gjennomforingId: UUID,
        override val tidspunkt: Instant,
        val payload: PrisinformasjonBesluttetPayload,
    ) : EnkeltplassHendelseV1()

    @Serializable
    @SerialName("PrisinformasjonSattPaVent")
    data class PrisinformasjonSattPaVent(
        override val hendelseId: UUID,
        override val gjennomforingId: UUID,
        override val tidspunkt: Instant,
        val payload: PrisinformasjonBesluttetPayload,
    ) : EnkeltplassHendelseV1()

    @Serializable
    @SerialName("PrisinformasjonReturnert")
    data class PrisinformasjonReturnert(
        override val hendelseId: UUID,
        override val gjennomforingId: UUID,
        override val tidspunkt: Instant,
        val payload: PrisinformasjonBesluttetPayload,
    ) : EnkeltplassHendelseV1()

    @Serializable
    data class PrisinformasjonTilBehandlingPayload(
        val totrinnskontrollId: UUID,
        val prisinformasjon: EnkeltplassPrisinformasjon,
        val behandletAv: HendelseAgent,
        val behandletBegrunnelse: String?,
    )

    @Serializable
    data class PrisinformasjonBesluttetPayload(
        val totrinnskontrollId: UUID,
        val prisinformasjon: EnkeltplassPrisinformasjon,
        val behandletAv: HendelseAgent,
        val behandletBegrunnelse: String?,
        val besluttetAv: HendelseAgent,
        val besluttetBegrunnelse: String?,
    )
}
