@file:UseSerializers(UUIDSerializer::class, LocalDateSerializer::class, LocalDateTimeSerializer::class)

package no.nav.amt.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import no.nav.mulighetsrommet.model.DeltakerStatusAarsakType
import no.nav.mulighetsrommet.model.DeltakerStatusType
import no.nav.mulighetsrommet.model.NavEnhetNummer
import no.nav.mulighetsrommet.model.NavIdent
import no.nav.mulighetsrommet.serializers.LocalDateSerializer
import no.nav.mulighetsrommet.serializers.LocalDateTimeSerializer
import no.nav.mulighetsrommet.serializers.UUIDSerializer
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

@Serializable
data class AmtDeltakerEksternV1Dto(
    val id: UUID,
    val gjennomforingId: UUID,
    val personIdent: String,
    val startDato: LocalDate?,
    val sluttDato: LocalDate?,
    val status: StatusDto,
    val registrertTidspunkt: LocalDateTime,
    val endretTidspunkt: LocalDateTime,
    val kilde: Kilde,
    val innhold: DeltakelsesinnholdDto?,
    val deltakelsesmengder: List<DeltakelsesmengdeDto>,
    val navVeileder: NavVeileder?,
    val deltakelsesprosent: Float? = null,
    val dagerPerUke: Float? = null,
) {
    @Serializable
    data class StatusDto(
        val type: DeltakerStatusType,
        val tekst: String,
        val aarsak: AarsakDto,
        val opprettetTidspunkt: LocalDateTime,
    )

    @Serializable
    data class AarsakDto(
        val type: DeltakerStatusAarsakType?,
        val beskrivelse: String?,
    )

    @Serializable
    data class DeltakelsesinnholdDto(
        val ledetekst: String?,
        val valgtInnhold: List<InnholdDto>,
    )

    @Serializable
    data class InnholdDto(
        val tekst: String,
        val innholdskode: String,
    )

    @Serializable
    data class DeltakelsesmengdeDto(
        val deltakelsesprosent: Float?,
        val dagerPerUke: Float?,
        val gyldigFraDato: LocalDate,
        val opprettetTidspunkt: LocalDateTime,
    )

    enum class Kilde {
        ARENA,
        KOMET,
    }

    @Serializable
    data class NavVeileder(
        val navIdent: NavIdent,
        val enhetsnummer: NavEnhetNummer?,
    )
}
