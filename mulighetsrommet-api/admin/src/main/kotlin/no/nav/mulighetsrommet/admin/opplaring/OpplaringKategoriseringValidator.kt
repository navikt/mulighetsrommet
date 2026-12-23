package no.nav.mulighetsrommet.admin.opplaring

import no.nav.mulighetsrommet.api.domain.opplaring.Kurstype
import no.nav.mulighetsrommet.api.domain.opplaring.OpplaringKategorisering
import no.nav.mulighetsrommet.model.Tiltakskode
import no.nav.mulighetsrommet.validation.FieldError
import no.nav.mulighetsrommet.validation.Validated
import no.nav.mulighetsrommet.validation.validation
import kotlin.reflect.KProperty1

object OpplaringKategoriseringValidator {
    fun validateAmo(
        tiltakskode: Tiltakskode,
        opplaring: OpplaringKategoriseringRequest?,
        field: KProperty1<*, OpplaringKategoriseringRequest?>,
    ): Validated<OpplaringKategorisering> = validation(field) {
        val kurstype = if (tiltakskode == Tiltakskode.ARBEIDSMARKEDSOPPLAERING) {
            Kurstype.Kode.BRANSJE_OG_YRKESRETTET
        } else {
            requireNotNull(opplaring?.kurstype) {
                FieldError.of("Du må velge en kurstype", OpplaringKategoriseringRequest::kurstype)
            }
        }
        val kreverBransje = tiltakskode == Tiltakskode.ARBEIDSMARKEDSOPPLAERING ||
            (tiltakskode == Tiltakskode.GRUPPE_ARBEIDSMARKEDSOPPLAERING && kurstype == Kurstype.Kode.BRANSJE_OG_YRKESRETTET)
        if (kreverBransje) {
            requireValid(opplaring?.bransje != null) {
                FieldError.of("Du må velge en bransje", OpplaringKategoriseringRequest::bransje)
            }
        }

        OpplaringKategorisering(
            kurstype = kurstype,
            bransje = opplaring?.bransje,
            forerkort = opplaring?.forerkort.orEmpty().toSet(),
            innholdElementer = opplaring?.innholdElementer.orEmpty().toSet(),
            norskprove = if (kurstype == Kurstype.Kode.NORSKOPPLAERING) opplaring?.norskprove ?: false else null,
            sertifiseringer = opplaring?.sertifiseringer.orEmpty().toSet(),
        )
    }
}
