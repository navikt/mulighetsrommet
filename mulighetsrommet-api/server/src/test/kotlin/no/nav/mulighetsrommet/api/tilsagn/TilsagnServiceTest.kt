package no.nav.mulighetsrommet.api.tilsagn

import io.kotest.assertions.arrow.core.shouldBeLeft
import io.kotest.assertions.arrow.core.shouldBeRight
import io.kotest.core.spec.style.FunSpec
import io.kotest.data.forAll
import io.kotest.data.row
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.should
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeTypeOf
import io.mockk.clearAllMocks
import io.mockk.mockk
import io.mockk.verify
import kotlinx.serialization.json.Json
import no.nav.mulighetsrommet.admin.aarsakerbegrunnelse.AarsakerOgBegrunnelseRequest
import no.nav.mulighetsrommet.admin.endringshistorikk.EndringshistorikkType
import no.nav.mulighetsrommet.admin.navansatt.service.NavAnsattService
import no.nav.mulighetsrommet.api.ApplicationConfigTest
import no.nav.mulighetsrommet.api.QueryContext
import no.nav.mulighetsrommet.api.domain.avtale.Avtale
import no.nav.mulighetsrommet.api.domain.navansatt.NavAnsattRolle
import no.nav.mulighetsrommet.api.domain.navansatt.Rolle
import no.nav.mulighetsrommet.api.domain.opplaring.OpplaringKategorisering
import no.nav.mulighetsrommet.api.domain.testing.fixture.ArrangorFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.AvtaleFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.DeltakerFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.KurstypeFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavAnsattFixture
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures.Gjovik
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures.Lillehammer
import no.nav.mulighetsrommet.api.domain.testing.fixture.PrismodellFixtures
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollStatus
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollType
import no.nav.mulighetsrommet.api.fixtures.MulighetsrommetTestDomain
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures
import no.nav.mulighetsrommet.api.tilsagn.model.BeregnTilsagnRequest
import no.nav.mulighetsrommet.api.tilsagn.model.GyldigTilsagnPeriode
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningAnnenAvtaltPris
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningAvtaltPrisPerBenyttetPlassPerManed
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningRequest
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningType
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnDeltakerRequest
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnInputLinjeRequest
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnRequest
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnStatus
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnStatusAarsak
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnType
import no.nav.mulighetsrommet.api.tilsagn.model.ValutaBelopRequest
import no.nav.mulighetsrommet.api.utbetaling.db.UtbetalingDbo
import no.nav.mulighetsrommet.api.utbetaling.db.UtbetalingLinjeDbo
import no.nav.mulighetsrommet.api.utbetaling.model.Tilskuddstype
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningFri
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingLinjeStatus
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingStatusType
import no.nav.mulighetsrommet.database.kotest.extensions.ApiDatabaseTestListener
import no.nav.mulighetsrommet.model.GjennomforingStatusType
import no.nav.mulighetsrommet.model.NOK
import no.nav.mulighetsrommet.model.NavIdent
import no.nav.mulighetsrommet.model.Periode
import no.nav.mulighetsrommet.model.Tiltaksadministrasjon
import no.nav.mulighetsrommet.model.Tiltakskode
import no.nav.mulighetsrommet.model.Valuta
import no.nav.mulighetsrommet.model.withValuta
import no.nav.mulighetsrommet.validation.FieldError
import no.nav.tiltak.okonomi.Artskonto
import no.nav.tiltak.okonomi.Bestillingsnummer
import no.nav.tiltak.okonomi.OkonomiBestillingMelding
import no.nav.tiltak.okonomi.OkonomiPart
import no.nav.tiltak.okonomi.Regnskapskonto
import java.time.LocalDate
import java.util.UUID

private val BESTILLING_TOPIC = ApplicationConfigTest.kafka.topics.okonomiBestillingTopic

class TilsagnServiceTest : FunSpec({
    val database = extension(ApiDatabaseTestListener())

    val ansatt1 = NavAnsattFixture.DonaldDuck.navIdent
    val ansatt2 = NavAnsattFixture.MikkeMus.navIdent

    val beregningAnnenAvtaltPris = {
        TilsagnBeregningRequest(
            type = TilsagnBeregningType.ANNEN_AVTALT_PRIS,
            valuta = Valuta.NOK,
            linjer = listOf(
                TilsagnInputLinjeRequest(
                    id = UUID.randomUUID(),
                    beskrivelse = "Beskrivelse",
                    pris = 1500.NOK,
                    antall = 1,
                ),
            ),
            prisbetingelser = null,
        )
    }

    val requestId = UUID.randomUUID()
    val request = TilsagnRequest(
        id = requestId,
        gjennomforingId = GjennomforingDboFixtures.AFT1.id,
        type = TilsagnType.TILSAGN,
        periodeStart = "2025-01-01",
        periodeSlutt = "2025-01-31",
        kostnadssted = Gjovik.enhetsnummer,
        beregning = beregningAnnenAvtaltPris(),
        kommentar = null,
    )

    beforeEach {
        MulighetsrommetTestDomain(
            norgEnheter = listOf(NavEnhetFixtures.Innlandet, Gjovik, Lillehammer),
            ansatte = listOf(NavAnsattFixture.DonaldDuck, NavAnsattFixture.MikkeMus, NavAnsattFixture.FetterAnton),
            arrangorer = listOf(ArrangorFixtures.hovedenhet, ArrangorFixtures.underenhet1),
            avtaler = listOf(AvtaleFixtures.AFT, AvtaleFixtures.ARR),
            gjennomforinger = listOf(
                GjennomforingDboFixtures.AFT1,
                GjennomforingDboFixtures.ArbeidsrettetRehabilitering,
                GjennomforingDboFixtures.EnkelAmo,
            ),
        ) {
            setRoller(
                ansatt1,
                setOf(
                    NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK),
                    NavAnsattRolle.kontorspesifikk(Rolle.OKONOMI_BESLUTTER_GRUPPETILTAK, setOf(Gjovik.enhetsnummer)),
                ),
            )
            setRoller(
                ansatt2,
                setOf(
                    NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK),
                    NavAnsattRolle.kontorspesifikk(Rolle.OKONOMI_BESLUTTER_GRUPPETILTAK, setOf(Gjovik.enhetsnummer)),
                ),
            )
            setRoller(
                NavAnsattFixture.FetterAnton.navIdent,
                setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK)),
            )
        }.initialize(database.api)
    }

    afterEach {
        database.truncateAll()
    }

    val gyldigTilsagnPeriode = Periode(LocalDate.of(2025, 1, 1), LocalDate.of(2028, 1, 1))

    fun createTilsagnService(
        navAnsattService: NavAnsattService = mockk(relaxed = true),
    ): TilsagnService {
        return TilsagnService(
            db = database.api,
            gyldigTilsagnPeriode = GyldigTilsagnPeriode(
                mapOf(
                    Tiltakskode.ARBEIDSFORBEREDENDE_TRENING to gyldigTilsagnPeriode,
                    Tiltakskode.ARBEIDSRETTET_REHABILITERING to gyldigTilsagnPeriode,
                    Tiltakskode.ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING to gyldigTilsagnPeriode,
                    Tiltakskode.NORSKOPPLAERING_GRUNNLEGGENDE_FERDIGHETER_FOV to gyldigTilsagnPeriode,
                ),
            ),
            navAnsattService = navAnsattService,
        )
    }

    context("opprett tilsagn") {
        val service = createTilsagnService()

        forAll(
            row(GjennomforingStatusType.ENKELTPLASS_IKKE_AKTUELL to "Ikke aktuell"),
            row(GjennomforingStatusType.ENKELTPLASS_FEILREGISTRERT to "Feilregistrert"),
        ) { entry: Pair<GjennomforingStatusType, String> ->
            test("oppretter ikke tilsagn for enkeltplass med status ${entry.second}") {
                database.run {
                    queries.gjennomforing.setStatus(
                        id = GjennomforingDboFixtures.EnkelAmo.id,
                        status = entry.first,
                        sluttDato = null,
                        aarsaker = null,
                        forklaring = null,
                    )
                    setRoller(
                        ansatt1,
                        setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS)),
                    )
                }

                service.upsert(
                    request.copy(
                        id = UUID.randomUUID(),
                        gjennomforingId = GjennomforingDboFixtures.EnkelAmo.id,
                    ),
                    ansatt1,
                ) shouldBeLeft TilsagnError.Valideringsfeil(
                    listOf(FieldError.of("Kan ikke opprette tilsagn fordi deltakelsen har status ${entry.second}")),
                )
            }
        }

        test("oppretter tilsagn med riktig periode og totrinnskontroll") {
            service.upsert(request, ansatt1).shouldBeRight().should {
                it.status shouldBe TilsagnStatus.TIL_GODKJENNING
                it.periode shouldBe Periode(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 2, 1))
            }

            database.run {
                queries.totrinnskontroll.getAll(requestId).shouldHaveSize(1).first().should {
                    it.behandling.utfortAv shouldBe ansatt1
                    it.type shouldBe TotrinnskontrollType.TILSAGN_OPPRETTELSE
                }
            }
        }

        test("lagrer prisbetingelser på beregnet tilsagn") {
            val nyePrisbetingelser = "Helt ferske prisbetingelser"
            val beregningInput = TilsagnBeregningRequest(
                type = TilsagnBeregningType.ANNEN_AVTALT_PRIS,
                valuta = Valuta.NOK,
                linjer = listOf(
                    TilsagnInputLinjeRequest(
                        id = UUID.randomUUID(),
                        beskrivelse = "1500",
                        pris = 1500.NOK,
                        antall = 1,
                    ),
                ),
                prisbetingelser = nyePrisbetingelser,
            )
            val gjennomforing = GjennomforingDboFixtures.ArbeidsrettetRehabilitering
            service.upsert(
                request.copy(
                    gjennomforingId = gjennomforing.id,
                    periodeStart = "2025-01-01",
                    periodeSlutt = "2025-02-01",
                    beregning = beregningInput,
                ),
                ansatt1,
            ).shouldBeRight().should {
                it.status shouldBe TilsagnStatus.TIL_GODKJENNING
                it.beregning.input.shouldBeTypeOf<TilsagnBeregningAnnenAvtaltPris.Input>().prisbetingelser shouldBe nyePrisbetingelser
            }
        }

        test("genererer løpenummer og bestillingsnummer") {
            val domain2 = MulighetsrommetTestDomain(
                gjennomforinger = listOf(
                    GjennomforingDboFixtures.AFT1,
                    GjennomforingDboFixtures.AFT1.copy(id = UUID.randomUUID()),
                ),
            ) {
                setRoller(ansatt1, setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK)))
            }.initialize(database.api)

            val tilsagn2 = UUID.randomUUID()
            val tilsagn3 = UUID.randomUUID()

            service.upsert(
                request,
                ansatt1,
            ).shouldBeRight()
            service.upsert(
                request.copy(id = tilsagn2, beregning = beregningAnnenAvtaltPris()),
                ansatt1,
            ).shouldBeRight()
            service.upsert(
                request.copy(
                    id = tilsagn3,
                    gjennomforingId = domain2.gjennomforinger[1].id,
                    beregning = beregningAnnenAvtaltPris(),
                ),
                ansatt1,
            ).shouldBeRight()

            database.run {
                val aft1 = queries.gjennomforing.getGjennomforingOrError(domain2.gjennomforinger[0].id)
                queries.tilsagn.getOrError(requestId).should {
                    it.lopenummer shouldBe 1
                }

                queries.tilsagn.getOrError(tilsagn2).should {
                    it.lopenummer shouldBe 2
                    it.bestilling.bestillingsnummer shouldBe "A-${aft1.lopenummer.value}-2"
                }

                val aft2 = queries.gjennomforing.getGjennomforingOrError(domain2.gjennomforinger[1].id)
                queries.tilsagn.getOrError(tilsagn3).should {
                    it.lopenummer shouldBe 1
                    it.bestilling.bestillingsnummer shouldBe "A-${aft2.lopenummer.value}-1"
                }
            }
        }

        test("tilsagn kan ikke opprettes for deltaker på en annen gjennomføring") {
            val deltaker = DeltakerFixtures.createDeltaker(gjennomforingId = GjennomforingDboFixtures.EnkelAmo.id)
            database.run {
                repository.deltaker.save(deltaker)
            }

            service.upsert(
                request.copy(deltakere = listOf(TilsagnDeltakerRequest(deltakerId = deltaker.id, innholdAnnet = null))),
                ansatt1,
            ) shouldBeLeft TilsagnError.Valideringsfeil(
                listOf(FieldError.of("Deltakerne må tilhøre gjennomføringen", TilsagnRequest::deltakere)),
            )
        }

        test("tilsagn kan ikke flyttes mellom gjennomføringer selv med begge saksbehandlerroller") {
            service.upsert(request, ansatt1).shouldBeRight()

            service.returnerTilsagn(requestId, ansatt2, listOf(TilsagnStatusAarsak.FEIL_BELOP), null).shouldBeRight()

            database.run {
                setRoller(
                    ansatt2,
                    setOf(
                        NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK),
                        NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS),
                    ),
                )
            }

            service.upsert(
                request.copy(gjennomforingId = GjennomforingDboFixtures.EnkelAmo.id),
                ansatt2,
            ) shouldBeLeft TilsagnError.Valideringsfeil(
                listOf(
                    FieldError.of(
                        "Tilsagnet kan ikke flyttes til en annen gjennomføring",
                        TilsagnRequest::gjennomforingId,
                    ),
                ),
            )
        }

        test("tilsagn for tilskudd kan ikke opprettes manuelt") {
            service.upsert(
                request.copy(type = TilsagnType.TILSKUDD_TIL_OPPLAERING),
                ansatt1,
            ) shouldBeLeft TilsagnError.Valideringsfeil(
                listOf(
                    FieldError.of(
                        "Tilskudd til opplæring kan ikke opprettes manuelt",
                        TilsagnRequest::type,
                    ),
                ),
            )
        }
    }

    context("slett tilsagn") {
        val navAnsattService = mockk<NavAnsattService>(relaxed = true)
        val service = createTilsagnService(navAnsattService)

        beforeEach {
            clearAllMocks()
        }

        test("kan ikke slette tilsagn når det er til godkjenning") {
            service.upsert(request, ansatt1)
                .shouldBeRight().status shouldBe TilsagnStatus.TIL_GODKJENNING

            service.slettTilsagn(
                requestId,
                ansatt1,
            ) shouldBeLeft TilsagnError.Valideringsfeil(listOf(FieldError.of("Kan ikke slette tilsagn som er godkjent")))
        }

        test("kan ikke slette tilsagn når det er godkjent") {
            service.upsert(request, ansatt1)
                .shouldBeRight().status shouldBe TilsagnStatus.TIL_GODKJENNING

            service.godkjennTilsagn(
                id = requestId,
                agent = ansatt2,
            ).shouldBeRight().status shouldBe TilsagnStatus.GODKJENT

            service.slettTilsagn(
                requestId,
                ansatt1,
            ) shouldBeLeft TilsagnError.Valideringsfeil(listOf(FieldError.of("Kan ikke slette tilsagn som er godkjent")))
        }

        test("kan slette tilsagn når det er returnert") {
            service.upsert(request, ansatt1)
                .shouldBeRight().status shouldBe TilsagnStatus.TIL_GODKJENNING

            service.returnerTilsagn(
                id = requestId,
                navIdent = ansatt2,
                aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP),
                begrunnelse = null,
            ).shouldBeRight().status shouldBe TilsagnStatus.RETURNERT

            service.slettTilsagn(requestId, ansatt1).shouldBeRight()

            database.run {
                queries.tilsagn.getAll() shouldHaveSize 0
                queries.totrinnskontroll.get(requestId, TotrinnskontrollType.TILSAGN_OPPRETTELSE).shouldBeNull()
                queries.endringshistorikk.getEndringshistorikk(EndringshistorikkType.TILSAGN, requestId).entries.shouldBeEmpty()
            }
        }

        test("kan ikke returnere tilsagn to ganger") {
            service.upsert(request, ansatt1)
                .shouldBeRight().status shouldBe TilsagnStatus.TIL_GODKJENNING

            service.returnerTilsagn(
                id = requestId,
                navIdent = ansatt2,
                aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP),
                begrunnelse = null,
            ).shouldBeRight().status shouldBe TilsagnStatus.RETURNERT

            service.returnerTilsagn(
                id = requestId,
                navIdent = ansatt2,
                aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP),
                begrunnelse = null,
            ) shouldBeLeft TilsagnError.Valideringsfeil(
                listOf(
                    FieldError.of("Tilsagnet kan ikke returneres fordi det har status Returnert"),
                ),
            )
        }

        test("skal sende notifikasjon til behandletAv når besluttetAv sletter tilsagn") {
            service.upsert(request, ansatt1)
                .shouldBeRight().status shouldBe TilsagnStatus.TIL_GODKJENNING

            service.returnerTilsagn(
                id = requestId,
                navIdent = ansatt2,
                aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP),
                begrunnelse = null,
            ).shouldBeRight().status shouldBe TilsagnStatus.RETURNERT

            service.slettTilsagn(requestId, ansatt2).shouldBeRight()
            verify(exactly = 1) { navAnsattService.getNavAnsattByNavIdent(ansatt2) }

            database.run {
                queries.notifications.getAll().size shouldBe 1
            }
        }

        test("skal ikke sende notifikasjon når behandletAv sletter tilsagn") {
            service.upsert(request, ansatt1)
                .shouldBeRight().status shouldBe TilsagnStatus.TIL_GODKJENNING

            service.returnerTilsagn(
                id = requestId,
                navIdent = ansatt2,
                aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP),
                begrunnelse = null,
            ).shouldBeRight().status shouldBe TilsagnStatus.RETURNERT

            service.slettTilsagn(requestId, ansatt1).shouldBeRight()

            verify(exactly = 0) { navAnsattService.getNavAnsattByNavIdent(any()) }
            database.run {
                queries.notifications.getAll().size shouldBe 0
            }
        }
    }

    context("beslutt tilsagn") {
        val service = createTilsagnService()

        test("kan ikke beslutte når ansatt mangler beslutter-rolle") {
            service.upsert(request, ansatt1)
                .shouldBeRight().status shouldBe TilsagnStatus.TIL_GODKJENNING

            database.run {
                setRoller(ansatt1, setOf())
            }

            service.godkjennTilsagn(id = requestId, agent = ansatt1) shouldBeLeft TilsagnError.ManglerTilgang(
                "Du mangler kontorspesifikk tilgang til tilsagnet",
                setOf(Rolle.OKONOMI_BESLUTTER_GRUPPETILTAK),
            )
        }

        test("kan ikke beslutte når ansatt bare har beslutter-rolle ved andre kostnadssteder") {
            service.upsert(request, ansatt1)
                .shouldBeRight().status shouldBe TilsagnStatus.TIL_GODKJENNING

            database.run {
                setRoller(
                    ansatt1,
                    setOf(
                        NavAnsattRolle.kontorspesifikk(
                            Rolle.OKONOMI_BESLUTTER_GRUPPETILTAK,
                            setOf(Lillehammer.enhetsnummer),
                        ),
                    ),
                )
            }

            service.godkjennTilsagn(id = requestId, agent = ansatt1) shouldBeLeft TilsagnError.ManglerTilgang(
                "Du mangler kontorspesifikk tilgang til tilsagnet",
                setOf(Rolle.OKONOMI_BESLUTTER_GRUPPETILTAK),
            )
        }

        test("kan ikke beslutte egne opprettelser") {
            service.upsert(request, ansatt1)
                .shouldBeRight().status shouldBe TilsagnStatus.TIL_GODKJENNING

            service.godkjennTilsagn(
                id = requestId,
                agent = ansatt1,
            ) shouldBeLeft TilsagnError.Valideringsfeil(listOf(FieldError.of("Du kan ikke beslutte noe du selv har behandlet")))
        }

        test("kan ikke beslutte to ganger") {
            service.upsert(request, ansatt1)
                .shouldBeRight().status shouldBe TilsagnStatus.TIL_GODKJENNING

            service.godkjennTilsagn(
                id = requestId,
                agent = ansatt2,
            ).shouldBeRight().status shouldBe TilsagnStatus.GODKJENT

            service.godkjennTilsagn(
                id = requestId,
                agent = ansatt2,
            ) shouldBeLeft TilsagnError.Valideringsfeil(listOf(FieldError.of("Tilsagnet kan ikke godkjennes fordi det har status Godkjent")))
        }

        test("godkjent tilsagn trigger melding til økonomi") {
            service.upsert(request, ansatt1)
                .shouldBeRight().status shouldBe TilsagnStatus.TIL_GODKJENNING

            service.godkjennTilsagn(
                id = requestId,
                agent = ansatt2,
            ).shouldBeRight().status shouldBe TilsagnStatus.GODKJENT

            val value = database.run { queries.kafkaProducerRecord.getRecords(50, listOf(BESTILLING_TOPIC)) }
                .shouldHaveSize(1)
                .first().value
            Json.decodeFromString<OkonomiBestillingMelding>(value.decodeToString())
                .shouldBeTypeOf<OkonomiBestillingMelding.Bestilling>()
                .payload.should {
                    it.behandletAv shouldBe OkonomiPart.NavAnsatt(navIdent = ansatt1)
                    it.besluttetAv shouldBe OkonomiPart.NavAnsatt(navIdent = ansatt2)
                    it.kostnadssted shouldBe request.kostnadssted
                    it.periode shouldBe Periode.fromInclusiveDates(
                        LocalDate.parse(request.periodeStart!!),
                        LocalDate.parse(request.periodeSlutt!!),
                    )
                }
        }

        test("tilsagn per deltaker sender artskonto etter tilsagnsåret") {
            val prismodell = PrismodellFixtures.TilsagnPerDeltaker
            val avtale = AvtaleFixtures.gruppeAmo.copy(
                id = UUID.randomUUID(),
                navn = "Norskopplæring",
                tiltakskode = Tiltakskode.NORSKOPPLAERING_GRUNNLEGGENDE_FERDIGHETER_FOV,
                startDato = LocalDate.of(2026, 1, 1),
                sluttDato = LocalDate.of(2027, 12, 31),
                opplaring = OpplaringKategorisering(kurstype = KurstypeFixtures.norskopplaering.id),
                prisinfo = Avtale.Prisinfo.Egendefinert(listOf(prismodell)),
            )
            val gjennomforing = GjennomforingDboFixtures.GruppeAmo1.copy(
                id = UUID.randomUUID(),
                navn = "Norskopplæring",
                tiltakskode = avtale.tiltakskode,
                avtaleId = avtale.id,
                startDato = LocalDate.of(2026, 1, 1),
                sluttDato = LocalDate.of(2027, 12, 31),
                prismodellId = prismodell.id,
            )
            val deltaker = DeltakerFixtures.createDeltaker(gjennomforingId = gjennomforing.id)
            MulighetsrommetTestDomain(
                avtaler = listOf(avtale),
                prismodeller = listOf(prismodell),
                gjennomforinger = listOf(gjennomforing),
                deltakere = listOf(deltaker),
            ).initialize(database.api)

            val service = createTilsagnService()

            forAll(
                row("2026-12-01", "2026-12-31", Artskonto.NORSKOPPLAERING_GRUNNLEGGENDE_FERDIGHETER_FOV),
                row("2027-01-01", "2027-01-31", Artskonto.ENKELTPLASS_NORSKOPPLAERING_GRUNNLEGGENDE_FERDIGHETER_FOV),
            ) { periodeStart, periodeSlutt, artskonto ->
                val tilsagnRequest = request.copy(
                    id = UUID.randomUUID(),
                    gjennomforingId = gjennomforing.id,
                    periodeStart = periodeStart,
                    periodeSlutt = periodeSlutt,
                    beregning = beregningAnnenAvtaltPris(),
                    deltakere = listOf(TilsagnDeltakerRequest(deltaker.id, null)),
                )
                val tilsagn = service.upsert(tilsagnRequest, Tiltaksadministrasjon).shouldBeRight()
                service.godkjennTilsagn(tilsagn.id, Tiltaksadministrasjon).shouldBeRight()

                val bestillinger = database.run { queries.kafkaProducerRecord.getRecords(50, listOf(BESTILLING_TOPIC)) }
                    .map {
                        Json.decodeFromString<OkonomiBestillingMelding>(it.value.decodeToString())
                            .shouldBeTypeOf<OkonomiBestillingMelding.Bestilling>()
                            .payload
                    }
                    .filter { it.bestillingsnummer == Bestillingsnummer(tilsagn.bestilling.bestillingsnummer) }
                bestillinger.shouldHaveSize(1).single().artskonto shouldBe artskonto
            }
        }

        test("enkeltplass-gjennomføringer benytter artskonto for enkeltplasser i melding til økonomi") {
            val gjennomforing = GjennomforingDboFixtures.EnkelAmo.copy(
                id = UUID.randomUUID(),
                tiltakskode = Tiltakskode.NORSKOPPLAERING_GRUNNLEGGENDE_FERDIGHETER_FOV,
                prismodellId = PrismodellFixtures.TilskuddTilOpplaering.id,
            )
            MulighetsrommetTestDomain(
                prismodeller = listOf(PrismodellFixtures.TilskuddTilOpplaering),
                gjennomforinger = listOf(gjennomforing),
            ).initialize(database.api)

            val tilsagn = request.copy(
                gjennomforingId = gjennomforing.id,
                type = TilsagnType.TILSKUDD_TIL_OPPLAERING,
                beregning = TilsagnBeregningRequest(
                    type = TilsagnBeregningType.FRI,
                    valuta = Valuta.NOK,
                    pris = ValutaBelopRequest(1000, Valuta.NOK),
                ),
            )
            service.upsert(tilsagn, Tiltaksadministrasjon).shouldBeRight()

            service.godkjennTilsagn(requestId, Tiltaksadministrasjon).shouldBeRight()

            val melding = database.run { queries.kafkaProducerRecord.getRecords(50, listOf(BESTILLING_TOPIC)) }
                .shouldHaveSize(1)
                .single()
            val bestilling = Json.decodeFromString<OkonomiBestillingMelding>(melding.value.decodeToString())
                .shouldBeTypeOf<OkonomiBestillingMelding.Bestilling>()
                .payload

            bestilling.artskonto shouldBe Artskonto.ENKELTPLASS_NORSKOPPLAERING_GRUNNLEGGENDE_FERDIGHETER_FOV
            bestilling.regnskapskonto shouldBe Regnskapskonto.TILTAK_OPPLAERING_TILSKUDD
        }

        test("totrinnskontroll blir oppdatert i forbindelse med opprettelse av tilsagn") {
            service.upsert(request, ansatt1)
                .shouldBeRight().status shouldBe TilsagnStatus.TIL_GODKJENNING

            database.run {
                queries.totrinnskontroll.getOrError(requestId, TotrinnskontrollType.TILSAGN_OPPRETTELSE).should {
                    it.status shouldBe TotrinnskontrollStatus.TIL_BEHANDLING
                    it.behandling.utfortAv shouldBe ansatt1
                    it.beslutning.shouldBeNull()
                }
            }

            service.returnerTilsagn(
                id = requestId,
                navIdent = ansatt2,
                aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP),
                begrunnelse = null,
            ).shouldBeRight().status shouldBe TilsagnStatus.RETURNERT

            database.run {
                queries.totrinnskontroll.getOrError(requestId, TotrinnskontrollType.TILSAGN_OPPRETTELSE).should {
                    it.status shouldBe TotrinnskontrollStatus.RETURNERT
                    it.behandling.utfortAv shouldBe ansatt1
                    it.beslutning.shouldNotBeNull().utfortAv shouldBe ansatt2
                }
            }

            service.upsert(request, NavAnsattFixture.FetterAnton.navIdent)
                .shouldBeRight().status shouldBe TilsagnStatus.TIL_GODKJENNING

            database.run {
                queries.totrinnskontroll.getOrError(requestId, TotrinnskontrollType.TILSAGN_OPPRETTELSE).should {
                    it.status shouldBe TotrinnskontrollStatus.TIL_BEHANDLING
                    it.behandling.utfortAv shouldBe NavAnsattFixture.FetterAnton.navIdent
                    it.beslutning.shouldBeNull()
                }
            }

            service.godkjennTilsagn(
                id = requestId,
                agent = ansatt2,
            ).shouldBeRight().status shouldBe TilsagnStatus.GODKJENT

            database.run {
                queries.totrinnskontroll.getOrError(requestId, TotrinnskontrollType.TILSAGN_OPPRETTELSE).should {
                    it.status shouldBe TotrinnskontrollStatus.GODKJENT
                    it.behandling.utfortAv shouldBe NavAnsattFixture.FetterAnton.navIdent
                    it.beslutning.shouldNotBeNull().utfortAv shouldBe ansatt2
                }

                queries.totrinnskontroll.getAll(requestId).shouldHaveSize(2)
            }
        }

        test("løpenummer beholdes når tilsagn blir returnert") {
            val aft1 = database.run { queries.gjennomforing.getGjennomforingOrError(GjennomforingDboFixtures.AFT1.id) }

            service.upsert(request, ansatt1).shouldBeRight().should {
                it.status shouldBe TilsagnStatus.TIL_GODKJENNING
                it.lopenummer shouldBe 1
                it.bestilling.bestillingsnummer shouldBe "A-${aft1.lopenummer.value}-1"
            }

            service.returnerTilsagn(
                id = requestId,
                navIdent = ansatt2,
                aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP),
                begrunnelse = null,
            ).shouldBeRight().status shouldBe TilsagnStatus.RETURNERT

            service.upsert(request, NavAnsattFixture.FetterAnton.navIdent).shouldBeRight().should {
                it.status shouldBe TilsagnStatus.TIL_GODKJENNING
                it.lopenummer shouldBe 1
                it.bestilling.bestillingsnummer shouldBe "A-${aft1.lopenummer.value}-1"
            }
        }

        test("returnere eget tilsagn") {
            val aft1 = database.run { queries.gjennomforing.getGjennomforingOrError(GjennomforingDboFixtures.AFT1.id) }

            service.upsert(request, ansatt1).shouldBeRight().should {
                it.status shouldBe TilsagnStatus.TIL_GODKJENNING
                it.lopenummer shouldBe 1
                it.bestilling.bestillingsnummer shouldBe "A-${aft1.lopenummer.value}-1"
            }

            service.returnerTilsagn(
                id = requestId,
                navIdent = ansatt1,
                aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP),
                begrunnelse = null,
            ).shouldBeRight().status shouldBe TilsagnStatus.RETURNERT
        }

        test("kan ikke returnere tilsagn uten tilgang") {
            database.run { setRoller(ansatt1, setOf()) }

            service.upsert(
                request = request,
                agent = ansatt2,
            ).shouldBeRight().status shouldBe TilsagnStatus.TIL_GODKJENNING

            service.returnerTilsagn(
                id = requestId,
                navIdent = ansatt1,
                aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP),
                begrunnelse = null,
            ) shouldBeLeft TilsagnError.ManglerTilgang(
                "Du kan ikke returnere tilsagnet fordi du mangler tilgang",
                setOf(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK, Rolle.OKONOMI_BESLUTTER_GRUPPETILTAK),
            )
        }

        test("saksbehandler kan returnere tilsagn") {
            database.run {
                setRoller(
                    ansatt1,
                    setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK)),
                )
            }

            service.upsert(
                request = request,
                agent = ansatt2,
            ).shouldBeRight().status shouldBe TilsagnStatus.TIL_GODKJENNING

            service.returnerTilsagn(
                id = requestId,
                navIdent = ansatt1,
                aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP),
                begrunnelse = null,
            ).shouldBeRight().status shouldBe TilsagnStatus.RETURNERT
        }

        test("kan ikke returnere tilsagn med status godkjent") {
            service.upsert(
                request = request,
                agent = ansatt1,
            ).shouldBeRight().status shouldBe TilsagnStatus.TIL_GODKJENNING

            service.godkjennTilsagn(
                id = requestId,
                agent = ansatt2,
            ).shouldBeRight().status shouldBe TilsagnStatus.GODKJENT

            service.returnerTilsagn(
                id = requestId,
                navIdent = ansatt2,
                aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP),
                begrunnelse = null,
            ) shouldBeLeft TilsagnError.Valideringsfeil(
                listOf(FieldError.of("Tilsagnet kan ikke returneres fordi det har status Godkjent")),
            )
        }
    }

    context("annuller tilsagn") {
        val service = createTilsagnService()

        test("totrinnskontroll blir oppdatert ved annullering av tilsagn") {
            service.upsert(request, ansatt1)
                .shouldBeRight().status shouldBe TilsagnStatus.TIL_GODKJENNING

            service.tilAnnulleringRequest(
                id = requestId,
                navIdent = ansatt2,
                request = AarsakerOgBegrunnelseRequest(
                    aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP),
                    begrunnelse = "Velg et annet beløp",
                ),
            ) shouldBeLeft TilsagnError.Valideringsfeil(listOf(FieldError.of("Kan bare annullere godkjente tilsagn")))

            service.godkjennTilsagn(
                id = requestId,
                agent = ansatt2,
            ).shouldBeRight().status shouldBe TilsagnStatus.GODKJENT

            service.tilAnnulleringRequest(
                id = requestId,
                navIdent = ansatt1,
                request = AarsakerOgBegrunnelseRequest(
                    aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP),
                    begrunnelse = "Velg et annet beløp",
                ),
            ).shouldBeRight().status shouldBe TilsagnStatus.TIL_ANNULLERING

            database.run {
                queries.totrinnskontroll.getOrError(requestId, TotrinnskontrollType.TILSAGN_ANNULLERING).should {
                    it.status shouldBe TotrinnskontrollStatus.TIL_BEHANDLING
                    it.behandling.utfortAv shouldBe ansatt1
                    it.beslutning.shouldBeNull()
                    it.behandling.aarsaker shouldBe listOf(TilsagnStatusAarsak.FEIL_BELOP.name)
                    it.behandling.begrunnelse shouldBe "Velg et annet beløp"
                }
            }

            service.godkjennTilsagn(
                id = requestId,
                agent = ansatt2,
            ).shouldBeRight().status shouldBe TilsagnStatus.ANNULLERT

            database.run {
                queries.totrinnskontroll.getOrError(requestId, TotrinnskontrollType.TILSAGN_ANNULLERING).should {
                    it.status shouldBe TotrinnskontrollStatus.GODKJENT
                    it.behandling.utfortAv shouldBe ansatt1
                    it.beslutning.shouldNotBeNull().utfortAv shouldBe ansatt2
                    it.behandling.aarsaker shouldBe listOf(TilsagnStatusAarsak.FEIL_BELOP.name)
                    it.behandling.begrunnelse shouldBe "Velg et annet beløp"
                }
            }
        }

        test("annullering av tilsagn trigger melding til økonomi") {
            service.upsert(request, ansatt1)
                .shouldBeRight().status shouldBe TilsagnStatus.TIL_GODKJENNING

            service.godkjennTilsagn(
                id = requestId,
                agent = ansatt2,
            ).shouldBeRight().status shouldBe TilsagnStatus.GODKJENT

            val value = database.run { queries.kafkaProducerRecord.getRecords(50, listOf(BESTILLING_TOPIC)) }
                .shouldHaveSize(1)
                .first().value
            val bestillingsnummer = Json.decodeFromString<OkonomiBestillingMelding>(value.decodeToString())
                .shouldBeTypeOf<OkonomiBestillingMelding.Bestilling>()
                .payload.bestillingsnummer

            service.tilAnnulleringRequest(
                id = requestId,
                navIdent = ansatt1,
                request = AarsakerOgBegrunnelseRequest(
                    aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP),
                    begrunnelse = "Velg et annet beløp",
                ),
            ).shouldBeRight().status shouldBe TilsagnStatus.TIL_ANNULLERING

            service.godkjennTilsagn(
                id = requestId,
                agent = ansatt2,
            ).shouldBeRight().status shouldBe TilsagnStatus.ANNULLERT

            val value2 = database.run { queries.kafkaProducerRecord.getRecords(50, listOf(BESTILLING_TOPIC)) }
                .shouldHaveSize(2).elementAt(1).value
            Json.decodeFromString<OkonomiBestillingMelding>(value2.decodeToString())
                .shouldBeTypeOf<OkonomiBestillingMelding.Annullering>()
                .payload.should {
                    it.bestillingsnummer shouldBe bestillingsnummer
                    it.behandletAv shouldBe OkonomiPart.NavAnsatt(navIdent = ansatt1)
                    it.besluttetAv shouldBe OkonomiPart.NavAnsatt(navIdent = ansatt2)
                }
        }

        test("kan ikke annullere eget tilsagn") {
            service.upsert(request, ansatt1).shouldBeRight()
            service.godkjennTilsagn(
                id = requestId,
                agent = ansatt2,
            ).shouldBeRight()
            service.tilAnnulleringRequest(
                id = requestId,
                navIdent = ansatt1,
                request = AarsakerOgBegrunnelseRequest(
                    aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP),
                    begrunnelse = "Velg et annet beløp",
                ),
            )
            service.godkjennTilsagn(
                id = requestId,
                agent = ansatt1,
            ) shouldBeLeft TilsagnError.Valideringsfeil(listOf(FieldError.of("Du kan ikke beslutte noe du selv har behandlet")))
            database.run { queries.tilsagn.getOrError(requestId).status shouldBe TilsagnStatus.TIL_ANNULLERING }
        }

        test("kan ikke annullere tilsagn med utbetalinger") {
            service.upsert(request, ansatt1).shouldBeRight()
            service.godkjennTilsagn(
                id = requestId,
                agent = ansatt2,
            ).shouldBeRight()
            service.tilAnnulleringRequest(
                id = requestId,
                navIdent = ansatt1,
                request = AarsakerOgBegrunnelseRequest(
                    aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP),
                    begrunnelse = "Velg et annet beløp",
                ),
            )
            database.run {
                val belop = 10.withValuta(Valuta.NOK)
                val utbetalingId = UUID.randomUUID()
                queries.utbetaling.upsert(
                    UtbetalingDbo(
                        id = utbetalingId,
                        status = UtbetalingStatusType.FERDIG_BEHANDLET,
                        periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
                        gjennomforingId = request.gjennomforingId,
                        valuta = Valuta.NOK,
                        journalpostId = null,
                        beregning = UtbetalingBeregningFri.from(belop),
                        betalingsinformasjon = null,
                        kommentar = null,
                        korreksjonGjelderUtbetalingId = null,
                        korreksjonBegrunnelse = null,
                        tilskuddstype = Tilskuddstype.TILTAK_DRIFTSTILSKUDD,
                        innsendtAvArrangorTidspunkt = null,
                        utbetalesTidligstTidspunkt = null,
                        avbrytelse = null,
                    ),
                )
                queries.utbetalingLinje.upsert(
                    UtbetalingLinjeDbo(
                        id = UUID.randomUUID(),
                        tilsagnId = requestId,
                        utbetalingId = utbetalingId,
                        status = UtbetalingLinjeStatus.OVERFORT_TIL_UTBETALING,
                        pris = belop,
                        gjorOppTilsagn = false,
                        periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
                        lopenummer = 1,
                        fakturanummer = "a-asdf2-3",
                        fakturaStatus = null,
                        fakturaStatusEndretTidspunkt = null,
                    ),
                )
            }
            service.godkjennTilsagn(
                id = requestId,
                agent = ansatt2,
            ) shouldBeLeft TilsagnError.Valideringsfeil(listOf(FieldError.of("Tilsagnet kan ikke annulleres fordi det har blitt brukt i utbetalinger")))
        }

        test("kan annullere tilsagn når eneste utbetalingslinje er avbrutt") {
            service.upsert(request, ansatt1).shouldBeRight()
            service.godkjennTilsagn(
                id = requestId,
                agent = ansatt2,
            ).shouldBeRight()
            service.tilAnnulleringRequest(
                id = requestId,
                navIdent = ansatt1,
                request = AarsakerOgBegrunnelseRequest(
                    aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP),
                    begrunnelse = "Velg et annet beløp",
                ),
            )
            database.run {
                val belop = 10.withValuta(Valuta.NOK)
                val utbetalingId = UUID.randomUUID()
                queries.utbetaling.upsert(
                    UtbetalingDbo(
                        id = utbetalingId,
                        status = UtbetalingStatusType.FERDIG_BEHANDLET,
                        periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
                        gjennomforingId = request.gjennomforingId,
                        valuta = Valuta.NOK,
                        journalpostId = null,
                        beregning = UtbetalingBeregningFri.from(belop),
                        betalingsinformasjon = null,
                        kommentar = null,
                        korreksjonGjelderUtbetalingId = null,
                        korreksjonBegrunnelse = null,
                        tilskuddstype = Tilskuddstype.TILTAK_DRIFTSTILSKUDD,
                        innsendtAvArrangorTidspunkt = null,
                        utbetalesTidligstTidspunkt = null,
                        avbrytelse = null,
                    ),
                )
                queries.utbetalingLinje.upsert(
                    UtbetalingLinjeDbo(
                        id = UUID.randomUUID(),
                        tilsagnId = requestId,
                        utbetalingId = utbetalingId,
                        status = UtbetalingLinjeStatus.AVBRUTT,
                        pris = belop,
                        gjorOppTilsagn = false,
                        periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
                        lopenummer = 1,
                        fakturanummer = "a-asdf2-4",
                        fakturaStatus = null,
                        fakturaStatusEndretTidspunkt = null,
                    ),
                )
            }
            service.godkjennTilsagn(
                id = requestId,
                agent = ansatt2,
            ).shouldBeRight()
            database.run { queries.tilsagn.getOrError(requestId).status shouldBe TilsagnStatus.ANNULLERT }
        }

        test("returnering av tilsagn når tilsagnet har status TIL_ANNULLERING setter annulleringen til RETURNERT og tilsagnet tilbake til godkjent") {
            service.upsert(
                request = request,
                agent = ansatt1,
            ).shouldBeRight().status shouldBe TilsagnStatus.TIL_GODKJENNING

            service.godkjennTilsagn(
                id = requestId,
                agent = ansatt2,
            ).shouldBeRight().status shouldBe TilsagnStatus.GODKJENT

            service.tilAnnulleringRequest(
                id = requestId,
                navIdent = ansatt1,
                request = AarsakerOgBegrunnelseRequest(
                    aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP),
                    begrunnelse = null,
                ),
            ).shouldBeRight().status shouldBe TilsagnStatus.TIL_ANNULLERING

            service.returnerTilsagn(
                id = requestId,
                navIdent = ansatt2,
                aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP),
                begrunnelse = null,
            ).shouldBeRight().status shouldBe TilsagnStatus.GODKJENT

            database.run {
                queries.totrinnskontroll.getOrError(requestId, TotrinnskontrollType.TILSAGN_ANNULLERING).should {
                    it.status shouldBe TotrinnskontrollStatus.RETURNERT
                    it.behandling.utfortAv shouldBe ansatt1
                    it.beslutning.shouldNotBeNull().utfortAv shouldBe ansatt2
                    it.beslutning.shouldNotBeNull().aarsaker shouldBe listOf(TilsagnStatusAarsak.FEIL_BELOP.name)
                }
            }
        }
    }

    context("Gjør opp tilsagn") {
        val service = createTilsagnService()

        test("kan ikke sende tilsagn til oppgjør før det er godkjent") {
            service.upsert(request, ansatt1).shouldBeRight()

            service.tilOppgjorRequest(
                id = requestId,
                navIdent = ansatt1,
                request = AarsakerOgBegrunnelseRequest(aarsaker = emptyList(), begrunnelse = null),
            ) shouldBeLeft TilsagnError.Valideringsfeil(listOf(FieldError.of("Kan bare gjøre opp godkjente tilsagn")))
        }

        test("kan ikke gjøre opp egen") {
            service.upsert(request, ansatt1)
                .shouldBeRight().status shouldBe TilsagnStatus.TIL_GODKJENNING
            service.godkjennTilsagn(
                id = requestId,
                agent = ansatt2,
            ).shouldBeRight().status shouldBe TilsagnStatus.GODKJENT

            service.tilOppgjorRequest(
                id = requestId,
                navIdent = ansatt1,
                request = AarsakerOgBegrunnelseRequest(aarsaker = emptyList(), begrunnelse = null),
            ).shouldBeRight().status shouldBe TilsagnStatus.TIL_OPPGJOR

            service.godkjennTilsagn(
                id = requestId,
                agent = ansatt1,
            ) shouldBeLeft TilsagnError.Valideringsfeil(listOf(FieldError.of("Du kan ikke beslutte noe du selv har behandlet")))

            database.run {
                queries.tilsagn.getOrError(requestId).status shouldBe TilsagnStatus.TIL_OPPGJOR
            }
        }

        test("returnering av tilsagn til oppgjør avvister oppgjøre og setter tilsagnet tilbake til godkjent") {
            service.upsert(request, ansatt1).shouldBeRight().status shouldBe TilsagnStatus.TIL_GODKJENNING

            service.godkjennTilsagn(
                id = requestId,
                agent = ansatt2,
            ).shouldBeRight().status shouldBe TilsagnStatus.GODKJENT

            service.tilOppgjorRequest(
                id = requestId,
                navIdent = ansatt1,
                request = AarsakerOgBegrunnelseRequest(aarsaker = emptyList(), begrunnelse = null),
            ).shouldBeRight().status shouldBe TilsagnStatus.TIL_OPPGJOR

            service.returnerTilsagn(
                id = requestId,
                navIdent = ansatt1,
                aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP),
                begrunnelse = null,
            ).shouldBeRight().status shouldBe TilsagnStatus.GODKJENT
        }

        test("oppgjort tilsagn trigger melding til økonomi") {
            service.upsert(request, ansatt1).shouldBeRight().status shouldBe TilsagnStatus.TIL_GODKJENNING

            service.godkjennTilsagn(
                id = requestId,
                agent = ansatt2,
            ).shouldBeRight().status shouldBe TilsagnStatus.GODKJENT

            service.tilOppgjorRequest(
                id = requestId,
                navIdent = ansatt1,
                request = AarsakerOgBegrunnelseRequest(
                    aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP),
                    begrunnelse = null,
                ),
            ).shouldBeRight().status shouldBe TilsagnStatus.TIL_OPPGJOR

            database.run {
                queries.totrinnskontroll.getOrError(requestId, TotrinnskontrollType.TILSAGN_OPPGJOR).should {
                    it.status shouldBe TotrinnskontrollStatus.TIL_BEHANDLING
                    it.behandling.utfortAv shouldBe ansatt1
                    it.beslutning.shouldBeNull()
                }
            }

            service.godkjennTilsagn(
                id = requestId,
                agent = ansatt2,
            ).shouldBeRight().status shouldBe TilsagnStatus.OPPGJORT

            database.run {
                queries.totrinnskontroll.getOrError(requestId, TotrinnskontrollType.TILSAGN_OPPGJOR).should {
                    it.status shouldBe TotrinnskontrollStatus.GODKJENT
                    it.behandling.utfortAv shouldBe ansatt1
                    it.beslutning.shouldNotBeNull().utfortAv shouldBe ansatt2
                }
            }

            val bestillingsnummer = database.run {
                Bestillingsnummer(queries.tilsagn.getOrError(requestId).bestilling.bestillingsnummer)
            }

            val value = database.run { queries.kafkaProducerRecord.getRecords(50, listOf(BESTILLING_TOPIC)) }
                .shouldHaveSize(2)
                .elementAt(1).value
            Json.decodeFromString<OkonomiBestillingMelding>(value.decodeToString())
                .shouldBeTypeOf<OkonomiBestillingMelding.GjorOppBestilling>()
                .payload.should {
                    it.bestillingsnummer shouldBe bestillingsnummer
                    it.behandletAv shouldBe OkonomiPart.NavAnsatt(navIdent = ansatt1)
                    it.besluttetAv shouldBe OkonomiPart.NavAnsatt(navIdent = ansatt2)
                }
        }
    }

    context("beregnTilsagnUnvalidated") {
        test("stengt periode som overlapper med tilsagnsperiode inkluderes, periode utenfor filtreres bort") {
            val service = createTilsagnService()

            database.run {
                queries.gjennomforing.setStengtHosArrangor(
                    GjennomforingDboFixtures.AFT1.id,
                    Periode.fromInclusiveDates(LocalDate.of(2024, 12, 15), LocalDate.of(2025, 1, 14)),
                    "Juleferie som strekker seg inn i januar",
                )
            }

            val beregning = service.beregnTilsagnUnvalidated(
                BeregnTilsagnRequest(
                    gjennomforingId = GjennomforingDboFixtures.AFT1.id,
                    periodeStart = LocalDate.of(2025, 1, 1),
                    periodeSlutt = LocalDate.of(2025, 1, 31),
                    beregning = TilsagnBeregningRequest(
                        type = TilsagnBeregningType.PRIS_PER_MANEDSVERK,
                        antallPlasser = 1,
                        valuta = Valuta.NOK,
                    ),
                ),
            )

            beregning.shouldBeTypeOf<TilsagnBeregningAvtaltPrisPerBenyttetPlassPerManed>().should {
                it.input.stengt shouldHaveSize 1
                it.input.stengt.first().periode shouldBe Periode.fromInclusiveDates(
                    LocalDate.of(2025, 1, 1),
                    LocalDate.of(2025, 1, 14),
                )
            }
        }
    }
})

private fun QueryContext.setRoller(navIdent: NavIdent, roller: Set<NavAnsattRolle>) {
    queries.ansatt.save(queries.ansatt.getOrError(navIdent).medRoller(roller))
}
