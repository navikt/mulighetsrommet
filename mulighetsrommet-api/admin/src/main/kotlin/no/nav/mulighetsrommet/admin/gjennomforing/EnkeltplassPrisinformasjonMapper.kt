package no.nav.mulighetsrommet.admin.gjennomforing

import no.nav.mulighetsrommet.api.contracts.gjennomforing.TiltaksgjennomforingV2Dto.EnkeltplassPrisinformasjon
import no.nav.mulighetsrommet.api.domain.tiltak.Prismodell

internal fun Prismodell.toEnkeltplassPrisinformasjon(): EnkeltplassPrisinformasjon = when (this) {
    is Prismodell.AnskaffetEnkeltplass -> EnkeltplassPrisinformasjon.Anskaffelse(
        pris = totalbelop.belop,
    )

    is Prismodell.IngenKostnader -> EnkeltplassPrisinformasjon.IngenKostnader(
        tilleggsopplysninger = prisbetingelser,
    )

    is Prismodell.TilskuddTilOpplaering -> EnkeltplassPrisinformasjon.Tilskudd(
        tilskudd = tilskudd.mapValues { it.value.belop },
        tilleggsopplysninger = prisbetingelser,
    )

    is Prismodell.AnnenAvtaltPris,
    is Prismodell.AnnenAvtaltPrisTilsagnPerDeltaker,
    is Prismodell.AvtaltPrisPerBenyttetPlassPerHeleUke,
    is Prismodell.AvtaltPrisPerBenyttetPlassPerManed,
    is Prismodell.AvtaltPrisPerBenyttetPlassPerUke,
    is Prismodell.AvtaltPrisPerTimeOppfolgingPerDeltaker,
    is Prismodell.FastSatsPerAvtaltPlassPerManed,
    is Prismodell.FastSatsPerBenyttetPlassPerManed,
    -> error("uventet prismodell $type for enkeltplass")
}
