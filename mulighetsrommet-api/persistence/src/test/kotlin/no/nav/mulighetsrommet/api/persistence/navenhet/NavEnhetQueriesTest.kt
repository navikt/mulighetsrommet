package no.nav.mulighetsrommet.api.persistence.navenhet

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import kotliquery.queryOf
import no.nav.mulighetsrommet.admin.kostnadssted.Kostnadssted
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhet
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhetEgenskap
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhetType
import no.nav.mulighetsrommet.api.domain.testing.fixture.AvtaleFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures
import no.nav.mulighetsrommet.api.persistence.AdminTestDomain
import no.nav.mulighetsrommet.api.persistence.SqlAdminDatabaseTestListener
import no.nav.mulighetsrommet.model.NavEnhetNummer

class NavEnhetQueriesTest : FunSpec({
    val database = extension(SqlAdminDatabaseTestListener())

    test("internt gruppenummer kan ikke hentes som Modia-valg eller skrives til Norg-replikaen") {
        database.runAndRollback {
            AdminTestDomain().initialize()
            navEnhet.save(NavEnhet(NavEnhet.INTERN_GRUPPE, "Spesialenheter", null, emptySet()))
            navEnhet.getModiaDto(NavEnhet.INTERN_GRUPPE) shouldBe null
            navEnhet.getManglendeNorgEnheter() shouldNotContain NavEnhet.INTERN_GRUPPE
            shouldThrow<IllegalStateException> { norgEnhet.save(NavEnhetFixtures.Innlandet.copy(enhetsnummer = NavEnhet.INTERN_GRUPPE)) }
        }
    }

    test("eksisterende Norg-rad med reservert gruppenummer oppdages som kollisjon") {
        checkNotNull(database.delegate).session { session ->
            val connection = session.connection.underlying
            connection.autoCommit = false
            try {
                session.execute(queryOf("insert into nav_enhet (enhetsnummer, navn, status, type) values (?, 'Kollisjon', 'AKTIV', 'LOKAL')", NavEnhet.INTERN_GRUPPE.value))
                NavEnhetQueries(session).harInternNummerKollisjon() shouldBe true
            } finally {
                connection.rollback()
                connection.autoCommit = true
            }
        }
    }

    test("avtale lagrer bare barnet og gjenoppbygger intern forelder fra hele kodeverket") {
        database.runAndRollback {
            AdminTestDomain().initialize()
            val barn = NavEnhetFixtures.Gjovik.copy(enhetsnummer = NavEnhetNummer("2103"), navn = "Nav Vikafossen", overordnetEnhet = null, type = NavEnhetType.KO)
            norgEnhet.save(barn)
            navEnhet.save(NavEnhet(NavEnhet.INTERN_GRUPPE, "Spesialenheter", null, emptySet()))
            navEnhet.save(NavEnhet(barn.enhetsnummer, "Navn fra kodeverket", NavEnhet.INTERN_GRUPPE, setOf(NavEnhetEgenskap.TILGJENGELIG_I_MODIA)))
            val valgtAvtale = AvtaleFixtures.AFT.copy(veilederinfo = AvtaleFixtures.AFT.veilederinfo.copy(navEnheter = setOf(barn.enhetsnummer)))
            avtale.save(valgtAvtale)

            checkNotNull(avtale.get(valgtAvtale.id)).veilederinfo.navEnheter shouldBe setOf(barn.enhetsnummer)
            val struktur = checkNotNull(avtale.getAvtaleDto(valgtAvtale.id)).kontorstruktur.single()
            struktur.region.enhetsnummer shouldBe NavEnhet.INTERN_GRUPPE
            struktur.region.navn shouldBe "Spesialenheter"
            struktur.region.egenskaper shouldBe emptySet()
            struktur.kontorer.single().enhetsnummer shouldBe barn.enhetsnummer
            struktur.kontorer.single().navn shouldBe "Navn fra kodeverket"
        }
    }

    test("alle egenskapssett bevares ved skriving og lesing av tekstarray-kolonnen") {
        database.runAndRollback {
            AdminTestDomain().initialize()
            val opprinnelig = checkNotNull(navEnhet.get(NavEnhetFixtures.Gjovik.enhetsnummer))
            val egenskaper = NavEnhetEgenskap.entries
            for (maske in 0 until (1 shl egenskaper.size)) {
                val sett = egenskaper.filterIndexed { indeks, _ -> maske and (1 shl indeks) != 0 }.toSet()
                navEnhet.save(opprinnelig.copy(egenskaper = sett))
                checkNotNull(navEnhet.get(NavEnhetFixtures.Gjovik.enhetsnummer)).egenskaper shouldBe sett
            }
        }
    }

    test("Norg-synkronisering endrer metadata uten å flytte eller aktivere eget kodeverk") {
        database.runAndRollback {
            AdminTestDomain(navEnheter = listOf(NavEnhetFixtures.Innlandet, NavEnhetFixtures.Gjovik, NavEnhetFixtures.Oslo)).initialize()
            val opprinnelig = checkNotNull(navEnhet.get(NavEnhetFixtures.Gjovik.enhetsnummer))
            navEnhet.save(opprinnelig.copy(overordnetEnhet = NavEnhetNummer("0300"), egenskaper = opprinnelig.egenskaper - NavEnhetEgenskap.KOSTNADSSTED))

            norgEnhet.save(NavEnhetFixtures.Gjovik.copy(navn = "Nytt navn fra Norg", overordnetEnhet = NavEnhetNummer("0400")))

            val resultat = checkNotNull(navEnhet.get(NavEnhetFixtures.Gjovik.enhetsnummer))
            resultat.navn shouldBe opprinnelig.navn
            resultat.overordnetEnhet shouldBe NavEnhetNummer("0300")
            (NavEnhetEgenskap.KOSTNADSSTED in resultat.egenskaper) shouldBe false
            Kostnadssted.fromNavEnheter(navEnhet.getAll(), listOf(NavEnhetNummer("0300"))).map { it.enhetsnummer } shouldNotContain NavEnhetFixtures.Gjovik.enhetsnummer
        }
    }

    test("kostnadssteder og Modia-valg følger separate egenskaper og nye foreldre") {
        database.runAndRollback {
            AdminTestDomain(navEnheter = listOf(NavEnhetFixtures.Innlandet, NavEnhetFixtures.Gjovik, NavEnhetFixtures.Oslo)).initialize()
            val kontor = checkNotNull(navEnhet.get(NavEnhetFixtures.Gjovik.enhetsnummer))
            navEnhet.save(kontor.copy(overordnetEnhet = NavEnhetNummer("0300"), egenskaper = kontor.egenskaper - NavEnhetEgenskap.TILGJENGELIG_I_MODIA))

            Kostnadssted.fromNavEnheter(navEnhet.getAll(), listOf(NavEnhetNummer("0400"))).map { it.enhetsnummer } shouldNotContain kontor.enhetsnummer
            Kostnadssted.fromNavEnheter(navEnhet.getAll(), listOf(NavEnhetNummer("0300"))).map { it.enhetsnummer } shouldContain kontor.enhetsnummer
            navEnhet.getModiaDto(NavEnhetFixtures.Gjovik.enhetsnummer) shouldBe null
        }
    }

    test("syntetisk gruppe gir ikke en fiktiv region eller fylkesarv for kostnadssted") {
        database.runAndRollback {
            AdminTestDomain().initialize()
            navEnhet.save(NavEnhet(NavEnhet.INTERN_GRUPPE, "Spesialenheter", null, emptySet()))
            val kontor = checkNotNull(navEnhet.get(NavEnhetFixtures.Gjovik.enhetsnummer))
            navEnhet.save(kontor.copy(overordnetEnhet = NavEnhet.INTERN_GRUPPE))

            Kostnadssted.fromNavEnheter(navEnhet.getAll(), listOf(NavEnhetNummer("0400"))).map { it.enhetsnummer } shouldNotContain kontor.enhetsnummer
            checkNotNull(navEnhet.getModiaDto(NavEnhetFixtures.Gjovik.enhetsnummer)).let {
                it.overordnetEnhet shouldBe NavEnhet.INTERN_GRUPPE
            }
            val resultat = Kostnadssted.fromNavEnheter(navEnhet.getAll()).single { it.enhetsnummer == kontor.enhetsnummer }
            resultat.region.enhetsnummer shouldBe NavEnhet.INTERN_GRUPPE
        }
    }
})
