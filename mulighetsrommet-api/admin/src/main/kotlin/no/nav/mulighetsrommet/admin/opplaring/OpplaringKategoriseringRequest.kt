package no.nav.mulighetsrommet.admin.opplaring

import kotlinx.serialization.Serializable
import no.nav.mulighetsrommet.api.domain.opplaring.Kurstype
import no.nav.mulighetsrommet.api.domain.opplaring.Sertifisering
import no.nav.mulighetsrommet.serializers.UUIDListSerializer
import no.nav.mulighetsrommet.serializers.UUIDSerializer
import java.util.UUID

@Serializable
data class OpplaringKategoriseringRequest(
    val kurstype: Kurstype.Kode? = null,
    @Serializable(with = UUIDSerializer::class)
    val bransjeId: UUID? = null,
    val sertifiseringer: Set<Sertifisering>? = null,
    @Serializable(with = UUIDListSerializer::class)
    val forerkort: List<UUID>? = null,
    @Serializable(with = UUIDListSerializer::class)
    val innholdElementer: List<UUID>? = null,
    val norskprove: Boolean? = null,
    @Serializable(with = UUIDSerializer::class)
    val utdanningsprogramId: UUID? = null,
    @Serializable(with = UUIDListSerializer::class)
    val larefag: List<UUID>? = null,
)
