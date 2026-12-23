package no.nav.mulighetsrommet.api.domain.opplaring

import kotlinx.serialization.Serializable

/**
 * Read model for opplæringskategorisering, beriket med visningsdata (navn/kode) for
 * kurstype, bransje, førerkort og innholdselementer.
 */
@Serializable
data class OpplaringKategoriseringDetaljer(
    val kurstype: Kurstype? = null,
    val bransje: Bransje? = null,
    val forerkort: Set<ForerkortKlasse> = emptySet(),
    val innholdElementer: Set<InnholdElement> = emptySet(),
    val norskprove: Boolean? = null,
    val sertifiseringer: Set<Sertifisering> = emptySet(),
    val utdanningslop: UtdanningslopDetaljer? = null,
)

fun OpplaringKategoriseringDetaljer.toOpplaringKategorisering(): OpplaringKategorisering = OpplaringKategorisering(
    kurstype = kurstype?.kode,
    bransje = bransje?.kode,
    forerkort = forerkort.map { it.kode }.toSet(),
    innholdElementer = innholdElementer.map { it.kode }.toSet(),
    norskprove = norskprove,
    sertifiseringer = sertifiseringer,
    utdanningslop = utdanningslop?.toUtdanningslop(),
)
