@file:UseSerializers(
    InstantSerializer::class,
    LocalDateSerializer::class,
)

package no.nav.tiltak.historikk.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import no.nav.mulighetsrommet.model.DeltakerStatusAarsakType
import no.nav.mulighetsrommet.model.DeltakerStatusType
import no.nav.mulighetsrommet.serializers.InstantSerializer
import no.nav.mulighetsrommet.serializers.LocalDateSerializer
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

data class KometDeltaker(
    val id: UUID,
    val gjennomforingId: UUID,
    val personIdent: String,
    val startDato: LocalDate?,
    val sluttDato: LocalDate?,
    val statusType: DeltakerStatusType,
    val statusOpprettetTidspunkt: LocalDateTime,
    val statusAarsak: DeltakerStatusAarsakType?,
    val opprettetTidspunkt: LocalDateTime,
    val oppdatertTidspunkt: LocalDateTime,
    val dagerPerUke: Float?,
    val deltakelsesprosent: Float?,
    val deltakelsesmengder: List<Deltakelsesmengde>,
) {
    @Serializable
    data class Deltakelsesmengde(
        val deltakelsesprosent: Float?,
        val dagerPerUke: Float?,
        val gyldigFraDato: LocalDate,
        val opprettetTidspunkt: Instant,
    )
}
