package no.nav.mulighetsrommet.api.domain.gjennomforing

import no.nav.mulighetsrommet.api.domain.deltaker.Deltaker
import no.nav.mulighetsrommet.model.DeltakerStatusType
import java.time.LocalDate

data class Deltakelse(
    val status: DeltakerStatusType,
    val startDato: LocalDate?,
    val sluttDato: LocalDate?,
    val deltakelsesprosent: Double?,
) {
    fun gyldigEllerNull(): Deltakelse? = takeUnless { status == DeltakerStatusType.FEILREGISTRERT }
}

fun Deltaker.toDeltakelse() = Deltakelse(
    status = status.type,
    startDato = startDato,
    sluttDato = sluttDato,
    deltakelsesprosent = deltakelsesprosent?.toDouble(),
)
