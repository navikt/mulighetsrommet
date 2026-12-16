package no.nav.mulighetsrommet.api.domain.navenhet

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import no.nav.mulighetsrommet.model.NavEnhetNummer

class NavEnhetTest : FunSpec({
    test("NavEnhet serialiserer egenskaper uten Norg-type, status eller boolske kodeverksfelt") {
        val enhet = NavEnhet(NavEnhetNummer("0502"), "Nav Gjøvik", NavEnhetNummer("0400"), NavEnhetEgenskap.entries.toSet())
        val json = Json.encodeToJsonElement(enhet).jsonObject
        json.keys shouldBe setOf("enhetsnummer", "navn", "overordnetEnhet", "egenskaper")
        Json.decodeFromString<NavEnhet>(json.toString()) shouldBe enhet
    }

    fun enhet(nummer: String, forelder: String?, kostnadssted: Boolean = true) = NavEnhet(
        enhetsnummer = NavEnhetNummer(nummer),
        navn = nummer,
        overordnetEnhet = forelder?.let(::NavEnhetNummer),
        egenskaper = buildSet {
            add(NavEnhetEgenskap.TILGJENGELIG_I_MODIA)
            if (kostnadssted) add(NavEnhetEgenskap.KOSTNADSSTED)
        },
    )

    test("Modia-tilgjengelighet følger egenskapen uavhengig av kostnadssted") {
        val repository = object : NavEnhetRepository {
            override fun getAll() = listOf(
                enhet("0502", "0400"),
                enhet("0501", "0400", kostnadssted = false),
                enhet("0314", "0300"),
                enhet("2103", NavEnhet.INTERN_GRUPPE.value),
            )
        }

        repository.getModiaDto(NavEnhetNummer("0501"))?.enhetsnummer shouldBe NavEnhetNummer("0501")
        repository.getModiaDto(NavEnhetNummer("0000")) shouldBe null
    }

    test("syntetisk gruppe kan ikke være kostnadssted eller tilgjengelig i Modia") {
        shouldThrow<IllegalArgumentException> {
            NavEnhet(NavEnhet.INTERN_GRUPPE, "Spesialenheter", null, setOf(NavEnhetEgenskap.KOSTNADSSTED))
        }
        shouldThrow<IllegalArgumentException> {
            NavEnhet(NavEnhet.INTERN_GRUPPE, "Spesialenheter", null, setOf(NavEnhetEgenskap.TILGJENGELIG_I_MODIA))
        }
    }
})
