package no.nav.mulighetsrommet.api.persistence.opplaring

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.should
import io.kotest.matchers.shouldBe
import no.nav.mulighetsrommet.api.domain.opplaring.Bransje
import no.nav.mulighetsrommet.api.domain.opplaring.ForerkortKlasse
import no.nav.mulighetsrommet.api.domain.opplaring.InnholdElement
import no.nav.mulighetsrommet.api.domain.opplaring.Kurstype
import no.nav.mulighetsrommet.api.domain.opplaring.OpplaringKategorisering
import no.nav.mulighetsrommet.api.domain.opplaring.toOpplaringKategorisering
import no.nav.mulighetsrommet.api.domain.testing.fixture.UtdanningFixtures
import no.nav.mulighetsrommet.api.domain.utdanning.Utdanning
import no.nav.mulighetsrommet.api.domain.utdanning.Utdanningsprogram
import no.nav.mulighetsrommet.api.domain.utdanning.UtdanningsprogramType
import no.nav.mulighetsrommet.api.persistence.SqlAdminDatabaseTestListener
import java.util.UUID

class OpplaringKategoriseringQueriesTest : FunSpec({
    val database = extension(SqlAdminDatabaseTestListener())

    fun utdanning(
        programomradekode: String,
        utdanningId: String,
        navn: String,
        nusKoder: List<String> = listOf("457103"),
    ) = Utdanning(
        programomradekode = programomradekode,
        utdanningId = utdanningId,
        navn = navn,
        sluttkompetanse = Utdanning.Sluttkompetanse.FAGBREV,
        aktiv = true,
        utdanningstatus = Utdanning.Status.GYLDIG,
        utdanningslop = listOf(programomradekode, "$utdanningId-vg2"),
        nusKoder = nusKoder,
    )

    test("kodeverket for kurstyper har en rad per kurstype") {
        database.runAndRollback {
            queries.opplaering.getKurstyper().map { it.kode } shouldContainExactlyInAnyOrder Kurstype.Kode.entries
        }
    }

    test("kodeverket for bransjer har en rad per bransje") {
        database.runAndRollback {
            queries.opplaering.getBransjer().map { it.kode } shouldContainExactlyInAnyOrder Bransje.Kode.entries
        }
    }

    test("kodeverket for førerkort har en rad per førerkortklasse") {
        database.runAndRollback {
            queries.opplaering.getForerkortKlasser().map { it.kode } shouldContainExactlyInAnyOrder ForerkortKlasse.Kode.entries
        }
    }

    test("kodeverket for innholdselementer har en rad per innholdselement") {
        database.runAndRollback {
            queries.opplaering.getInnholdElementer().map { it.kode } shouldContainExactlyInAnyOrder InnholdElement.Kode.entries
        }
    }

    test("kategorisering uten norskprøve leses tilbake uendret") {
        database.runAndRollback {
            val id = UUID.fromString("5d3d4f2e-6b55-4d0a-9a43-1f3c2a8b7e10")
            val kategorisering = OpplaringKategorisering(
                kurstype = Kurstype.Kode.BRANSJE_OG_YRKESRETTET,
                bransje = Bransje.Kode.KONTORARBEID,
            )

            queries.opplaering.upsert(id, kategorisering)

            queries.opplaering.get(id)?.toOpplaringKategorisering() shouldBe OpplaringKategorisering(
                kurstype = Kurstype.Kode.BRANSJE_OG_YRKESRETTET,
                bransje = Bransje.Kode.KONTORARBEID,
                norskprove = null,
            )
        }
    }

    test("henter flere utdanningsprogram med tilhørende utdanninger korrekt gruppert") {
        database.runAndRollback {
            repository.utdanning.save(UtdanningFixtures.Utdanningsprogrammer.byggOgAnlegg)
            repository.utdanning.save(UtdanningFixtures.Utdanningsprogrammer.handVerkDesignOgProduktutvikling)

            queries.opplaering.getUtdanningslop().should { [first, second] ->
                first.utdanningsprogram.navn shouldBe "Bygg- og anleggsteknikk"
                first.utdanninger.map { it.navn } shouldContainExactlyInAnyOrder listOf(
                    "Banemontørfaget",
                    "Byggdrifterfaget",
                    "Fjell- og bergverksfaget",
                )

                second.utdanningsprogram.navn shouldBe "Håndverk, design og produktutvikling"
                second.utdanninger.map { it.navn } shouldContainExactlyInAnyOrder listOf(
                    "Bunadstilvirkerfaget",
                    "Gjørtlerfaget",
                    "Glassblåserfaget",
                )
            }
        }
    }

    test("henter utdanningsprogram og utdanninger sortert etter norsk alfabet") {
        database.runAndRollback {
            val aprikos = Utdanningsprogram.opprett(
                programomradekode = "BABAT1----",
                navn = "Aprikosprogrammet",
                type = UtdanningsprogramType.YRKESFAGLIG,
                utdanninger = listOf(
                    utdanning(programomradekode = "BABAT1----", utdanningId = "a1", navn = "Aprikosfaget"),
                    utdanning(programomradekode = "BABAT1----", utdanningId = "a2", navn = "Zeppelinerfaget"),
                    utdanning(programomradekode = "BABAT1----", utdanningId = "a3", navn = "Ærlighetsfaget"),
                    utdanning(programomradekode = "BABAT1----", utdanningId = "a5", navn = "Åpenhetsfaget"),
                ),
            ).getOrNull().shouldNotBeNull()
            repository.utdanning.save(aprikos)

            val zeppeliner = Utdanningsprogram.opprett(
                programomradekode = "ELELE1----",
                navn = "Zeppelinerprogrammet",
                type = UtdanningsprogramType.YRKESFAGLIG,
                utdanninger = listOf(
                    utdanning(programomradekode = "ELELE1----", utdanningId = "z1", navn = "Zeppelinbyggerfaget"),
                ),
            ).getOrNull().shouldNotBeNull()
            repository.utdanning.save(zeppeliner)

            val aerlighet = Utdanningsprogram.opprett(
                programomradekode = "FDFBI1----",
                navn = "Ærlighetsprogrammet",
                type = UtdanningsprogramType.YRKESFAGLIG,
                utdanninger = listOf(
                    utdanning(programomradekode = "FDFBI1----", utdanningId = "ae1", navn = "Ærligfaget"),
                ),
            ).getOrNull().shouldNotBeNull()
            repository.utdanning.save(aerlighet)

            val aapenhet = Utdanningsprogram.opprett(
                programomradekode = "DTDTH1----",
                navn = "Åpenhetsprogrammet",
                type = UtdanningsprogramType.YRKESFAGLIG,
                utdanninger = listOf(
                    utdanning(programomradekode = "DTDTH1----", utdanningId = "aa1", navn = "Åpenfaget"),
                ),
            ).getOrNull().shouldNotBeNull()
            repository.utdanning.save(aapenhet)

            val utdanningslop = queries.opplaering.getUtdanningslop()

            utdanningslop.map { it.utdanningsprogram.navn } shouldBe listOf(
                "Aprikosprogrammet",
                "Zeppelinerprogrammet",
                "Ærlighetsprogrammet",
                "Åpenhetsprogrammet",
            )

            utdanningslop.first().utdanninger.map { it.navn } shouldBe listOf(
                "Aprikosfaget",
                "Zeppelinerfaget",
                "Ærlighetsfaget",
                "Åpenhetsfaget",
            )
        }
    }
})
