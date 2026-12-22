package no.nav.mulighetsrommet.api.tilskuddbehandling

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.should
import io.kotest.matchers.shouldBe
import kotliquery.queryOf
import no.nav.mulighetsrommet.api.TransactionalQueryContext
import no.nav.mulighetsrommet.api.brukerutbetaling.db.UpsertBrukerUtbetalingDbo
import no.nav.mulighetsrommet.api.contracts.helved.HelVedUtbetaling
import no.nav.mulighetsrommet.api.domain.opplaring.Opplaeringtilskudd
import no.nav.mulighetsrommet.api.domain.testing.fixture.AvtaleFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavAnsattFixture
import no.nav.mulighetsrommet.api.fixtures.MulighetsrommetTestDomain
import no.nav.mulighetsrommet.api.fixtures.UtbetalingFixtures
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures
import no.nav.mulighetsrommet.api.tilskuddbehandling.db.BrukerUtbetalingType
import no.nav.mulighetsrommet.api.tilskuddbehandling.db.TilskuddBehandlingStatus
import no.nav.mulighetsrommet.api.tilskuddbehandling.db.TilskuddBehandlingType
import no.nav.mulighetsrommet.api.tilskuddbehandling.db.TilskuddVedtak
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.ArrangorReferanse
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.TilskuddBehandling
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.TilskuddMottaker
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.VedtakResultat
import no.nav.mulighetsrommet.database.kotest.extensions.ApiDatabaseTestListener
import no.nav.mulighetsrommet.model.Fakturanummer
import no.nav.mulighetsrommet.model.JournalpostId
import no.nav.mulighetsrommet.model.Kid
import no.nav.mulighetsrommet.model.NavEnhetNummer
import no.nav.mulighetsrommet.model.Periode
import no.nav.mulighetsrommet.model.Valuta
import no.nav.mulighetsrommet.model.ValutaBelop
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

class TilskuddBehandlingQueriesTest : FunSpec({
    val database = extension(ApiDatabaseTestListener())

    val domain = MulighetsrommetTestDomain(
        avtaler = listOf(AvtaleFixtures.AFT),
        gjennomforinger = listOf(GjennomforingDboFixtures.AFT1),
    )

    val behandling = TilskuddBehandling(
        id = UUID.randomUUID(),
        gjennomforingId = GjennomforingDboFixtures.AFT1.id,
        tilskudd = listOf(
            TilskuddVedtak(
                id = UUID.randomUUID(),
                tilskuddId = UUID.randomUUID(),
                tilskuddOpplaeringType = Opplaeringtilskudd.Kode.SKOLEPENGER,
                soknadBelop = ValutaBelop(
                    belop = 100,
                    valuta = Valuta.SEK,
                ),
                utbetalingBelop = ValutaBelop(
                    belop = 100,
                    valuta = Valuta.NOK,
                ),
                vedtakResultat = VedtakResultat.INNVILGELSE,
                kommentarVedtaksbrev = "k1",
                utbetalingMottaker = TilskuddMottaker.Bruker(utbetalingType = BrukerUtbetalingType.REFUSJON),
                soknadJournalpostId = JournalpostId("123"),
                soknadDato = LocalDate.of(2024, 1, 15),
                periode = Periode(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 7, 1)),
                kostnadssted = NavEnhetNummer("0502"),
                kommentarIntern = "kommentar intern 1",
            ),
            TilskuddVedtak(
                id = UUID.randomUUID(),
                tilskuddId = UUID.randomUUID(),
                tilskuddOpplaeringType = Opplaeringtilskudd.Kode.EKSAMENSGEBYR,
                soknadBelop = ValutaBelop(
                    belop = 1000,
                    valuta = Valuta.NOK,
                ),
                utbetalingBelop = ValutaBelop(
                    belop = 200,
                    valuta = Valuta.NOK,
                ),
                vedtakResultat = VedtakResultat.INNVILGELSE,
                kommentarVedtaksbrev = "k2",
                utbetalingMottaker = TilskuddMottaker.Arrangor(referanse = ArrangorReferanse.Kid(Kid.parseOrThrow("116"))),
                soknadJournalpostId = JournalpostId("123"),
                soknadDato = LocalDate.of(2024, 1, 15),
                periode = Periode(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 7, 1)),
                kostnadssted = NavEnhetNummer("0502"),
                kommentarIntern = "kommentar intern 2",
            ),
            TilskuddVedtak(
                id = UUID.randomUUID(),
                tilskuddId = UUID.randomUUID(),
                tilskuddOpplaeringType = Opplaeringtilskudd.Kode.INTEGRERT_BOTILBUD,
                soknadBelop = ValutaBelop(
                    belop = 1000,
                    valuta = Valuta.NOK,
                ),
                utbetalingBelop = null,
                vedtakResultat = VedtakResultat.AVSLAG,
                kommentarVedtaksbrev = "k2",
                utbetalingMottaker = TilskuddMottaker.Arrangor(referanse = ArrangorReferanse.Kid(Kid.parseOrThrow("116"))),
                soknadJournalpostId = JournalpostId("123"),
                soknadDato = LocalDate.of(2024, 1, 15),
                periode = Periode(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 7, 1)),
                kostnadssted = NavEnhetNummer("0502"),
                kommentarIntern = "kommentar intern 3",
            ),
        ),
        status = TilskuddBehandlingStatus.TIL_GODKJENNING,
        type = TilskuddBehandlingType.REGISTRERING,
        behandlendeEnhet = NavEnhetNummer("0502"),
    )

    context("insert and get") {
        test("insert og get returnerer tilskuddvedtak med fakturanummer som arrangørreferanse") {
            database.runAndRollback {
                domain.initialize()
                val mottaker = TilskuddMottaker.Arrangor(ArrangorReferanse.Fakturanummer(Fakturanummer.parseOrThrow("123456")))
                val vedtak = behandling.tilskudd[1].copy(utbetalingMottaker = mottaker)
                val behandlingMedReferanse = behandling.copy(tilskudd = listOf(vedtak))

                queries.tilskuddBehandling.upsert(behandlingMedReferanse)

                val (id, utbetalingMottaker) = requireNotNull(queries.tilskuddBehandling.get(behandlingMedReferanse.id))
                    .tilskuddVedtak.single()

                id shouldBe vedtak.id
                utbetalingMottaker shouldBe mottaker
            }
        }

        test("insert og get returnerer tilskuddvedtak med KID som arrangørreferanse") {
            database.runAndRollback {
                domain.initialize()
                val mottaker = TilskuddMottaker.Arrangor(ArrangorReferanse.Kid(Kid.parseOrThrow("116")))
                val vedtak = behandling.tilskudd[1].copy(utbetalingMottaker = mottaker)
                val behandlingMedReferanse = behandling.copy(tilskudd = listOf(vedtak))

                queries.tilskuddBehandling.upsert(behandlingMedReferanse)

                val (id, utbetalingMottaker) = requireNotNull(queries.tilskuddBehandling.get(behandlingMedReferanse.id))
                    .tilskuddVedtak.single()

                id shouldBe vedtak.id
                utbetalingMottaker shouldBe mottaker
            }
        }

        test("insert og get returnerer tilskuddvedtak med null KID som arrangørreferanse") {
            database.runAndRollback {
                domain.initialize()
                val mottaker = TilskuddMottaker.Arrangor(ArrangorReferanse.Kid(null))
                val vedtak = behandling.tilskudd[1].copy(utbetalingMottaker = mottaker)
                val behandlingMedReferanse = behandling.copy(tilskudd = listOf(vedtak))

                queries.tilskuddBehandling.upsert(behandlingMedReferanse)

                val (id, utbetalingMottaker) = requireNotNull(queries.tilskuddBehandling.get(behandlingMedReferanse.id))
                    .tilskuddVedtak.single()

                id shouldBe vedtak.id
                utbetalingMottaker shouldBe mottaker
            }
        }

        test("insert og get returnerer behandling med tilskudd") {
            database.runAndRollback {
                domain.initialize()

                queries.tilskuddBehandling.upsert(behandling)

                queries.tilskuddBehandling.get(behandling.id) should {
                    requireNotNull(it)
                    it.id shouldBe behandling.id
                    it.gjennomforingId shouldBe GjennomforingDboFixtures.AFT1.id

                    it.tilskuddVedtak.size shouldBe 3
                    val vedtakById = it.tilskuddVedtak.associateBy { vedtak -> vedtak.id }
                    vedtakById[behandling.tilskudd[0].id] should { v ->
                        requireNotNull(v)
                        v.id shouldBe behandling.tilskudd[0].id
                        v.tilskuddId shouldBe behandling.tilskudd[0].tilskuddId
                        v.tilskuddOpplaeringType shouldBe Opplaeringtilskudd.Kode.SKOLEPENGER
                        v.soknadBelop.belop shouldBe 100
                        v.soknadBelop.valuta shouldBe Valuta.SEK
                        v.vedtakResultat.type shouldBe VedtakResultat.INNVILGELSE
                        v.kommentarVedtaksbrev shouldBe "k1"
                        v.utbetalingMottaker shouldBe TilskuddMottaker.Bruker(utbetalingType = BrukerUtbetalingType.REFUSJON)
                        v.utbetalingBelop?.valuta shouldBe Valuta.NOK
                        v.utbetalingBelop?.belop shouldBe 100
                        v.soknadJournalpostId shouldBe behandling.tilskudd[0].soknadJournalpostId
                        v.soknadDato shouldBe behandling.tilskudd[0].soknadDato
                        v.periode shouldBe behandling.tilskudd[0].periode
                        v.kostnadssted.enhetsnummer shouldBe behandling.tilskudd[0].kostnadssted
                        v.kommentarIntern shouldBe behandling.tilskudd[0].kommentarIntern
                    }
                    vedtakById[behandling.tilskudd[1].id] should { v ->
                        requireNotNull(v)
                        v.id shouldBe behandling.tilskudd[1].id
                        v.tilskuddId shouldBe behandling.tilskudd[1].tilskuddId
                        v.tilskuddOpplaeringType shouldBe Opplaeringtilskudd.Kode.EKSAMENSGEBYR
                        v.soknadBelop.belop shouldBe 1000
                        v.soknadBelop.valuta shouldBe Valuta.NOK
                        v.vedtakResultat.type shouldBe VedtakResultat.INNVILGELSE
                        v.kommentarVedtaksbrev shouldBe "k2"
                        v.utbetalingMottaker shouldBe TilskuddMottaker.Arrangor(referanse = ArrangorReferanse.Kid(Kid.parseOrThrow("116")))
                        v.utbetalingBelop?.belop shouldBe 200
                        v.utbetalingBelop?.valuta shouldBe Valuta.NOK
                        v.soknadJournalpostId shouldBe behandling.tilskudd[1].soknadJournalpostId
                        v.soknadDato shouldBe behandling.tilskudd[1].soknadDato
                        v.periode shouldBe behandling.tilskudd[1].periode
                        v.kostnadssted.enhetsnummer shouldBe behandling.tilskudd[1].kostnadssted
                        v.kommentarIntern shouldBe behandling.tilskudd[1].kommentarIntern
                    }
                    vedtakById[behandling.tilskudd[2].id] should { v ->
                        requireNotNull(v)
                        v.id shouldBe behandling.tilskudd[2].id
                        v.tilskuddId shouldBe behandling.tilskudd[2].tilskuddId
                        v.tilskuddOpplaeringType shouldBe Opplaeringtilskudd.Kode.INTEGRERT_BOTILBUD
                        v.utbetalingBelop shouldBe null
                        v.vedtakResultat.type shouldBe VedtakResultat.AVSLAG
                        v.soknadJournalpostId shouldBe behandling.tilskudd[2].soknadJournalpostId
                        v.soknadDato shouldBe behandling.tilskudd[2].soknadDato
                        v.periode shouldBe behandling.tilskudd[2].periode
                        v.kostnadssted.enhetsnummer shouldBe behandling.tilskudd[2].kostnadssted
                        v.kommentarIntern shouldBe behandling.tilskudd[2].kommentarIntern
                    }
                }
            }
        }

        test("getByGjennomforingId grupperer behandlinger og vedtak") {
            database.runAndRollback {
                domain.initialize()
                val otherVedtak = behandling.tilskudd.first().copy(
                    id = UUID.randomUUID(),
                    tilskuddId = UUID.randomUUID(),
                )
                val otherBehandling = behandling.copy(
                    id = UUID.randomUUID(),
                    tilskudd = listOf(otherVedtak),
                )
                queries.tilskuddBehandling.upsert(behandling)
                queries.tilskuddBehandling.upsert(otherBehandling)

                val result = queries.tilskuddBehandling.getByGjennomforingId(GjennomforingDboFixtures.AFT1.id)
                    .groupBy { it.id }

                result.keys shouldBe setOf(behandling.id, otherBehandling.id)
                result.getValue(behandling.id).map { it.tilskuddVedtakId }.toSet() shouldBe behandling.tilskudd.map { it.id }.toSet()
                result.getValue(otherBehandling.id).map { it.tilskuddVedtakId }.toSet() shouldBe setOf(otherVedtak.id)
                queries.tilskuddBehandling.get(UUID.randomUUID()) shouldBe null
            }
        }

        test("behandling uten vedtak gir feil ved henting") {
            database.runAndRollback {
                domain.initialize()
                val noVedtakBehandling = behandling.copy(id = UUID.randomUUID(), tilskudd = emptyList())
                insertBehandlingUtenVedtak(noVedtakBehandling)

                shouldThrow<IllegalArgumentException> {
                    queries.tilskuddBehandling.get(noVedtakBehandling.id)
                }.message shouldBe "Tilskuddsbehandling med id ${noVedtakBehandling.id} mangler vedtak"
            }
        }

        test("getByGjennomforingId viser bare tilskuddsbehandlinger med vedtak") {
            database.runAndRollback {
                domain.initialize()
                queries.tilskuddBehandling.upsert(behandling)
                val noVedtakBehandling = behandling.copy(id = UUID.randomUUID(), tilskudd = emptyList())
                insertBehandlingUtenVedtak(noVedtakBehandling)

                val result =
                    queries.tilskuddBehandling.getByGjennomforingId(GjennomforingDboFixtures.AFT1.id)

                result.map { it.id }.toSet() shouldBe setOf(behandling.id)

                queries.tilskuddBehandling.getByGjennomforingId(UUID.randomUUID()) shouldBe emptyList()
            }
        }
    }

    test("utbetaling_id kan settes") {
        database.runAndRollback {
            domain.initialize()

            val tilskudd = behandling.tilskudd[0]
            queries.tilskuddBehandling.upsert(behandling)
            queries.utbetaling.upsert(UtbetalingFixtures.utbetaling1)

            queries.tilskuddBehandling.setUtbetalingTilskuddVedtak(tilskudd.id, UtbetalingFixtures.utbetaling1.id)

            queries.utbetaling.getByTilskuddVedtak(tilskudd.id) should {
                it!!.id shouldBe UtbetalingFixtures.utbetaling1.id
            }
        }
    }

    context("synkronisering av vedtak") {
        beforeEach { domain.initialize(database.api) }
        afterEach { database.truncateAll() }

        test("sletter utelatt vedtak og tilskudd uten gjenværende vedtak") {
            database.api.session { queries.tilskuddBehandling.upsert(behandling.copy(status = TilskuddBehandlingStatus.RETURNERT)) }
            val beholdt = behandling.tilskudd.first()
            database.api.session { queries.tilskuddBehandling.upsert(behandling.copy(tilskudd = listOf(beholdt))) }

            database.api.session {
                val (tilskuddVedtak, status) = requireNotNull(queries.tilskuddBehandling.get(behandling.id))
                tilskuddVedtak.map { it.id } shouldBe listOf(beholdt.id)
                status.type shouldBe TilskuddBehandlingStatus.TIL_GODKJENNING
                session.list(queryOf("select id from tilskudd")) { it.uuid("id") } shouldBe listOf(beholdt.tilskuddId)
                session.list(queryOf("select id from tilskudd_vedtak")) { it.uuid("id") } shouldBe listOf(beholdt.id)
            }
        }

        test("beholder tilskudd med innvilget vedtak i en annen behandling") {
            val tidligereVedtak = behandling.tilskudd.last().copy(id = UUID.randomUUID(), vedtakResultat = VedtakResultat.INNVILGELSE)
            val tidligereBehandling = behandling.copy(
                id = UUID.randomUUID(),
                status = TilskuddBehandlingStatus.FERDIG_BEHANDLET,
                tilskudd = listOf(tidligereVedtak),
            )
            database.api.transaction {
                queries.tilskuddBehandling.upsert(tidligereBehandling)
                queries.tilskuddBehandling.setJournalpostId(tidligereBehandling.id, "123456")
                queries.tilskuddBehandling.upsert(behandling.copy(status = TilskuddBehandlingStatus.RETURNERT))
            }
            database.api.session { queries.tilskuddBehandling.upsert(behandling.copy(tilskudd = listOf(behandling.tilskudd.first()))) }

            database.api.session {
                queries.tilskuddBehandling.get(tidligereBehandling.id)?.tilskuddVedtak?.map { it.id } shouldBe listOf(tidligereVedtak.id)
                session.list(queryOf("select id from tilskudd")) { it.uuid("id") }.toSet() shouldBe
                    setOf(behandling.tilskudd.first().tilskuddId, tidligereVedtak.tilskuddId)
            }
        }

        test("kan ikke endre et annet vedtak når ett vedtak i en returnert behandling er journalført") {
            val [forste, andre, siste] = behandling.tilskudd
            val innsendteVedtak = listOf(forste.copy(kommentarIntern = "Endret"), andre, siste)
            database.api.transaction {
                queries.tilskuddBehandling.upsert(behandling.copy(status = TilskuddBehandlingStatus.RETURNERT))
                session.execute(queryOf("update tilskudd_vedtak set vedtak_journalpost_id = ? where id = ?::uuid", "123456", siste.id))
            }

            shouldThrow<IllegalArgumentException> {
                database.api.session { queries.tilskuddBehandling.upsert(behandling.copy(tilskudd = innsendteVedtak)) }
            }.message shouldBe "En journalført tilskuddsbehandling kan ikke redigeres"

            database.api.session {
                val (tilskuddVedtak, status) = queries.tilskuddBehandling.getOrError(behandling.id)
                status.type shouldBe TilskuddBehandlingStatus.RETURNERT
                tilskuddVedtak.map { it.id }.toSet() shouldBe setOf(forste.id, andre.id, siste.id)
                tilskuddVedtak.single { it.id == forste.id }.kommentarIntern shouldBe "kommentar intern 1"
                tilskuddVedtak.single { it.id == siste.id }.vedtakJournalpostId shouldBe "123456"
            }
        }

        test("kan ikke legge til et vedtak når ett vedtak i en returnert behandling er journalført") {
            val [forste, andre, siste] = behandling.tilskudd
            val nyttVedtak = forste.copy(id = UUID.randomUUID(), tilskuddId = UUID.randomUUID())
            val innsendteVedtak = behandling.tilskudd + nyttVedtak
            database.api.transaction {
                queries.tilskuddBehandling.upsert(behandling.copy(status = TilskuddBehandlingStatus.RETURNERT))
                session.execute(queryOf("update tilskudd_vedtak set vedtak_journalpost_id = ? where id = ?::uuid", "123456", siste.id))
            }

            shouldThrow<IllegalArgumentException> {
                database.api.session { queries.tilskuddBehandling.upsert(behandling.copy(tilskudd = innsendteVedtak)) }
            }.message shouldBe "En journalført tilskuddsbehandling kan ikke redigeres"

            database.api.session {
                val (tilskuddVedtak, status) = queries.tilskuddBehandling.getOrError(behandling.id)
                status.type shouldBe TilskuddBehandlingStatus.RETURNERT
                tilskuddVedtak.map { it.id }.toSet() shouldBe setOf(forste.id, andre.id, siste.id)
                tilskuddVedtak.single { it.id == forste.id }.kommentarIntern shouldBe "kommentar intern 1"
                tilskuddVedtak.single { it.id == siste.id }.vedtakJournalpostId shouldBe "123456"
                session.single(queryOf("select id from tilskudd where id = ?::uuid", nyttVedtak.tilskuddId)) { it.uuid("id") } shouldBe null
            }
        }

        test("kan ikke slette det journalførte vedtaket når ett vedtak i en returnert behandling er journalført") {
            val [forste, andre, siste] = behandling.tilskudd
            val innsendteVedtak = listOf(forste, andre)
            database.api.transaction {
                queries.tilskuddBehandling.upsert(behandling.copy(status = TilskuddBehandlingStatus.RETURNERT))
                session.execute(queryOf("update tilskudd_vedtak set vedtak_journalpost_id = ? where id = ?::uuid", "123456", siste.id))
            }

            shouldThrow<IllegalArgumentException> {
                database.api.session { queries.tilskuddBehandling.upsert(behandling.copy(tilskudd = innsendteVedtak)) }
            }.message shouldBe "En journalført tilskuddsbehandling kan ikke redigeres"

            database.api.session {
                val (tilskuddVedtak, status) = queries.tilskuddBehandling.getOrError(behandling.id)
                status.type shouldBe TilskuddBehandlingStatus.RETURNERT
                tilskuddVedtak.map { it.id }.toSet() shouldBe setOf(forste.id, andre.id, siste.id)
                tilskuddVedtak.single { it.id == forste.id }.kommentarIntern shouldBe "kommentar intern 1"
                tilskuddVedtak.single { it.id == siste.id }.vedtakJournalpostId shouldBe "123456"
            }
        }

        test("kan ikke slette et annet vedtak når ett vedtak i en returnert behandling er journalført") {
            val [forste, andre, siste] = behandling.tilskudd
            val innsendteVedtak = listOf(andre, siste)
            database.api.transaction {
                queries.tilskuddBehandling.upsert(behandling.copy(status = TilskuddBehandlingStatus.RETURNERT))
                session.execute(queryOf("update tilskudd_vedtak set vedtak_journalpost_id = ? where id = ?::uuid", "123456", siste.id))
            }

            shouldThrow<IllegalArgumentException> {
                database.api.session { queries.tilskuddBehandling.upsert(behandling.copy(tilskudd = innsendteVedtak)) }
            }.message shouldBe "En journalført tilskuddsbehandling kan ikke redigeres"

            database.api.session {
                val (tilskuddVedtak, status) = queries.tilskuddBehandling.getOrError(behandling.id)
                status.type shouldBe TilskuddBehandlingStatus.RETURNERT
                tilskuddVedtak.map { it.id }.toSet() shouldBe setOf(forste.id, andre.id, siste.id)
                tilskuddVedtak.single { it.id == forste.id }.kommentarIntern shouldBe "kommentar intern 1"
                tilskuddVedtak.single { it.id == siste.id }.vedtakJournalpostId shouldBe "123456"
            }
        }

        test("avviser identisk innsending når lagret status er TIL_GODKJENNING") {
            val lagret = behandling.copy(status = TilskuddBehandlingStatus.TIL_GODKJENNING)
            val vedtak = behandling.tilskudd.first()
            database.api.session { queries.tilskuddBehandling.upsert(lagret) }

            shouldThrow<IllegalArgumentException> {
                database.api.session { queries.tilskuddBehandling.upsert(lagret) }
            }.message shouldBe "Behandlingen må være returnert og tilhøre samme gjennomføring"

            val (tilskuddVedtak, status) = database.api.session { queries.tilskuddBehandling.getOrError(behandling.id) }
            status.type shouldBe TilskuddBehandlingStatus.TIL_GODKJENNING
            tilskuddVedtak.size shouldBe 3
            tilskuddVedtak.single { it.id == vedtak.id }.utbetalingBelop?.belop shouldBe 100
        }

        test("avviser endret beløp når lagret status er TIL_GODKJENNING") {
            val lagret = behandling.copy(status = TilskuddBehandlingStatus.TIL_GODKJENNING)
            val vedtak = behandling.tilskudd.first()
            val endret = vedtak.copy(utbetalingBelop = ValutaBelop(500, Valuta.NOK))
            val innsendt = behandling.copy(tilskudd = listOf(endret) + behandling.tilskudd.drop(1))
            database.api.session { queries.tilskuddBehandling.upsert(lagret) }

            shouldThrow<IllegalArgumentException> {
                database.api.session { queries.tilskuddBehandling.upsert(innsendt) }
            }.message shouldBe "Behandlingen må være returnert og tilhøre samme gjennomføring"

            val (tilskuddVedtak, status) = database.api.session { queries.tilskuddBehandling.getOrError(behandling.id) }
            status.type shouldBe TilskuddBehandlingStatus.TIL_GODKJENNING
            tilskuddVedtak.size shouldBe 3
            tilskuddVedtak.single { it.id == vedtak.id }.utbetalingBelop?.belop shouldBe 100
        }

        test("avviser nytt vedtak når lagret status er TIL_GODKJENNING") {
            val lagret = behandling.copy(status = TilskuddBehandlingStatus.TIL_GODKJENNING)
            val vedtak = behandling.tilskudd.first()
            val nytt = vedtak.copy(id = UUID.randomUUID(), tilskuddId = UUID.randomUUID())
            val innsendt = behandling.copy(tilskudd = behandling.tilskudd + nytt)
            database.api.session { queries.tilskuddBehandling.upsert(lagret) }

            shouldThrow<IllegalArgumentException> {
                database.api.session { queries.tilskuddBehandling.upsert(innsendt) }
            }.message shouldBe "Behandlingen må være returnert og tilhøre samme gjennomføring"

            val (tilskuddVedtak, status) = database.api.session { queries.tilskuddBehandling.getOrError(behandling.id) }
            status.type shouldBe TilskuddBehandlingStatus.TIL_GODKJENNING
            tilskuddVedtak.size shouldBe 3
            tilskuddVedtak.single { it.id == vedtak.id }.utbetalingBelop?.belop shouldBe 100
        }

        test("avviser sletting av vedtak når lagret status er TIL_GODKJENNING") {
            val lagret = behandling.copy(status = TilskuddBehandlingStatus.TIL_GODKJENNING)
            val vedtak = behandling.tilskudd.first()
            val innsendt = behandling.copy(tilskudd = listOf(vedtak))
            database.api.session { queries.tilskuddBehandling.upsert(lagret) }

            shouldThrow<IllegalArgumentException> {
                database.api.session { queries.tilskuddBehandling.upsert(innsendt) }
            }.message shouldBe "Behandlingen må være returnert og tilhøre samme gjennomføring"

            val (tilskuddVedtak, status) = database.api.session { queries.tilskuddBehandling.getOrError(behandling.id) }
            status.type shouldBe TilskuddBehandlingStatus.TIL_GODKJENNING
            tilskuddVedtak.size shouldBe 3
            tilskuddVedtak.single { it.id == vedtak.id }.utbetalingBelop?.belop shouldBe 100
        }

        test("avviser innsendt status RETURNERT når lagret status er TIL_GODKJENNING") {
            val lagret = behandling.copy(status = TilskuddBehandlingStatus.TIL_GODKJENNING)
            val vedtak = behandling.tilskudd.first()
            val innsendt = behandling.copy(status = TilskuddBehandlingStatus.RETURNERT)
            database.api.session { queries.tilskuddBehandling.upsert(lagret) }

            shouldThrow<IllegalArgumentException> {
                database.api.session { queries.tilskuddBehandling.upsert(innsendt) }
            }.message shouldBe "Behandlingen må være returnert og tilhøre samme gjennomføring"

            val (tilskuddVedtak, status) = database.api.session { queries.tilskuddBehandling.getOrError(behandling.id) }
            status.type shouldBe TilskuddBehandlingStatus.TIL_GODKJENNING
            tilskuddVedtak.size shouldBe 3
            tilskuddVedtak.single { it.id == vedtak.id }.utbetalingBelop?.belop shouldBe 100
        }

        test("avviser identisk innsending når lagret status er FERDIG_BEHANDLET") {
            val lagret = behandling.copy(status = TilskuddBehandlingStatus.FERDIG_BEHANDLET)
            val vedtak = behandling.tilskudd.first()
            database.api.session { queries.tilskuddBehandling.upsert(lagret) }

            shouldThrow<IllegalArgumentException> {
                database.api.session { queries.tilskuddBehandling.upsert(lagret) }
            }.message shouldBe "Behandlingen må være returnert og tilhøre samme gjennomføring"

            val (tilskuddVedtak, status) = database.api.session { queries.tilskuddBehandling.getOrError(behandling.id) }
            status.type shouldBe TilskuddBehandlingStatus.FERDIG_BEHANDLET
            tilskuddVedtak.size shouldBe 3
            tilskuddVedtak.single { it.id == vedtak.id }.utbetalingBelop?.belop shouldBe 100
        }

        test("avviser endret beløp når lagret status er FERDIG_BEHANDLET") {
            val lagret = behandling.copy(status = TilskuddBehandlingStatus.FERDIG_BEHANDLET)
            val vedtak = behandling.tilskudd.first()
            val endret = vedtak.copy(utbetalingBelop = ValutaBelop(500, Valuta.NOK))
            val innsendt = behandling.copy(tilskudd = listOf(endret) + behandling.tilskudd.drop(1))
            database.api.session { queries.tilskuddBehandling.upsert(lagret) }

            shouldThrow<IllegalArgumentException> {
                database.api.session { queries.tilskuddBehandling.upsert(innsendt) }
            }.message shouldBe "Behandlingen må være returnert og tilhøre samme gjennomføring"

            val (tilskuddVedtak, status) = database.api.session { queries.tilskuddBehandling.getOrError(behandling.id) }
            status.type shouldBe TilskuddBehandlingStatus.FERDIG_BEHANDLET
            tilskuddVedtak.size shouldBe 3
            tilskuddVedtak.single { it.id == vedtak.id }.utbetalingBelop?.belop shouldBe 100
        }

        test("avviser nytt vedtak når lagret status er FERDIG_BEHANDLET") {
            val lagret = behandling.copy(status = TilskuddBehandlingStatus.FERDIG_BEHANDLET)
            val vedtak = behandling.tilskudd.first()
            val nytt = vedtak.copy(id = UUID.randomUUID(), tilskuddId = UUID.randomUUID())
            val innsendt = behandling.copy(tilskudd = behandling.tilskudd + nytt)
            database.api.session { queries.tilskuddBehandling.upsert(lagret) }

            shouldThrow<IllegalArgumentException> {
                database.api.session { queries.tilskuddBehandling.upsert(innsendt) }
            }.message shouldBe "Behandlingen må være returnert og tilhøre samme gjennomføring"

            val (tilskuddVedtak, status) = database.api.session { queries.tilskuddBehandling.getOrError(behandling.id) }
            status.type shouldBe TilskuddBehandlingStatus.FERDIG_BEHANDLET
            tilskuddVedtak.size shouldBe 3
            tilskuddVedtak.single { it.id == vedtak.id }.utbetalingBelop?.belop shouldBe 100
        }

        test("avviser sletting av vedtak når lagret status er FERDIG_BEHANDLET") {
            val lagret = behandling.copy(status = TilskuddBehandlingStatus.FERDIG_BEHANDLET)
            val vedtak = behandling.tilskudd.first()
            val innsendt = behandling.copy(tilskudd = listOf(vedtak))
            database.api.session { queries.tilskuddBehandling.upsert(lagret) }

            shouldThrow<IllegalArgumentException> {
                database.api.session { queries.tilskuddBehandling.upsert(innsendt) }
            }.message shouldBe "Behandlingen må være returnert og tilhøre samme gjennomføring"

            val (tilskuddVedtak, status) = database.api.session { queries.tilskuddBehandling.getOrError(behandling.id) }
            status.type shouldBe TilskuddBehandlingStatus.FERDIG_BEHANDLET
            tilskuddVedtak.size shouldBe 3
            tilskuddVedtak.single { it.id == vedtak.id }.utbetalingBelop?.belop shouldBe 100
        }

        test("avviser innsendt status RETURNERT når lagret status er FERDIG_BEHANDLET") {
            val lagret = behandling.copy(status = TilskuddBehandlingStatus.FERDIG_BEHANDLET)
            val vedtak = behandling.tilskudd.first()
            val innsendt = behandling.copy(status = TilskuddBehandlingStatus.RETURNERT)
            database.api.session { queries.tilskuddBehandling.upsert(lagret) }

            shouldThrow<IllegalArgumentException> {
                database.api.session { queries.tilskuddBehandling.upsert(innsendt) }
            }.message shouldBe "Behandlingen må være returnert og tilhøre samme gjennomføring"

            val (tilskuddVedtak, status) = database.api.session { queries.tilskuddBehandling.getOrError(behandling.id) }
            status.type shouldBe TilskuddBehandlingStatus.FERDIG_BEHANDLET
            tilskuddVedtak.size shouldBe 3
            tilskuddVedtak.single { it.id == vedtak.id }.utbetalingBelop?.belop shouldBe 100
        }

        test("avviser tom vedtaksliste uten å opprette behandling") {
            shouldThrow<IllegalArgumentException> {
                database.api.session { queries.tilskuddBehandling.upsert(behandling.copy(tilskudd = emptyList())) }
            }
            database.api.session { queries.tilskuddBehandling.get(behandling.id) } shouldBe null
        }

        test("tom vedtaksliste kan ikke slette alle vedtak i en returnert behandling") {
            database.api.session { queries.tilskuddBehandling.upsert(behandling.copy(status = TilskuddBehandlingStatus.RETURNERT)) }

            shouldThrow<IllegalArgumentException> {
                database.api.session { queries.tilskuddBehandling.upsert(behandling.copy(tilskudd = emptyList())) }
            }

            val (tilskuddVedtak, status) = database.api.session { queries.tilskuddBehandling.getOrError(behandling.id) }
            status.type shouldBe TilskuddBehandlingStatus.RETURNERT
            tilskuddVedtak.map { it.id }.toSet() shouldBe behandling.tilskudd.map { it.id }.toSet()
        }

        test("avviser vedtak fra annen behandling og ruller tilbake nye tilskudd") {
            database.api.session { queries.tilskuddBehandling.upsert(behandling) }
            val annen = behandling.copy(id = UUID.randomUUID())
            shouldThrow<IllegalArgumentException> {
                database.api.session { queries.tilskuddBehandling.upsert(annen) }
            }.message shouldBe "Vedtaket kan ikke flyttes til en annen behandling eller et annet tilskudd"
            database.api.session {
                queries.tilskuddBehandling.get(annen.id) shouldBe null
                queries.tilskuddBehandling.get(behandling.id)?.tilskuddVedtak?.size shouldBe 3
            }
        }

        test("avviser flytting av vedtak til nytt tilskudd og ruller tilbake oppdateringer") {
            database.api.session { queries.tilskuddBehandling.upsert(behandling.copy(status = TilskuddBehandlingStatus.RETURNERT)) }
            val nyttTilskuddId = UUID.randomUUID()
            val endret = behandling.copy(tilskudd = listOf(behandling.tilskudd.first().copy(tilskuddId = nyttTilskuddId)))
            shouldThrow<IllegalArgumentException> {
                database.api.session { queries.tilskuddBehandling.upsert(endret) }
            }.message shouldBe "Vedtaket kan ikke flyttes til en annen behandling eller et annet tilskudd"
            database.api.session {
                val (tilskuddVedtak, status) = requireNotNull(queries.tilskuddBehandling.get(behandling.id))
                status.type shouldBe TilskuddBehandlingStatus.RETURNERT
                tilskuddVedtak.size shouldBe 3
                session.single(queryOf("select id from tilskudd where id = ?::uuid", nyttTilskuddId)) { it.uuid("id") } shouldBe null
            }
        }

        test("avviser tilskudd fra annen gjennomføring og flytting av behandling") {
            val annenGjennomforing = GjennomforingDboFixtures.AFT1.copy(id = UUID.randomUUID())
            MulighetsrommetTestDomain(gjennomforinger = listOf(annenGjennomforing)).initialize(database.api)
            database.api.session { queries.tilskuddBehandling.upsert(behandling.copy(status = TilskuddBehandlingStatus.RETURNERT)) }
            val annen = behandling.copy(
                id = UUID.randomUUID(),
                gjennomforingId = annenGjennomforing.id,
                tilskudd = listOf(behandling.tilskudd.first().copy(id = UUID.randomUUID())),
            )
            shouldThrow<IllegalArgumentException> {
                database.api.session { queries.tilskuddBehandling.upsert(annen) }
            }.message shouldBe "Tilskuddet tilhører ikke denne gjennomføringen"
            shouldThrow<IllegalArgumentException> {
                database.api.session { queries.tilskuddBehandling.upsert(behandling.copy(gjennomforingId = annenGjennomforing.id)) }
            }.message shouldBe "Behandlingen må være returnert og tilhøre samme gjennomføring"
            database.api.session {
                queries.tilskuddBehandling.get(annen.id) shouldBe null
                queries.tilskuddBehandling.get(behandling.id)?.gjennomforingId shouldBe behandling.gjennomforingId
            }
        }

        test("beholder brukerutbetaling og ruller tilbake ved forsøk på sletting") {
            database.api.transaction {
                queries.tilskuddBehandling.upsert(behandling.copy(status = TilskuddBehandlingStatus.RETURNERT))
                queries.brukerUtbetaling.insert(
                    UpsertBrukerUtbetalingDbo(
                        id = UUID.randomUUID(),
                        sakId = "SAK-1",
                        belop = 100,
                        transaksjonsDato = LocalDate.of(2026, 1, 1),
                        tilskuddstype = HelVedUtbetaling.Tilskuddstype.SKOLEPENGER,
                        tiltakskode = HelVedUtbetaling.Tiltakskode.ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING,
                        saksbehandler = NavAnsattFixture.DonaldDuck.navIdent,
                        beslutter = NavAnsattFixture.MikkeMus.navIdent,
                        besluttetTidspunkt = Instant.parse("2026-01-01T10:00:00Z"),
                        tilskuddVedtakId = behandling.tilskudd.first().id,
                    ),
                )
            }
            shouldThrow<IllegalArgumentException> {
                database.api.session { queries.tilskuddBehandling.upsert(behandling.copy(tilskudd = listOf(behandling.tilskudd.last()))) }
            }.message shouldBe "Vedtak med tilknyttet utbetaling kan ikke slettes"
            database.api.session {
                queries.tilskuddBehandling.get(behandling.id)?.status?.type shouldBe TilskuddBehandlingStatus.RETURNERT
                queries.tilskuddBehandling.get(behandling.id)?.tilskuddVedtak?.size shouldBe 3
                queries.brukerUtbetaling.getByTilskuddVedtak(behandling.tilskudd.first().id)?.sakId shouldBe "SAK-1"
            }
        }

        test("beholder arrangørutbetaling ved forsøk på sletting") {
            database.api.transaction {
                queries.tilskuddBehandling.upsert(behandling.copy(status = TilskuddBehandlingStatus.RETURNERT))
                queries.utbetaling.upsert(UtbetalingFixtures.utbetaling1)
                queries.tilskuddBehandling.setUtbetalingTilskuddVedtak(behandling.tilskudd.first().id, UtbetalingFixtures.utbetaling1.id)
            }
            shouldThrow<IllegalArgumentException> {
                database.api.session { queries.tilskuddBehandling.upsert(behandling.copy(tilskudd = listOf(behandling.tilskudd.last()))) }
            }.message shouldBe "Vedtak med tilknyttet utbetaling kan ikke slettes"
            database.api.session {
                queries.utbetaling.getByTilskuddVedtak(behandling.tilskudd.first().id)?.id shouldBe UtbetalingFixtures.utbetaling1.id
                queries.tilskuddBehandling.get(behandling.id)?.tilskuddVedtak?.size shouldBe 3
            }
        }

        test("nummeret til slettet siste tilskudd kan gjenbrukes") {
            database.api.session { queries.tilskuddBehandling.upsert(behandling.copy(status = TilskuddBehandlingStatus.RETURNERT)) }
            val slettetNummer = database.api.transaction { tilskuddsnummerFor(behandling.tilskudd.last().tilskuddId) }
            database.api.session { queries.tilskuddBehandling.upsert(behandling.copy(tilskudd = behandling.tilskudd.take(2))) }
            val nyttVedtak = behandling.tilskudd.last().copy(id = UUID.randomUUID(), tilskuddId = UUID.randomUUID())
            database.api.session {
                queries.tilskuddBehandling.upsert(behandling.copy(id = UUID.randomUUID(), tilskudd = listOf(nyttVedtak)))
            }
            database.api.transaction { tilskuddsnummerFor(nyttVedtak.tilskuddId) } shouldBe slettetNummer
        }
    }

    test("redigering av returnert behandling beholder tilskuddsnummeret") {
        database.runAndRollback {
            domain.initialize()
            val vedtak = behandling.tilskudd.first()
            queries.tilskuddBehandling.upsert(behandling.copy(status = TilskuddBehandlingStatus.RETURNERT))
            val nummer = tilskuddsnummerFor(vedtak.tilskuddId)

            val endret = vedtak.copy(utbetalingBelop = ValutaBelop(500, Valuta.NOK))
            queries.tilskuddBehandling.upsert(behandling.copy(tilskudd = listOf(endret) + behandling.tilskudd.drop(1)))

            val (tilskuddVedtak, status) = queries.tilskuddBehandling.getOrError(behandling.id)
            status.type shouldBe TilskuddBehandlingStatus.TIL_GODKJENNING
            tilskuddVedtak.single { it.id == vedtak.id }.utbetalingBelop?.belop shouldBe 500
            tilskuddsnummerFor(vedtak.tilskuddId) shouldBe nummer
        }
    }
})

private fun TransactionalQueryContext.insertBehandlingUtenVedtak(behandling: TilskuddBehandling) {
    session.execute(
        queryOf(
            """
                insert into tilskudd_behandling (id, gjennomforing_id, status, type, behandlende_enhet)
                values (?::uuid, ?::uuid, ?, ?, ?)
            """.trimIndent(),
            behandling.id,
            behandling.gjennomforingId,
            behandling.status.name,
            behandling.type.name,
            requireNotNull(behandling.behandlendeEnhet).value,
        ),
    )
}

private fun TransactionalQueryContext.tilskuddsnummerFor(tilskuddId: UUID): String {
    return requireNotNull(
        session.single(queryOf("select tilskuddsnummer from tilskudd where id = ?::uuid", tilskuddId)) {
            it.string("tilskuddsnummer")
        },
    )
}
