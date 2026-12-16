package no.nav.mulighetsrommet.api.tilsagn.model

import kotlinx.serialization.Serializable
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingType
import no.nav.mulighetsrommet.api.domain.navenhet.NorgEnhet
import no.nav.mulighetsrommet.model.DeltakerStatusType
import no.nav.mulighetsrommet.model.Organisasjonsnummer
import no.nav.mulighetsrommet.model.Periode
import no.nav.mulighetsrommet.model.Tiltakskode
import no.nav.mulighetsrommet.model.Tiltaksnummer
import no.nav.mulighetsrommet.model.ValutaBelop
import no.nav.mulighetsrommet.model.withValuta
import no.nav.mulighetsrommet.serializers.LocalDateSerializer
import no.nav.mulighetsrommet.serializers.UUIDSerializer
import no.nav.tiltak.okonomi.BestillingStatusType
import java.time.LocalDate
import java.util.UUID

@Serializable
data class Tilsagn(
    @Serializable(with = UUIDSerializer::class)
    val id: UUID,
    val type: TilsagnType,
    val periode: Periode,
    val belopBrukt: ValutaBelop,
    val kostnadssted: NorgEnhet,
    val beregning: TilsagnBeregning,
    val lopenummer: Int,
    val bestilling: Bestilling,
    val tiltakstype: Tiltakstype,
    val gjennomforing: Gjennomforing,
    val arrangor: Arrangor,
    val status: TilsagnStatus,
    val kommentar: String?,
    val beskrivelse: String?,
    val bekreftelsesbrev: Bekreftelsesbrev?,
    val deltakere: List<Deltaker>,
) {
    @Serializable
    data class Tiltakstype(
        val tiltakskode: Tiltakskode,
        val navn: String,
    )

    @Serializable
    data class Gjennomforing(
        @Serializable(with = UUIDSerializer::class)
        val id: UUID,
        val lopenummer: Tiltaksnummer,
        val navn: String,
        val type: GjennomforingType,
    )

    @Serializable
    data class Arrangor(
        @Serializable(with = UUIDSerializer::class)
        val id: UUID,
        val organisasjonsnummer: Organisasjonsnummer,
        val navn: String,
        val slettet: Boolean,
    )

    @Serializable
    data class Bestilling(
        val bestillingsnummer: String,
        val status: BestillingStatusType?,
    )

    @Serializable
    data class Bekreftelsesbrev(
        val journalpostId: String?,
        val altinnCorrespondenceId: String?,
    )

    @Serializable
    data class Deltaker(
        @Serializable(with = UUIDSerializer::class)
        val deltakerId: UUID,
        val innholdAnnet: String?,
        val status: DeltakerStatusType,
        @Serializable(with = LocalDateSerializer::class)
        val startDato: LocalDate?,
        @Serializable(with = LocalDateSerializer::class)
        val sluttDato: LocalDate?,
    )

    fun gjenstaendeBelop(): ValutaBelop = if (status in listOf(TilsagnStatus.ANNULLERT, TilsagnStatus.OPPGJORT)) {
        0.withValuta(belopBrukt.valuta)
    } else {
        beregning.output.pris - belopBrukt
    }

    fun getTiltaksnavn(): String {
        return "${tiltakstype.navn} (${gjennomforing.lopenummer.value})"
    }
}
