package no.nav.mulighetsrommet.api.domain.opplaring

import kotlinx.serialization.Serializable

@Serializable
data class OpplaringKategorisering(
    val kurstype: Kurstype.Kode? = null,
    val bransje: Bransje.Kode? = null,
    val forerkort: Set<ForerkortKlasse.Kode> = emptySet(),
    val innholdElementer: Set<InnholdElement.Kode> = emptySet(),
    val norskprove: Boolean? = null,
    val sertifiseringer: Set<Sertifisering> = emptySet(),
    val utdanningslop: Utdanningslop? = null,
)
