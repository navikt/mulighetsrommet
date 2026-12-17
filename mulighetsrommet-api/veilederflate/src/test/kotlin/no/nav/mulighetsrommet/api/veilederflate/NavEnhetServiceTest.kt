package no.nav.mulighetsrommet.api.veilederflate

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhet
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhetEgenskap
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhetRepository
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.toKodeverk

class NavEnhetServiceTest : FunSpec({
    val kontor = NavEnhetFixtures.Gjovik

    fun service(enheter: List<NavEnhet>): NavEnhetService {
        val kodeverk = object : NavEnhetRepository {
            override fun getAll() = enheter
        }
        return NavEnhetService(kodeverk)
    }

    test("en geografisk enhet under syntetisk gruppe blir ikke returnert som sitt eget fylke") {
        val gruppe = NavEnhet(NavEnhet.INTERN_GRUPPE, "Spesialenheter", null, emptySet(), false)
        val lokal = kontor.toKodeverk().copy(overordnetEnhet = gruppe.enhetsnummer)
        service(listOf(gruppe, lokal)).hentOverordnetFylkesenhet(kontor.enhetsnummer) shouldBe null
    }

    test("enhet utenfor kodeverket bruker ikke fylket fra Norg") {
        service(emptyList()).hentOverordnetFylkesenhet(kontor.enhetsnummer) shouldBe null
        service(emptyList()).hentEnhet(kontor.enhetsnummer) shouldBe null
    }

    test("overordnet fylke følger kodeverkets hierarki") {
        val fylke = NavEnhetFixtures.Innlandet
        val lokal = kontor.toKodeverk()
        val region = fylke.toKodeverk()
        service(listOf(region, lokal)).hentOverordnetFylkesenhet(kontor.enhetsnummer)?.enhetsnummer shouldBe fylke.enhetsnummer
    }

    test("henter navn og egenskaper direkte fra kodeverket uten Norg-repository") {
        val enhet = kontor.toKodeverk().copy(navn = "Nav-enhet fra kodeverket")
        val dto = checkNotNull(service(listOf(enhet)).hentEnhet(kontor.enhetsnummer))
        dto.navn shouldBe enhet.navn
        dto.enhetsnummer shouldBe enhet.enhetsnummer
        dto.overordnetEnhet shouldBe enhet.overordnetEnhet
        dto.egenskaper shouldBe enhet.egenskaper
    }

    test("DTO serialiserer hele egenskapssettet og tomt sett uten geografisk boolean") {
        for (egenskaper in listOf(NavEnhetEgenskap.entries.toSet(), emptySet())) {
            val dto = kontor.toKodeverk().copy(egenskaper = egenskaper).toDto()
            val json = Json.encodeToJsonElement(dto).jsonObject

            json.keys shouldBe setOf("navn", "enhetsnummer", "overordnetEnhet", "egenskaper")
            json.getValue("egenskaper").jsonArray.map { it.jsonPrimitive.content }.toSet() shouldBe
                egenskaper.map { it.name }.toSet()
            Json.decodeFromString<NavEnhetDto>(json.toString()) shouldBe dto
        }
    }
})
