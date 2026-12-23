package no.nav.mulighetsrommet.admin.opplaring

import kotlinx.serialization.Serializable
import no.nav.mulighetsrommet.api.domain.opplaring.Bransje
import no.nav.mulighetsrommet.api.domain.opplaring.ForerkortKlasse
import no.nav.mulighetsrommet.api.domain.opplaring.InnholdElement
import no.nav.mulighetsrommet.api.domain.opplaring.Kurstype
import no.nav.mulighetsrommet.api.domain.opplaring.Sertifisering
import no.nav.mulighetsrommet.serializers.UUIDListSerializer
import no.nav.mulighetsrommet.serializers.UUIDSerializer
import java.util.UUID

@Serializable
data class OpplaringKategoriseringRequest(
    val kurstype: Kurstype.Kode? = null,
    val bransje: Bransje.Kode? = null,
    val sertifiseringer: Set<Sertifisering>? = null,
    val forerkort: List<ForerkortKlasse.Kode>? = null,
    val innholdElementer: List<InnholdElement.Kode>? = null,
    val norskprove: Boolean? = null,
    @Serializable(with = UUIDSerializer::class)
    val utdanningsprogramId: UUID? = null,
    @Serializable(with = UUIDListSerializer::class)
    val larefag: List<UUID>? = null,
)
