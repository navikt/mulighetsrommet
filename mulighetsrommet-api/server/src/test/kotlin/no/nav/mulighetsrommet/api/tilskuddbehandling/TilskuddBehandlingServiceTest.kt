package no.nav.mulighetsrommet.api.tilskuddbehandling

import arrow.core.nel
import io.kotest.assertions.arrow.core.shouldBeLeft
import io.kotest.assertions.arrow.core.shouldBeRight
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.should
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeTypeOf
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withTimeout
import kotliquery.Session
import kotliquery.queryOf
import no.nav.mulighetsrommet.admin.arrangor.BetalingsinformasjonQuery
import no.nav.mulighetsrommet.admin.totrinnskontroll.TotrinnskontrollDto
import no.nav.mulighetsrommet.api.brukerutbetaling.db.UpsertBrukerUtbetalingDbo
import no.nav.mulighetsrommet.api.contracts.helved.HelVedUtbetaling
import no.nav.mulighetsrommet.api.domain.arrangor.Betalingsinformasjon
import no.nav.mulighetsrommet.api.domain.navansatt.NavAnsattRolle
import no.nav.mulighetsrommet.api.domain.navansatt.Rolle
import no.nav.mulighetsrommet.api.domain.opplaring.Opplaeringtilskudd
import no.nav.mulighetsrommet.api.domain.testing.fixture.AvtaleFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.DeltakerFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavAnsattFixture
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.Totrinnskontroll
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollType
import no.nav.mulighetsrommet.api.fixtures.MulighetsrommetTestDomain
import no.nav.mulighetsrommet.api.fixtures.UtbetalingFixtures
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures
import no.nav.mulighetsrommet.api.tilsagn.model.GyldigTilsagnPeriode
import no.nav.mulighetsrommet.api.tilskuddbehandling.db.TilskuddBehandlingStatus
import no.nav.mulighetsrommet.api.tilskuddbehandling.db.TilskuddMottakerType
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.ArrangorReferanseType
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.TilskuddBehandlingHandling
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.TilskuddBehandlingRequest
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.TilskuddBehandlingStatusAarsak
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.TilskuddVedtakRequest
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.VedtakResultat
import no.nav.mulighetsrommet.api.utbetaling.api.ValutaBelopRequest
import no.nav.mulighetsrommet.database.kotest.extensions.ApiDatabaseTestListener
import no.nav.mulighetsrommet.model.GjennomforingStatusType
import no.nav.mulighetsrommet.model.NavEnhetNummer
import no.nav.mulighetsrommet.model.Periode
import no.nav.mulighetsrommet.model.Tiltakskode
import no.nav.mulighetsrommet.model.Valuta
import no.nav.mulighetsrommet.validation.FieldError
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds

class TilskuddBehandlingServiceTest : FunSpec({
    val database = extension(ApiDatabaseTestListener())

    val ansatt1 = NavAnsattFixture.DonaldDuck.navIdent
    val ansatt2 = NavAnsattFixture.MikkeMus.navIdent

    beforeEach {
        MulighetsrommetTestDomain(
            ansatte = listOf(
                NavAnsattFixture.DonaldDuck.medRoller(
                    setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS)),
                ),
                NavAnsattFixture.MikkeMus.medRoller(
                    setOf(
                        NavAnsattRolle.kontorspesifikk(
                            Rolle.OKONOMI_BESLUTTER_ENKELTPLASS,
                            setOf(NavEnhetNummer("0502")),
                        ),
                    ),
                ),
            ),
            avtaler = listOf(AvtaleFixtures.AFT),
            gjennomforinger = listOf(GjennomforingDboFixtures.AFT1),
            deltakere = listOf(
                DeltakerFixtures.createDeltaker(
                    id = UUID.randomUUID(),
                    gjennomforingId = GjennomforingDboFixtures.AFT1.id,
                ),
            ),
        ).initialize(database.api)
    }

    afterEach {
        database.truncateAll()
    }

    val request = TilskuddBehandlingRequest(
        id = UUID.randomUUID(),
        gjennomforingId = GjennomforingDboFixtures.AFT1.id,
        tilskuddVedtak = listOf(
            TilskuddVedtakRequest(
                id = UUID.randomUUID(),
                tilskuddId = UUID.randomUUID(),
                tilskuddOpplaeringType = Opplaeringtilskudd.Kode.SKOLEPENGER,
                soknadJournalpostId = "12345",
                soknadDato = LocalDate.of(2024, 1, 15),
                soknadBelop = ValutaBelopRequest(
                    belop = 12,
                    valuta = Valuta.SEK,
                ),
                vedtakResultat = VedtakResultat.INNVILGELSE,
                kommentarVedtaksbrev = null,
                utbetalingMottaker = TilskuddMottakerType.ARRANGOR,
                arrangorReferanse = ArrangorReferanseType.KID,
                kidNummer = "116",
                fakturanummer = null,
                brukerUtbetalingType = null,
                belop = 100,
                periodeStart = "2026-01-01",
                periodeSlutt = "2026-07-01",
                kostnadssted = NavEnhetNummer("0502"),
                kommentarIntern = "kommentar intern",
            ),
        ),
    )

    fun createService(
        arrangorBetalingsinformasjon: Betalingsinformasjon? = mockk(relaxed = true),
    ): TilskuddBehandlingService {
        val betalingsinformasjon = mockk<BetalingsinformasjonQuery>()
        coEvery { betalingsinformasjon.execute(any()) } returns arrangorBetalingsinformasjon
        return TilskuddBehandlingService(
            gyldigTilsagnPeriode = GyldigTilsagnPeriode(
                Tiltakskode.entries.associateWith {
                    Periode(LocalDate.of(2025, 1, 1), LocalDate.of(2027, 1, 1))
                },
            ),
            db = database.api,
            journalforVedtaksbrev = mockk(relaxed = true),
            pdf = mockk(relaxed = true),
            journalpostValidator = gyldigJournalpostValidator(),
            personaliaService = mockk(relaxed = true),
            betalingsinformasjon = betalingsinformasjon,
        )
    }

    test("tilskuddsbehandling krever besluttertilgang ved alle tilskuddenes kostnadssteder") {
        val service = createService()
        service.upsert(request, ansatt1).shouldBeRight()

        val (behandling, opprettelse) = requireNotNull(service.getDetaljerDto(request.id, ansatt2))
        service.handlinger(behandling, ansatt2, opprettelse) shouldContain TilskuddBehandlingHandling.GODKJENN

        val tilskudd = behandling.tilskuddVedtak.single()
        val toKostnadssteder = behandling.copy(
            tilskuddVedtak = listOf(
                tilskudd,
                tilskudd.copy(
                    id = UUID.randomUUID(),
                    kostnadssted = tilskudd.kostnadssted.copy(enhetsnummer = NavEnhetNummer("0301")),
                ),
            ),
        )
        service.handlinger(
            toKostnadssteder,
            ansatt2,
            opprettelse,
        ) shouldNotContain TilskuddBehandlingHandling.GODKJENN
    }

    context("synkronisering av vedtak") {
        suspend fun TilskuddBehandlingService.opprettReturnertBehandlingMedToVedtak(): TilskuddVedtakRequest {
            val ekstraVedtak = request.tilskuddVedtak.single().copy(id = UUID.randomUUID(), tilskuddId = UUID.randomUUID())
            upsert(request.copy(tilskuddVedtak = request.tilskuddVedtak + ekstraVedtak), ansatt1).shouldBeRight()
            returner(request.id, ansatt2, listOf(TilskuddBehandlingStatusAarsak.ANNET), null).shouldBeRight()
            return ekstraVedtak
        }

        data class KontrollOgHendelser(val kontroll: Totrinnskontroll, val hendelser: Long, val endringer: Long)

        fun hentTotrinnskontrollOgHendelser() = database.api.session {
            val kontroll = queries.totrinnskontroll.getOrError(request.id, TotrinnskontrollType.TILSKUDD_OPPRETTELSE)
            val hendelser = session.single(queryOf("select count(*) as antall from kafka_producer_record")) { it.long("antall") }
            val endringer = session.single(queryOf("select count(*) as antall from endringshistorikk")) { it.long("antall") }
            KontrollOgHendelser(kontroll, requireNotNull(hendelser), requireNotNull(endringer))
        }

        test("identisk innsending avvises uten ny totrinnskontroll, hendelse eller endringslogg") {
            val service = createService()
            service.upsert(request, ansatt1).shouldBeRight()
            val forInnsending = hentTotrinnskontrollOgHendelser()

            shouldThrow<IllegalArgumentException> {
                service.upsert(request, ansatt1)
            }.message shouldBe "Behandlingen må være returnert og tilhøre samme gjennomføring"

            hentTotrinnskontrollOgHendelser() shouldBe forInnsending
        }

        test("returnert behandling kan sendes inn med færre vedtak") {
            val service = createService()
            val ekstraVedtak = service.opprettReturnertBehandlingMedToVedtak()

            service.upsert(request, ansatt1).shouldBeRight()

            database.api.session {
                val (tilskuddVedtak, status) = requireNotNull(queries.tilskuddBehandling.get(request.id))
                tilskuddVedtak.map { it.id } shouldBe listOf(request.tilskuddVedtak.single().id)
                status.type shouldBe TilskuddBehandlingStatus.TIL_GODKJENNING
                session.single(queryOf("select id from tilskudd where id = ?::uuid", ekstraVedtak.tilskuddId)) { it.uuid("id") } shouldBe null
            }
        }

        test("avviser tom liste uten å endre returnert behandling") {
            val service = createService()
            service.upsert(request, ansatt1).shouldBeRight()
            service.returner(request.id, ansatt2, listOf(TilskuddBehandlingStatusAarsak.ANNET), null).shouldBeRight()

            service.upsert(request.copy(tilskuddVedtak = emptyList()), ansatt1).shouldBeLeft() shouldBe
                listOf(FieldError("/tilskuddVedtak", "Du må legge til minst ett vedtak"))

            database.api.session {
                queries.tilskuddBehandling.get(request.id)?.status?.type shouldBe TilskuddBehandlingStatus.RETURNERT
                queries.tilskuddBehandling.get(request.id)?.tilskuddVedtak?.size shouldBe 1
            }
        }

        test("saksbehandler ser REDIGER for returnerte behandlinger uavhengig av journalpost-ID") {
            val service = createService()
            fun handlinger() = requireNotNull(service.getDetaljerDto(request.id, ansatt1)).handlinger

            service.upsert(request, ansatt1).shouldBeRight()
            handlinger() shouldNotContain TilskuddBehandlingHandling.REDIGER

            service.returner(request.id, ansatt2, listOf(TilskuddBehandlingStatusAarsak.ANNET), null).shouldBeRight()
            handlinger() shouldContain TilskuddBehandlingHandling.REDIGER

            database.api.transaction { queries.tilskuddBehandling.setJournalpostId(request.id, "123456") }
            handlinger() shouldContain TilskuddBehandlingHandling.REDIGER
        }

        test("journalført behandling avviser innsending uten nye hendelser") {
            val service = createService()
            service.opprettReturnertBehandlingMedToVedtak()
            database.api.transaction { queries.tilskuddBehandling.setJournalpostId(request.id, "123456") }
            val forInnsending = hentTotrinnskontrollOgHendelser()

            shouldThrow<IllegalArgumentException> {
                service.upsert(request, ansatt1)
            }.message shouldBe "En journalført tilskuddsbehandling kan ikke redigeres"

            hentTotrinnskontrollOgHendelser() shouldBe forInnsending
        }

        test("innsending som venter på journalføring avvises når journalposten er lagret") {
            val service = createService()
            service.opprettReturnertBehandlingMedToVedtak()

            val feil = withTimeout(10.seconds) {
                val innsending = async(Dispatchers.IO, start = CoroutineStart.LAZY) {
                    shouldThrow<IllegalArgumentException> { service.upsert(request, ansatt1) }
                }
                database.api.transaction {
                    queries.tilskuddBehandling.setJournalpostId(request.id, "123456")
                    innsending.start()
                    session.awaitBlockedTransaction()
                }
                innsending.await()
            }

            feil.message shouldBe "En journalført tilskuddsbehandling kan ikke redigeres"
            val (status, tilskuddVedtak) = database.api.session { queries.tilskuddBehandling.getOrError(request.id) }
            status.type shouldBe TilskuddBehandlingStatus.RETURNERT
            tilskuddVedtak.map { it.vedtakJournalpostId } shouldBe listOf("123456", "123456")
        }

        test("betalingsreferanse avviser upsert uten nye hendelser eller endringslogg") {
            val service = createService()
            val ekstraVedtak = service.opprettReturnertBehandlingMedToVedtak()
            database.api.transaction {
                queries.utbetaling.upsert(UtbetalingFixtures.utbetaling1)
                queries.tilskuddBehandling.setUtbetalingTilskuddVedtak(ekstraVedtak.id, UtbetalingFixtures.utbetaling1.id)
            }
            val forUpsert = hentTotrinnskontrollOgHendelser()

            shouldThrow<IllegalArgumentException> {
                service.upsert(request, ansatt1)
            }.message shouldBe "Vedtak med tilknyttet utbetaling kan ikke slettes"

            database.api.session {
                queries.tilskuddBehandling.get(request.id)?.status?.type shouldBe TilskuddBehandlingStatus.RETURNERT
                queries.tilskuddBehandling.get(request.id)?.tilskuddVedtak?.size shouldBe 2
                queries.utbetaling.getByTilskuddVedtak(ekstraVedtak.id)?.id shouldBe UtbetalingFixtures.utbetaling1.id
            }
            hentTotrinnskontrollOgHendelser() shouldBe forUpsert
        }

        test("samtidig vedtak i annen behandling hindrer sletting av tilskuddet") {
            val service = createService()
            val ekstraVedtak = service.opprettReturnertBehandlingMedToVedtak()
            val annenRequest = request.copy(
                id = UUID.randomUUID(),
                tilskuddVedtak = listOf(ekstraVedtak.copy(id = UUID.randomUUID())),
            )
            val annenDbo = service.validerRequest(annenRequest, ansatt1).shouldBeRight()

            withTimeout(10.seconds) {
                val innsending = async(Dispatchers.IO, start = CoroutineStart.LAZY) { service.upsert(request, ansatt1) }
                database.api.transaction {
                    queries.tilskuddBehandling.upsert(annenDbo)
                    innsending.start()
                    session.awaitBlockedTransaction()
                }
                innsending.await()
            }.shouldBeRight()

            database.api.session {
                queries.tilskuddBehandling.get(request.id)?.tilskuddVedtak?.map { it.id } shouldBe listOf(request.tilskuddVedtak.single().id)
                queries.tilskuddBehandling.get(annenRequest.id)?.tilskuddVedtak?.map { it.id } shouldBe listOf(annenRequest.tilskuddVedtak.single().id)
                session.single(queryOf("select id from tilskudd where id = ?::uuid", ekstraVedtak.tilskuddId)) { it.uuid("id") } shouldBe ekstraVedtak.tilskuddId
            }
        }

        test("samtidig brukerutbetaling hindrer sletting og ruller tilbake upsert") {
            val service = createService()
            val ekstraVedtak = service.opprettReturnertBehandlingMedToVedtak()

            val feil = withTimeout(10.seconds) {
                val innsending = async(Dispatchers.IO, start = CoroutineStart.LAZY) {
                    shouldThrow<IllegalArgumentException> { service.upsert(request, ansatt1) }
                }
                database.api.transaction {
                    queries.tilskuddBehandling.acquireLockTilskudd(ekstraVedtak.tilskuddId)
                    queries.brukerUtbetaling.insert(
                        UpsertBrukerUtbetalingDbo(
                            id = UUID.randomUUID(),
                            sakId = "SAK-1",
                            belop = 100,
                            transaksjonsDato = LocalDate.of(2026, 1, 1),
                            tilskuddstype = HelVedUtbetaling.Tilskuddstype.SKOLEPENGER,
                            tiltakskode = HelVedUtbetaling.Tiltakskode.ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING,
                            saksbehandler = ansatt1,
                            beslutter = ansatt2,
                            besluttetTidspunkt = Instant.parse("2026-01-01T10:00:00Z"),
                            tilskuddVedtakId = ekstraVedtak.id,
                        ),
                    )
                    innsending.start()
                    session.awaitBlockedTransaction()
                }
                innsending.await()
            }

            feil.message shouldBe "Vedtak med tilknyttet utbetaling kan ikke slettes"
            database.api.session {
                queries.tilskuddBehandling.get(request.id)?.status?.type shouldBe TilskuddBehandlingStatus.RETURNERT
                queries.tilskuddBehandling.get(request.id)?.tilskuddVedtak?.size shouldBe 2
                queries.brukerUtbetaling.getByTilskuddVedtak(ekstraVedtak.id)?.sakId shouldBe "SAK-1"
            }
        }

        test("bare én av to samtidige innsendinger av en returnert behandling lagres") {
            val service = createService()
            service.opprettReturnertBehandlingMedToVedtak()
            val forInnsending = hentTotrinnskontrollOgHendelser()
            val start = CyclicBarrier(2)

            val resultater = withTimeout(10.seconds) {
                List(2) {
                    async(Dispatchers.IO) {
                        start.await(10, TimeUnit.SECONDS)
                        runCatching { service.upsert(request, ansatt1).shouldBeRight() }
                    }
                }.awaitAll()
            }

            resultater.count { it.isSuccess } shouldBe 1
            val feil = resultater.single { it.isFailure }.exceptionOrNull().shouldBeTypeOf<IllegalArgumentException>()
            feil.message shouldBe "Behandlingen må være returnert og tilhøre samme gjennomføring"
            val (tilskuddVedtak, status) = database.api.session { queries.tilskuddBehandling.getOrError(request.id) }
            tilskuddVedtak.single().id shouldBe request.tilskuddVedtak.single().id
            status.type shouldBe TilskuddBehandlingStatus.TIL_GODKJENNING
            val etterInnsending = hentTotrinnskontrollOgHendelser()
            etterInnsending.hendelser - forInnsending.hendelser shouldBe 1L
            etterInnsending.endringer - forInnsending.endringer shouldBe 1L
        }

        test("innsending som venter på radlåsen kan ikke overskrive den første innsendingen") {
            val service = createService()
            val ekstraVedtak = service.opprettReturnertBehandlingMedToVedtak()
            val forste = service.validerRequest(request, ansatt1).shouldBeRight()
            val andre = request.copy(tilskuddVedtak = listOf(ekstraVedtak))

            val feil = withTimeout(10.seconds) {
                val innsending = async(Dispatchers.IO, start = CoroutineStart.LAZY) {
                    shouldThrow<IllegalArgumentException> { service.upsert(andre, ansatt1) }
                }
                database.api.transaction {
                    queries.tilskuddBehandling.upsert(forste)
                    innsending.start()
                    session.awaitBlockedTransaction()
                }
                innsending.await()
            }

            feil.message shouldBe "Behandlingen må være returnert og tilhøre samme gjennomføring"

            val lagret = database.api.session { queries.tilskuddBehandling.getOrError(request.id) }
            lagret.tilskuddVedtak.single().id shouldBe request.tilskuddVedtak.single().id
        }

        test("godkjenning avvises når behandlingen samtidig returneres") {
            val service = createService()
            service.upsert(request, ansatt1).shouldBeRight()

            val resultat = withTimeout(10.seconds) {
                val godkjenning = async(Dispatchers.IO, start = CoroutineStart.LAZY) { service.godkjenn(request.id, ansatt2) }
                database.api.transaction {
                    queries.tilskuddBehandling.setStatus(request.id, TilskuddBehandlingStatus.RETURNERT)
                    godkjenning.start()
                    session.awaitBlockedTransaction()
                }
                godkjenning.await()
            }

            resultat.shouldBeLeft() shouldBe listOf(FieldError.of("Tilskuddsbehandling kan ikke godkjennes fordi det har status Returnert"))
            database.api.session { queries.tilskuddBehandling.getOrError(request.id).status.type } shouldBe TilskuddBehandlingStatus.RETURNERT
        }

        test("retur avvises når behandlingen samtidig godkjennes") {
            val service = createService()
            service.upsert(request, ansatt1).shouldBeRight()

            val resultat = withTimeout(10.seconds) {
                val retur = async(Dispatchers.IO, start = CoroutineStart.LAZY) {
                    service.returner(request.id, ansatt2, listOf(TilskuddBehandlingStatusAarsak.ANNET), null)
                }
                database.api.transaction {
                    queries.tilskuddBehandling.setStatus(request.id, TilskuddBehandlingStatus.FERDIG_BEHANDLET)
                    retur.start()
                    session.awaitBlockedTransaction()
                }
                retur.await()
            }

            resultat.shouldBeLeft() shouldBe listOf(FieldError.of("Tilskuddsbehandling kan ikke returneres fordi det har status Ferdig behandlet"))
            database.api.session { queries.tilskuddBehandling.getOrError(request.id).status.type } shouldBe TilskuddBehandlingStatus.FERDIG_BEHANDLET
        }

        test("samtidig revurdering bruker ikke et vedtak som slettes") {
            val service = createService()
            val ekstraVedtak = service.opprettReturnertBehandlingMedToVedtak()
            val dbo = service.validerRequest(request, ansatt1).shouldBeRight()

            val feil = withTimeout(10.seconds) {
                val revurdering = async(Dispatchers.IO, start = CoroutineStart.LAZY) {
                    shouldThrow<IllegalStateException> { service.revurderingOpphor(ekstraVedtak.id, request.id, ansatt1) }
                }
                database.api.transaction {
                    queries.tilskuddBehandling.upsert(dbo)
                    revurdering.start()
                    session.awaitBlockedTransaction()
                }
                revurdering.await()
            }

            feil.message shouldBe "Fant ikke tilskudd for tilskuddVedtakId=${ekstraVedtak.id} i behandlingId=${request.id}"
            database.api.session {
                queries.tilskuddBehandling.get(request.id)?.tilskuddVedtak?.size shouldBe 1
                session.single(queryOf("select id from tilskudd where id = ?::uuid", ekstraVedtak.tilskuddId)) { it.uuid("id") } shouldBe null
                session.single(queryOf("select count(*) as antall from tilskudd_behandling")) { it.int("antall") } shouldBe 1
            }
        }
    }

    context("validering av journalpost") {
        test("upsert feiler når journalpost ikke er gyldig") {
            val service = createService()

            service.upsert(
                request.copy(tilskuddVedtak = request.tilskuddVedtak.first().copy(soknadJournalpostId = "asdf").nel()),
                ansatt1,
            ).shouldBeLeft().should {
                it shouldHaveSize 1
                it.first().pointer shouldBe "/tilskuddVedtak/0/soknadJournalpostId"
            }
        }
    }

    context("status som sperrer ny økonomi") {
        test("upsert sperres for ikke aktuell enkeltplass med deltaker") {
            val enkeltplass = GjennomforingDboFixtures.EnkelAmo.copy(
                startDato = LocalDate.of(2026, 1, 1),
                sluttDato = LocalDate.of(2026, 12, 31),
                status = GjennomforingStatusType.ENKELTPLASS_IKKE_AKTUELL,
            )
            val deltaker = DeltakerFixtures.createDeltaker(
                id = UUID.randomUUID(),
                gjennomforingId = enkeltplass.id,
            )
            MulighetsrommetTestDomain(
                gjennomforinger = listOf(enkeltplass),
                deltakere = listOf(deltaker),
            ).initialize(database.api)

            createService().upsert(request.copy(gjennomforingId = enkeltplass.id), ansatt1)
                .shouldBeLeft() shouldBe listOf(
                FieldError.of(
                    "Kan ikke opprette tilskuddsbehandling fordi deltakelsen har status IkkeAktuell",
                ),
            )
        }
    }

    context("validering av betalingsinformasjon") {
        test("upsert feiler når utbetaling går til arrangør uten betalingsinformasjon") {
            val service = createService(arrangorBetalingsinformasjon = null)

            service.upsert(request, ansatt1).shouldBeLeft().should {
                it shouldHaveSize 1
                it.first().pointer shouldBe "/tilskuddVedtak/0/utbetalingMottaker"
                it.first().detail shouldBe "Betalingsinformasjon for arrangøren må være registrert"
            }
        }
    }

    context("godkjenn og returner") {
        test("kan ikke godkjenne sin egen behandling") {
            val service = createService()

            service.upsert(request, ansatt1).shouldBeRight()

            service.godkjenn(request.id, ansatt1).shouldBeLeft().shouldHaveSize(1).first().should {
                it.detail shouldBe "Du kan ikke beslutte noe du selv har behandlet"
            }
        }

        test("annen ansatt kan godkjenne behandling") {
            val service = createService()

            service.upsert(request, ansatt1).shouldBeRight()

            service.godkjenn(request.id, ansatt2).shouldBeRight()

            val detaljer = service.getDetaljerDto(request.id, ansatt1)
            detaljer?.behandling?.status?.type shouldBe TilskuddBehandlingStatus.FERDIG_BEHANDLET
        }

        test("happy case returner") {
            val service = createService()

            service.upsert(request, ansatt1).shouldBeRight()

            service.returner(
                request.id,
                ansatt2,
                listOf(TilskuddBehandlingStatusAarsak.FEIL_VEDTAKSRESULTAT, TilskuddBehandlingStatusAarsak.ANNET),
                begrunnelse = "fordi",
            ).shouldBeRight()

            service.getDetaljerDto(
                request.id,
                ansatt1,
            )?.opprettelse.shouldBeTypeOf<TotrinnskontrollDto.Besluttet>() should {
                it.beslutning.utfall shouldBe TotrinnskontrollDto.Utfall.RETURNERT
                it.beslutning.aarsaker shouldBe listOf(
                    TilskuddBehandlingStatusAarsak.FEIL_VEDTAKSRESULTAT.name,
                    TilskuddBehandlingStatusAarsak.ANNET.name,
                )
                it.beslutning.begrunnelse shouldBe "fordi"
                it.beslutning.utfortAv.navn shouldBe "Mikke Mus"
            }
        }
    }
})

private fun Session.awaitBlockedTransaction() {
    val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
    while (System.nanoTime() < deadline) {
        val blocked = single(
            queryOf(
                "select exists(select 1 from pg_locks where not granted and pg_backend_pid() = any(pg_blocking_pids(pid))) as blocked",
            ),
        ) { it.boolean("blocked") } == true
        if (blocked) return
        Thread.yield()
    }
    error("Den konkurrerende transaksjonen ventet ikke på radlåsen")
}
