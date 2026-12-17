package no.nav.mulighetsrommet.api.domain.testing.fixture

import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhet
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhetDto
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhetEgenskap
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhetStatus
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhetType
import no.nav.mulighetsrommet.api.domain.navenhet.NorgEnhet
import no.nav.mulighetsrommet.model.NavEnhetNummer

fun NorgEnhet.toKodeverkDto() = NavEnhetDto(
    navn = navn,
    enhetsnummer = enhetsnummer,
    overordnetEnhet = overordnetEnhet,
    egenskaper = setOfNotNull(
        NavEnhetEgenskap.GEOGRAFISK_ENHET.takeIf { type in listOf(NavEnhetType.FYLKE, NavEnhetType.LOKAL) },
    ),
)

fun NorgEnhet.toKodeverk() = NavEnhet(
    enhetsnummer = enhetsnummer,
    navn = navn,
    overordnetEnhet = overordnetEnhet,
    egenskaper = buildSet {
        add(NavEnhetEgenskap.TILGJENGELIG_I_MODIA)
        if (type == NavEnhetType.LOKAL) add(NavEnhetEgenskap.KOSTNADSSTED)
        if (type in listOf(NavEnhetType.FYLKE, NavEnhetType.LOKAL)) add(NavEnhetEgenskap.GEOGRAFISK_ENHET)
    },
    utilgjengelig = false,
)

object NavEnhetFixtures {
    val Innlandet = NorgEnhet(
        navn = "Nav Innlandet",
        enhetsnummer = NavEnhetNummer("0400"),
        status = NavEnhetStatus.AKTIV,
        type = NavEnhetType.FYLKE,
        overordnetEnhet = null,
    )
    val Gjovik = NorgEnhet(
        navn = "Nav Gjøvik",
        enhetsnummer = NavEnhetNummer("0502"),
        status = NavEnhetStatus.AKTIV,
        type = NavEnhetType.LOKAL,
        overordnetEnhet = NavEnhetNummer("0400"),
    )
    val Lillehammer = NorgEnhet(
        navn = "Nav Lillehammer",
        enhetsnummer = NavEnhetNummer("0501"),
        status = NavEnhetStatus.AKTIV,
        type = NavEnhetType.LOKAL,
        overordnetEnhet = NavEnhetNummer("0400"),
    )
    val Sel = NorgEnhet(
        navn = "Nav Sel",
        enhetsnummer = NavEnhetNummer("0517"),
        status = NavEnhetStatus.AKTIV,
        type = NavEnhetType.LOKAL,
        overordnetEnhet = NavEnhetNummer("0400"),
    )

    val Oslo = NorgEnhet(
        navn = "Nav Oslo",
        enhetsnummer = NavEnhetNummer("0300"),
        status = NavEnhetStatus.AKTIV,
        type = NavEnhetType.FYLKE,
        overordnetEnhet = null,
    )
    val TiltakOslo = NorgEnhet(
        navn = "Nav Tiltak Oslo",
        enhetsnummer = NavEnhetNummer("0387"),
        status = NavEnhetStatus.AKTIV,
        type = NavEnhetType.TILTAK,
        overordnetEnhet = NavEnhetNummer("0300"),
    )
    val Sagene = NorgEnhet(
        navn = "Nav Sagene",
        enhetsnummer = NavEnhetNummer("0314"),
        status = NavEnhetStatus.AKTIV,
        type = NavEnhetType.LOKAL,
        overordnetEnhet = NavEnhetNummer("0300"),
    )
}
