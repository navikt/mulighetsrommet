package no.nav.mulighetsrommet.admin.kostnadssted

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhet
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhetEgenskap
import no.nav.mulighetsrommet.model.NavEnhetNummer

class KostnadsstedTest : FunSpec({
    fun enhet(nummer: String, forelder: String?, vararg egenskaper: NavEnhetEgenskap) = NavEnhet(
        enhetsnummer = NavEnhetNummer(nummer),
        navn = "Enhet $nummer",
        overordnetEnhet = forelder?.let(::NavEnhetNummer),
        egenskaper = egenskaper.toSet(),
        utilgjengelig = false,
    )

    fun kostnadssted(nummer: String, region: String) = Kostnadssted(
        enhetsnummer = NavEnhetNummer(nummer),
        navn = "Enhet $nummer",
        region = Kostnadssted.Region(NavEnhetNummer(region), "Enhet $region"),
    )

    val enheter = listOf(
        enhet("0600", null, NavEnhetEgenskap.KOSTNADSSTED, NavEnhetEgenskap.GEOGRAFISK_ENHET),
        enhet("0602", "0600", NavEnhetEgenskap.KOSTNADSSTED, NavEnhetEgenskap.TILGJENGELIG_I_MODIA),
        enhet("0617", "0600", NavEnhetEgenskap.KOSTNADSSTED),
        enhet("0699", "0600", NavEnhetEgenskap.TILGJENGELIG_I_MODIA),
        enhet("0300", null, NavEnhetEgenskap.GEOGRAFISK_ENHET),
        enhet("0387", "0300", NavEnhetEgenskap.KOSTNADSSTED),
        enhet("0501", "0400", NavEnhetEgenskap.KOSTNADSSTED),
    )

    test("kostnadssteder er enheter med egenskapen, med overordnet enhet eller seg selv som region, og 0501 uten forelder i kodeverket utelates") {
        Kostnadssted.fromNavEnheter(enheter) shouldContainExactlyInAnyOrder listOf(
            kostnadssted("0600", "0600"),
            kostnadssted("0602", "0600"),
            kostnadssted("0617", "0600"),
            kostnadssted("0387", "0300"),
        )
    }

    test("filtrerer på region") {
        Kostnadssted.fromNavEnheter(enheter, listOf(NavEnhetNummer("0300"))) shouldBe listOf(kostnadssted("0387", "0300"))
        Kostnadssted.fromNavEnheter(enheter, listOf(NavEnhetNummer("0400"))) shouldBe emptyList()
    }

    test("grupperes per region") {
        RegionKostnadssteder.fromKostnadssteder(Kostnadssted.fromNavEnheter(enheter, listOf(NavEnhetNummer("0600")))) shouldBe listOf(
            RegionKostnadssteder(
                region = RegionKostnadssteder.Region("Enhet 0600", NavEnhetNummer("0600")),
                kostnadssteder = listOf(
                    RegionKostnadssteder.Kontor("Enhet 0600", NavEnhetNummer("0600")),
                    RegionKostnadssteder.Kontor("Enhet 0602", NavEnhetNummer("0602")),
                    RegionKostnadssteder.Kontor("Enhet 0617", NavEnhetNummer("0617")),
                ),
            ),
        )
    }
})
