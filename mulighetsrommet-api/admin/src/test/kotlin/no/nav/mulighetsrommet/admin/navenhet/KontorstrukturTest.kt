package no.nav.mulighetsrommet.admin.navenhet

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import no.nav.mulighetsrommet.api.domain.navenhet.Kontorstruktur
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhet
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhetDto
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhetEgenskap
import no.nav.mulighetsrommet.api.domain.navenhet.medOverordnedeEnheter
import no.nav.mulighetsrommet.model.NavEnhetNummer

class KontorstrukturTest : FunSpec({
    test("valgt barn gjenoppbygger intern forelder uten å velge andre barn fra kodeverket") {
        val gruppe = NavEnhetDto("Spesialenheter", NavEnhet.INTERN_GRUPPE, null, egenskaper = emptySet())
        val annenRot = NavEnhetDto(
            "Fylke",
            NavEnhetNummer("0400"),
            null,
            egenskaper = setOf(NavEnhetEgenskap.GEOGRAFISK_ENHET),
        )
        val valgtBarn = NavEnhetDto(
            "Nav Vikafossen",
            NavEnhetNummer("2103"),
            NavEnhet.INTERN_GRUPPE,
            egenskaper = setOf(NavEnhetEgenskap.TILGJENGELIG_I_MODIA),
        )
        val annetBarn = NavEnhetDto("Nav utland", NavEnhetNummer("2100"), NavEnhet.INTERN_GRUPPE, egenskaper = emptySet())

        val struktur = Kontorstruktur.fromNavEnheter(
            listOf(valgtBarn.copy(overordnetEnhet = NavEnhetNummer("0300")))
                .medOverordnedeEnheter(listOf(gruppe, valgtBarn, annetBarn, annenRot)),
        ).single()

        struktur.region.enhetsnummer shouldBe NavEnhet.INTERN_GRUPPE
        struktur.region.navn shouldBe gruppe.navn
        struktur.region.egenskaper shouldBe emptySet()
        struktur.kontorer.map { it.enhetsnummer } shouldBe listOf(valgtBarn.enhetsnummer)
        struktur.kontorer.single().egenskaper shouldBe valgtBarn.egenskaper
    }

    test("kontortype følger GEOGRAFISK_ENHET-egenskapen fra kodeverket") {
        val enheter = listOf(
            NavEnhetDto("Fylke", NavEnhetNummer("0400"), null, egenskaper = setOf(NavEnhetEgenskap.GEOGRAFISK_ENHET)),
            NavEnhetDto("Geografisk", NavEnhetNummer("0502"), NavEnhetNummer("0400"), egenskaper = setOf(NavEnhetEgenskap.GEOGRAFISK_ENHET)),
            NavEnhetDto("Annen enhet", NavEnhetNummer("0501"), NavEnhetNummer("0400"), egenskaper = emptySet()),
        )
        val kontorer = Kontorstruktur.fromNavEnheter(enheter).single().kontorer.associateBy { it.enhetsnummer.value }
        kontorer["0502"]?.type shouldBe Kontorstruktur.Kontortype.LOKAL
        kontorer["0501"]?.type shouldBe Kontorstruktur.Kontortype.SPESIALENHET
    }

    test("beholder forelder uten barn og utelater barn uten forelder") {
        val forelder = NavEnhetDto(
            "Fylke",
            NavEnhetNummer("0400"),
            null,
            egenskaper = setOf(NavEnhetEgenskap.GEOGRAFISK_ENHET),
        )
        val barnUtenForelder = NavEnhetDto(
            "Ukjent enhet",
            NavEnhetNummer("0501"),
            NavEnhetNummer("0300"),
            egenskaper = setOf(NavEnhetEgenskap.GEOGRAFISK_ENHET),
        )

        val struktur = Kontorstruktur.fromNavEnheter(listOf(forelder, barnUtenForelder))

        struktur shouldBe listOf(
            Kontorstruktur(
                region = Kontorstruktur.Region(
                    "Fylke",
                    forelder.enhetsnummer,
                    egenskaper = setOf(NavEnhetEgenskap.GEOGRAFISK_ENHET),
                ),
                kontorer = emptyList(),
            ),
        )
    }

    test("buildNavRegioner skal gruppere enheter etter fylke og inkludere underenheter") {
        val enheter = listOf(
            NavEnhetDto("Fylke 2", NavEnhetNummer("0500"), null, egenskaper = setOf(NavEnhetEgenskap.GEOGRAFISK_ENHET)),
            NavEnhetDto("Fylke 1", NavEnhetNummer("0400"), null, egenskaper = setOf(NavEnhetEgenskap.GEOGRAFISK_ENHET)),
            NavEnhetDto("Lokal 2", NavEnhetNummer("0402"), NavEnhetNummer("0400"), egenskaper = setOf(NavEnhetEgenskap.GEOGRAFISK_ENHET)),
            NavEnhetDto("Lokal 1", NavEnhetNummer("0401"), NavEnhetNummer("0400"), egenskaper = setOf(NavEnhetEgenskap.GEOGRAFISK_ENHET)),
            NavEnhetDto("Kø 2", NavEnhetNummer("0498"), NavEnhetNummer("0400"), egenskaper = emptySet()),
            NavEnhetDto("Kø 1", NavEnhetNummer("0499"), NavEnhetNummer("0400"), egenskaper = emptySet()),
            NavEnhetDto("Lokal 3", NavEnhetNummer("0501"), NavEnhetNummer("0500"), egenskaper = setOf(NavEnhetEgenskap.GEOGRAFISK_ENHET)),
        )

        val result = Kontorstruktur.fromNavEnheter(enheter)

        result shouldBe listOf(
            Kontorstruktur(
                region = Kontorstruktur.Region(
                    "Fylke 1",
                    NavEnhetNummer("0400"),
                    egenskaper = setOf(NavEnhetEgenskap.GEOGRAFISK_ENHET),
                ),
                kontorer = listOf(
                    Kontorstruktur.Kontor("Lokal 1", NavEnhetNummer("0401"), Kontorstruktur.Kontortype.LOKAL, setOf(NavEnhetEgenskap.GEOGRAFISK_ENHET)),
                    Kontorstruktur.Kontor("Lokal 2", NavEnhetNummer("0402"), Kontorstruktur.Kontortype.LOKAL, setOf(NavEnhetEgenskap.GEOGRAFISK_ENHET)),
                    Kontorstruktur.Kontor("Kø 1", NavEnhetNummer("0499"), Kontorstruktur.Kontortype.SPESIALENHET, emptySet()),
                    Kontorstruktur.Kontor("Kø 2", NavEnhetNummer("0498"), Kontorstruktur.Kontortype.SPESIALENHET, emptySet()),
                ),
            ),
            Kontorstruktur(
                region = Kontorstruktur.Region(
                    "Fylke 2",
                    NavEnhetNummer("0500"),
                    egenskaper = setOf(NavEnhetEgenskap.GEOGRAFISK_ENHET),
                ),
                kontorer = listOf(
                    Kontorstruktur.Kontor("Lokal 3", NavEnhetNummer("0501"), Kontorstruktur.Kontortype.LOKAL, setOf(NavEnhetEgenskap.GEOGRAFISK_ENHET)),
                ),
            ),
        )
    }

    test("buildNavRegioner skal fjerne dupliserte underenheter og fylker") {
        val enheter = listOf(
            NavEnhetDto("Fylke 1", NavEnhetNummer("0400"), null, egenskaper = setOf(NavEnhetEgenskap.GEOGRAFISK_ENHET)),
            NavEnhetDto("Lokal 1", NavEnhetNummer("0401"), NavEnhetNummer("0400"), egenskaper = setOf(NavEnhetEgenskap.GEOGRAFISK_ENHET)),
            NavEnhetDto("Lokal 1", NavEnhetNummer("0401"), NavEnhetNummer("0400"), egenskaper = setOf(NavEnhetEgenskap.GEOGRAFISK_ENHET)),
            NavEnhetDto("Fylke 1", NavEnhetNummer("0400"), null, egenskaper = setOf(NavEnhetEgenskap.GEOGRAFISK_ENHET)),
            NavEnhetDto("Lokal 1", NavEnhetNummer("0401"), NavEnhetNummer("0400"), egenskaper = setOf(NavEnhetEgenskap.GEOGRAFISK_ENHET)),
        )

        val result = Kontorstruktur.fromNavEnheter(enheter)

        result shouldBe listOf(
            Kontorstruktur(
                region = Kontorstruktur.Region(
                    "Fylke 1",
                    NavEnhetNummer("0400"),
                    egenskaper = setOf(NavEnhetEgenskap.GEOGRAFISK_ENHET),
                ),
                kontorer = listOf(
                    Kontorstruktur.Kontor("Lokal 1", NavEnhetNummer("0401"), Kontorstruktur.Kontortype.LOKAL, setOf(NavEnhetEgenskap.GEOGRAFISK_ENHET)),
                ),
            ),
        )
    }

    test("buildNavRegioner skal fjerne underenheter som mangler fylke") {
        val enheter = listOf(
            NavEnhetDto("Fylke 1", NavEnhetNummer("0400"), null, egenskaper = setOf(NavEnhetEgenskap.GEOGRAFISK_ENHET)),
            NavEnhetDto("Lokal 1", NavEnhetNummer("0401"), NavEnhetNummer("0400"), egenskaper = setOf(NavEnhetEgenskap.GEOGRAFISK_ENHET)),
            NavEnhetDto("Lokal 1", NavEnhetNummer("0401"), NavEnhetNummer("0400"), egenskaper = setOf(NavEnhetEgenskap.GEOGRAFISK_ENHET)),
            NavEnhetDto("Lokal 3", NavEnhetNummer("0401"), NavEnhetNummer("0300"), egenskaper = setOf(NavEnhetEgenskap.GEOGRAFISK_ENHET)),
            NavEnhetDto("Lokal 4", NavEnhetNummer("0301"), null, egenskaper = emptySet()),
        )

        val result = Kontorstruktur.fromNavEnheter(enheter)

        result shouldBe listOf(
            Kontorstruktur(
                region = Kontorstruktur.Region(
                    "Fylke 1",
                    NavEnhetNummer("0400"),
                    egenskaper = setOf(NavEnhetEgenskap.GEOGRAFISK_ENHET),
                ),
                kontorer = listOf(
                    Kontorstruktur.Kontor("Lokal 1", NavEnhetNummer("0401"), Kontorstruktur.Kontortype.LOKAL, setOf(NavEnhetEgenskap.GEOGRAFISK_ENHET)),
                ),
            ),
        )
    }
})
