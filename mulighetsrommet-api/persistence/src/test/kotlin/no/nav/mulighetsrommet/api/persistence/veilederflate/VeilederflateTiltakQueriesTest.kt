package no.nav.mulighetsrommet.api.persistence.veilederflate

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.should
import io.kotest.matchers.shouldBe
import no.nav.mulighetsrommet.api.domain.testing.fixture.AvtaleFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavAnsattFixture
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures.Gjovik
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures.Innlandet
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures.Lillehammer
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures.Oslo
import no.nav.mulighetsrommet.api.domain.testing.fixture.TiltakstypeFixtures
import no.nav.mulighetsrommet.api.domain.tiltakbeskrivelse.TiltakBeskrivelse
import no.nav.mulighetsrommet.api.persistence.AdminTestDomain
import no.nav.mulighetsrommet.api.persistence.SqlAdminDatabaseTestListener
import no.nav.mulighetsrommet.api.persistence.gjennomforing.GjennomforingKontaktpersonDbo
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures.AFT1
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures.ArbeidsrettetRehabilitering
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures.Oppfolging1
import no.nav.mulighetsrommet.api.veilederflate.VeilederflateKontaktinfoTiltaksansvarlig
import no.nav.mulighetsrommet.api.veilederflate.VeilederflateTiltakBeskrivelse
import no.nav.mulighetsrommet.api.veilederflate.VeilederflateTiltaksansvarligHovedenhet
import no.nav.mulighetsrommet.model.Innsatsgruppe
import no.nav.mulighetsrommet.model.NavEnhetNummer
import no.nav.mulighetsrommet.model.Tiltakskode
import java.util.UUID

class VeilederflateTiltakQueriesTest : FunSpec({
    val database = extension(SqlAdminDatabaseTestListener())

    context("getAll") {
        val oppfolgingSanityId = UUID.randomUUID()
        val aftSanityId = UUID.randomUUID()

        val domain = AdminTestDomain(
            navEnheter = listOf(Innlandet, Gjovik, Oslo),
            tiltakstyper = listOf(TiltakstypeFixtures.AFT, TiltakstypeFixtures.Oppfolging),
            avtaler = listOf(AvtaleFixtures.oppfolging, AvtaleFixtures.AFT),
            gjennomforinger = listOf(Oppfolging1, AFT1),
        ) {
            tiltakstype.save(
                TiltakstypeFixtures.Oppfolging.copy(
                    sanityId = oppfolgingSanityId,
                    innsatsgrupper = setOf(Innsatsgruppe.LITEN_MULIGHET_TIL_A_JOBBE),
                ),
            )
            gjennomforing.setNavEnheter(Oppfolging1.id, setOf(NavEnhetNummer("0400"), NavEnhetNummer("0502")))
            gjennomforing.setPublisert(Oppfolging1.id, true)

            tiltakstype.save(
                TiltakstypeFixtures.AFT.copy(
                    sanityId = aftSanityId,
                    innsatsgrupper = setOf(Innsatsgruppe.LITEN_MULIGHET_TIL_A_JOBBE),
                ),
            )
            gjennomforing.setNavEnheter(AFT1.id, setOf(NavEnhetNummer("0400"), NavEnhetNummer("0502")))
            gjennomforing.setPublisert(AFT1.id, true)
        }

        test("skal filtrere basert på om tiltaket er publisert") {
            database.runAndRollback {
                domain.initialize()

                val veilederflateTiltakQueries = veilederTiltak

                veilederflateTiltakQueries.getAll(
                    brukersEnheter = listOf(NavEnhetNummer("0502")),
                    innsatsgruppe = Innsatsgruppe.LITEN_MULIGHET_TIL_A_JOBBE,
                ) shouldHaveSize 2

                gjennomforing.setPublisert(Oppfolging1.id, false)

                veilederflateTiltakQueries.getAll(
                    brukersEnheter = listOf(NavEnhetNummer("0502")),
                    innsatsgruppe = Innsatsgruppe.LITEN_MULIGHET_TIL_A_JOBBE,
                ) shouldHaveSize 1

                gjennomforing.setPublisert(AFT1.id, false)

                veilederflateTiltakQueries.getAll(
                    brukersEnheter = listOf(NavEnhetNummer("0502")),
                    innsatsgruppe = Innsatsgruppe.LITEN_MULIGHET_TIL_A_JOBBE,
                ) shouldHaveSize 0
            }
        }

        test("skal filtrere basert på innsatsgruppe") {
            database.runAndRollback {
                domain.initialize()

                tiltakstype.save(TiltakstypeFixtures.Oppfolging.copy(innsatsgrupper = setOf(Innsatsgruppe.TRENGER_VEILEDNING_NEDSATT_ARBEIDSEVNE)))

                tiltakstype.save(
                    TiltakstypeFixtures.AFT.copy(
                        innsatsgrupper = setOf(
                            Innsatsgruppe.GODE_MULIGHETER,
                            Innsatsgruppe.TRENGER_VEILEDNING_NEDSATT_ARBEIDSEVNE,
                        ),
                    ),
                )

                veilederTiltak.getAll(
                    innsatsgruppe = Innsatsgruppe.GODE_MULIGHETER,
                    brukersEnheter = listOf(NavEnhetNummer("0502")),
                ).should {
                    it.shouldHaveSize(1).first().id.shouldBe(AFT1.id)
                }

                veilederTiltak.getAll(
                    innsatsgruppe = Innsatsgruppe.TRENGER_VEILEDNING_NEDSATT_ARBEIDSEVNE,
                    brukersEnheter = listOf(NavEnhetNummer("0502")),
                ) shouldHaveSize 2
            }
        }

        test("skal filtrere på brukers enheter") {
            database.runAndRollback {
                domain.initialize()

                gjennomforing.setNavEnheter(
                    Oppfolging1.id,
                    setOf(NavEnhetNummer("0400"), NavEnhetNummer("0502")),
                )
                gjennomforing.setNavEnheter(AFT1.id, setOf(NavEnhetNummer("0400"), NavEnhetNummer("0300")))

                veilederTiltak.getAll(
                    brukersEnheter = listOf(NavEnhetNummer("0502")),
                    innsatsgruppe = Innsatsgruppe.LITEN_MULIGHET_TIL_A_JOBBE,
                ).should {
                    it.shouldHaveSize(1).first().id.shouldBe(Oppfolging1.id)
                }

                veilederTiltak.getAll(
                    innsatsgruppe = Innsatsgruppe.LITEN_MULIGHET_TIL_A_JOBBE,
                    brukersEnheter = listOf(NavEnhetNummer("0300")),
                ).should {
                    it.shouldHaveSize(1).first().id.shouldBe(AFT1.id)
                }

                veilederTiltak.getAll(
                    innsatsgruppe = Innsatsgruppe.LITEN_MULIGHET_TIL_A_JOBBE,
                    brukersEnheter = listOf(NavEnhetNummer("0502"), NavEnhetNummer("0300")),
                ) shouldHaveSize 2

                veilederTiltak.getAll(
                    innsatsgruppe = Innsatsgruppe.LITEN_MULIGHET_TIL_A_JOBBE,
                    brukersEnheter = listOf(NavEnhetNummer("0400")),
                ) shouldHaveSize 2
            }
        }

        test("skal filtrere basert på tiltakskode") {
            database.runAndRollback {
                domain.initialize()

                veilederTiltak.getAll(
                    tiltakskoder = null,
                    brukersEnheter = listOf(NavEnhetNummer("0502")),
                    innsatsgruppe = Innsatsgruppe.LITEN_MULIGHET_TIL_A_JOBBE,
                ) shouldHaveSize 2

                veilederTiltak.getAll(
                    innsatsgruppe = Innsatsgruppe.LITEN_MULIGHET_TIL_A_JOBBE,
                    tiltakskoder = listOf(Tiltakskode.OPPFOLGING),
                    brukersEnheter = listOf(NavEnhetNummer("0502")),
                ).should {
                    it.shouldHaveSize(1).first().id.shouldBe(Oppfolging1.id)
                }

                veilederTiltak.getAll(
                    innsatsgruppe = Innsatsgruppe.LITEN_MULIGHET_TIL_A_JOBBE,
                    tiltakskoder = listOf(Tiltakskode.ARBEIDSFORBEREDENDE_TRENING),
                    brukersEnheter = listOf(NavEnhetNummer("0502")),
                ).should {
                    it.shouldHaveSize(1).first().id.shouldBe(AFT1.id)
                }
            }
        }

        test("skal filtrere basert på fritekst som er satt på gjennomføring") {
            database.runAndRollback {
                domain.initialize()

                gjennomforing.setFreeTextSearch(Oppfolging1.id, listOf("Oppfølging hos Erik"))
                gjennomforing.setFreeTextSearch(AFT1.id, listOf("AFT hos Frank"))

                veilederTiltak.getAll(
                    innsatsgruppe = Innsatsgruppe.LITEN_MULIGHET_TIL_A_JOBBE,
                    brukersEnheter = listOf(NavEnhetNummer("0502")),
                    search = "erik",
                ).shouldHaveSize(1).first().id.shouldBe(Oppfolging1.id)

                veilederTiltak.getAll(
                    innsatsgruppe = Innsatsgruppe.LITEN_MULIGHET_TIL_A_JOBBE,
                    brukersEnheter = listOf(NavEnhetNummer("0502")),
                    search = "frank aft",
                ).shouldHaveSize(1).first().id.shouldBe(AFT1.id)

                veilederTiltak.getAll(
                    innsatsgruppe = Innsatsgruppe.LITEN_MULIGHET_TIL_A_JOBBE,
                    brukersEnheter = listOf(NavEnhetNummer("0502")),
                    search = "aft erik",
                ).shouldHaveSize(0)

                veilederTiltak.getAll(
                    innsatsgruppe = Innsatsgruppe.LITEN_MULIGHET_TIL_A_JOBBE,
                    brukersEnheter = listOf(NavEnhetNummer("0502")),
                    search = "af",
                ).shouldHaveSize(1).first().id.shouldBe(AFT1.id)
            }
        }

        test("skal filtrere basert på apent_for_pamelding") {
            database.runAndRollback {
                domain.initialize()

                gjennomforing.setApentForPamelding(AFT1.id, false)

                veilederTiltak.getAll(
                    innsatsgruppe = Innsatsgruppe.LITEN_MULIGHET_TIL_A_JOBBE,
                    apentForPamelding = true,
                    brukersEnheter = listOf(NavEnhetNummer("0502")),
                ).should {
                    it.shouldHaveSize(1).first().id.shouldBe(Oppfolging1.id)
                }

                veilederTiltak.getAll(
                    innsatsgruppe = Innsatsgruppe.LITEN_MULIGHET_TIL_A_JOBBE,
                    apentForPamelding = false,
                    brukersEnheter = listOf(NavEnhetNummer("0502")),
                ).should {
                    it.shouldHaveSize(1).first().id.shouldBe(AFT1.id)
                }

                veilederTiltak.getAll(
                    innsatsgruppe = Innsatsgruppe.LITEN_MULIGHET_TIL_A_JOBBE,
                    apentForPamelding = null,
                    brukersEnheter = listOf(NavEnhetNummer("0502")),
                ) shouldHaveSize 2
            }
        }
    }

    context("sykemeldt med arbeidsgiver") {
        val domain = AdminTestDomain(
            navEnheter = listOf(Innlandet, Gjovik),
            tiltakstyper = listOf(TiltakstypeFixtures.ArbeidsrettetRehabilitering),
            avtaler = listOf(AvtaleFixtures.ARR),
            gjennomforinger = listOf(ArbeidsrettetRehabilitering),
        ) {
            tiltakstype.save(
                TiltakstypeFixtures.ArbeidsrettetRehabilitering.copy(
                    sanityId = UUID.randomUUID(),
                    innsatsgrupper = setOf(Innsatsgruppe.LITEN_MULIGHET_TIL_A_JOBBE),
                ),
            )

            gjennomforing.setPublisert(ArbeidsrettetRehabilitering.id, true)
            gjennomforing.setNavEnheter(
                ArbeidsrettetRehabilitering.id,
                setOf(NavEnhetNummer("0400"), NavEnhetNummer("0502")),
            )
        }

        test("skal ta med ARR hvis sykmeldt med TRENGER_VEILEDNING") {
            database.runAndRollback {
                domain.initialize()

                // Riktig innsatsgruppe
                veilederTiltak.getAll(
                    innsatsgruppe = Innsatsgruppe.LITEN_MULIGHET_TIL_A_JOBBE,
                    brukersEnheter = listOf(NavEnhetNummer("0502")),
                ).size shouldBe 1

                // Feil innsatsgruppe
                veilederTiltak.getAll(
                    innsatsgruppe = Innsatsgruppe.TRENGER_VEILEDNING,
                    brukersEnheter = listOf(NavEnhetNummer("0502")),
                ).size shouldBe 0

                // Feil innsatsgruppe men sykmeldt
                veilederTiltak.getAll(
                    innsatsgruppe = Innsatsgruppe.TRENGER_VEILEDNING,
                    brukersEnheter = listOf(NavEnhetNummer("0502")),
                    erSykmeldtMedArbeidsgiver = true,
                ).size shouldBe 1
            }
        }
    }

    context("kontaktpersoner") {
        val domain = AdminTestDomain(
            ansatte = listOf(NavAnsattFixture.DonaldDuck, NavAnsattFixture.MikkeMus),
            navEnheter = listOf(Innlandet, Gjovik),
            tiltakstyper = listOf(TiltakstypeFixtures.Oppfolging),
            avtaler = listOf(AvtaleFixtures.oppfolging),
            gjennomforinger = listOf(Oppfolging1),
        ) {
            tiltakstype.save(TiltakstypeFixtures.Oppfolging.copy(sanityId = UUID.randomUUID()))
            gjennomforing.setNavEnheter(Oppfolging1.id, setOf(Innlandet.enhetsnummer, Gjovik.enhetsnummer))
            gjennomforing.setKontaktpersoner(
                Oppfolging1.id,
                setOf(GjennomforingKontaktpersonDbo(NavAnsattFixture.DonaldDuck.navIdent, "Tiltaksansvarlig")),
            )
        }

        test("henter tiltaksansvarlige som er koblet til tiltaket") {
            database.runAndRollback {
                domain.initialize()

                veilederTiltak.get(Oppfolging1.id).shouldNotBeNull().should {
                    it.kontaktinfo.tiltaksansvarlige shouldBe listOf(
                        VeilederflateKontaktinfoTiltaksansvarlig(
                            navn = "Donald Duck",
                            telefon = "12345678",
                            enhet = VeilederflateTiltaksansvarligHovedenhet(
                                navn = "Nav Innlandet",
                                enhetsnummer = NavEnhetNummer("0400"),
                            ),
                            epost = "donald.duck@nav.no",
                            beskrivelse = "Tiltaksansvarlig",
                        ),
                    )
                }
            }
        }
    }

    context("getAllTiltakBeskrivelse") {
        fun minimalDokument(
            id: UUID = UUID.randomUUID(),
            navn: String = "Test",
            navEnheter: List<NavEnhetNummer> = emptyList(),
        ) = TiltakBeskrivelse(
            id = id,
            navn = navn,
            tiltakstypeId = TiltakstypeFixtures.Oppfolging.id,
            stedForGjennomforing = null,
            arrangorId = null,
            faneinnhold = null,
            beskrivelse = null,
            tiltaksnummer = null,
            sanityId = null,
            publisert = true,
            administratorer = emptyList(),
            navEnheter = navEnheter,
            kontaktpersoner = emptyList(),
            arrangorKontaktpersoner = emptyList(),
        )

        test("inkluderer dokument med kun fylke når enhet i fylket filtreres") {
            database.runAndRollback {
                val domain = AdminTestDomain(
                    navEnheter = listOf(Innlandet, Gjovik, Oslo),
                    tiltakstyper = listOf(TiltakstypeFixtures.Oppfolging),
                )
                domain.initialize()

                val medFylkeId = UUID.randomUUID()
                val medEnhetId = UUID.randomUUID()

                tiltakBeskrivelse.save(
                    minimalDokument(id = medFylkeId, navn = "Kun fylke", navEnheter = listOf(Innlandet.enhetsnummer)),
                )
                tiltakBeskrivelse.save(
                    minimalDokument(id = medEnhetId, navn = "Med enhet", navEnheter = listOf(Gjovik.enhetsnummer)),
                )

                val result = veilederTiltak.getAllTiltakBeskrivelse(
                    brukersEnheter = listOf(Gjovik.enhetsnummer),
                )
                result shouldHaveSize 2
                result.map { it.id } shouldContainExactlyInAnyOrder listOf(medFylkeId, medEnhetId)
            }
        }

        test("leser tiltaksbeskrivelse med utilgjengelig enhet fra felles view-JSON") {
            database.runAndRollback {
                AdminTestDomain().initialize()
                val historiskEnhet = Gjovik.copy(enhetsnummer = NavEnhetNummer("8888"), navn = "Historisk kontor")
                norgEnhet.save(historiskEnhet)
                val dokument = minimalDokument(navEnheter = listOf(historiskEnhet.enhetsnummer))
                tiltakBeskrivelse.save(dokument)

                val forventet = VeilederflateTiltakBeskrivelse.NavEnhet(
                    enhetsnummer = historiskEnhet.enhetsnummer,
                    navn = historiskEnhet.navn,
                    overordnetEnhet = historiskEnhet.overordnetEnhet,
                    egenskaper = emptySet(),
                )
                veilederTiltak.getTiltakBeskrivelse(dokument.id).shouldNotBeNull().navEnheter.single() shouldBe forventet
                veilederTiltak.getAllTiltakBeskrivelse(brukersEnheter = listOf(historiskEnhet.enhetsnummer))
                    .single { it.id == dokument.id }.navEnheter.single() shouldBe forventet
            }
        }

        test("ekskluderer dokument med annen fylke") {
            database.runAndRollback {
                val domain = AdminTestDomain(
                    navEnheter = listOf(Innlandet, Gjovik, Oslo),
                    tiltakstyper = listOf(TiltakstypeFixtures.Oppfolging),
                )
                domain.initialize()

                tiltakBeskrivelse.save(
                    minimalDokument(navn = "Annen fylke", navEnheter = listOf(Oslo.enhetsnummer)),
                )

                val result = veilederTiltak.getAllTiltakBeskrivelse(
                    brukersEnheter = listOf(Gjovik.enhetsnummer),
                )
                result.shouldBeEmpty()
            }
        }

        test("eksluderer dokument med riktig fylke men feil underenhet") {
            database.runAndRollback {
                val domain = AdminTestDomain(
                    navEnheter = listOf(Innlandet, Gjovik, Oslo, Lillehammer),
                    tiltakstyper = listOf(TiltakstypeFixtures.Oppfolging),
                )
                domain.initialize()

                tiltakBeskrivelse.save(
                    minimalDokument(navn = "Riktig fylke, feil underenhet", navEnheter = listOf(Innlandet.enhetsnummer, Lillehammer.enhetsnummer)),
                )

                val result = veilederTiltak.getAllTiltakBeskrivelse(
                    brukersEnheter = listOf(Gjovik.enhetsnummer),
                )
                result.shouldBeEmpty()
            }
        }
    }

    context("enkeltplasser og Arena-tiltak") {
        val arenatiltak = GjennomforingDboFixtures.ArenaArbeidsrettetRehabilitering
        val enkeltplass = GjennomforingDboFixtures.EnkelAmo

        val domain = AdminTestDomain(
            navEnheter = listOf(Innlandet, Gjovik),
            tiltakstyper = listOf(TiltakstypeFixtures.ArbeidsrettetRehabilitering, TiltakstypeFixtures.EnkelAmo),
            gjennomforinger = listOf(arenatiltak, enkeltplass),
        ) {
            tiltakstype.save(
                TiltakstypeFixtures.ArbeidsrettetRehabilitering.copy(
                    sanityId = UUID.randomUUID(),
                    innsatsgrupper = setOf(Innsatsgruppe.LITEN_MULIGHET_TIL_A_JOBBE),
                ),
            )

            tiltakstype.save(
                TiltakstypeFixtures.EnkelAmo.copy(
                    sanityId = UUID.randomUUID(),
                    innsatsgrupper = setOf(Innsatsgruppe.LITEN_MULIGHET_TIL_A_JOBBE),
                ),
            )
        }

        test("hentes ikke fra getAll-spørring selv om tiltaket er publisert") {
            database.runAndRollback {
                domain.initialize()

                listOf(arenatiltak.id, enkeltplass.id).forEach { id ->
                    gjennomforing.setNavEnheter(id, setOf(NavEnhetNummer("0502")))
                    gjennomforing.setPublisert(id, true)
                }

                veilederTiltak.getAll(
                    innsatsgruppe = Innsatsgruppe.LITEN_MULIGHET_TIL_A_JOBBE,
                    brukersEnheter = listOf(NavEnhetNummer("0502")),
                ).shouldBeEmpty()
            }
        }

        test("hentes ikke fra get-spørring") {
            database.runAndRollback {
                domain.initialize()

                veilederTiltak.get(arenatiltak.id).shouldBeNull()

                veilederTiltak.get(enkeltplass.id).shouldBeNull()
            }
        }
    }
})
