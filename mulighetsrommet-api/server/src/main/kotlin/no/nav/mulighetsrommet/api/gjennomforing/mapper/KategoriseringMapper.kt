package no.nav.mulighetsrommet.api.gjennomforing.mapper

import no.nav.mulighetsrommet.admin.opplaring.OpplaringKategoriseringRequest
import no.nav.mulighetsrommet.admin.opplaring.OpplaringKategoriseringResponse
import no.nav.mulighetsrommet.api.domain.opplaring.Kurstype
import no.nav.mulighetsrommet.api.domain.opplaring.Sertifisering
import no.nav.mulighetsrommet.api.gjennomforing.kafka.GjennomforingRequest

object KategoriseringMapper {
    fun fromKafkaPayload(
        kategorisering: GjennomforingRequest.OpplaringKategorisering,
        kurstyper: Set<Kurstype>,
    ): OpplaringKategoriseringRequest {
        val kurstype = kategorisering.verdier[OpplaringKategoriseringResponse.Representerer.KURSTYPE_ID]
            ?.firstOrNull()
            ?.let { id -> requireNotNull(kurstyper.find { it.id == id }) { "Ukjent kurstype med id=$id" }.kode }
        return OpplaringKategoriseringRequest(
            kurstype = kurstype,
            bransjeId = kategorisering.verdier[OpplaringKategoriseringResponse.Representerer.BRANSJE_ID]?.firstOrNull(),
            sertifiseringer = kategorisering.sertifiseringer.map { Sertifisering(it.id, it.navn) }.toSet(),
            forerkort = kategorisering.verdier[OpplaringKategoriseringResponse.Representerer.FORERKORT],
            utdanningsprogramId = kategorisering.verdier[OpplaringKategoriseringResponse.Representerer.UTDANNINGSPROGRAM_ID]?.firstOrNull(),
            larefag = kategorisering.verdier[OpplaringKategoriseringResponse.Representerer.LAREFAG],
            // Ikke kategorisert hos Komet
            innholdElementer = null,
            norskprove = null,
        )
    }
}
