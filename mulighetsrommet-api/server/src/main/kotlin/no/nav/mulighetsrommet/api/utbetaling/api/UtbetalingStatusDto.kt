package no.nav.mulighetsrommet.api.utbetaling.api

import kotlinx.serialization.Serializable
import no.nav.mulighetsrommet.model.DataElement

@Serializable
data class UtbetalingStatusDto(
    val type: Type,
    val status: DataElement.Status,
) {
    companion object {
        fun from(type: Type) = UtbetalingStatusDto(type, DataElement.Status(type.beskrivelse, type.variant))
    }

    enum class Type(val beskrivelse: String, val variant: DataElement.Status.Variant) {
        VENTER_PA_ARRANGOR("Venter på arrangør", DataElement.Status.Variant.ALT_1),
        BLOKKERT_FOR_INNSENDING("Blokkert for innsending", DataElement.Status.Variant.WARNING),
        KLAR_TIL_BEHANDLING("Klar til behandling", DataElement.Status.Variant.SUCCESS),
        TIL_GODKJENNING("Til godkjenning", DataElement.Status.Variant.INFO),
        RETURNERT("Returnert", DataElement.Status.Variant.ERROR),
        OVERFORT_TIL_UTBETALING("Overført til utbetaling", DataElement.Status.Variant.SUCCESS),
        DELVIS_UTBETALT("Delvis utbetalt", DataElement.Status.Variant.SUCCESS),
        UTBETALT("Utbetalt", DataElement.Status.Variant.SUCCESS),
        AVBRUTT_AV_ARRANGOR("Avbrutt av arrangør", DataElement.Status.Variant.NEUTRAL),
        AVBRUTT_AV_NAV("Avbrutt av Nav", DataElement.Status.Variant.NEUTRAL),
        TIL_AVBRYTELSE("Til avbrytelse", DataElement.Status.Variant.NEUTRAL),
    }
}
