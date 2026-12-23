package no.nav.mulighetsrommet.api.gjennomforing.mapper

import no.nav.mulighetsrommet.admin.opplaring.OpplaringKategoriseringRequest
import no.nav.mulighetsrommet.admin.opplaring.OpplaringKategoriseringResponse.Representerer
import no.nav.mulighetsrommet.api.domain.opplaring.Bransje
import no.nav.mulighetsrommet.api.domain.opplaring.ForerkortKlasse
import no.nav.mulighetsrommet.api.domain.opplaring.Kurstype
import no.nav.mulighetsrommet.api.domain.opplaring.Sertifisering
import no.nav.mulighetsrommet.api.domain.opplaring.Utdanningslop
import no.nav.mulighetsrommet.api.gjennomforing.kafka.GjennomforingRequest

object KategoriseringMapper {
    data class Kodeverk(
        val kurstyper: Set<Kurstype>,
        val bransjer: Set<Bransje>,
        val forerkort: Set<ForerkortKlasse>,
    )

    fun fromKafkaPayload(
        kategorisering: GjennomforingRequest.OpplaringKategorisering,
        kodeverk: Kodeverk,
    ): OpplaringKategoriseringRequest {
        val verdier = kategorisering.verdier
        return OpplaringKategoriseringRequest(
            kurstype = verdier[Representerer.KURSTYPE_ID]?.firstOrNull()?.let { id ->
                requireNotNull(kodeverk.kurstyper.find { it.id == id }) { "Ukjent kurstype med id=$id" }.kode
            },
            bransje = verdier[Representerer.BRANSJE_ID]?.firstOrNull()?.let { id ->
                requireNotNull(kodeverk.bransjer.find { it.id == id }) { "Ukjent bransje med id=$id" }.kode
            },
            sertifiseringer = kategorisering.sertifiseringer.map { Sertifisering(it.id, it.navn) },
            forerkort = verdier[Representerer.FORERKORT]?.map { id ->
                requireNotNull(kodeverk.forerkort.find { it.id == id }) { "Ukjent førerkort med id=$id" }.kode
            },
            utdanningslop = verdier[Representerer.UTDANNINGSPROGRAM_ID]?.firstOrNull()?.let { programId ->
                Utdanningslop(
                    utdanningsprogram = programId,
                    utdanninger = verdier[Representerer.LAREFAG].orEmpty().toSet(),
                )
            },
        )
    }
}
