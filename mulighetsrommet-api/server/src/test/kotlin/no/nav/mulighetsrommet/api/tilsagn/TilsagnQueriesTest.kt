package no.nav.mulighetsrommet.api.tilsagn

import io.kotest.assertions.arrow.core.shouldBeLeft
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.should
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeTypeOf
import kotlinx.serialization.json.Json
import no.nav.amt.model.AmtDeltakerEksternV1Dto
import no.nav.amt.model.AmtDeltakerEksternV1Dto.InnholdDto
import no.nav.mulighetsrommet.api.domain.testing.fixture.ArrangorFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.AvtaleFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.DeltakerFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures.Gjovik
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures.Innlandet
import no.nav.mulighetsrommet.api.domain.testing.fixture.TiltakstypeFixtures
import no.nav.mulighetsrommet.api.fixtures.MulighetsrommetTestDomain
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures
import no.nav.mulighetsrommet.api.shared.Pagination
import no.nav.mulighetsrommet.api.tilsagn.db.TilsagnDbo
import no.nav.mulighetsrommet.api.tilsagn.model.Tilsagn
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningAnnenAvtaltPris
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningAvtaltPrisPerBenyttetPlassPerHeleUke
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningAvtaltPrisPerBenyttetPlassPerManed
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningAvtaltPrisPerBenyttetPlassPerUke
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningAvtaltPrisPerTimeOppfolgingPerDeltaker
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningFastSatsPerBenyttetPlassPerManed
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnStatus
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnType
import no.nav.mulighetsrommet.api.utbetaling.model.StengtPeriode
import no.nav.mulighetsrommet.database.kotest.extensions.ApiDatabaseTestListener
import no.nav.mulighetsrommet.database.utils.IntegrityConstraintViolation
import no.nav.mulighetsrommet.database.utils.query
import no.nav.mulighetsrommet.model.DeltakerStatusType
import no.nav.mulighetsrommet.model.NOK
import no.nav.mulighetsrommet.model.NavEnhetNummer
import no.nav.mulighetsrommet.model.Periode
import no.nav.tiltak.okonomi.BestillingStatusType
import java.time.LocalDate
import java.util.UUID

class TilsagnQueriesTest : FunSpec({
    val database = extension(ApiDatabaseTestListener())

    val deltaker = DeltakerFixtures.createDeltaker(
        gjennomforingId = GjennomforingDboFixtures.AFT1.id,
        startDato = GjennomforingDboFixtures.AFT1.startDato,
        sluttDato = null,
        status = DeltakerStatusType.DELTAR,
        innhold = Json.encodeToString(
            AmtDeltakerEksternV1Dto.DeltakelsesinnholdDto(
                ledetekst = null,
                valgtInnhold = listOf(
                    InnholdDto(
                        tekst = "hallo",
                        innholdskode = "annet",
                    ),
                ),
            ),
        ),
    )

    val domain = MulighetsrommetTestDomain(
        avtaler = listOf(AvtaleFixtures.AFT, AvtaleFixtures.ARR),
        gjennomforinger = listOf(GjennomforingDboFixtures.AFT1, GjennomforingDboFixtures.ArbeidsrettetRehabilitering),
        deltakere = listOf(deltaker),
    )

    val beregningAnnenAvtaltPris = {
        TilsagnBeregningAnnenAvtaltPris(
            TilsagnBeregningAnnenAvtaltPris.Input(
                listOf(
                    TilsagnBeregningAnnenAvtaltPris.InputLinje(
                        id = UUID.randomUUID(),
                        beskrivelse = "Beskrivelse",
                        pris = 123.NOK,
                        antall = 1,
                    ),
                ),
                prisbetingelser = "Prisbetingelser fra avtale",
            ),
            TilsagnBeregningAnnenAvtaltPris.Output(
                pris = 123.NOK,
            ),
        )
    }

    val tilsagn = TilsagnDbo(
        id = UUID.randomUUID(),
        gjennomforingId = GjennomforingDboFixtures.AFT1.id,
        type = TilsagnType.TILSAGN,
        periode = Periode.forMonthOf(LocalDate.of(2023, 1, 1)),
        lopenummer = 1,
        kostnadssted = Gjovik.enhetsnummer,
        bestillingsnummer = "1",
        bestillingStatus = null,
        belopBrukt = 0.NOK,
        beregning = beregningAnnenAvtaltPris(),
        kommentar = "Kommentar",
        beskrivelse = "Beskrivelse til arrangør",
        deltakere = emptyList(),
    )

    context("CRUD") {
        test("upsert, get, delete") {
            database.runAndRollback {
                domain.initialize()

                queries.tilsagn.upsert(tilsagn)

                queries.tilsagn.getOrError(tilsagn.id) should {
                    it.id shouldBe tilsagn.id
                    it.tiltakstype shouldBe Tilsagn.Tiltakstype(
                        tiltakskode = TiltakstypeFixtures.AFT.tiltakskode,
                        navn = TiltakstypeFixtures.AFT.navn,
                    )
                    it.gjennomforing.id shouldBe GjennomforingDboFixtures.AFT1.id
                    it.gjennomforing.lopenummer.shouldNotBeNull()
                    it.periode shouldBe Periode(LocalDate.of(2023, 1, 1), LocalDate.of(2023, 2, 1))
                    it.kostnadssted shouldBe Gjovik
                    it.lopenummer shouldBe 1
                    it.bestilling shouldBe Tilsagn.Bestilling(
                        bestillingsnummer = "1",
                        status = null,
                    )
                    it.arrangor shouldBe Tilsagn.Arrangor(
                        navn = ArrangorFixtures.underenhet1.navn,
                        id = ArrangorFixtures.underenhet1.id,
                        organisasjonsnummer = ArrangorFixtures.underenhet1.organisasjonsnummer,
                        slettet = false,
                    )
                    it.beregning shouldBe TilsagnBeregningAnnenAvtaltPris(
                        TilsagnBeregningAnnenAvtaltPris.Input(
                            linjer = (tilsagn.beregning as TilsagnBeregningAnnenAvtaltPris).input.linjer,
                            prisbetingelser = "Prisbetingelser fra avtale",
                        ),
                        TilsagnBeregningAnnenAvtaltPris.Output(
                            pris = 123.NOK,
                        ),
                    )
                    it.type shouldBe TilsagnType.TILSAGN
                    it.status shouldBe TilsagnStatus.TIL_GODKJENNING
                    it.kommentar shouldBe "Kommentar"
                    it.beskrivelse shouldBe "Beskrivelse til arrangør"
                }

                queries.tilsagn.delete(tilsagn.id)

                queries.tilsagn.get(tilsagn.id) shouldBe null
            }
        }

        test("upsert beregning - fri") {
            database.runAndRollback {
                domain.initialize()

                val beregning = TilsagnBeregningAnnenAvtaltPris(
                    input = TilsagnBeregningAnnenAvtaltPris.Input(
                        prisbetingelser = "Betingelser",
                        linjer = listOf(
                            TilsagnBeregningAnnenAvtaltPris.InputLinje(
                                id = UUID.randomUUID(),
                                beskrivelse = "To ting",
                                pris = 500.NOK,
                                antall = 2,
                            ),
                            TilsagnBeregningAnnenAvtaltPris.InputLinje(
                                id = UUID.randomUUID(),
                                beskrivelse = "En ting",
                                pris = 100.NOK,
                                antall = 1,
                            ),
                        ),
                    ),
                    output = TilsagnBeregningAnnenAvtaltPris.Output(
                        pris = 1100.NOK,
                    ),
                )
                queries.tilsagn.upsert(tilsagn.copy(beregning = beregning))

                queries.tilsagn.getOrError(tilsagn.id).beregning shouldBe beregning
            }
        }

        test("upsert beregning - Fast sats per benyttet tiltaksplass per måned") {
            database.runAndRollback {
                domain.initialize()

                val beregning = TilsagnBeregningFastSatsPerBenyttetPlassPerManed(
                    input = TilsagnBeregningFastSatsPerBenyttetPlassPerManed.Input(
                        periode = tilsagn.periode,
                        antallPlasser = 10,
                        sats = 100.NOK,
                        stengt = setOf(
                            StengtPeriode(
                                Periode(LocalDate.of(2023, 1, 10), LocalDate.of(2023, 1, 17)),
                                "Vinterstengt",
                            ),
                        ),
                    ),
                    output = TilsagnBeregningFastSatsPerBenyttetPlassPerManed.Output(
                        pris = 1000.NOK,
                    ),
                )
                queries.tilsagn.upsert(tilsagn.copy(beregning = beregning))

                queries.tilsagn.getOrError(tilsagn.id).beregning shouldBe beregning
            }
        }

        test("upsert beregning - pris per månedsverk") {
            database.runAndRollback {
                domain.initialize()

                val beregning = TilsagnBeregningAvtaltPrisPerBenyttetPlassPerManed(
                    input = TilsagnBeregningAvtaltPrisPerBenyttetPlassPerManed.Input(
                        periode = tilsagn.periode,
                        antallPlasser = 10,
                        sats = 100.NOK,
                        prisbetingelser = "Per måned",
                        stengt = setOf(
                            StengtPeriode(
                                Periode(LocalDate.of(2023, 1, 10), LocalDate.of(2023, 1, 17)),
                                "Juleferie",
                            ),
                        ),
                    ),
                    output = TilsagnBeregningAvtaltPrisPerBenyttetPlassPerManed.Output(
                        pris = 1000.NOK,
                    ),
                )
                queries.tilsagn.upsert(tilsagn.copy(beregning = beregning))

                queries.tilsagn.getOrError(tilsagn.id).beregning shouldBe beregning
            }
        }

        test("upsert beregning - pris per ukesverk") {
            database.runAndRollback {
                domain.initialize()

                val beregning = TilsagnBeregningAvtaltPrisPerBenyttetPlassPerUke(
                    input = TilsagnBeregningAvtaltPrisPerBenyttetPlassPerUke.Input(
                        periode = tilsagn.periode,
                        antallPlasser = 10,
                        sats = 100.NOK,
                        prisbetingelser = "Per uke",
                        stengt = setOf(
                            StengtPeriode(
                                Periode(LocalDate.of(2023, 1, 10), LocalDate.of(2023, 1, 17)),
                                "Juleferie",
                            ),
                        ),
                    ),
                    output = TilsagnBeregningAvtaltPrisPerBenyttetPlassPerUke.Output(
                        pris = 1000.NOK,
                    ),
                )
                queries.tilsagn.upsert(tilsagn.copy(beregning = beregning))

                queries.tilsagn.getOrError(tilsagn.id).beregning shouldBe beregning
            }
        }

        test("upsert beregning - Avtalt pris per uke med påbegynt oppfølging per deltaker") {
            database.runAndRollback {
                domain.initialize()

                val beregning = TilsagnBeregningAvtaltPrisPerBenyttetPlassPerHeleUke(
                    input = TilsagnBeregningAvtaltPrisPerBenyttetPlassPerHeleUke.Input(
                        periode = tilsagn.periode,
                        antallPlasser = 10,
                        sats = 100.NOK,
                        prisbetingelser = "Per uke",
                        stengt = setOf(
                            StengtPeriode(
                                Periode(LocalDate.of(2023, 1, 10), LocalDate.of(2023, 1, 17)),
                                "Juleferie",
                            ),
                        ),
                    ),
                    output = TilsagnBeregningAvtaltPrisPerBenyttetPlassPerHeleUke.Output(
                        1000.NOK,
                    ),
                )
                queries.tilsagn.upsert(tilsagn.copy(beregning = beregning))

                queries.tilsagn.getOrError(tilsagn.id).beregning shouldBe beregning
            }
        }

        test("upsert beregning - pris per time oppfølging") {
            database.runAndRollback {
                domain.initialize()

                val beregning = TilsagnBeregningAvtaltPrisPerTimeOppfolgingPerDeltaker(
                    input = TilsagnBeregningAvtaltPrisPerTimeOppfolgingPerDeltaker.Input(
                        periode = tilsagn.periode,
                        sats = 100.NOK,
                        antallPlasser = 10,
                        antallTimerOppfolgingPerDeltaker = 5,
                        prisbetingelser = "Betingelser",
                    ),
                    output = TilsagnBeregningAvtaltPrisPerTimeOppfolgingPerDeltaker.Output(
                        pris = 5000.NOK,
                    ),
                )
                queries.tilsagn.upsert(tilsagn.copy(beregning = beregning))

                queries.tilsagn.getOrError(tilsagn.id).beregning shouldBe beregning
            }
        }

        test("løpenummer er unikt per gjennomføring") {
            val aft2 = GjennomforingDboFixtures.AFT1.copy(id = UUID.randomUUID())

            database.runAndRollback {
                MulighetsrommetTestDomain(
                    avtaler = listOf(AvtaleFixtures.AFT),
                    gjennomforinger = listOf(GjennomforingDboFixtures.AFT1, aft2),
                ).initialize()

                queries.tilsagn.upsert(
                    tilsagn.copy(
                        id = UUID.randomUUID(),
                        lopenummer = 1,
                        bestillingsnummer = "1",
                        gjennomforingId = GjennomforingDboFixtures.AFT1.id,
                        beregning = beregningAnnenAvtaltPris(),
                    ),
                )

                queries.tilsagn.upsert(
                    tilsagn.copy(
                        id = UUID.randomUUID(),
                        lopenummer = 1,
                        bestillingsnummer = "2",
                        gjennomforingId = aft2.id,
                        beregning = beregningAnnenAvtaltPris(),
                    ),
                )

                query {
                    queries.tilsagn.upsert(
                        tilsagn.copy(
                            id = UUID.randomUUID(),
                            lopenummer = 1,
                            bestillingsnummer = "3",
                            gjennomforingId = GjennomforingDboFixtures.AFT1.id,
                            beregning = beregningAnnenAvtaltPris(),
                        ),
                    )
                }.shouldBeLeft().shouldBeTypeOf<IntegrityConstraintViolation.UniqueViolation>()
            }
        }

        test("bestillingsnummer er unikt per tilsagn") {
            database.runAndRollback {
                domain.initialize()

                queries.tilsagn.upsert(
                    tilsagn.copy(
                        id = UUID.randomUUID(),
                        lopenummer = 1,
                        bestillingsnummer = "1",
                    ),
                )

                query {
                    queries.tilsagn.upsert(
                        tilsagn.copy(
                            id = UUID.randomUUID(),
                            lopenummer = 2,
                            bestillingsnummer = "1",
                        ),
                    )
                }.shouldBeLeft().shouldBeTypeOf<IntegrityConstraintViolation.UniqueViolation>()
            }
        }

        test("get all") {
            database.runAndRollback {
                domain.initialize()

                queries.tilsagn.upsert(tilsagn)

                queries.tilsagn.getAll(statuser = listOf(TilsagnStatus.TIL_GODKJENNING)).shouldHaveSize(1)
                queries.tilsagn.getAll(statuser = listOf(TilsagnStatus.TIL_ANNULLERING)).shouldHaveSize(0)

                queries.tilsagn.getAll(gjennomforingId = GjennomforingDboFixtures.AFT1.id).shouldHaveSize(1)
                queries.tilsagn.getAll(gjennomforingId = UUID.randomUUID()).shouldHaveSize(0)

                queries.tilsagn.getAll(typer = listOf(TilsagnType.TILSAGN)).shouldHaveSize(1)
                queries.tilsagn.getAll(typer = listOf(TilsagnType.EKSTRATILSAGN)).shouldHaveSize(0)
            }
        }

        test("get all paginated") {
            database.runAndRollback {
                domain.initialize()
                queries.tilsagn.upsert(tilsagn)
                queries.tilsagn.upsert(
                    tilsagn.copy(
                        id = UUID.randomUUID(),
                        lopenummer = 2,
                        bestillingsnummer = "2",
                        beregning = beregningAnnenAvtaltPris(),
                    ),
                )

                val result = queries.tilsagn.getAllPaginated(pagination = Pagination.of(page = 2, size = 1))

                result.totalCount shouldBe 2
                result.items.shouldHaveSize(1)
            }
        }

        test("filter by kostnadssteder before pagination") {
            database.runAndRollback {
                domain.initialize()
                queries.tilsagn.upsert(tilsagn)
                queries.tilsagn.upsert(
                    tilsagn.copy(
                        id = UUID.randomUUID(),
                        lopenummer = 2,
                        bestillingsnummer = "2",
                        beregning = beregningAnnenAvtaltPris(),
                    ),
                )
                queries.tilsagn.upsert(
                    tilsagn.copy(
                        id = UUID.randomUUID(),
                        lopenummer = 3,
                        bestillingsnummer = "3",
                        kostnadssted = Innlandet.enhetsnummer,
                        beregning = beregningAnnenAvtaltPris(),
                    ),
                )

                val result = queries.tilsagn.getAllPaginated(
                    kostnadssteder = setOf(Gjovik.enhetsnummer),
                    pagination = Pagination.of(page = 2, size = 1),
                )
                result.totalCount shouldBe 2
                result.items.map { it.kostnadssted.enhetsnummer } shouldBe listOf(NavEnhetNummer("0502"))

                queries.tilsagn.getAll(
                    kostnadssteder = setOf(Innlandet.enhetsnummer),
                ).map { it.bestilling.bestillingsnummer } shouldBe listOf("3")
                queries.tilsagn.getAll(
                    kostnadssteder = setOf(Gjovik.enhetsnummer, Innlandet.enhetsnummer),
                ).shouldHaveSize(3)
                queries.tilsagn.getAll(
                    kostnadssteder = setOf(NavEnhetNummer("9999")),
                ).shouldHaveSize(0)
                queries.tilsagn.getAll(kostnadssteder = emptySet()).shouldHaveSize(0)
            }
        }

        test("sorterer før paginering") {
            database.runAndRollback {
                domain.initialize()
                val forste = tilsagn
                val andre = tilsagn.copy(
                    id = UUID.randomUUID(),
                    lopenummer = 2,
                    bestillingsnummer = "2",
                    periode = Periode.forMonthOf(LocalDate.of(2023, 3, 1)),
                    kostnadssted = Innlandet.enhetsnummer,
                    beregning = beregningAnnenAvtaltPris().copy(
                        output = TilsagnBeregningAnnenAvtaltPris.Output(pris = 500.NOK),
                    ),
                )
                val tredje = tilsagn.copy(
                    id = UUID.randomUUID(),
                    lopenummer = 3,
                    bestillingsnummer = "3",
                    periode = Periode.forMonthOf(LocalDate.of(2023, 2, 1)),
                    beregning = beregningAnnenAvtaltPris().copy(
                        output = TilsagnBeregningAnnenAvtaltPris.Output(pris = 50.NOK),
                    ),
                )
                listOf(forste, andre, tredje).forEach { queries.tilsagn.upsert(it) }

                fun sorter(sortering: String, pagination: Pagination = Pagination.all()) = queries.tilsagn
                    .getAllPaginated(sortering = sortering, pagination = pagination)
                    .items
                    .map { it.id }

                sorter("bestillingsnummer-descending", Pagination.of(page = 1, size = 1)) shouldBe listOf(tredje.id)
                sorter("periodeStart-ascending") shouldBe listOf(forste.id, tredje.id, andre.id)
                sorter("periodeSlutt-descending") shouldBe listOf(andre.id, tredje.id, forste.id)
                sorter("kostnadssted-descending").first() shouldBe andre.id
                sorter("belop-ascending") shouldBe listOf(tredje.id, forste.id, andre.id)
            }
        }

        test("set status") {
            database.runAndRollback {
                domain.initialize()

                queries.tilsagn.upsert(tilsagn)

                queries.tilsagn.getOrError(tilsagn.id).status shouldBe TilsagnStatus.TIL_GODKJENNING

                queries.tilsagn.setStatus(tilsagn.id, TilsagnStatus.TIL_ANNULLERING)

                queries.tilsagn.getOrError(tilsagn.id).status shouldBe TilsagnStatus.TIL_ANNULLERING
            }
        }

        test("set bestilling-status") {
            database.runAndRollback {
                domain.initialize()

                queries.tilsagn.upsert(tilsagn.copy(bestillingStatus = BestillingStatusType.SENDT))

                queries.tilsagn.getOrError(tilsagn.id).bestilling.status shouldBe BestillingStatusType.SENDT

                queries.tilsagn.setBestillingStatus(tilsagn.bestillingsnummer, BestillingStatusType.OPPGJORT)

                queries.tilsagn.getOrError(tilsagn.id).bestilling.status shouldBe BestillingStatusType.OPPGJORT
            }
        }

        test("med deltakere") {
            database.runAndRollback {
                domain.initialize()

                queries.tilsagn.upsert(
                    tilsagn.copy(
                        deltakere = listOf(
                            TilsagnDbo.Deltaker(deltaker.id, "hello"),
                        ),
                    ),
                )
                queries.tilsagn.getOrError(tilsagn.id) should {
                    it.deltakere.map { it.deltakerId } shouldBe listOf(deltaker.id)
                }

                queries.tilsagn.upsert(tilsagn.copy(deltakere = emptyList()))
                queries.tilsagn.getOrError(tilsagn.id) should {
                    it.deltakere shouldBe emptyList()
                }
            }
        }
    }
})
