@file:UseSerializers(
    UUIDSerializer::class,
    InstantSerializer::class,
    LocalDateSerializer::class,
)

package no.nav.tiltak.historikk.kafka.dto

import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import no.nav.mulighetsrommet.model.NorskIdent
import no.nav.mulighetsrommet.serializers.InstantSerializer
import no.nav.mulighetsrommet.serializers.LocalDateSerializer
import no.nav.mulighetsrommet.serializers.UUIDSerializer
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

@Serializable
data class EkspertbistandDeltakelseDto(
    val deltakelseId: UUID,
    val deltakerFnr: NorskIdent,
    val virksomhetsnummer: String,
    val startDato: LocalDate,
    val sluttDato: LocalDate,
    val status: Status,
    val opprettetTidspunkt: Instant,
    val sistEndret: Instant,
) {
    @Serializable
    enum class Status {
        KLAR_FOR_OPPSTART,
        GJENNOMFORES,
        AVSLUTTET,
        AVBRUTT,
        ANNULLERT,
    }
}
