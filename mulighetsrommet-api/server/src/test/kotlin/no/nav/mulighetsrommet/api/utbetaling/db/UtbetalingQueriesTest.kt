package no.nav.mulighetsrommet.api.utbetaling.db

import io.kotest.assertions.arrow.core.shouldBeRight
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.should
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeTypeOf
import kotliquery.queryOf
import no.nav.mulighetsrommet.api.domain.arrangor.Betalingsinformasjon
import no.nav.mulighetsrommet.api.domain.arrangor.Betalingsreferanse
import no.nav.mulighetsrommet.api.domain.testing.fixture.ArrangorFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.AvtaleFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavAnsattFixture
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.TiltakstypeFixtures
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.Totrinnskontroll
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollType
import no.nav.mulighetsrommet.api.fixtures.MulighetsrommetTestDomain
import no.nav.mulighetsrommet.api.fixtures.TilsagnFixtures.Tilsagn1
import no.nav.mulighetsrommet.api.fixtures.TilsagnFixtures.Tilsagn2
import no.nav.mulighetsrommet.api.fixtures.TilsagnFixtures.createTilsagn
import no.nav.mulighetsrommet.api.fixtures.UtbetalingFixtures
import no.nav.mulighetsrommet.api.fixtures.UtbetalingFixtures.utbetaling1
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures.AFT1
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures.VTA1
import no.nav.mulighetsrommet.api.shared.Pagination
import no.nav.mulighetsrommet.api.tilsagn.api.KostnadsstedDto
import no.nav.mulighetsrommet.api.utbetaling.api.UtbetalingStatusDto.Type
import no.nav.mulighetsrommet.api.utbetaling.api.UtbetalingSum
import no.nav.mulighetsrommet.api.utbetaling.api.UtbetalingType
import no.nav.mulighetsrommet.api.utbetaling.api.toDto
import no.nav.mulighetsrommet.api.utbetaling.model.DeltakelseDeltakelsesprosentPerioder
import no.nav.mulighetsrommet.api.utbetaling.model.DeltakelsePeriode
import no.nav.mulighetsrommet.api.utbetaling.model.DeltakelsesprosentPeriode
import no.nav.mulighetsrommet.api.utbetaling.model.SatsPeriode
import no.nav.mulighetsrommet.api.utbetaling.model.StengtPeriode
import no.nav.mulighetsrommet.api.utbetaling.model.Tilskuddstype
import no.nav.mulighetsrommet.api.utbetaling.model.Utbetaling
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerHeleUke
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerManed
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerUke
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningAvtaltPrisPerTimeOppfolging
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningFastSatsPerAvtaltTiltaksplassPerManed
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningFastSatsPerBenyttetPlassPerManed
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningFri
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningOutputDeltakelse
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingStatusType
import no.nav.mulighetsrommet.database.kotest.extensions.ApiDatabaseTestListener
import no.nav.mulighetsrommet.model.JournalpostId
import no.nav.mulighetsrommet.model.Kid
import no.nav.mulighetsrommet.model.Kontonummer
import no.nav.mulighetsrommet.model.NOK
import no.nav.mulighetsrommet.model.NavEnhetNummer
import no.nav.mulighetsrommet.model.Periode
import no.nav.mulighetsrommet.model.Valuta
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

class UtbetalingQueriesTest : FunSpec({
    val database = extension(ApiDatabaseTestListener())

    val domain = MulighetsrommetTestDomain(
        avtaler = listOf(AvtaleFixtures.AFT, AvtaleFixtures.VTA),
        gjennomforinger = listOf(AFT1, VTA1),
        tilsagn = listOf(
            Tilsagn1.copy(kostnadssted = NavEnhetFixtures.Innlandet.enhetsnummer),
            Tilsagn2.copy(kostnadssted = NavEnhetFixtures.Gjovik.enhetsnummer),
        ),
    )

    val periode = Periode.forMonthOf(LocalDate.of(2023, 1, 1))

    val friBeregning = UtbetalingBeregningFri(
        input = UtbetalingBeregningFri.Input(pris = 137_077.NOK),
        output = UtbetalingBeregningFri.Output(pris = 137_077.NOK),
    )

    val utbetalesTidligstTidspunkt = Instant.parse("2025-12-01T00:00:00Z")
    val utbetaling = UtbetalingDbo(
        id = UUID.randomUUID(),
        gjennomforingId = AFT1.id,
        status = UtbetalingStatusType.GENERERT,
        valuta = Valuta.NOK,
        beregning = friBeregning,
        betalingsinformasjon = Betalingsinformasjon.BBan(Kontonummer("11111111111"), Betalingsreferanse.KidNummer(Kid.parseOrThrow("006402710013"))),
        periode = periode,
        kommentar = "En kommentar",
        korreksjonGjelderUtbetalingId = null,
        korreksjonBegrunnelse = null,
        tilskuddstype = Tilskuddstype.TILTAK_DRIFTSTILSKUDD,
        journalpostId = JournalpostId("12345"),
        innsendtAvArrangorTidspunkt = null,
        utbetalesTidligstTidspunkt = utbetalesTidligstTidspunkt,
        avbrytelse = null,
    )
    val innsendtUtbetaling = utbetaling.copy(
        innsendtAvArrangorTidspunkt = LocalDateTime.of(2026, 1, 1, 0, 0),
    )

    test("upsert and get utbetaling med fri beregning") {
        database.runAndRollback {
            domain.initialize()

            queries.utbetaling.upsert(utbetaling)

            queries.utbetaling.getOrError(utbetaling.id).should { utbetaling ->
                utbetaling.id shouldBe utbetaling.id
                utbetaling.tiltakstype shouldBe Utbetaling.Tiltakstype(
                    navn = TiltakstypeFixtures.AFT.navn,
                    tiltakskode = TiltakstypeFixtures.AFT.tiltakskode,
                )
                utbetaling.gjennomforing.id shouldBe AFT1.id
                utbetaling.gjennomforing.lopenummer.shouldNotBeNull()
                utbetaling.arrangor shouldBe Utbetaling.Arrangor(
                    navn = ArrangorFixtures.underenhet1.navn,
                    id = ArrangorFixtures.underenhet1.id,
                    organisasjonsnummer = ArrangorFixtures.underenhet1.organisasjonsnummer,
                    slettet = ArrangorFixtures.underenhet1.slettetDato != null,
                )
                utbetaling.beregning shouldBe friBeregning
                utbetaling.betalingsinformasjon.shouldBeTypeOf<Betalingsinformasjon.BBan>() should {
                    it.kontonummer shouldBe Kontonummer("11111111111")
                    it.referanse shouldBe Betalingsreferanse.KidNummer(Kid.parseOrThrow("006402710013"))
                }
                utbetaling.journalpostId shouldBe JournalpostId("12345")
                utbetaling.periode shouldBe periode
                utbetaling.utbetalesTidligstTidspunkt shouldBe utbetalesTidligstTidspunkt
                utbetaling.korreksjon shouldBe null
                utbetaling.innsending shouldBe null
                utbetaling.kommentar shouldBe "En kommentar"
            }
        }
    }

    test("avvikskommentar kan lagres, erstattes og slettes") {
        database.runAndRollback {
            domain.initialize()
            queries.utbetaling.upsert(utbetaling)

            queries.utbetaling.setKommentarAvvik(utbetaling.id, "Første kommentar")
            queries.utbetaling.getOrError(utbetaling.id).kommentarAvvik shouldBe "Første kommentar"
            queries.arrangorflate.utbetaling.getOrError(utbetaling.id).kommentarAvvik shouldBe "Første kommentar"
            session.list(
                queryOf("select kommentar_avvik from view_utbetaling where id = ?::uuid", utbetaling.id),
            ) { it.string("kommentar_avvik") } shouldBe listOf("Første kommentar")
            session.list(
                queryOf("select kommentar_avvik from view_arrangorflate_utbetaling where id = ?::uuid", utbetaling.id),
            ) { it.string("kommentar_avvik") } shouldBe listOf("Første kommentar")

            queries.utbetaling.setKommentarAvvik(utbetaling.id, "Ny kommentar")
            queries.utbetaling.getOrError(utbetaling.id).kommentarAvvik shouldBe "Ny kommentar"
            queries.arrangorflate.utbetaling.getOrError(utbetaling.id).kommentarAvvik shouldBe "Ny kommentar"

            queries.utbetaling.setKommentarAvvik(utbetaling.id, null)
            queries.utbetaling.getOrError(utbetaling.id).kommentarAvvik shouldBe null
            queries.arrangorflate.utbetaling.getOrError(utbetaling.id).kommentarAvvik shouldBe null
            queries.utbetaling.getAll().map { it.id } shouldBe listOf(utbetaling.id)
        }
    }

    test("eldre utbetaling uten innsending har null innsending") {
        database.runAndRollback {
            domain.initialize()
            queries.utbetaling.upsert(utbetaling)

            queries.utbetaling.getOrError(utbetaling.id).innsending shouldBe null
        }
    }

    test("innsendt utbetaling uten koblede tilsagn har et tomt sett") {
        database.runAndRollback {
            domain.initialize()
            queries.utbetaling.upsert(innsendtUtbetaling)

            queries.utbetaling.getOrError(innsendtUtbetaling.id).innsending.shouldNotBeNull().valgteTilsagn shouldBe emptySet()
        }
    }

    test("erstatter valgte tilsagn fra innsending") {
        database.runAndRollback {
            domain.initialize()
            queries.utbetaling.upsert(innsendtUtbetaling)

            queries.utbetaling.setValgteTilsagnFraInnsending(utbetaling.id, setOf(Tilsagn1.id, Tilsagn2.id))
            queries.utbetaling.setValgteTilsagnFraInnsending(utbetaling.id, setOf(Tilsagn2.id))

            queries.utbetaling.getOrError(utbetaling.id).innsending.shouldNotBeNull().valgteTilsagn shouldBe setOf(Tilsagn2.id)
        }
    }

    test("tomt sett fjerner alle valgte tilsagn fra innsending") {
        database.runAndRollback {
            domain.initialize()
            queries.utbetaling.upsert(innsendtUtbetaling)

            queries.utbetaling.setValgteTilsagnFraInnsending(utbetaling.id, setOf(Tilsagn1.id, Tilsagn2.id))
            queries.utbetaling.setValgteTilsagnFraInnsending(utbetaling.id, emptySet())

            queries.utbetaling.getOrError(utbetaling.id).innsending.shouldNotBeNull().valgteTilsagn shouldBe emptySet()
        }
    }

    test("ugyldig tilsagn ruller tilbake erstatning og utbetalingsoppdatering i felles transaksjon") {
        database.runAndRollback {
            domain.initialize()
            queries.utbetaling.upsert(innsendtUtbetaling)
            queries.utbetaling.setValgteTilsagnFraInnsending(utbetaling.id, setOf(Tilsagn1.id))

            session.execute(queryOf("savepoint erstatt_valgte_tilsagn"))
            shouldThrow<Exception> {
                queries.utbetaling.upsert(innsendtUtbetaling.copy(kommentar = "Oppdatert kommentar"))
                queries.utbetaling.setValgteTilsagnFraInnsending(utbetaling.id, setOf(Tilsagn2.id, UUID.randomUUID()))
            }
            session.execute(queryOf("rollback to savepoint erstatt_valgte_tilsagn"))

            queries.utbetaling.getOrError(utbetaling.id).should {
                it.kommentar shouldBe "En kommentar"
                it.innsending.shouldNotBeNull().valgteTilsagn shouldBe setOf(Tilsagn1.id)
            }
        }
    }

    test("sletting av utbetaling sletter valgte tilsagn") {
        database.runAndRollback {
            domain.initialize()
            queries.utbetaling.upsert(innsendtUtbetaling)
            queries.utbetaling.setValgteTilsagnFraInnsending(utbetaling.id, setOf(Tilsagn1.id))

            queries.utbetaling.delete(utbetaling.id)

            val koblinger = session.list(
                queryOf("select count(*) as antall from utbetaling_tilsagn_innsending where utbetaling_id = ?::uuid", utbetaling.id),
            ) { it.long("antall") }
            koblinger shouldBe listOf(0L)
        }
    }

    test("sletting av koblet tilsagn blokkeres") {
        database.runAndRollback {
            domain.initialize()
            queries.utbetaling.upsert(innsendtUtbetaling)
            queries.utbetaling.setValgteTilsagnFraInnsending(utbetaling.id, setOf(Tilsagn1.id))

            session.execute(queryOf("savepoint slett_koblet_tilsagn"))
            shouldThrow<Exception> {
                queries.tilsagn.delete(Tilsagn1.id)
            }
            session.execute(queryOf("rollback to savepoint slett_koblet_tilsagn"))
            queries.utbetaling.getOrError(utbetaling.id).innsending.shouldNotBeNull().valgteTilsagn shouldBe setOf(Tilsagn1.id)
        }
    }

    test("opprett utbetaling som korreksjon") {
        database.runAndRollback {
            domain.initialize()
            queries.utbetaling.upsert(utbetaling)

            val korreksjon = utbetaling.copy(
                id = UUID.randomUUID(),
                korreksjonBegrunnelse = "Fordi",
                korreksjonGjelderUtbetalingId = utbetaling.id,
            )
            queries.utbetaling.upsert(korreksjon)

            queries.utbetaling.getOrError(korreksjon.id).korreksjon shouldBe Utbetaling.Korreksjon(
                gjelderUtbetalingId = utbetaling.id,
                begrunnelse = "Fordi",
            )
        }
    }

    test("set godkjent av arrangør") {
        database.runAndRollback {
            domain.initialize()

            queries.utbetaling.upsert(utbetaling)

            queries.utbetaling.getOrError(utbetaling.id).innsending shouldBe null

            val tidspunkt = LocalDateTime.of(2026, 1, 1, 0, 0, 0)
            queries.utbetaling.setInnsendtAvArrangor(utbetaling.id, tidspunkt)

            queries.utbetaling.getOrError(utbetaling.id).innsending shouldBe Utbetaling.Innsending(
                tidspunkt = tidspunkt,
                valgteTilsagn = emptySet(),
            )
        }
    }

    test("set journalpost id") {
        database.runAndRollback {
            domain.initialize()

            queries.utbetaling.upsert(utbetaling)

            queries.utbetaling.setJournalpostId(utbetaling.id, JournalpostId("123"))

            queries.utbetaling.getOrError(utbetaling.id).journalpostId shouldBe JournalpostId("123")
        }
    }

    context("utbetaling med beregning for månedsverk med fast sats per tiltaksplass") {
        test("upsert and get beregning") {
            database.runAndRollback {
                domain.initialize()

                val deltakelse1Id = UUID.randomUUID()
                val deltakelse2Id = UUID.randomUUID()
                val beregning = UtbetalingBeregningFastSatsPerBenyttetPlassPerManed(
                    input = UtbetalingBeregningFastSatsPerBenyttetPlassPerManed.Input(
                        satser = setOf(SatsPeriode(periode, 20_205.NOK)),
                        stengt = setOf(
                            StengtPeriode(
                                Periode(LocalDate.of(2023, 1, 10), LocalDate.of(2023, 1, 20)),
                                "Ferie",
                            ),
                        ),
                        deltakelser = setOf(
                            DeltakelseDeltakelsesprosentPerioder(
                                deltakelseId = deltakelse1Id,
                                perioder = listOf(
                                    DeltakelsesprosentPeriode(
                                        periode = Periode(LocalDate.of(2023, 1, 1), LocalDate.of(2023, 1, 10)),
                                        deltakelsesprosent = 100.0,
                                    ),
                                    DeltakelsesprosentPeriode(
                                        periode = Periode(LocalDate.of(2023, 1, 10), LocalDate.of(2023, 1, 20)),
                                        deltakelsesprosent = 50.0,
                                    ),
                                    DeltakelsesprosentPeriode(
                                        periode = Periode(LocalDate.of(2023, 1, 20), LocalDate.of(2023, 2, 1)),
                                        deltakelsesprosent = 50.0,
                                    ),
                                ),
                            ),
                            DeltakelseDeltakelsesprosentPerioder(
                                deltakelseId = deltakelse2Id,
                                perioder = listOf(
                                    DeltakelsesprosentPeriode(
                                        periode = Periode(LocalDate.of(2023, 1, 1), LocalDate.of(2023, 2, 1)),
                                        deltakelsesprosent = 100.0,
                                    ),
                                ),
                            ),
                        ),
                    ),
                    output = UtbetalingBeregningFastSatsPerBenyttetPlassPerManed.Output(
                        pris = 100_000.NOK,
                        deltakelser = setOf(
                            UtbetalingBeregningOutputDeltakelse(
                                deltakelse1Id,
                                setOf(
                                    UtbetalingBeregningOutputDeltakelse.BeregnetPeriode(
                                        periode,
                                        1.0,
                                        20_205.NOK,
                                    ),
                                ),
                            ),
                            UtbetalingBeregningOutputDeltakelse(
                                deltakelse2Id,
                                setOf(
                                    UtbetalingBeregningOutputDeltakelse.BeregnetPeriode(
                                        periode,
                                        1.0,
                                        20_205.NOK,
                                    ),
                                ),
                            ),
                        ),
                    ),
                )

                queries.utbetaling.upsert(utbetaling.copy(beregning = beregning))

                queries.utbetaling.getOrError(utbetaling.id).beregning shouldBe beregning
            }
        }

        test("tillater lagring av overlappende deltakelsesperioder") {
            database.runAndRollback {
                domain.initialize()

                val deltakelsePeriode = DeltakelsesprosentPeriode(
                    periode = Periode(LocalDate.of(2023, 1, 1), LocalDate.of(2023, 1, 2)),
                    deltakelsesprosent = 100.0,
                )
                val deltakelse = DeltakelseDeltakelsesprosentPerioder(
                    deltakelseId = UUID.randomUUID(),
                    perioder = listOf(deltakelsePeriode, deltakelsePeriode),
                )
                val beregning = UtbetalingBeregningFastSatsPerBenyttetPlassPerManed(
                    input = UtbetalingBeregningFastSatsPerBenyttetPlassPerManed.Input(
                        satser = setOf(
                            SatsPeriode(
                                Periode.forMonthOf(LocalDate.of(2023, 1, 1)),
                                20_205.NOK,
                            ),
                        ),
                        stengt = emptySet(),
                        deltakelser = setOf(deltakelse),
                    ),
                    output = UtbetalingBeregningFastSatsPerBenyttetPlassPerManed.Output(
                        pris = 0.NOK,
                        deltakelser = emptySet(),
                    ),
                )

                queries.utbetaling.upsert(utbetaling.copy(beregning = beregning))
            }
        }
    }

    context("utbetaling med beregning for månedsverk") {
        test("upsert and get beregning") {
            database.runAndRollback {
                domain.initialize()

                val deltakelse1Id = UUID.randomUUID()
                val deltakelse2Id = UUID.randomUUID()
                val beregning = UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerManed(
                    input = UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerManed.Input(
                        satser = setOf(
                            SatsPeriode(
                                Periode(periode.start, LocalDate.of(2023, 1, 15)),
                                20_205.NOK,
                            ),
                            SatsPeriode(
                                Periode(LocalDate.of(2023, 1, 15), periode.slutt),
                                20_975.NOK,
                            ),
                        ),
                        stengt = setOf(
                            StengtPeriode(
                                Periode(LocalDate.of(2023, 1, 10), LocalDate.of(2023, 1, 20)),
                                "Ferie",
                            ),
                        ),
                        deltakelser = setOf(
                            DeltakelsePeriode(
                                deltakelseId = deltakelse1Id,
                                periode = Periode(LocalDate.of(2023, 1, 1), LocalDate.of(2023, 1, 16)),
                            ),
                            DeltakelsePeriode(
                                deltakelseId = deltakelse2Id,
                                periode = Periode(LocalDate.of(2023, 1, 1), LocalDate.of(2023, 2, 1)),
                            ),
                        ),
                    ),
                    output = UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerManed.Output(
                        pris = 100_000.NOK,
                        deltakelser = setOf(
                            UtbetalingBeregningOutputDeltakelse(
                                deltakelse1Id,
                                setOf(
                                    UtbetalingBeregningOutputDeltakelse.BeregnetPeriode(
                                        periode,
                                        0.5,
                                        20_205.NOK,
                                    ),
                                ),
                            ),
                            UtbetalingBeregningOutputDeltakelse(
                                deltakelse2Id,
                                setOf(
                                    UtbetalingBeregningOutputDeltakelse.BeregnetPeriode(
                                        periode,
                                        1.0,
                                        20_205.NOK,
                                    ),
                                ),
                            ),
                        ),
                    ),
                )

                queries.utbetaling.upsert(utbetaling.copy(beregning = beregning))

                queries.utbetaling.getOrError(utbetaling.id).beregning shouldBe beregning
            }
        }
    }

    context("utbetaling med beregning for ukesverk") {
        test("upsert and get beregning") {
            database.runAndRollback {
                domain.initialize()

                val deltakelse1Id = UUID.randomUUID()
                val deltakelse2Id = UUID.randomUUID()
                val beregning = UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerUke(
                    input = UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerUke.Input(
                        satser = setOf(SatsPeriode(periode, 2999.NOK)),
                        stengt = setOf(
                            StengtPeriode(
                                Periode(LocalDate.of(2023, 1, 10), LocalDate.of(2023, 1, 20)),
                                "Ferie",
                            ),
                        ),
                        deltakelser = setOf(
                            DeltakelsePeriode(
                                deltakelseId = deltakelse1Id,
                                periode = Periode(LocalDate.of(2023, 1, 1), LocalDate.of(2023, 1, 10)),
                            ),
                            DeltakelsePeriode(
                                deltakelseId = deltakelse2Id,
                                periode = Periode(LocalDate.of(2023, 1, 1), LocalDate.of(2023, 2, 1)),
                            ),
                        ),
                    ),
                    output = UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerUke.Output(
                        pris = 5999.NOK,
                        deltakelser = setOf(
                            UtbetalingBeregningOutputDeltakelse(
                                deltakelse1Id,
                                setOf(
                                    UtbetalingBeregningOutputDeltakelse.BeregnetPeriode(
                                        periode,
                                        2.2,
                                        20_205.NOK,
                                    ),
                                ),
                            ),
                            UtbetalingBeregningOutputDeltakelse(
                                deltakelse2Id,
                                setOf(
                                    UtbetalingBeregningOutputDeltakelse.BeregnetPeriode(
                                        periode,
                                        4.2,
                                        20_205.NOK,
                                    ),
                                ),
                            ),
                        ),
                    ),
                )

                queries.utbetaling.upsert(utbetaling.copy(beregning = beregning))

                queries.utbetaling.getOrError(utbetaling.id).beregning shouldBe beregning
            }
        }
    }

    context("utbetaling med beregning for hele ukesverk") {
        test("upsert and get beregning") {
            database.runAndRollback {
                domain.initialize()

                val deltakelse1Id = UUID.randomUUID()
                val deltakelse2Id = UUID.randomUUID()
                val beregning = UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerHeleUke(
                    input = UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerHeleUke.Input(
                        satser = setOf(SatsPeriode(periode, 2999.NOK)),
                        stengt = setOf(
                            StengtPeriode(
                                Periode(LocalDate.of(2023, 1, 10), LocalDate.of(2023, 1, 20)),
                                "Ferie",
                            ),
                        ),
                        deltakelser = setOf(
                            DeltakelsePeriode(
                                deltakelseId = deltakelse1Id,
                                periode = Periode(LocalDate.of(2023, 1, 1), LocalDate.of(2023, 1, 10)),
                            ),
                            DeltakelsePeriode(
                                deltakelseId = deltakelse2Id,
                                periode = Periode(LocalDate.of(2023, 1, 1), LocalDate.of(2023, 2, 1)),
                            ),
                        ),
                    ),
                    output = UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerHeleUke.Output(
                        pris = 5999.NOK,
                        deltakelser = setOf(
                            UtbetalingBeregningOutputDeltakelse(
                                deltakelse1Id,
                                setOf(
                                    UtbetalingBeregningOutputDeltakelse.BeregnetPeriode(
                                        periode,
                                        2.0,
                                        20_205.NOK,
                                    ),
                                ),
                            ),
                            UtbetalingBeregningOutputDeltakelse(
                                deltakelse2Id,
                                setOf(
                                    UtbetalingBeregningOutputDeltakelse.BeregnetPeriode(
                                        periode,
                                        4.0,
                                        20_205.NOK,
                                    ),
                                ),
                            ),
                        ),
                    ),
                )

                queries.utbetaling.upsert(utbetaling.copy(beregning = beregning))

                queries.utbetaling.getOrError(utbetaling.id).beregning shouldBe beregning
            }
        }
    }

    context("utbetaling med beregning for pris per time oppfølging") {
        test("upsert and get beregning") {
            database.runAndRollback {
                domain.initialize()

                val deltakelse1Id = UUID.randomUUID()
                val deltakelse2Id = UUID.randomUUID()
                val beregning = UtbetalingBeregningAvtaltPrisPerTimeOppfolging(
                    input = UtbetalingBeregningAvtaltPrisPerTimeOppfolging.Input(
                        pris = 1999.NOK,
                        satser = setOf(
                            SatsPeriode(periode, 100.NOK),
                            SatsPeriode(periode, 200.NOK),
                        ),
                        stengt = setOf(
                            StengtPeriode(
                                Periode(LocalDate.of(2023, 1, 10), LocalDate.of(2023, 1, 20)),
                                "Ferie",
                            ),
                        ),
                        deltakelser = setOf(
                            DeltakelsePeriode(
                                deltakelseId = deltakelse1Id,
                                periode = Periode(LocalDate.of(2023, 1, 1), LocalDate.of(2023, 1, 10)),
                            ),
                            DeltakelsePeriode(
                                deltakelseId = deltakelse2Id,
                                periode = Periode(LocalDate.of(2023, 1, 1), LocalDate.of(2023, 2, 1)),
                            ),
                        ),
                    ),
                    output = UtbetalingBeregningAvtaltPrisPerTimeOppfolging.Output(
                        pris = 1999.NOK,
                    ),
                )

                queries.utbetaling.upsert(utbetaling.copy(beregning = beregning))

                queries.utbetaling.getOrError(utbetaling.id).beregning shouldBe beregning
            }
        }
    }

    context("Filter for manglende innsendinger") {
        test("Henter kun innsendinger som venter på arrangor") {
            database.runAndRollback {
                domain.initialize()

                val utbetaling1 = utbetaling1.copy(
                    status = UtbetalingStatusType.GENERERT,
                )
                val utbetaling2 = UtbetalingFixtures.utbetaling2.copy(status = UtbetalingStatusType.TIL_BEHANDLING)
                val utbetaling3 = UtbetalingFixtures.utbetaling3.copy(
                    status = UtbetalingStatusType.GENERERT,
                    gjennomforingId = AFT1.id,
                )

                queries.utbetaling.upsert(utbetaling1)
                queries.utbetaling.upsert(utbetaling2)

                queries.utbetaling.getAll().shouldHaveSize(1).should { [first] ->
                    first.id shouldBe utbetaling1.id
                    first.status.type shouldBe Type.VENTER_PA_ARRANGOR
                }

                queries.utbetaling.upsert(utbetaling3)

                queries.utbetaling.getAll().shouldHaveSize(2).should { [first, second] ->
                    first.id shouldBe utbetaling1.id
                    first.status.type shouldBe Type.VENTER_PA_ARRANGOR

                    second.id shouldBe utbetaling3.id
                    second.status.type shouldBe Type.VENTER_PA_ARRANGOR
                }
            }
        }

        test("Utleder kostnadssteder fra tilsagn og ansvarlig enhet") {
            val periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1))

            database.runAndRollback {
                domain.copy(
                    tilsagn = listOf(
                        Tilsagn1.copy(
                            periode = periode,
                            kostnadssted = NavEnhetFixtures.Innlandet.enhetsnummer,
                        ),
                        Tilsagn2.copy(
                            periode = periode,
                            kostnadssted = NavEnhetFixtures.Gjovik.enhetsnummer,
                        ),
                    ),
                ).initialize()

                val utbetalingQueries = UtbetalingQueries(session)

                val utbetaling1 = utbetaling1.copy(
                    status = UtbetalingStatusType.GENERERT,
                    gjennomforingId = AFT1.id,
                    periode = periode,
                )

                utbetalingQueries.upsert(utbetaling1)

                utbetalingQueries.getAll().shouldHaveSize(1).should { [utbetaling] ->
                    utbetaling.kostnadssteder shouldContainExactlyInAnyOrder listOf(
                        KostnadsstedDto(
                            NavEnhetFixtures.Innlandet.navn,
                            NavEnhetFixtures.Innlandet.enhetsnummer,
                        ),
                        KostnadsstedDto(
                            NavEnhetFixtures.Gjovik.navn,
                            NavEnhetFixtures.Gjovik.enhetsnummer,
                        ),
                    )
                }
            }
        }

        test("Innsending uten overlappende tilsagn kan filtreres på ansvarlig enhet") {
            database.runAndRollback {
                domain.initialize()

                val utbetalingQueries = UtbetalingQueries(session)
                val utbetalingUtenOverlappendeTilsagn = utbetaling1.copy(
                    status = UtbetalingStatusType.GENERERT,
                    gjennomforingId = AFT1.id,
                    periode = Periode.forMonthOf(LocalDate.of(2099, 1, 1)),
                )
                utbetalingQueries.upsert(utbetalingUtenOverlappendeTilsagn)

                val filteredByInnlandet = utbetalingQueries.getAll(
                    navEnheter = listOf(NavEnhetFixtures.Innlandet.enhetsnummer),
                )
                filteredByInnlandet.shouldHaveSize(1).should { [utbetaling] ->
                    utbetaling.id shouldBe utbetalingUtenOverlappendeTilsagn.id
                    utbetaling.kostnadssteder shouldBe listOf(
                        KostnadsstedDto(
                            NavEnhetFixtures.Innlandet.navn,
                            NavEnhetFixtures.Innlandet.enhetsnummer,
                        ),
                    )
                }

                utbetalingQueries.getAll(
                    navEnheter = listOf(NavEnhetFixtures.Gjovik.enhetsnummer),
                ).shouldHaveSize(0)
            }
        }

        test("Ansvarlig enhet som også er tilsagnets kostnadssted gir ikke duplikat") {
            database.runAndRollback {
                domain.copy(
                    tilsagn = listOf(
                        Tilsagn1.copy(kostnadssted = NavEnhetFixtures.Innlandet.enhetsnummer),
                    ),
                ).initialize()

                val utbetalingQueries = UtbetalingQueries(session)
                val utbetalingMedSammeAnsvarligEnhetOgKostnadssted = utbetaling1.copy(
                    status = UtbetalingStatusType.GENERERT,
                    gjennomforingId = AFT1.id,
                    periode = Tilsagn1.periode,
                )
                utbetalingQueries.upsert(utbetalingMedSammeAnsvarligEnhetOgKostnadssted)

                utbetalingQueries.getAll().shouldHaveSize(1).should { [utbetaling] ->
                    utbetaling.kostnadssteder shouldBe listOf(
                        KostnadsstedDto(
                            NavEnhetFixtures.Innlandet.navn,
                            NavEnhetFixtures.Innlandet.enhetsnummer,
                        ),
                    )
                }
            }
        }

        test("Filtrer på tiltakstype") {
            database.runAndRollback {
                domain.initialize()

                val utbetaling1 = utbetaling1.copy(
                    status = UtbetalingStatusType.GENERERT,
                    gjennomforingId = AFT1.id,
                )
                val utbetaling2 = UtbetalingFixtures.utbetaling2.copy(
                    status = UtbetalingStatusType.GENERERT,
                    gjennomforingId = VTA1.id,
                )

                queries.utbetaling.upsert(utbetaling1)
                queries.utbetaling.upsert(utbetaling2)

                queries.utbetaling.getAll(
                    tiltakskoder = listOf(TiltakstypeFixtures.AFT.tiltakskode),
                ).shouldHaveSize(1).should { [first] ->
                    first.id shouldBe utbetaling1.id
                }
            }
        }

        test("Filtrer på kostnadssted") {
            database.runAndRollback {
                domain.initialize()

                val utbetalingQueries = UtbetalingQueries(session)

                val utbetaling1 = utbetaling1.copy(
                    status = UtbetalingStatusType.GENERERT,
                    gjennomforingId = Tilsagn1.gjennomforingId,
                    periode = Tilsagn1.periode,
                )
                val utbetaling2 = UtbetalingFixtures.utbetaling2.copy(
                    status = UtbetalingStatusType.GENERERT,
                    gjennomforingId = Tilsagn2.gjennomforingId,
                    periode = Tilsagn2.periode,
                )

                utbetalingQueries.upsert(utbetaling1)
                utbetalingQueries.upsert(utbetaling2)

                utbetalingQueries.getAll(
                    navEnheter = listOf(NavEnhetFixtures.Gjovik.enhetsnummer),
                ).shouldHaveSize(1).should { [first] ->
                    first.id shouldBe utbetaling2.id
                    first.kostnadssteder shouldContainExactlyInAnyOrder listOf(
                        KostnadsstedDto(
                            NavEnhetFixtures.Gjovik.navn,
                            NavEnhetFixtures.Gjovik.enhetsnummer,
                        ),
                        KostnadsstedDto(
                            NavEnhetFixtures.Innlandet.navn,
                            NavEnhetFixtures.Innlandet.enhetsnummer,
                        ),
                    )
                }
            }
        }
    }

    context("hent utbetalinger for gjennomføring med filter") {
        val venterPaArrangor = utbetaling1.copy(
            status = UtbetalingStatusType.GENERERT,
        )
        val utbetalt = UtbetalingFixtures.utbetaling2.copy(
            status = UtbetalingStatusType.UTBETALT,
        )
        val korrigering = UtbetalingFixtures.utbetaling3.copy(
            gjennomforingId = AFT1.id,
            status = UtbetalingStatusType.TIL_BEHANDLING,
            korreksjonGjelderUtbetalingId = utbetaling1.id,
            korreksjonBegrunnelse = "Fordi",
        )
        val annenGjennomforing = utbetaling.copy(
            gjennomforingId = VTA1.id,
        )

        val utbetalingLinjeTilsagn1 = UtbetalingFixtures.utbetalingLinje1
        val utbetalingLinjeTilsagn2 = UtbetalingFixtures.utbetalingLinje2.copy(
            utbetalingId = utbetalt.id,
            periode = utbetalt.periode,
        )

        val testDomain = domain.copy(
            utbetalinger = listOf(venterPaArrangor, utbetalt, korrigering, annenGjennomforing),
            utbetalingLinjer = listOf(utbetalingLinjeTilsagn1, utbetalingLinjeTilsagn2),
        )

        val ekstraTilsagn = createTilsagn(lopenummer = 3)
        val testDomainMedFlereKostnadssteder = testDomain.copy(
            tilsagn = testDomain.tilsagn + ekstraTilsagn,
            utbetalingLinjer = testDomain.utbetalingLinjer + listOf(
                utbetalingLinjeTilsagn1.copy(
                    id = UUID.randomUUID(),
                    utbetalingId = utbetalt.id,
                    periode = utbetalt.periode,
                    lopenummer = 2,
                    fakturanummer = "${Tilsagn1.bestillingsnummer}-2",
                ),
                utbetalingLinjeTilsagn2.copy(
                    id = UUID.randomUUID(),
                    tilsagnId = ekstraTilsagn.id,
                    lopenummer = 3,
                    fakturanummer = "${ekstraTilsagn.bestillingsnummer}-1",
                ),
            ),
        )

        val forsteSide = Pagination.of(page = 1, size = 10)

        test("filtrerer på gjennomføring og paginerer") {
            database.runAndRollback {
                testDomain.initialize()

                queries.utbetaling.getAllPaginated(
                    gjennomforingId = AFT1.id,
                    pagination = forsteSide,
                ).should {
                    it.totalCount shouldBe 3
                    it.items.map { it.id } shouldContainExactlyInAnyOrder listOf(
                        venterPaArrangor.id,
                        utbetalt.id,
                        korrigering.id,
                    )
                }

                queries.utbetaling.getAllPaginated(
                    gjennomforingId = AFT1.id,
                    pagination = Pagination.of(page = 2, size = 2),
                ).should {
                    it.totalCount shouldBe 3
                    it.items.shouldHaveSize(1)
                }
            }
        }

        test("filtrerer på status") {
            database.runAndRollback {
                testDomain.initialize()

                queries.utbetaling.getAllPaginated(
                    gjennomforingId = AFT1.id,
                    statuser = setOf(Type.VENTER_PA_ARRANGOR),
                    pagination = forsteSide,
                ).items.map { it.id } shouldBe listOf(venterPaArrangor.id)

                queries.utbetaling.getAllPaginated(
                    gjennomforingId = AFT1.id,
                    statuser = setOf(Type.UTBETALT, Type.KLAR_TIL_BEHANDLING),
                    pagination = forsteSide,
                ).items.map { it.id } shouldContainExactlyInAnyOrder listOf(utbetalt.id, korrigering.id)
            }
        }

        test("filtrerer på type") {
            database.runAndRollback {
                testDomain.initialize()

                queries.utbetaling.getAllPaginated(
                    gjennomforingId = AFT1.id,
                    typer = setOf(UtbetalingType.KORRIGERING),
                    pagination = forsteSide,
                ).items.map { it.id } shouldBe listOf(korrigering.id)

                queries.utbetaling.getAllPaginated(
                    gjennomforingId = AFT1.id,
                    typer = setOf(UtbetalingType.INNSENDING),
                    pagination = forsteSide,
                ).items.map { it.id } shouldContainExactlyInAnyOrder listOf(venterPaArrangor.id, utbetalt.id)
            }
        }

        test("filtrerer på kostnadssted") {
            database.runAndRollback {
                testDomain.initialize()

                queries.utbetaling.getAllPaginated(
                    gjennomforingId = AFT1.id,
                    kostnadssteder = setOf(NavEnhetNummer("0502")),
                    pagination = forsteSide,
                ).items.map { it.id } shouldBe listOf(utbetalt.id)

                queries.utbetaling.getAllPaginated(
                    gjennomforingId = AFT1.id,
                    kostnadssteder = setOf(NavEnhetNummer("0400"), NavEnhetNummer("0502")),
                    pagination = forsteSide,
                ).items.map { it.id } shouldContainExactlyInAnyOrder listOf(venterPaArrangor.id, utbetalt.id)
            }
        }

        test("sorterer utbetalinger") {
            database.runAndRollback {
                testDomainMedFlereKostnadssteder.initialize()

                queries.utbetaling.getAllPaginated(
                    gjennomforingId = AFT1.id,
                    sortering = "statusType-ascending",
                    pagination = forsteSide,
                ).items.map { it.id } shouldBe listOf(korrigering.id, utbetalt.id, venterPaArrangor.id)

                queries.utbetaling.getAllPaginated(
                    gjennomforingId = AFT1.id,
                    sortering = "statusType-descending",
                    pagination = forsteSide,
                ).items.map { it.id } shouldBe listOf(venterPaArrangor.id, utbetalt.id, korrigering.id)

                queries.utbetaling.getAllPaginated(
                    gjennomforingId = AFT1.id,
                    sortering = "periodeStart-descending",
                    pagination = forsteSide,
                ).items.first().id shouldBe venterPaArrangor.id

                queries.utbetaling.getAllPaginated(
                    gjennomforingId = AFT1.id,
                    sortering = "belopUtbetalt-descending",
                    pagination = forsteSide,
                ).items.first().id shouldBe utbetalt.id

                queries.utbetaling.getAllPaginated(
                    gjennomforingId = AFT1.id,
                    sortering = "kostnadssteder-ascending",
                    pagination = forsteSide,
                ).items.map { it.id } shouldBe listOf(utbetalt.id, venterPaArrangor.id, korrigering.id)

                queries.utbetaling.getAllPaginated(
                    gjennomforingId = AFT1.id,
                    sortering = "kostnadssteder-descending",
                    pagination = forsteSide,
                ).items.map { it.id } shouldBe listOf(venterPaArrangor.id, utbetalt.id, korrigering.id)
            }
        }

        test("kostnadssteder er alfabetisk sortert og uten duplikater") {
            database.runAndRollback {
                testDomainMedFlereKostnadssteder.initialize()

                val utbetalinger = queries.utbetaling.getAllPaginated(
                    gjennomforingId = AFT1.id,
                    pagination = forsteSide,
                ).items

                utbetalinger.single { it.id == utbetalt.id }.kostnadssteder shouldBe listOf(
                    KostnadsstedDto(navn = "Nav Gjøvik", enhetsnummer = NavEnhetNummer("0502")),
                    KostnadsstedDto(navn = "Nav Innlandet", enhetsnummer = NavEnhetNummer("0400")),
                )
                utbetalinger.single { it.id == korrigering.id }.kostnadssteder shouldBe emptyList()
            }
        }

        test("henter kostnadssteder fra utbetalingslinjer") {
            database.runAndRollback {
                testDomain.initialize()

                queries.utbetaling.getGjennomforingKostnadssteder(AFT1.id) shouldBe listOf(
                    NavEnhetNummer("0400"),
                    NavEnhetNummer("0502"),
                )
                queries.utbetaling.getGjennomforingKostnadssteder(VTA1.id) shouldBe listOf()
            }
        }

        test("summerer utbetalt beløp for filtrerte utbetalinger") {
            database.runAndRollback {
                testDomain.initialize()

                queries.utbetaling.getSumUtbetalt(gjennomforingId = AFT1.id) shouldBe listOf(
                    UtbetalingSum(belop = 150, valuta = Valuta.NOK),
                )
                queries.utbetaling.getSumUtbetalt(
                    gjennomforingId = AFT1.id,
                    typer = setOf(UtbetalingType.KORRIGERING),
                ) shouldBe listOf(
                    UtbetalingSum(belop = 0, valuta = Valuta.NOK),
                )
            }
        }
    }

    context("mapping i view_utbetaling_dto") {
        val pagination = Pagination.of(page = 1, size = 10)

        test("mapper utbetalingsstatus til statustype") {
            database.runAndRollback {
                domain.initialize()

                val forventedeStatuser = mapOf(
                    UtbetalingStatusType.GENERERT to Type.VENTER_PA_ARRANGOR,
                    UtbetalingStatusType.TIL_BEHANDLING to Type.KLAR_TIL_BEHANDLING,
                    UtbetalingStatusType.TIL_GODKJENNING to Type.TIL_GODKJENNING,
                    UtbetalingStatusType.RETURNERT to Type.RETURNERT,
                    UtbetalingStatusType.FERDIG_BEHANDLET to Type.OVERFORT_TIL_UTBETALING,
                    UtbetalingStatusType.DELVIS_UTBETALT to Type.DELVIS_UTBETALT,
                    UtbetalingStatusType.UTBETALT to Type.UTBETALT,
                    UtbetalingStatusType.TIL_AVBRYTELSE to Type.TIL_AVBRYTELSE,
                    UtbetalingStatusType.AVBRUTT to Type.AVBRUTT_AV_ARRANGOR,
                )
                forventedeStatuser.keys shouldBe UtbetalingStatusType.entries.toSet()

                forventedeStatuser.forEach { [status, forventet] ->
                    queries.utbetaling.upsert(utbetaling.copy(status = status))

                    queries.utbetaling.getDtoOrError(utbetaling.id).status.type shouldBe forventet
                    queries.utbetaling.getAllPaginated(pagination = pagination).items.single().status.type shouldBe forventet

                    if (status == UtbetalingStatusType.GENERERT) {
                        queries.utbetaling.getAll().single().status.type shouldBe Type.VENTER_PA_ARRANGOR
                    }
                }
            }
        }

        test("SQL og Kotlin mapper tilskuddstype og korreksjon til samme utbetalingstype") {
            database.runAndRollback {
                domain.copy(utbetalinger = listOf(utbetaling1)).initialize()

                val forventedeTyper = mapOf(
                    Tilskuddstype.TILTAK_DRIFTSTILSKUDD to UtbetalingType.INNSENDING,
                    Tilskuddstype.TILTAK_INVESTERINGER to UtbetalingType.INVESTERING,
                    Tilskuddstype.TILTAK_OPPLAERING_TILSKUDD to UtbetalingType.INNSENDING,
                )
                forventedeTyper.keys shouldBe Tilskuddstype.entries.toSet()

                forventedeTyper.forEach { [tilskuddstype, forventetType] ->
                    listOf(
                        null to forventetType,
                        utbetaling1.id to UtbetalingType.KORRIGERING,
                    ).forEach { [korreksjonId, forventet] ->
                        queries.utbetaling.upsert(
                            utbetaling.copy(
                                tilskuddstype = tilskuddstype,
                                korreksjonGjelderUtbetalingId = korreksjonId,
                                korreksjonBegrunnelse = if (korreksjonId != null) "Korrigering" else null,
                            ),
                        )

                        queries.utbetaling.getDtoOrError(utbetaling.id).type shouldBe forventet.toDto()
                        queries.utbetaling.getAllPaginated(pagination = pagination)
                            .items.single { it.id == utbetaling.id }.type shouldBe forventet.toDto()
                        UtbetalingType.from(korreksjonId, tilskuddstype) shouldBe forventet
                    }
                }
            }
        }

        test("utbetalt beløp følger samme ferdigstatus i SQL og Kotlin") {
            database.runAndRollback {
                domain.copy(
                    utbetalinger = listOf(utbetaling1),
                    utbetalingLinjer = listOf(UtbetalingFixtures.utbetalingLinje1, UtbetalingFixtures.utbetalingLinje2),
                ).initialize()

                val forventedeBelop = mapOf(
                    UtbetalingStatusType.GENERERT to null,
                    UtbetalingStatusType.TIL_BEHANDLING to null,
                    UtbetalingStatusType.TIL_GODKJENNING to null,
                    UtbetalingStatusType.RETURNERT to null,
                    UtbetalingStatusType.FERDIG_BEHANDLET to 350.NOK,
                    UtbetalingStatusType.DELVIS_UTBETALT to 350.NOK,
                    UtbetalingStatusType.UTBETALT to 350.NOK,
                    UtbetalingStatusType.TIL_AVBRYTELSE to null,
                    UtbetalingStatusType.AVBRUTT to null,
                )
                forventedeBelop.keys shouldBe UtbetalingStatusType.entries.toSet()

                forventedeBelop.forEach { [status, forventet] ->
                    queries.utbetaling.upsert(utbetaling1.copy(status = status))

                    queries.utbetaling.getDtoOrError(utbetaling1.id).utbetalt shouldBe forventet
                    queries.utbetaling.getOrError(utbetaling1.id).erFerdigBehandlet() shouldBe (forventet != null)
                }
            }
        }

        test("generert utbetaling med blokkeringer er blokkert for innsending") {
            database.runAndRollback {
                domain.initialize()

                queries.utbetaling.upsert(utbetaling)
                queries.utbetaling.setBlokkeringer(utbetaling.id, setOf(Utbetaling.Blokkering.MANGLER_TILSAGN))

                queries.utbetaling.getDtoOrError(utbetaling.id).status.type shouldBe Type.BLOKKERT_FOR_INNSENDING
                queries.utbetaling.getAllPaginated(pagination = pagination)
                    .items.single().status.type shouldBe Type.BLOKKERT_FOR_INNSENDING
                queries.utbetaling.getAll().single().status.type shouldBe Type.BLOKKERT_FOR_INNSENDING
            }
        }

        test("avbrutt utbetaling med godkjent avbrytelse er avbrutt av Nav") {
            database.runAndRollback {
                domain.initialize()

                val avbrytelse = Totrinnskontroll.opprett(
                    id = UUID.randomUUID(),
                    entityId = utbetaling.id,
                    type = TotrinnskontrollType.UTBETALING_AVBRYTELSE,
                    behandletAv = NavAnsattFixture.MikkeMus.navIdent,
                )
                queries.totrinnskontroll.upsert(avbrytelse)
                queries.utbetaling.upsert(
                    utbetaling.copy(
                        status = UtbetalingStatusType.AVBRUTT,
                        avbrytelse = UtbetalingTilstandsendringDbo(avbrytelse.id, UtbetalingStatusType.GENERERT),
                    ),
                )

                queries.utbetaling.getDtoOrError(utbetaling.id).status.type shouldBe Type.AVBRUTT_AV_ARRANGOR
                queries.utbetaling.getAllPaginated(pagination = pagination)
                    .items.single().status.type shouldBe Type.AVBRUTT_AV_ARRANGOR

                queries.totrinnskontroll.upsert(
                    avbrytelse.godkjenn(NavAnsattFixture.DonaldDuck.navIdent).shouldBeRight(),
                )

                queries.utbetaling.getDtoOrError(utbetaling.id).status.type shouldBe Type.AVBRUTT_AV_NAV
                queries.utbetaling.getAllPaginated(pagination = pagination)
                    .items.single().status.type shouldBe Type.AVBRUTT_AV_NAV
            }
        }
    }

    context("utbetaling med beregning for fast sats per avtalt tiltaksplass per måned") {
        test("upsert and get beregning") {
            database.runAndRollback {
                domain.initialize()

                val tilsagnId = Tilsagn1.id
                val beregning = UtbetalingBeregningFastSatsPerAvtaltTiltaksplassPerManed(
                    input = UtbetalingBeregningFastSatsPerAvtaltTiltaksplassPerManed.Input(
                        tilsagn = listOf(
                            UtbetalingBeregningFastSatsPerAvtaltTiltaksplassPerManed.TilsagnInput(
                                tilsagnId = tilsagnId,
                                periode = Tilsagn1.periode,
                                beregnetBelop = 1000.NOK,
                                gjenstaendeBelop = 1000.NOK,
                            ),
                        ),
                    ),
                    output = UtbetalingBeregningFastSatsPerAvtaltTiltaksplassPerManed.Output(
                        pris = 1000.NOK,
                        tilsagnBidrag = listOf(
                            UtbetalingBeregningFastSatsPerAvtaltTiltaksplassPerManed.TilsagnBidrag(
                                tilsagnId = tilsagnId,
                                periode = periode,
                                bidrag = 1000.NOK,
                            ),
                        ),
                    ),
                )

                queries.utbetaling.upsert(utbetaling.copy(beregning = beregning))

                queries.utbetaling.getOrError(utbetaling.id).beregning shouldBe beregning
            }
        }
    }

    test("avbryt utbetaling") {
        database.runAndRollback {
            domain.initialize()

            queries.utbetaling.upsert(utbetaling)
            queries.utbetaling.avbrytUtbetaling(utbetaling.id, "min begrunnelse", Instant.now())

            queries.utbetaling.getOrError(utbetaling.id).status shouldBe UtbetalingStatusType.AVBRUTT
        }
    }
})
