package no.nav.mulighetsrommet.api.oppgaver

import arrow.core.left
import arrow.core.right
import io.kotest.assertions.arrow.core.shouldBeRight
import io.kotest.core.spec.style.FunSpec
import io.kotest.data.forAll
import io.kotest.data.row
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.collections.shouldHaveSingleElement
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.should
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldEndWith
import io.mockk.clearMocks
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import no.nav.mulighetsrommet.api.clients.amtDeltaker.AmtDeltakerError
import no.nav.mulighetsrommet.api.domain.avtale.AvtaleStatus
import no.nav.mulighetsrommet.api.domain.navansatt.NavAnsattRolle
import no.nav.mulighetsrommet.api.domain.navansatt.Rolle
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhetDto
import no.nav.mulighetsrommet.api.domain.navenhet.toDto
import no.nav.mulighetsrommet.api.domain.testing.fixture.ArrangorFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.ArrangorFixtures.underenhet1
import no.nav.mulighetsrommet.api.domain.testing.fixture.AvtaleFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.DeltakerFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavAnsattFixture
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.PrismodellFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.TiltakstypeFixtures
import no.nav.mulighetsrommet.api.domain.tiltak.Prismodell
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollType
import no.nav.mulighetsrommet.api.fixtures.MulighetsrommetTestDomain
import no.nav.mulighetsrommet.api.fixtures.TilsagnFixtures
import no.nav.mulighetsrommet.api.fixtures.TilskuddFixtures
import no.nav.mulighetsrommet.api.fixtures.UtbetalingFixtures
import no.nav.mulighetsrommet.api.fixtures.setGodkjent
import no.nav.mulighetsrommet.api.fixtures.setPaVent
import no.nav.mulighetsrommet.api.fixtures.setReturnert
import no.nav.mulighetsrommet.api.fixtures.setTilBehandling
import no.nav.mulighetsrommet.api.fixtures.setTilsagnStatus
import no.nav.mulighetsrommet.api.fixtures.setUtbetalingLinjeStatus
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures.AFT1
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures.VTA1
import no.nav.mulighetsrommet.api.tilsagn.db.TilsagnDbo
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnStatus
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnType
import no.nav.mulighetsrommet.api.tilskuddbehandling.db.TilskuddBehandlingStatus
import no.nav.mulighetsrommet.api.utbetaling.model.Utbetaling
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingLinjeStatus
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingStatusType
import no.nav.mulighetsrommet.api.utbetaling.service.PersonaliaService
import no.nav.mulighetsrommet.database.kotest.extensions.ApiDatabaseTestListener
import no.nav.mulighetsrommet.model.DeltakerStatusType
import no.nav.mulighetsrommet.model.GjennomforingStatusType
import no.nav.mulighetsrommet.model.NavEnhetNummer
import no.nav.mulighetsrommet.model.Periode
import no.nav.mulighetsrommet.model.Tiltakskode
import no.nav.mulighetsrommet.model.Valuta
import no.nav.mulighetsrommet.oppgaver.Oppgave
import no.nav.mulighetsrommet.oppgaver.OppgaveEnhet
import no.nav.mulighetsrommet.oppgaver.OppgaveTag
import no.nav.mulighetsrommet.oppgaver.OppgaveType
import no.nav.mulighetsrommet.oppgaver.OppgaverService
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

class OppgaverServiceTest : FunSpec({
    val database = extension(ApiDatabaseTestListener())
    val personaliaService = mockk<PersonaliaService>()

    beforeEach {
        coEvery { personaliaService.getOppfolgingsenheter(any()) } returns emptyMap<UUID, NavEnhetDto>().right()
    }

    afterEach {
        database.truncateAll()
        clearMocks(personaliaService)
    }

    context("tilsagn") {
        test("merker bare tilsagnoppgaver som gjelder en enkeltplass") {
            val enkeltplass = GjennomforingDboFixtures.EnkelAmo
            val enkeltplassTilsagn = TilsagnFixtures.createTilsagn(gjennomforingId = enkeltplass.id, lopenummer = 2)
            val gruppetiltakTilsagn = TilsagnFixtures.Tilsagn1
            MulighetsrommetTestDomain(
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(enkeltplass, AFT1),
                tilsagn = listOf(enkeltplassTilsagn, gruppetiltakTilsagn),
            ) {
                setTilsagnStatus(enkeltplassTilsagn, TilsagnStatus.TIL_GODKJENNING)
                setTilsagnStatus(gruppetiltakTilsagn, TilsagnStatus.TIL_GODKJENNING)
            }.initialize(database.api)

            val oppgaver = OppgaverService(database.api, personaliaService).oppgaver(
                oppgavetyper = setOf(OppgaveType.TILSAGN_TIL_GODKJENNING),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    setOf(
                        NavAnsattRolle.generell(Rolle.OKONOMI_BESLUTTER_ENKELTPLASS),
                        NavAnsattRolle.generell(Rolle.OKONOMI_BESLUTTER_GRUPPETILTAK),
                    ),
                ),
            )

            oppgaver.associate { it.id to it.tags } shouldBe mapOf(
                enkeltplassTilsagn.id to setOf(OppgaveTag.ENKELTPLASS),
                gruppetiltakTilsagn.id to emptySet(),
            )
        }

        test("tilsagn for enkeltplass krever enkeltplassbeslutter") {
            val tilsagn =
                TilsagnFixtures.createTilsagn(gjennomforingId = GjennomforingDboFixtures.EnkelAmo.id, lopenummer = 1)
            MulighetsrommetTestDomain(
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
                tilsagn = listOf(tilsagn),
            ) {
                setTilsagnStatus(tilsagn, TilsagnStatus.TIL_GODKJENNING)
            }.initialize(database.api)

            val service = OppgaverService(database.api, personaliaService)
            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.TILSAGN_TIL_GODKJENNING),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    setOf(NavAnsattRolle.generell(Rolle.OKONOMI_BESLUTTER_ENKELTPLASS)),
                ),
            ) shouldMatchAllOppgaver listOf(PartialOppgave(tilsagn.id, OppgaveType.TILSAGN_TIL_GODKJENNING))

            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.TILSAGN_TIL_GODKJENNING),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    setOf(NavAnsattRolle.generell(Rolle.OKONOMI_BESLUTTER_GRUPPETILTAK)),
                ),
            ).shouldBeEmpty()
        }

        test("annullering skjules for behandleren av annulleringen, ikke behandleren av opprettelsen") {
            val tilsagn = TilsagnFixtures.Tilsagn1
            MulighetsrommetTestDomain(
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(tilsagn),
            ) {
                setTilsagnStatus(
                    tilsagn,
                    TilsagnStatus.TIL_ANNULLERING,
                    behandletAv = NavAnsattFixture.MikkeMus.navIdent,
                )
                setTilBehandling(
                    tilsagn.id,
                    TotrinnskontrollType.TILSAGN_ANNULLERING,
                    NavAnsattFixture.DonaldDuck.navIdent,
                )
            }.initialize(database.api)

            val service = OppgaverService(database.api, personaliaService)
            val roller = setOf(NavAnsattRolle.generell(Rolle.OKONOMI_BESLUTTER_GRUPPETILTAK))

            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.TILSAGN_TIL_ANNULLERING),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.DonaldDuck.medRoller(roller),
            ).shouldBeEmpty()

            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.TILSAGN_TIL_ANNULLERING),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(roller),
            ) shouldMatchAllOppgaver listOf(PartialOppgave(tilsagn.id, OppgaveType.TILSAGN_TIL_ANNULLERING))
        }

        test("oppgjør skjules for behandleren av oppgjøret, ikke behandleren av opprettelsen") {
            val tilsagn = TilsagnFixtures.Tilsagn1
            MulighetsrommetTestDomain(
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(tilsagn),
            ) {
                setTilsagnStatus(tilsagn, TilsagnStatus.TIL_OPPGJOR, behandletAv = NavAnsattFixture.MikkeMus.navIdent)
                setTilBehandling(tilsagn.id, TotrinnskontrollType.TILSAGN_OPPGJOR, NavAnsattFixture.DonaldDuck.navIdent)
            }.initialize(database.api)

            val service = OppgaverService(database.api, personaliaService)
            val roller = setOf(NavAnsattRolle.generell(Rolle.OKONOMI_BESLUTTER_GRUPPETILTAK))

            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.TILSAGN_TIL_OPPGJOR),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.DonaldDuck.medRoller(roller),
            ).shouldBeEmpty()

            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.TILSAGN_TIL_OPPGJOR),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(roller),
            ) shouldMatchAllOppgaver listOf(PartialOppgave(tilsagn.id, OppgaveType.TILSAGN_TIL_OPPGJOR))
        }

        test("Skal hente oppgaver for tilsagn med filter") {
            val service = OppgaverService(database.api, personaliaService)

            MulighetsrommetTestDomain(
                tiltakstyper = listOf(TiltakstypeFixtures.AFT),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(TilsagnFixtures.Tilsagn1),
            ) {
                setTilsagnStatus(
                    TilsagnFixtures.Tilsagn1,
                    TilsagnStatus.TIL_GODKJENNING,
                    behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                )
            }.initialize(database.api)

            service.oppgaver(
                oppgavetyper = setOf(),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    setOf(NavAnsattRolle.generell(Rolle.OKONOMI_BESLUTTER_GRUPPETILTAK)),
                ),
            ) shouldMatchAllOppgaver listOf(
                PartialOppgave(TilsagnFixtures.Tilsagn1.id, OppgaveType.TILSAGN_TIL_GODKJENNING),
            )
        }

        test("Skal ikke se oppgaver som ansatt selv har sendt til godkjenning") {
            val service = OppgaverService(database.api, personaliaService)
            MulighetsrommetTestDomain(
                tiltakstyper = listOf(TiltakstypeFixtures.AFT),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(TilsagnFixtures.Tilsagn1),
            ) {
                setTilsagnStatus(
                    TilsagnFixtures.Tilsagn1,
                    TilsagnStatus.TIL_GODKJENNING,
                    behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                )
            }.initialize(database.api)

            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.TILSAGN_TIL_GODKJENNING),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.DonaldDuck.medRoller(
                    roller = setOf(
                        NavAnsattRolle.generell(Rolle.TILTAKSGJENNOMFORINGER_SKRIV),
                        NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK),
                        NavAnsattRolle.generell(Rolle.OKONOMI_BESLUTTER_GRUPPETILTAK),
                    ),
                ),
            ).shouldBeEmpty()
        }

        test("Skal bare se oppgaver for tilsagn til godkjenning, annullering og til oppgjør når ansatt har beslutter-rolle") {
            val tilsagn3 = TilsagnFixtures.createTilsagn(gjennomforingId = AFT1.id, lopenummer = 3)
            val tilsagn4 = TilsagnFixtures.createTilsagn(gjennomforingId = AFT1.id, lopenummer = 4)

            MulighetsrommetTestDomain(
                tiltakstyper = listOf(TiltakstypeFixtures.AFT),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(
                    TilsagnFixtures.Tilsagn1,
                    TilsagnFixtures.Tilsagn2,
                    tilsagn3,
                    tilsagn4,
                ),
            ) {
                setTilsagnStatus(TilsagnFixtures.Tilsagn1, TilsagnStatus.TIL_GODKJENNING)
                setTilsagnStatus(TilsagnFixtures.Tilsagn2, TilsagnStatus.TIL_ANNULLERING)
                setTilsagnStatus(tilsagn3, TilsagnStatus.ANNULLERT)
                setTilsagnStatus(tilsagn4, TilsagnStatus.TIL_OPPGJOR)
            }.initialize(database.api)

            val service = OppgaverService(database.api, personaliaService)
            service.oppgaver(
                oppgavetyper = setOf(),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    roller = setOf(NavAnsattRolle.generell(Rolle.OKONOMI_BESLUTTER_GRUPPETILTAK)),
                ),
            ).size shouldBe 3
        }

        test("Skal bare se oppgaver som er returnert når ansatt har saksbehandler-rolle") {
            val tilsagn3 = TilsagnFixtures.createTilsagn(gjennomforingId = AFT1.id, lopenummer = 3)

            MulighetsrommetTestDomain(
                tiltakstyper = listOf(TiltakstypeFixtures.AFT),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(
                    TilsagnFixtures.Tilsagn1,
                    TilsagnFixtures.Tilsagn2,
                    tilsagn3,
                ),
            ) {
                setTilsagnStatus(TilsagnFixtures.Tilsagn1, TilsagnStatus.TIL_GODKJENNING)
                setTilsagnStatus(TilsagnFixtures.Tilsagn2, TilsagnStatus.TIL_GODKJENNING)
                setTilsagnStatus(tilsagn3, TilsagnStatus.RETURNERT)
            }.initialize(database.api)

            val service = OppgaverService(database.api, personaliaService)
            service.oppgaver(
                oppgavetyper = setOf(),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    roller = setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK)),
                ),
            ) shouldMatchAllOppgaver listOf(
                PartialOppgave(tilsagn3.id, OppgaveType.TILSAGN_RETURNERT),
            )
        }

        test("Skal bare se oppgaver for valgt navEnhet") {
            val tilsagn3 = TilsagnFixtures.createTilsagn(gjennomforingId = AFT1.id, lopenummer = 3)

            MulighetsrommetTestDomain(
                tiltakstyper = listOf(TiltakstypeFixtures.AFT),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                navEnheter = listOf(NavEnhetFixtures.Innlandet, NavEnhetFixtures.Gjovik, NavEnhetFixtures.Oslo),
                tilsagn = listOf(
                    TilsagnFixtures.Tilsagn1.copy(kostnadssted = NavEnhetFixtures.Innlandet.enhetsnummer),
                    TilsagnFixtures.Tilsagn2.copy(kostnadssted = NavEnhetFixtures.Gjovik.enhetsnummer),
                    tilsagn3.copy(kostnadssted = NavEnhetFixtures.Oslo.enhetsnummer),
                ),
            ) {
                setTilsagnStatus(TilsagnFixtures.Tilsagn1, TilsagnStatus.TIL_GODKJENNING)
                setTilsagnStatus(TilsagnFixtures.Tilsagn2, TilsagnStatus.TIL_GODKJENNING)
                setTilsagnStatus(tilsagn3, TilsagnStatus.TIL_GODKJENNING)
            }.initialize(database.api)

            val service = OppgaverService(database.api, personaliaService)

            service.oppgaver(
                oppgavetyper = setOf(),
                tiltakskoder = setOf(),
                navEnheter = setOf(NavEnhetFixtures.Innlandet.enhetsnummer, NavEnhetFixtures.Gjovik.enhetsnummer),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    roller = setOf(NavAnsattRolle.generell(Rolle.OKONOMI_BESLUTTER_GRUPPETILTAK)),
                ),
            ) shouldMatchAllOppgaver listOf(
                PartialOppgave(TilsagnFixtures.Tilsagn1.id, OppgaveType.TILSAGN_TIL_GODKJENNING),
                PartialOppgave(TilsagnFixtures.Tilsagn2.id, OppgaveType.TILSAGN_TIL_GODKJENNING),
            )
        }

        test("Skal se oppgaver for returnert tilsagn når ansatt selv har sendt tilsagn til godkjenning") {
            val service = OppgaverService(database.api, personaliaService)
            MulighetsrommetTestDomain(
                tiltakstyper = listOf(TiltakstypeFixtures.AFT),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(TilsagnFixtures.Tilsagn1),
            ) {
                setTilsagnStatus(
                    TilsagnFixtures.Tilsagn1,
                    TilsagnStatus.RETURNERT,
                    behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                )
            }.initialize(database.api)

            service.oppgaver(
                oppgavetyper = setOf(),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.DonaldDuck.medRoller(
                    roller = setOf(
                        NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK),
                    ),
                ),
            ) shouldMatchAllOppgaver listOf(
                PartialOppgave(TilsagnFixtures.Tilsagn1.id, OppgaveType.TILSAGN_RETURNERT),
            )
        }

        test("Skal bare se oppgaver for kostnadssteder som overlapper med ansattes roller") {
            val tilsagn3 = TilsagnFixtures.createTilsagn(gjennomforingId = AFT1.id, lopenummer = 3)

            MulighetsrommetTestDomain(
                tiltakstyper = listOf(TiltakstypeFixtures.AFT),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                navEnheter = listOf(NavEnhetFixtures.Innlandet, NavEnhetFixtures.Gjovik, NavEnhetFixtures.Oslo),
                tilsagn = listOf(
                    TilsagnFixtures.Tilsagn1.copy(kostnadssted = NavEnhetFixtures.Innlandet.enhetsnummer),
                    TilsagnFixtures.Tilsagn2.copy(kostnadssted = NavEnhetFixtures.Gjovik.enhetsnummer),
                    tilsagn3.copy(kostnadssted = NavEnhetFixtures.Oslo.enhetsnummer),
                ),
            ) {
                setTilsagnStatus(TilsagnFixtures.Tilsagn1, TilsagnStatus.TIL_GODKJENNING)
                setTilsagnStatus(TilsagnFixtures.Tilsagn2, TilsagnStatus.TIL_GODKJENNING)
                setTilsagnStatus(tilsagn3, TilsagnStatus.TIL_GODKJENNING)
            }.initialize(database.api)

            val service = OppgaverService(database.api, personaliaService)

            service.oppgaver(
                oppgavetyper = setOf(),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    roller = setOf(
                        NavAnsattRolle.kontorspesifikk(
                            Rolle.OKONOMI_BESLUTTER_GRUPPETILTAK,
                            setOf(NavEnhetFixtures.Gjovik.enhetsnummer),
                        ),
                    ),
                ),
            ) shouldMatchAllOppgaver listOf(
                PartialOppgave(TilsagnFixtures.Tilsagn2.id, OppgaveType.TILSAGN_TIL_GODKJENNING),
            )
        }

        test("Arrangor data kommer med") {
            val service = OppgaverService(database.api, personaliaService)

            MulighetsrommetTestDomain(
                tiltakstyper = listOf(TiltakstypeFixtures.AFT),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(TilsagnFixtures.Tilsagn1),
            ) {
                setTilsagnStatus(
                    TilsagnFixtures.Tilsagn1,
                    TilsagnStatus.TIL_GODKJENNING,
                    behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                )
            }.initialize(database.api)

            service.oppgaver(
                oppgavetyper = setOf(),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    setOf(NavAnsattRolle.generell(Rolle.OKONOMI_BESLUTTER_GRUPPETILTAK)),
                ),
            )[0].arrangor should {
                it!!.navn shouldBe underenhet1.navn
                it.organisasjonsnummer shouldBe underenhet1.organisasjonsnummer
            }
        }
    }

    context("utbetalingslinjer") {
        val enkeltplassTilsagn = TilsagnFixtures.createTilsagn(
            gjennomforingId = GjennomforingDboFixtures.EnkelAmo.id,
            lopenummer = 1,
        )
        val enkeltplassUtbetaling = UtbetalingFixtures.utbetaling1.copy(
            gjennomforingId = GjennomforingDboFixtures.EnkelAmo.id,
            status = UtbetalingStatusType.TIL_GODKJENNING,
        )
        val enkeltplassLinje = UtbetalingFixtures.utbetalingLinje1.copy(
            tilsagnId = enkeltplassTilsagn.id,
            fakturanummer = "${enkeltplassTilsagn.bestillingsnummer}-1",
        )
        val enkeltplassBeslutter = NavAnsattFixture.MikkeMus.medRoller(
            setOf(
                NavAnsattRolle.kontorspesifikk(
                    Rolle.OKONOMI_BESLUTTER_ENKELTPLASS,
                    setOf(NavEnhetFixtures.Innlandet.enhetsnummer),
                ),
            ),
        )

        test("enkeltplass-beslutter ser enkeltplassutbetaling til godkjenning") {
            MulighetsrommetTestDomain(
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
                tilsagn = listOf(enkeltplassTilsagn),
                utbetalinger = listOf(enkeltplassUtbetaling),
                utbetalingLinjer = listOf(enkeltplassLinje),
            ) {
                setUtbetalingLinjeStatus(enkeltplassLinje, UtbetalingLinjeStatus.TIL_GODKJENNING)
            }.initialize(database.api)

            val service = OppgaverService(database.api, personaliaService)

            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.UTBETALING_TIL_GODKJENNING),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = enkeltplassBeslutter,
            ) shouldMatchAllOppgaver listOf(PartialOppgave(enkeltplassLinje.id, OppgaveType.UTBETALING_TIL_GODKJENNING))
        }

        test("gruppetiltak-attestant ser ikke enkeltplassutbetaling til godkjenning") {
            val attestant = NavAnsattFixture.MikkeMus.medRoller(
                setOf(NavAnsattRolle.generell(Rolle.OKONOMI_ATTESTANT_GRUPPETILTAK)),
            )
            MulighetsrommetTestDomain(
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
                tilsagn = listOf(enkeltplassTilsagn),
                utbetalinger = listOf(enkeltplassUtbetaling),
                utbetalingLinjer = listOf(enkeltplassLinje),
            ) {
                setUtbetalingLinjeStatus(enkeltplassLinje, UtbetalingLinjeStatus.TIL_GODKJENNING)
            }.initialize(database.api)

            val service = OppgaverService(database.api, personaliaService)

            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.UTBETALING_TIL_GODKJENNING),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = attestant,
            ).shouldBeEmpty()
        }

        test("enkeltplass-beslutter uten tilgang til kostnadsstedet ser ikke godkjenningssoppgaven") {
            val beslutterVedAnnetKostnadssted = enkeltplassBeslutter.medRoller(
                setOf(
                    NavAnsattRolle.kontorspesifikk(
                        Rolle.OKONOMI_BESLUTTER_ENKELTPLASS,
                        setOf(NavEnhetFixtures.Gjovik.enhetsnummer),
                    ),
                ),
            )
            MulighetsrommetTestDomain(
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
                tilsagn = listOf(enkeltplassTilsagn),
                utbetalinger = listOf(enkeltplassUtbetaling),
                utbetalingLinjer = listOf(enkeltplassLinje),
            ) {
                setUtbetalingLinjeStatus(enkeltplassLinje, UtbetalingLinjeStatus.TIL_GODKJENNING)
            }.initialize(database.api)

            val service = OppgaverService(database.api, personaliaService)

            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.UTBETALING_TIL_GODKJENNING),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = beslutterVedAnnetKostnadssted,
            ).shouldBeEmpty()
        }

        test("returnert enkeltplassutbetaling krever enkeltplass-saksbehandler") {
            val enkeltplassSaksbehandler = NavAnsattFixture.DonaldDuck.medRoller(
                setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS)),
            )
            val saksbehandler = NavAnsattFixture.DonaldDuck.medRoller(
                setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK)),
            )
            MulighetsrommetTestDomain(
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
                tilsagn = listOf(enkeltplassTilsagn),
                utbetalinger = listOf(enkeltplassUtbetaling.copy(status = UtbetalingStatusType.RETURNERT)),
                utbetalingLinjer = listOf(enkeltplassLinje),
            ) {
                setUtbetalingLinjeStatus(enkeltplassLinje, UtbetalingLinjeStatus.RETURNERT)
            }.initialize(database.api)

            val service = OppgaverService(database.api, personaliaService)

            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.UTBETALING_RETURNERT),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = enkeltplassSaksbehandler,
            ) shouldMatchAllOppgaver listOf(PartialOppgave(enkeltplassLinje.id, OppgaveType.UTBETALING_RETURNERT))

            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.UTBETALING_RETURNERT),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = saksbehandler,
            ).shouldBeEmpty()
        }

        test("Skal hente oppgaver for utbetalingslinjer med filter") {
            val service = OppgaverService(database.api, personaliaService)
            MulighetsrommetTestDomain(
                ansatte = listOf(NavAnsattFixture.DonaldDuck, NavAnsattFixture.MikkeMus),
                navEnheter = listOf(
                    NavEnhetFixtures.Innlandet,
                    NavEnhetFixtures.Gjovik,
                    NavEnhetFixtures.Oslo,
                    NavEnhetFixtures.TiltakOslo,
                ),
                arrangorer = listOf(ArrangorFixtures.hovedenhet, underenhet1),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(
                    TilsagnFixtures.Tilsagn1,
                    TilsagnFixtures.Tilsagn2.copy(kostnadssted = NavEnhetFixtures.TiltakOslo.enhetsnummer),
                ),
                utbetalinger = listOf(UtbetalingFixtures.utbetaling1),
                utbetalingLinjer = listOf(
                    UtbetalingFixtures.utbetalingLinje1,
                    UtbetalingFixtures.utbetalingLinje2,
                ),
            ) {
                setTilsagnStatus(TilsagnFixtures.Tilsagn1, TilsagnStatus.GODKJENT)
                setTilsagnStatus(TilsagnFixtures.Tilsagn2, TilsagnStatus.GODKJENT)
                setUtbetalingLinjeStatus(UtbetalingFixtures.utbetalingLinje1, UtbetalingLinjeStatus.TIL_GODKJENNING)
                setUtbetalingLinjeStatus(UtbetalingFixtures.utbetalingLinje2, UtbetalingLinjeStatus.RETURNERT)
            }.initialize(database.api)

            // Skal se utbetaling til godkjenning når ansatt har attestant-rolle
            service.oppgaver(
                oppgavetyper = setOf(),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    roller = setOf(NavAnsattRolle.generell(Rolle.OKONOMI_ATTESTANT_GRUPPETILTAK)),
                ),
            ) shouldMatchAllOppgaver listOf(
                PartialOppgave(UtbetalingFixtures.utbetalingLinje1.id, OppgaveType.UTBETALING_TIL_GODKJENNING),
            )

            // Skal se returnert utbetaling når ansatt har saksbehandler-rolle
            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.UTBETALING_RETURNERT),
                tiltakskoder = setOf(),
                navEnheter = setOf(NavEnhetFixtures.TiltakOslo.enhetsnummer),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    roller = setOf(
                        NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK),
                        NavAnsattRolle.generell(Rolle.OKONOMI_ATTESTANT_GRUPPETILTAK),
                    ),
                ),
            ) shouldMatchAllOppgaver listOf(
                PartialOppgave(UtbetalingFixtures.utbetalingLinje2.id, OppgaveType.UTBETALING_RETURNERT),
            )

            // Skal se returnert utbetaling når ansatt selv var den som sendte til godkjenning
            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.UTBETALING_RETURNERT),
                tiltakskoder = setOf(),
                navEnheter = setOf(NavEnhetFixtures.TiltakOslo.enhetsnummer),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.DonaldDuck.medRoller(
                    roller = setOf(
                        NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK),
                    ),
                ),
            ) shouldMatchAllOppgaver listOf(
                PartialOppgave(UtbetalingFixtures.utbetalingLinje2.id, OppgaveType.UTBETALING_RETURNERT),
            )

            // Skal ikke se returnert utbetaling når ansatt ikke har saksbehandler-rolle
            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.UTBETALING_RETURNERT),
                tiltakskoder = setOf(),
                navEnheter = setOf(NavEnhetFixtures.TiltakOslo.enhetsnummer),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    roller = setOf(
                        NavAnsattRolle.generell(Rolle.OKONOMI_BESLUTTER_GRUPPETILTAK),
                    ),
                ),
            ).shouldBeEmpty()
        }

        test("Skal ikke hente oppgaver som ansatt selv har sendt til godkjenning") {
            val service = OppgaverService(database.api, personaliaService)
            MulighetsrommetTestDomain(
                ansatte = listOf(NavAnsattFixture.DonaldDuck, NavAnsattFixture.MikkeMus),
                navEnheter = listOf(NavEnhetFixtures.Innlandet, NavEnhetFixtures.Gjovik),
                arrangorer = listOf(ArrangorFixtures.hovedenhet, underenhet1),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(TilsagnFixtures.Tilsagn1),
                utbetalinger = listOf(UtbetalingFixtures.utbetaling1),
                utbetalingLinjer = listOf(UtbetalingFixtures.utbetalingLinje1),
            ) {
                setTilsagnStatus(TilsagnFixtures.Tilsagn1, TilsagnStatus.GODKJENT)
                setUtbetalingLinjeStatus(
                    UtbetalingFixtures.utbetalingLinje1,
                    UtbetalingLinjeStatus.TIL_GODKJENNING,
                    behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                )
            }.initialize(database.api)

            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.UTBETALING_TIL_GODKJENNING),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.DonaldDuck.medRoller(
                    roller = setOf(
                        NavAnsattRolle.generell(Rolle.TILTAKSGJENNOMFORINGER_SKRIV),
                        NavAnsattRolle.generell(Rolle.OKONOMI_ATTESTANT_GRUPPETILTAK),
                    ),
                ),
            ).shouldBeEmpty()
        }

        test("Skal hente oppgaver selv om ansatt selv har besluttet tilsagnet") {
            val service = OppgaverService(database.api, personaliaService)
            MulighetsrommetTestDomain(
                ansatte = listOf(NavAnsattFixture.DonaldDuck, NavAnsattFixture.MikkeMus),
                navEnheter = listOf(NavEnhetFixtures.Innlandet, NavEnhetFixtures.Gjovik),
                arrangorer = listOf(ArrangorFixtures.hovedenhet, underenhet1),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(TilsagnFixtures.Tilsagn1),
                utbetalinger = listOf(UtbetalingFixtures.utbetaling1),
                utbetalingLinjer = listOf(UtbetalingFixtures.utbetalingLinje1),
            ) {
                setTilsagnStatus(
                    TilsagnFixtures.Tilsagn1,
                    TilsagnStatus.GODKJENT,
                    besluttetAv = NavAnsattFixture.DonaldDuck.navIdent,
                )
                setUtbetalingLinjeStatus(
                    UtbetalingFixtures.utbetalingLinje1,
                    UtbetalingLinjeStatus.TIL_GODKJENNING,
                    behandletAv = NavAnsattFixture.MikkeMus.navIdent,
                )
            }.initialize(database.api)

            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.UTBETALING_TIL_GODKJENNING),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.DonaldDuck.medRoller(
                    roller = setOf(
                        NavAnsattRolle.generell(Rolle.TILTAKSGJENNOMFORINGER_SKRIV),
                        NavAnsattRolle.generell(Rolle.OKONOMI_ATTESTANT_GRUPPETILTAK),
                    ),
                ),
            ) shouldMatchAllOppgaver listOf(
                PartialOppgave(UtbetalingFixtures.utbetalingLinje1.id, OppgaveType.UTBETALING_TIL_GODKJENNING),
            )
            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.UTBETALING_TIL_GODKJENNING),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.FetterAnton.medRoller(
                    roller = setOf(
                        NavAnsattRolle.generell(Rolle.TILTAKSGJENNOMFORINGER_SKRIV),
                        NavAnsattRolle.generell(Rolle.OKONOMI_ATTESTANT_GRUPPETILTAK),
                    ),
                ),
            ) shouldMatchAllOppgaver listOf(
                PartialOppgave(UtbetalingFixtures.utbetalingLinje1.id, OppgaveType.UTBETALING_TIL_GODKJENNING),
            )
        }

        test("Skal bare se oppgaver for kostandssteder som overlapper med ansattes roller") {
            val service = OppgaverService(database.api, personaliaService)
            MulighetsrommetTestDomain(
                ansatte = listOf(NavAnsattFixture.DonaldDuck, NavAnsattFixture.MikkeMus),
                navEnheter = listOf(NavEnhetFixtures.Innlandet, NavEnhetFixtures.Gjovik),
                arrangorer = listOf(ArrangorFixtures.hovedenhet, underenhet1),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(TilsagnFixtures.Tilsagn1),
                utbetalinger = listOf(UtbetalingFixtures.utbetaling1),
                utbetalingLinjer = listOf(UtbetalingFixtures.utbetalingLinje1),
            ) {
                setTilsagnStatus(TilsagnFixtures.Tilsagn1, TilsagnStatus.GODKJENT)
                setUtbetalingLinjeStatus(
                    UtbetalingFixtures.utbetalingLinje1,
                    UtbetalingLinjeStatus.TIL_GODKJENNING,
                    behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                )
            }.initialize(database.api)

            forAll(
                row(
                    NavAnsattRolle.generell(Rolle.TILTAKSGJENNOMFORINGER_SKRIV),
                    listOf(),
                ),
                row(
                    NavAnsattRolle.generell(Rolle.OKONOMI_ATTESTANT_GRUPPETILTAK),
                    listOf(
                        PartialOppgave(UtbetalingFixtures.utbetalingLinje1.id, OppgaveType.UTBETALING_TIL_GODKJENNING),
                    ),
                ),
                row(
                    NavAnsattRolle.kontorspesifikk(
                        Rolle.OKONOMI_ATTESTANT_GRUPPETILTAK,
                        setOf(NavEnhetFixtures.Oslo.enhetsnummer),
                    ),
                    listOf(),
                ),
                row(
                    NavAnsattRolle.kontorspesifikk(
                        Rolle.OKONOMI_ATTESTANT_GRUPPETILTAK,
                        setOf(NavEnhetFixtures.Innlandet.enhetsnummer),
                    ),
                    listOf(
                        PartialOppgave(UtbetalingFixtures.utbetalingLinje1.id, OppgaveType.UTBETALING_TIL_GODKJENNING),
                    ),
                ),
            ) { rolle, expectedOppgaver ->
                service.oppgaver(
                    oppgavetyper = setOf(OppgaveType.UTBETALING_TIL_GODKJENNING),
                    tiltakskoder = setOf(),
                    navEnheter = setOf(),
                    arrangorer = setOf(),
                    ansatt = NavAnsattFixture.MikkeMus.medRoller(
                        roller = setOf(rolle),
                    ),
                ) shouldMatchAllOppgaver expectedOppgaver
            }
        }

        test("skal ikke se utbetalingslinje oppgaver for avbrutte utbetalinger") {
            val service = OppgaverService(database.api, personaliaService)
            MulighetsrommetTestDomain(
                ansatte = listOf(NavAnsattFixture.DonaldDuck, NavAnsattFixture.MikkeMus),
                navEnheter = listOf(
                    NavEnhetFixtures.Innlandet,
                    NavEnhetFixtures.Gjovik,
                    NavEnhetFixtures.Oslo,
                    NavEnhetFixtures.TiltakOslo,
                ),
                arrangorer = listOf(ArrangorFixtures.hovedenhet, underenhet1),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(
                    TilsagnFixtures.Tilsagn1,
                    TilsagnFixtures.Tilsagn2.copy(kostnadssted = NavEnhetFixtures.TiltakOslo.enhetsnummer),
                ),
                utbetalinger = listOf(UtbetalingFixtures.utbetaling1),
                utbetalingLinjer = listOf(
                    UtbetalingFixtures.utbetalingLinje1,
                    UtbetalingFixtures.utbetalingLinje2,
                ),
            ) {
                setTilsagnStatus(TilsagnFixtures.Tilsagn1, TilsagnStatus.GODKJENT)
                setTilsagnStatus(TilsagnFixtures.Tilsagn2, TilsagnStatus.GODKJENT)
                setUtbetalingLinjeStatus(UtbetalingFixtures.utbetalingLinje1, UtbetalingLinjeStatus.RETURNERT)
                setUtbetalingLinjeStatus(UtbetalingFixtures.utbetalingLinje2, UtbetalingLinjeStatus.AVBRUTT)
            }.initialize(database.api)

            // Skal se utbetaling til godkjenning når ansatt har attestant-rolle
            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.UTBETALING_RETURNERT),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    roller = setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK)),
                ),
            ) shouldMatchAllOppgaver listOf(
                PartialOppgave(UtbetalingFixtures.utbetalingLinje1.id, OppgaveType.UTBETALING_RETURNERT),
            )
        }
    }

    context("utbetalinger") {
        test("valgt tilsagn bruker kostnadsstedet selv om det er ulikt ansvarlig enhet") {
            val tilsagn = TilsagnFixtures.Tilsagn1.copy(kostnadssted = NavEnhetFixtures.Gjovik.enhetsnummer)
            val utbetaling = UtbetalingFixtures.utbetaling1.copy(status = UtbetalingStatusType.TIL_BEHANDLING)

            MulighetsrommetTestDomain(
                avtaler = listOf(AvtaleFixtures.AFT),
                navEnheter = listOf(NavEnhetFixtures.Innlandet, NavEnhetFixtures.Gjovik),
                gjennomforinger = listOf(AFT1.copy(ansvarligEnhet = NavEnhetFixtures.Innlandet.enhetsnummer)),
                tilsagn = listOf(tilsagn),
                utbetalinger = listOf(utbetaling),
                additionalSetup = {
                    queries.utbetaling.setValgteTilsagnFraInnsending(utbetaling.id, setOf(tilsagn.id))
                },
            ).initialize(database.api)

            val oppgave = OppgaverService(database.api, personaliaService).oppgaver(
                oppgavetyper = setOf(OppgaveType.UTBETALING_TIL_BEHANDLING),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK)),
                ),
            ).single()

            oppgave.enheter shouldBe listOf(OppgaveEnhet(NavEnhetNummer("0502"), "Nav Gjøvik"))
            val json = Json.encodeToJsonElement(oppgave).jsonObject
            json["enheter"] shouldBe Json.encodeToJsonElement(listOf(OppgaveEnhet(NavEnhetNummer("0502"), "Nav Gjøvik")))
            json.containsKey("enhet") shouldBe false
        }

        test("flere valgte tilsagn gir hver sin enhet i én oppgave") {
            val tilsagnInnlandet = TilsagnFixtures.Tilsagn1.copy(kostnadssted = NavEnhetFixtures.Innlandet.enhetsnummer)
            val tilsagnGjovik = TilsagnFixtures.Tilsagn2.copy(kostnadssted = NavEnhetFixtures.Gjovik.enhetsnummer)
            val utbetaling = UtbetalingFixtures.utbetaling1.copy(status = UtbetalingStatusType.TIL_BEHANDLING)

            MulighetsrommetTestDomain(
                avtaler = listOf(AvtaleFixtures.AFT),
                navEnheter = listOf(NavEnhetFixtures.Innlandet, NavEnhetFixtures.Gjovik),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(tilsagnInnlandet, tilsagnGjovik),
                utbetalinger = listOf(utbetaling),
                additionalSetup = {
                    queries.utbetaling.setValgteTilsagnFraInnsending(
                        utbetaling.id,
                        setOf(tilsagnInnlandet.id, tilsagnGjovik.id),
                    )
                },
            ).initialize(database.api)

            val oppgave = OppgaverService(database.api, personaliaService).oppgaver(
                oppgavetyper = setOf(OppgaveType.UTBETALING_TIL_BEHANDLING),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK)),
                ),
            ).single()

            oppgave.enheter shouldContainExactlyInAnyOrder listOf(
                OppgaveEnhet(NavEnhetNummer("0400"), NavEnhetFixtures.Innlandet.navn),
                OppgaveEnhet(NavEnhetNummer("0502"), NavEnhetFixtures.Gjovik.navn),
            )
        }

        test("utbetaling uten valgte tilsagn har tom enhetsliste selv om gjennomføringen har tilsagn") {
            val utbetaling = UtbetalingFixtures.utbetaling1.copy(status = UtbetalingStatusType.TIL_BEHANDLING)

            MulighetsrommetTestDomain(
                avtaler = listOf(AvtaleFixtures.AFT),
                navEnheter = listOf(NavEnhetFixtures.Innlandet, NavEnhetFixtures.Gjovik),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(TilsagnFixtures.Tilsagn1),
                utbetalinger = listOf(utbetaling),
            ).initialize(database.api)

            val oppgave = OppgaverService(database.api, personaliaService).oppgaver(
                oppgavetyper = setOf(OppgaveType.UTBETALING_TIL_BEHANDLING),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK)),
                ),
            ).single()

            oppgave.enheter shouldBe emptyList()
        }

        test("utbetalingsoppgaven viser bare valgte tilsagn") {
            val valgtTilsagn = TilsagnFixtures.Tilsagn1.copy(kostnadssted = NavEnhetFixtures.Gjovik.enhetsnummer)
            val ikkeValgtTilsagn = TilsagnFixtures.Tilsagn2.copy(kostnadssted = NavEnhetFixtures.Oslo.enhetsnummer)
            val utbetaling = UtbetalingFixtures.utbetaling1.copy(status = UtbetalingStatusType.TIL_BEHANDLING)

            MulighetsrommetTestDomain(
                avtaler = listOf(AvtaleFixtures.AFT),
                navEnheter = listOf(NavEnhetFixtures.Innlandet, NavEnhetFixtures.Gjovik, NavEnhetFixtures.Oslo),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(valgtTilsagn, ikkeValgtTilsagn),
                utbetalinger = listOf(utbetaling),
                additionalSetup = {
                    queries.utbetaling.setValgteTilsagnFraInnsending(utbetaling.id, setOf(valgtTilsagn.id))
                },
            ).initialize(database.api)

            val oppgave = OppgaverService(database.api, personaliaService).oppgaver(
                oppgavetyper = setOf(OppgaveType.UTBETALING_TIL_BEHANDLING),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK)),
                ),
            ).single()

            oppgave.enheter shouldBe listOf(OppgaveEnhet(NavEnhetNummer("0502"), "Nav Gjøvik"))
        }

        test("valg av tilsagn er isolert mellom utbetalinger på samme gjennomføring") {
            val tilsagnInnlandet = TilsagnFixtures.Tilsagn1.copy(kostnadssted = NavEnhetFixtures.Innlandet.enhetsnummer)
            val tilsagnGjovik = TilsagnFixtures.Tilsagn2.copy(kostnadssted = NavEnhetFixtures.Gjovik.enhetsnummer)
            val utbetalingInnlandet = UtbetalingFixtures.utbetaling1.copy(status = UtbetalingStatusType.TIL_BEHANDLING)
            val utbetalingGjovik = UtbetalingFixtures.utbetaling2.copy(
                status = UtbetalingStatusType.TIL_BEHANDLING,
                periode = Periode.forMonthOf(LocalDate.of(2025, 2, 1)),
            )

            MulighetsrommetTestDomain(
                avtaler = listOf(AvtaleFixtures.AFT),
                navEnheter = listOf(NavEnhetFixtures.Innlandet, NavEnhetFixtures.Gjovik),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(tilsagnInnlandet, tilsagnGjovik),
                utbetalinger = listOf(utbetalingInnlandet, utbetalingGjovik),
                additionalSetup = {
                    queries.utbetaling.setValgteTilsagnFraInnsending(utbetalingInnlandet.id, setOf(tilsagnInnlandet.id))
                    queries.utbetaling.setValgteTilsagnFraInnsending(utbetalingGjovik.id, setOf(tilsagnGjovik.id))
                },
            ).initialize(database.api)

            val oppgaver = OppgaverService(database.api, personaliaService).oppgaver(
                oppgavetyper = setOf(OppgaveType.UTBETALING_TIL_BEHANDLING),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK)),
                ),
            )

            oppgaver shouldHaveSize 2
            oppgaver.single { it.id == utbetalingInnlandet.id }.enheter shouldBe listOf(
                OppgaveEnhet(NavEnhetNummer("0400"), NavEnhetFixtures.Innlandet.navn),
            )
            oppgaver.single { it.id == utbetalingGjovik.id }.enheter shouldBe listOf(
                OppgaveEnhet(NavEnhetNummer("0502"), "Nav Gjøvik"),
            )
        }

        test("utbetaling til avbrytelse erstatter oppgaven for returnert utbetalingslinje") {
            val utbetaling = UtbetalingFixtures.utbetaling1.copy(status = UtbetalingStatusType.RETURNERT)
            val linje = UtbetalingFixtures.utbetalingLinje1
            MulighetsrommetTestDomain(
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(TilsagnFixtures.Tilsagn1),
                utbetalinger = listOf(utbetaling),
                utbetalingLinjer = listOf(linje),
            ) {
                setTilsagnStatus(TilsagnFixtures.Tilsagn1, TilsagnStatus.GODKJENT)
                setUtbetalingLinjeStatus(
                    linje,
                    UtbetalingLinjeStatus.RETURNERT,
                    besluttetTidspunkt = Instant.parse("2025-02-01T12:00:00Z"),
                )
            }.initialize(database.api)

            val service = OppgaverService(database.api, personaliaService)
            val ansatt = NavAnsattFixture.MikkeMus.medRoller(
                setOf(
                    NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK),
                    NavAnsattRolle.generell(Rolle.OKONOMI_ATTESTANT_GRUPPETILTAK),
                ),
            )
            val oppgavetyper = setOf(OppgaveType.UTBETALING_RETURNERT, OppgaveType.UTBETALING_TIL_AVBRYTELSE)

            service.oppgaver(oppgavetyper, setOf(), setOf(), setOf(), ansatt) shouldMatchAllOppgaver listOf(
                PartialOppgave(linje.id, OppgaveType.UTBETALING_RETURNERT),
            )

            database.api.transaction {
                val lagret = queries.utbetaling.get(utbetaling.id).shouldNotBeNull()
                val tilAvbrytelse = lagret.settTilAbrytelse(
                    agent = NavAnsattFixture.DonaldDuck.navIdent,
                    aarsaker = listOf("ANNET"),
                    begrunnelse = "Skal ikke utbetales",
                ).shouldBeRight()
                queries.utbetaling.save(tilAvbrytelse)
                queries.utbetaling.get(utbetaling.id).shouldNotBeNull().status shouldBe UtbetalingStatusType.TIL_AVBRYTELSE
                queries.utbetalingLinje.get(linje.id).shouldNotBeNull().status shouldBe UtbetalingLinjeStatus.RETURNERT
            }

            service.oppgaver(oppgavetyper, setOf(), setOf(), setOf(), ansatt) shouldMatchAllOppgaver listOf(
                PartialOppgave(utbetaling.id, OppgaveType.UTBETALING_TIL_AVBRYTELSE),
            )
            service.oppgaver(
                setOf(OppgaveType.UTBETALING_RETURNERT),
                setOf(),
                setOf(),
                setOf(),
                ansatt,
            ).shouldBeEmpty()
            service.oppgaver(
                setOf(OppgaveType.UTBETALING_TIL_AVBRYTELSE),
                setOf(),
                setOf(),
                setOf(),
                ansatt,
            ) shouldMatchAllOppgaver listOf(PartialOppgave(utbetaling.id, OppgaveType.UTBETALING_TIL_AVBRYTELSE))

            database.api.transaction {
                val lagret = queries.utbetaling.get(utbetaling.id).shouldNotBeNull()
                queries.utbetaling.save(lagret.godkjennAvbrytelse(ansatt.navIdent).shouldBeRight())
                queries.utbetaling.get(utbetaling.id).shouldNotBeNull().status shouldBe UtbetalingStatusType.AVBRUTT
            }

            service.oppgaver(oppgavetyper, setOf(), setOf(), setOf(), ansatt).shouldBeEmpty()
        }

        test("filter for utbetaling til avbrytelse er tilgjengelig for attestant, ikke beslutter eller saksbehandler") {
            val service = OppgaverService(database.api, personaliaService)
            forAll(
                row(Rolle.OKONOMI_ATTESTANT_GRUPPETILTAK, listOf(OppgaveType.UTBETALING_TIL_AVBRYTELSE)),
                row(Rolle.OKONOMI_BESLUTTER_GRUPPETILTAK, emptyList()),
                row(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK, emptyList()),
            ) { rolle, forventet ->
                val ansatt = NavAnsattFixture.MikkeMus.medRoller(setOf(NavAnsattRolle.generell(rolle)))
                service.getOppgavetyper(ansatt)
                    .map { it.type }
                    .filter { it == OppgaveType.UTBETALING_TIL_AVBRYTELSE } shouldBe forventet
            }
        }

        test("enkeltplassutbetaling til behandling krever enkeltplass-saksbehandler") {
            val enkeltplassSaksbehandler = NavAnsattFixture.DonaldDuck.medRoller(
                setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS)),
            )
            val saksbehandler = NavAnsattFixture.DonaldDuck.medRoller(
                setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK)),
            )
            val utbetaling = UtbetalingFixtures.utbetaling1.copy(
                gjennomforingId = GjennomforingDboFixtures.EnkelAmo.id,
                status = UtbetalingStatusType.TIL_BEHANDLING,
            )
            MulighetsrommetTestDomain(
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
                utbetalinger = listOf(utbetaling),
            ).initialize(database.api)

            val service = OppgaverService(database.api, personaliaService)

            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.UTBETALING_TIL_BEHANDLING),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = enkeltplassSaksbehandler,
            ) shouldMatchAllOppgaver listOf(PartialOppgave(utbetaling.id, OppgaveType.UTBETALING_TIL_BEHANDLING))

            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.UTBETALING_TIL_BEHANDLING),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = saksbehandler,
            ).shouldBeEmpty()
        }

        test("Skal hente oppgaver for utbetalinger med filter") {
            val tilAvbrytelseId = UUID.randomUUID()

            MulighetsrommetTestDomain(
                ansatte = listOf(NavAnsattFixture.DonaldDuck, NavAnsattFixture.MikkeMus),
                arrangorer = listOf(ArrangorFixtures.hovedenhet, underenhet1),
                avtaler = listOf(AvtaleFixtures.AFT, AvtaleFixtures.VTA),
                navEnheter = listOf(
                    NavEnhetFixtures.Innlandet,
                    NavEnhetFixtures.Gjovik,
                    NavEnhetFixtures.Oslo,
                    NavEnhetFixtures.TiltakOslo,
                ),
                gjennomforinger = listOf(AFT1, VTA1.copy(ansvarligEnhet = NavEnhetFixtures.TiltakOslo.enhetsnummer)),
                tilsagn = listOf(
                    TilsagnFixtures.Tilsagn1.copy(
                        gjennomforingId = AFT1.id,
                        kostnadssted = NavEnhetFixtures.Innlandet.enhetsnummer,
                        lopenummer = 1,
                        bestillingsnummer = "A-1",
                    ),
                    TilsagnFixtures.Tilsagn2.copy(
                        gjennomforingId = VTA1.id,
                        kostnadssted = NavEnhetFixtures.TiltakOslo.enhetsnummer,
                        lopenummer = 2,
                        bestillingsnummer = "A-2",
                    ),
                ),
                utbetalinger = listOf(
                    UtbetalingFixtures.utbetaling1.copy(
                        status = UtbetalingStatusType.TIL_BEHANDLING,
                        gjennomforingId = AFT1.id,
                        periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
                    ),
                    UtbetalingFixtures.utbetaling2.copy(
                        status = UtbetalingStatusType.FERDIG_BEHANDLET,
                        gjennomforingId = AFT1.id,
                        periode = Periode.forMonthOf(LocalDate.of(2025, 2, 1)),
                    ),
                    UtbetalingFixtures.utbetaling3.copy(
                        status = UtbetalingStatusType.TIL_BEHANDLING,
                        gjennomforingId = VTA1.id,
                        periode = Periode.forMonthOf(LocalDate.of(2025, 3, 1)),
                    ),
                    UtbetalingFixtures.utbetaling3.copy(
                        id = tilAvbrytelseId,
                        status = UtbetalingStatusType.TIL_BEHANDLING,
                        gjennomforingId = VTA1.id,
                        periode = Periode.forMonthOf(LocalDate.of(2025, 3, 1)),
                    ),
                ),
                utbetalingLinjer = listOf(
                    UtbetalingFixtures.utbetalingLinje1.copy(utbetalingId = UtbetalingFixtures.utbetaling2.id),
                ),
            ) {
                setTilsagnStatus(TilsagnFixtures.Tilsagn1, TilsagnStatus.GODKJENT)
                setTilsagnStatus(TilsagnFixtures.Tilsagn2, TilsagnStatus.GODKJENT)
                setUtbetalingLinjeStatus(UtbetalingFixtures.utbetalingLinje1, UtbetalingLinjeStatus.GODKJENT)
                val utbetaling = queries.utbetaling.get(tilAvbrytelseId).shouldNotBeNull()
                utbetaling.settTilAbrytelse(
                    agent = NavAnsattFixture.DonaldDuck.navIdent,
                    aarsaker = listOf("ANNET"),
                    begrunnelse = "Skal ikke utbetales",
                ).map { queries.utbetaling.save(it) }.shouldBeRight()
            }.initialize(database.api)

            val service = OppgaverService(database.api, personaliaService)

            val oppgaver = service.oppgaver(
                oppgavetyper = setOf(),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    roller = setOf(
                        NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK),
                        NavAnsattRolle.kontorspesifikk(
                            Rolle.OKONOMI_ATTESTANT_GRUPPETILTAK,
                            setOf(NavEnhetNummer("0400")),
                        ),
                    ),
                ),
            )
            oppgaver shouldMatchAllOppgaver listOf(
                PartialOppgave(UtbetalingFixtures.utbetaling1.id, OppgaveType.UTBETALING_TIL_BEHANDLING),
                PartialOppgave(UtbetalingFixtures.utbetaling3.id, OppgaveType.UTBETALING_TIL_BEHANDLING),
            )

            service.oppgaver(
                oppgavetyper = setOf(),
                tiltakskoder = setOf(),
                navEnheter = setOf(NavEnhetFixtures.Innlandet.enhetsnummer),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    roller = setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK)),
                ),
            ) shouldMatchAllOppgaver listOf(
                PartialOppgave(UtbetalingFixtures.utbetaling1.id, OppgaveType.UTBETALING_TIL_BEHANDLING),
            )

            service.oppgaver(
                oppgavetyper = setOf(),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    roller = setOf(
                        NavAnsattRolle.kontorspesifikk(
                            Rolle.OKONOMI_ATTESTANT_GRUPPETILTAK,
                            setOf(NavEnhetFixtures.TiltakOslo.enhetsnummer),
                        ),
                    ),
                ),
            ) shouldMatchAllOppgaver listOf(
                PartialOppgave(tilAvbrytelseId, OppgaveType.UTBETALING_TIL_AVBRYTELSE),
            )

            service.oppgaver(
                oppgavetyper = setOf(),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    roller = setOf(NavAnsattRolle.generell(Rolle.OKONOMI_ATTESTANT_GRUPPETILTAK)),
                ),
            ) shouldHaveSize 1

            service.oppgaver(
                oppgavetyper = setOf(),
                tiltakskoder = setOf(Tiltakskode.ARBEIDSFORBEREDENDE_TRENING),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    roller = setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK)),
                ),
            ) shouldMatchAllOppgaver listOf(
                PartialOppgave(UtbetalingFixtures.utbetaling1.id, OppgaveType.UTBETALING_TIL_BEHANDLING),
            )
        }

        test("avbrytelsesoppgave krever attestant ved ansvarlig enhet, ikke tilsagnets kostnadssted") {
            val utbetaling = UtbetalingFixtures.utbetaling1.copy(status = UtbetalingStatusType.TIL_BEHANDLING)
            MulighetsrommetTestDomain(
                navEnheter = listOf(NavEnhetFixtures.Innlandet, NavEnhetFixtures.Gjovik, NavEnhetFixtures.Oslo),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1.copy(ansvarligEnhet = NavEnhetFixtures.Oslo.enhetsnummer)),
                tilsagn = listOf(TilsagnFixtures.Tilsagn1.copy(kostnadssted = NavEnhetFixtures.Innlandet.enhetsnummer)),
                utbetalinger = listOf(utbetaling),
            ) {
                val lagret = queries.utbetaling.get(utbetaling.id).shouldNotBeNull()
                queries.utbetaling.save(
                    lagret.settTilAbrytelse(
                        agent = NavAnsattFixture.DonaldDuck.navIdent,
                        aarsaker = listOf("ANNET"),
                        begrunnelse = "Skal ikke utbetales",
                    ).shouldBeRight(),
                )
            }.initialize(database.api)

            val service = OppgaverService(database.api, personaliaService)
            forAll(
                row(
                    NavAnsattFixture.MikkeMus,
                    NavEnhetFixtures.Oslo.enhetsnummer,
                    listOf(PartialOppgave(utbetaling.id, OppgaveType.UTBETALING_TIL_AVBRYTELSE)),
                ),
                row(NavAnsattFixture.MikkeMus, NavEnhetFixtures.Innlandet.enhetsnummer, emptyList()),
                row(NavAnsattFixture.DonaldDuck, NavEnhetFixtures.Oslo.enhetsnummer, emptyList()),
            ) { ansatt, enhet, forventet ->
                val attestant = ansatt.medRoller(
                    setOf(NavAnsattRolle.kontorspesifikk(Rolle.OKONOMI_ATTESTANT_GRUPPETILTAK, setOf(enhet))),
                )
                service.oppgaver(
                    oppgavetyper = setOf(OppgaveType.UTBETALING_TIL_AVBRYTELSE),
                    tiltakskoder = setOf(),
                    navEnheter = setOf(),
                    arrangorer = setOf(),
                    ansatt = attestant,
                ) shouldMatchAllOppgaver forventet
            }
        }

        test("Skal bruke gjennomføringens Nav-enheter for utbetaling uten tilsagn") {
            MulighetsrommetTestDomain(
                avtaler = listOf(AvtaleFixtures.AFT),
                navEnheter = listOf(
                    NavEnhetFixtures.Innlandet,
                    NavEnhetFixtures.Gjovik,
                    NavEnhetFixtures.Oslo,
                    NavEnhetFixtures.TiltakOslo,
                ),
                gjennomforinger = listOf(AFT1),
                utbetalinger = listOf(
                    UtbetalingFixtures.utbetaling1.copy(
                        status = UtbetalingStatusType.TIL_BEHANDLING,
                        gjennomforingId = AFT1.id,
                    ),
                ),
                additionalSetup = {
                    queries.gjennomforing.setNavEnheter(
                        AFT1.id,
                        setOf(NavEnhetFixtures.TiltakOslo.enhetsnummer),
                    )
                },
            ).initialize(database.api)

            val service = OppgaverService(database.api, personaliaService)

            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.UTBETALING_TIL_BEHANDLING),
                tiltakskoder = setOf(),
                navEnheter = setOf(NavEnhetFixtures.TiltakOslo.enhetsnummer),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    roller = setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK)),
                ),
            ) shouldMatchAllOppgaver listOf(
                PartialOppgave(UtbetalingFixtures.utbetaling1.id, OppgaveType.UTBETALING_TIL_BEHANDLING),
            )
        }
    }

    context("utbetaling mangler tilsagn") {
        test("Skal hente oppgave for utbetaling som er blokkert på grunn av manglende tilsagn") {
            val utbetaling4id = UUID.randomUUID()
            MulighetsrommetTestDomain(
                ansatte = listOf(NavAnsattFixture.DonaldDuck, NavAnsattFixture.MikkeMus),
                arrangorer = listOf(ArrangorFixtures.hovedenhet, underenhet1),
                avtaler = listOf(AvtaleFixtures.AFT, AvtaleFixtures.VTA),
                navEnheter = listOf(
                    NavEnhetFixtures.Innlandet,
                    NavEnhetFixtures.Gjovik,
                    NavEnhetFixtures.Oslo,
                    NavEnhetFixtures.TiltakOslo,
                ),
                gjennomforinger = listOf(AFT1, VTA1),
                utbetalinger = listOf(
                    UtbetalingFixtures.utbetaling1.copy(
                        status = UtbetalingStatusType.GENERERT,
                        gjennomforingId = AFT1.id,
                        periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
                    ),
                    UtbetalingFixtures.utbetaling3.copy(
                        status = UtbetalingStatusType.GENERERT,
                        gjennomforingId = VTA1.id,
                        periode = Periode.forMonthOf(LocalDate.of(2025, 2, 1)),
                    ),
                    UtbetalingFixtures.utbetaling2.copy(
                        status = UtbetalingStatusType.GENERERT,
                        gjennomforingId = AFT1.id,
                        periode = Periode.forMonthOf(LocalDate.of(2025, 3, 1)),
                    ),
                    UtbetalingFixtures.utbetaling1.copy(
                        id = utbetaling4id,
                        status = UtbetalingStatusType.AVBRUTT,
                        gjennomforingId = AFT1.id,
                        periode = Periode.forMonthOf(LocalDate.of(2025, 3, 1)),
                    ),
                ),
                additionalSetup = {
                    // Bare utbetaling1 og utbetaling3 er blokkert på grunn av manglende tilsagn
                    queries.utbetaling.setBlokkeringer(
                        UtbetalingFixtures.utbetaling1.id,
                        setOf(Utbetaling.Blokkering.MANGLER_TILSAGN),
                    )
                    queries.utbetaling.setBlokkeringer(
                        UtbetalingFixtures.utbetaling3.id,
                        setOf(Utbetaling.Blokkering.MANGLER_TILSAGN),
                    )
                    queries.utbetaling.setBlokkeringer(
                        utbetaling4id,
                        setOf(Utbetaling.Blokkering.MANGLER_TILSAGN),
                    )
                },
            ).initialize(database.api)

            val service = OppgaverService(database.api, personaliaService)

            // Skal se oppgave for begge blokkerte utbetalinger, men ikke for utbetaling2 som ikke er blokkert og u4 som ikke har riktig status
            service.oppgaver(
                oppgavetyper = setOf(),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    roller = setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK)),
                ),
            ) shouldMatchAllOppgaver listOf(
                PartialOppgave(UtbetalingFixtures.utbetaling1.id, OppgaveType.UTBETALING_MANGLER_TILSAGN),
                PartialOppgave(UtbetalingFixtures.utbetaling3.id, OppgaveType.UTBETALING_MANGLER_TILSAGN),
            )

            // Skal kunne filtrere på oppgavetype
            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.UTBETALING_MANGLER_TILSAGN),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    roller = setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK)),
                ),
            ) shouldMatchAllOppgaver listOf(
                PartialOppgave(UtbetalingFixtures.utbetaling1.id, OppgaveType.UTBETALING_MANGLER_TILSAGN),
                PartialOppgave(UtbetalingFixtures.utbetaling3.id, OppgaveType.UTBETALING_MANGLER_TILSAGN),
            )
        }
    }

    context("deltaker mangler tilsagn") {
        test("ingen oppgave for deltaker med godkjent eller oppgjort ordinært tilsagn") {
            val prismodell = Prismodell.TilsagnPerDeltaker(
                id = UUID.randomUUID(),
                valuta = Valuta.NOK,
                prisbetingelser = null,
            )
            val gjennomforing = GjennomforingDboFixtures.GruppeAmo1.copy(prismodellId = prismodell.id)
            val deltakerMedTilsagn = DeltakerFixtures.createDeltaker(
                gjennomforingId = gjennomforing.id,
                startDato = LocalDate.of(2025, 1, 1),
                sluttDato = LocalDate.of(2025, 3, 31),
            )
            val deltakerUtenTilsagn = DeltakerFixtures.createDeltaker(
                gjennomforingId = gjennomforing.id,
                startDato = LocalDate.of(2025, 1, 1),
                sluttDato = LocalDate.of(2025, 3, 31),
            )
            val tilsagn = TilsagnFixtures.createTilsagn(gjennomforingId = gjennomforing.id, lopenummer = 1).copy(
                deltakere = listOf(TilsagnDbo.Deltaker(deltakerMedTilsagn.id, innholdAnnet = null)),
            )

            MulighetsrommetTestDomain(
                avtaler = listOf(AvtaleFixtures.gruppeAmo),
                prismodeller = listOf(prismodell),
                gjennomforinger = listOf(gjennomforing),
                deltakere = listOf(deltakerMedTilsagn, deltakerUtenTilsagn),
                tilsagn = listOf(tilsagn),
            ).initialize(database.api)

            val service = OppgaverService(database.api, personaliaService)
            val ansatt = NavAnsattFixture.DonaldDuck.medRoller(
                setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK)),
            )

            forAll(
                row(TilsagnStatus.GODKJENT),
                row(TilsagnStatus.OPPGJORT),
            ) { status ->
                database.api.transaction {
                    queries.tilsagn.setStatus(tilsagn.id, status)
                }

                service.oppgaver(
                    oppgavetyper = setOf(OppgaveType.DELTAKER_MANGLER_TILSAGN),
                    tiltakskoder = setOf(),
                    navEnheter = setOf(),
                    arrangorer = setOf(),
                    ansatt = ansatt,
                ) shouldMatchAllOppgaver listOf(
                    PartialOppgave(deltakerUtenTilsagn.id, OppgaveType.DELTAKER_MANGLER_TILSAGN),
                )
            }
        }

        test("oppgave for deltaker som bare har ekstratilsagn når prismodellen krever tilsagn per deltaker") {
            val prismodell = Prismodell.TilsagnPerDeltaker(
                id = UUID.randomUUID(),
                valuta = Valuta.NOK,
                prisbetingelser = null,
            )
            val gjennomforing = GjennomforingDboFixtures.GruppeAmo1.copy(prismodellId = prismodell.id)
            val deltakerMedEkstratilsagn = DeltakerFixtures.createDeltaker(
                gjennomforingId = gjennomforing.id,
                startDato = LocalDate.of(2025, 1, 1),
                sluttDato = LocalDate.of(2025, 3, 31),
            )
            val ekstratilsagn = TilsagnFixtures.createTilsagn(
                gjennomforingId = gjennomforing.id,
                lopenummer = 1,
                type = TilsagnType.EKSTRATILSAGN,
            ).copy(
                deltakere = listOf(TilsagnDbo.Deltaker(deltakerMedEkstratilsagn.id, innholdAnnet = null)),
            )

            MulighetsrommetTestDomain(
                avtaler = listOf(AvtaleFixtures.gruppeAmo),
                prismodeller = listOf(prismodell),
                gjennomforinger = listOf(gjennomforing),
                deltakere = listOf(deltakerMedEkstratilsagn),
                tilsagn = listOf(ekstratilsagn),
            ) {
                setTilsagnStatus(ekstratilsagn, TilsagnStatus.GODKJENT)
            }.initialize(database.api)

            val oppgaver = OppgaverService(database.api, personaliaService).oppgaver(
                oppgavetyper = setOf(OppgaveType.DELTAKER_MANGLER_TILSAGN),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.DonaldDuck.medRoller(
                    setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK)),
                ),
            )

            oppgaver shouldMatchAllOppgaver listOf(
                PartialOppgave(deltakerMedEkstratilsagn.id, OppgaveType.DELTAKER_MANGLER_TILSAGN),
            )
            oppgaver.single().link.link shouldBe "/gjennomforinger/${gjennomforing.id}/tilsagn/opprett-tilsagn" +
                "?type=TILSAGN&periodeStart=2025-01-01&periodeSlutt=2025-03-31&deltakerId=${deltakerMedEkstratilsagn.id}" +
                "&kostnadssted=0400"
        }

        test("oppgave for deltaker med annullert ordinært tilsagn når prismodellen krever tilsagn per deltaker") {
            val prismodell = Prismodell.TilsagnPerDeltaker(
                id = UUID.randomUUID(),
                valuta = Valuta.NOK,
                prisbetingelser = null,
            )
            val gjennomforing = GjennomforingDboFixtures.GruppeAmo1.copy(prismodellId = prismodell.id)
            val deltakerMedAnnullertTilsagn = DeltakerFixtures.createDeltaker(
                gjennomforingId = gjennomforing.id,
                startDato = LocalDate.of(2025, 1, 1),
                sluttDato = LocalDate.of(2025, 3, 31),
            )
            val tilsagn = TilsagnFixtures.createTilsagn(gjennomforingId = gjennomforing.id, lopenummer = 1).copy(
                deltakere = listOf(TilsagnDbo.Deltaker(deltakerMedAnnullertTilsagn.id, innholdAnnet = null)),
            )

            MulighetsrommetTestDomain(
                avtaler = listOf(AvtaleFixtures.gruppeAmo),
                prismodeller = listOf(prismodell),
                gjennomforinger = listOf(gjennomforing),
                deltakere = listOf(deltakerMedAnnullertTilsagn),
                tilsagn = listOf(tilsagn),
            ) {
                setTilsagnStatus(tilsagn, TilsagnStatus.ANNULLERT)
            }.initialize(database.api)

            val oppgaver = OppgaverService(database.api, personaliaService).oppgaver(
                oppgavetyper = setOf(OppgaveType.DELTAKER_MANGLER_TILSAGN),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.DonaldDuck.medRoller(
                    setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK)),
                ),
            )

            oppgaver shouldMatchAllOppgaver listOf(
                PartialOppgave(deltakerMedAnnullertTilsagn.id, OppgaveType.DELTAKER_MANGLER_TILSAGN),
            )
        }

        test("bruker oppfølgingsenhet for filtrering når prismodell er tilsagn per deltaker") {
            val prismodell = Prismodell.TilsagnPerDeltaker(
                id = UUID.randomUUID(),
                valuta = Valuta.NOK,
                prisbetingelser = null,
            )
            val gjennomforing = GjennomforingDboFixtures.GruppeAmo1.copy(
                prismodellId = prismodell.id,
                ansvarligEnhet = NavEnhetFixtures.Innlandet.enhetsnummer,
            )
            val deltaker = DeltakerFixtures.createDeltaker(
                gjennomforingId = gjennomforing.id,
                startDato = LocalDate.of(2025, 1, 1),
                sluttDato = LocalDate.of(2025, 3, 31),
            )
            MulighetsrommetTestDomain(
                avtaler = listOf(AvtaleFixtures.gruppeAmo),
                prismodeller = listOf(prismodell),
                gjennomforinger = listOf(gjennomforing),
                deltakere = listOf(deltaker),
            ).initialize(database.api)
            val ansatt = NavAnsattFixture.DonaldDuck.medRoller(
                setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK)),
            )

            coEvery {
                personaliaService.getOppfolgingsenheter(listOf(deltaker.id))
            } returns mapOf(deltaker.id to NavEnhetFixtures.Gjovik.toDto()).right()
            val service = OppgaverService(database.api, personaliaService)

            val oppgaver = service.oppgaver(
                oppgavetyper = setOf(OppgaveType.DELTAKER_MANGLER_TILSAGN),
                tiltakskoder = setOf(),
                navEnheter = setOf(NavEnhetNummer("0502")),
                arrangorer = setOf(),
                ansatt = ansatt,
            )

            oppgaver shouldHaveSize 1
            oppgaver.single().enheter shouldBe listOf(OppgaveEnhet(NavEnhetNummer("0502"), "Nav Gjøvik"))
            oppgaver.single().link.link shouldEndWith "&kostnadssted=0502"

            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.DELTAKER_MANGLER_TILSAGN),
                tiltakskoder = setOf(),
                navEnheter = setOf(NavEnhetNummer("0400")),
                arrangorer = setOf(),
                ansatt = ansatt,
            ).shouldBeEmpty()
        }

        test("bruker ansvarlig enhet når oppfølgingsenhet ikke kan hentes") {
            val prismodell = Prismodell.TilsagnPerDeltaker(
                id = UUID.randomUUID(),
                valuta = Valuta.NOK,
                prisbetingelser = null,
            )
            val gjennomforing = GjennomforingDboFixtures.GruppeAmo1.copy(
                prismodellId = prismodell.id,
                ansvarligEnhet = NavEnhetFixtures.Innlandet.enhetsnummer,
            )
            val deltaker = DeltakerFixtures.createDeltaker(
                gjennomforingId = gjennomforing.id,
                startDato = LocalDate.of(2025, 1, 1),
                sluttDato = LocalDate.of(2025, 3, 31),
            )
            MulighetsrommetTestDomain(
                avtaler = listOf(AvtaleFixtures.gruppeAmo),
                prismodeller = listOf(prismodell),
                gjennomforinger = listOf(gjennomforing),
                deltakere = listOf(deltaker),
            ).initialize(database.api)
            val ansatt = NavAnsattFixture.DonaldDuck.medRoller(
                setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK)),
            )

            coEvery {
                personaliaService.getOppfolgingsenheter(listOf(deltaker.id))
            } returns AmtDeltakerError.Error.left()
            val service = OppgaverService(database.api, personaliaService)

            val oppgaver = service.oppgaver(
                oppgavetyper = setOf(OppgaveType.DELTAKER_MANGLER_TILSAGN),
                tiltakskoder = setOf(),
                navEnheter = setOf(NavEnhetNummer("0400")),
                arrangorer = setOf(),
                ansatt = ansatt,
            )

            oppgaver shouldHaveSize 1
            oppgaver.single().enheter shouldBe listOf(
                OppgaveEnhet(NavEnhetNummer("0400"), NavEnhetFixtures.Innlandet.navn),
            )
        }

        test("henter ikke oppfølgingsenhet når oppgavetypen ikke er valgt") {
            val prismodell = Prismodell.TilsagnPerDeltaker(
                id = UUID.randomUUID(),
                valuta = Valuta.NOK,
                prisbetingelser = null,
            )
            val gjennomforing = GjennomforingDboFixtures.GruppeAmo1.copy(
                prismodellId = prismodell.id,
                ansvarligEnhet = NavEnhetFixtures.Innlandet.enhetsnummer,
            )
            val deltaker = DeltakerFixtures.createDeltaker(
                gjennomforingId = gjennomforing.id,
                startDato = LocalDate.of(2025, 1, 1),
                sluttDato = LocalDate.of(2025, 3, 31),
            )
            MulighetsrommetTestDomain(
                avtaler = listOf(AvtaleFixtures.gruppeAmo),
                prismodeller = listOf(prismodell),
                gjennomforinger = listOf(gjennomforing),
                deltakere = listOf(deltaker),
            ).initialize(database.api)
            val ansatt = NavAnsattFixture.DonaldDuck.medRoller(
                setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK)),
            )

            OppgaverService(database.api, personaliaService).oppgaver(
                oppgavetyper = setOf(OppgaveType.TILSAGN_TIL_GODKJENNING),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = ansatt,
            )

            coVerify(exactly = 0) { personaliaService.getOppfolgingsenheter(any()) }
        }

        test("ordinær annen avtalt pris gir ikke oppgave per deltaker") {
            val prismodell = PrismodellFixtures.AnnenAvtaltPris.copy(id = UUID.randomUUID())
            val gjennomforing = GjennomforingDboFixtures.GruppeAmo1.copy(prismodellId = prismodell.id)
            val deltaker = DeltakerFixtures.createDeltaker(
                gjennomforingId = gjennomforing.id,
                startDato = LocalDate.of(2025, 1, 1),
                sluttDato = LocalDate.of(2025, 3, 31),
            )

            MulighetsrommetTestDomain(
                avtaler = listOf(AvtaleFixtures.gruppeAmo),
                prismodeller = listOf(prismodell),
                gjennomforinger = listOf(gjennomforing),
                deltakere = listOf(deltaker),
            ).initialize(database.api)

            val oppgaver = OppgaverService(database.api, personaliaService).oppgaver(
                oppgavetyper = setOf(OppgaveType.DELTAKER_MANGLER_TILSAGN),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.DonaldDuck.medRoller(
                    setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK)),
                ),
            )

            oppgaver.shouldBeEmpty()
        }

        test("ingen oppgave for enkeltplass uten tilsagn når deltakelsen er fullført") {
            val enkeltplass = GjennomforingDboFixtures.EnkelAmo
            val deltaker = DeltakerFixtures.createDeltaker(
                gjennomforingId = enkeltplass.id,
                status = DeltakerStatusType.FULLFORT,
                startDato = LocalDate.of(2025, 1, 1),
                sluttDato = LocalDate.of(2025, 3, 31),
                endretTidspunkt = Instant.parse("2025-03-31T12:00:00Z"),
            )
            MulighetsrommetTestDomain(
                gjennomforinger = listOf(enkeltplass),
                deltakere = listOf(deltaker),
            ).initialize(database.api)

            val oppgaver = OppgaverService(database.api, personaliaService).oppgaver(
                oppgavetyper = setOf(OppgaveType.DELTAKER_MANGLER_TILSAGN),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.DonaldDuck.medRoller(
                    setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS)),
                ),
            )

            oppgaver.shouldBeEmpty()
        }

        test("én oppgave per enkeltplass uten ordinært tilsagn") {
            val enkeltplass = GjennomforingDboFixtures.EnkelAmo

            MulighetsrommetTestDomain(
                gjennomforinger = listOf(enkeltplass),
                deltakere = listOf(DeltakerFixtures.createDeltaker(gjennomforingId = enkeltplass.id)),
            ).initialize(database.api)

            val service = OppgaverService(database.api, personaliaService)
            val saksbehandlerEnkeltplass = NavAnsattFixture.DonaldDuck.medRoller(
                setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS)),
            )

            val oppgaver = service.oppgaver(
                oppgavetyper = setOf(OppgaveType.DELTAKER_MANGLER_TILSAGN),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = saksbehandlerEnkeltplass,
            )
            oppgaver shouldMatchAllOppgaver listOf(
                PartialOppgave(enkeltplass.id, OppgaveType.DELTAKER_MANGLER_TILSAGN),
            )
            oppgaver.single().link.link shouldBe "/gjennomforinger/${enkeltplass.id}/tilsagn/opprett-tilsagn?type=TILSAGN"

            val oppgaverForAnsvarligEnhet = service.oppgaver(
                oppgavetyper = setOf(OppgaveType.DELTAKER_MANGLER_TILSAGN),
                tiltakskoder = setOf(),
                navEnheter = setOf(NavEnhetNummer("0400")),
                arrangorer = setOf(),
                ansatt = saksbehandlerEnkeltplass,
            )
            oppgaverForAnsvarligEnhet shouldHaveSize 1

            val oppgaverForAnnenEnhet = service.oppgaver(
                oppgavetyper = setOf(OppgaveType.DELTAKER_MANGLER_TILSAGN),
                tiltakskoder = setOf(),
                navEnheter = setOf(NavEnhetFixtures.Gjovik.enhetsnummer),
                arrangorer = setOf(),
                ansatt = saksbehandlerEnkeltplass,
            )
            oppgaverForAnnenEnhet.shouldBeEmpty()

            database.run {
                val tilsagn = TilsagnFixtures.createTilsagn(gjennomforingId = enkeltplass.id, lopenummer = 1)
                queries.tilsagn.upsert(tilsagn)
                setTilsagnStatus(tilsagn, TilsagnStatus.GODKJENT)
            }

            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.DELTAKER_MANGLER_TILSAGN),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = saksbehandlerEnkeltplass,
            ).shouldBeEmpty()
        }

        test("ingen tilsagnoppgave for enkeltplass med okonomi eller prisendring som ikke er godkjent") {
            val enkeltplass = GjennomforingDboFixtures.EnkelAmo

            MulighetsrommetTestDomain(
                gjennomforinger = listOf(enkeltplass),
                deltakere = listOf(DeltakerFixtures.createDeltaker(gjennomforingId = enkeltplass.id)),
            ) {
                setTilBehandling(
                    enkeltplass.id,
                    TotrinnskontrollType.ENKELTPLASS_PRISENDRING,
                    behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                )
            }.initialize(database.api)

            OppgaverService(database.api, personaliaService).oppgaver(
                oppgavetyper = setOf(OppgaveType.DELTAKER_MANGLER_TILSAGN),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.DonaldDuck.medRoller(
                    setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS)),
                ),
            ).shouldBeEmpty()
        }
    }

    context("avtaler") {
        test("oppgaver når aktive avtaler mangler administrator") {
            MulighetsrommetTestDomain(
                ansatte = listOf(NavAnsattFixture.DonaldDuck, NavAnsattFixture.MikkeMus),
                avtaler = listOf(
                    AvtaleFixtures.AFT.copy(
                        administratorer = emptySet(),
                    ),
                    AvtaleFixtures.gruppeAmo.copy(
                        administratorer = emptySet(),
                        status = AvtaleStatus.Avsluttet,
                    ),
                    AvtaleFixtures.VTA.copy(
                        administratorer = setOf(NavAnsattFixture.DonaldDuck.navIdent),
                    ),
                ),
            ).initialize(database.api)

            val service = OppgaverService(database.api, personaliaService)

            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.AVTALE_MANGLER_ADMINISTRATOR),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    roller = setOf(NavAnsattRolle.generell(Rolle.AVTALER_SKRIV)),
                ),
            ) shouldMatchAllOppgaver listOf(
                PartialOppgave(
                    AvtaleFixtures.AFT.id,
                    OppgaveType.AVTALE_MANGLER_ADMINISTRATOR,
                ),
            )

            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.AVTALE_MANGLER_ADMINISTRATOR),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    roller = emptySet(),
                ),
            ) shouldHaveSize 0
        }
    }

    context("enkeltplasser") {
        val beslutterEnkeltplass = NavAnsattRolle.kontorspesifikk(
            Rolle.OKONOMI_BESLUTTER_ENKELTPLASS,
            setOf(NavEnhetFixtures.Innlandet.enhetsnummer),
        )
        val saksbehandlerEnkeltplass = NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS)

        test("oppgavetyper følger rollene for enkeltplass") {
            val service = OppgaverService(database.api, personaliaService)

            service.getOppgavetyper(
                NavAnsattFixture.DonaldDuck.medRoller(setOf(saksbehandlerEnkeltplass)),
            ).map { it.type } shouldBe listOf(
                OppgaveType.TILSAGN_RETURNERT,
                OppgaveType.DELTAKER_MANGLER_TILSAGN,
                OppgaveType.UTBETALING_TIL_BEHANDLING,
                OppgaveType.UTBETALING_RETURNERT,
                OppgaveType.TILSKUDDBEHANDLING_RETURNERT,
            )

            service.getOppgavetyper(
                NavAnsattFixture.MikkeMus.medRoller(setOf(beslutterEnkeltplass)),
            ).map { it.type } shouldBe listOf(
                OppgaveType.TILSAGN_TIL_GODKJENNING,
                OppgaveType.TILSAGN_TIL_ANNULLERING,
                OppgaveType.TILSAGN_TIL_OPPGJOR,
                OppgaveType.UTBETALING_TIL_GODKJENNING,
                OppgaveType.ENKELTPLASS_TIL_GODKJENNING,
                OppgaveType.ENKELTPLASS_SATT_PA_VENT,
                OppgaveType.TILSKUDDBEHANDLING_TIL_GODKJENNING,
            )
        }

        test("beslutter som ikke har opprettet enkeltplass ser oppgave for enkeltplass til godkjenning") {
            val service = OppgaverService(database.api, personaliaService)

            MulighetsrommetTestDomain(
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
                deltakere = listOf(
                    DeltakerFixtures.createDeltaker(
                        gjennomforingId = GjennomforingDboFixtures.EnkelAmo.id,
                    ),
                ),
            ) {
                setTilBehandling(
                    GjennomforingDboFixtures.EnkelAmo.id,
                    TotrinnskontrollType.ENKELTPLASS_OKONOMI,
                    behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                )
            }.initialize(database.api)

            service.oppgaver(
                oppgavetyper = setOf(),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(setOf(beslutterEnkeltplass)),
            ) shouldMatchAllOppgaver listOf(
                PartialOppgave(GjennomforingDboFixtures.EnkelAmo.id, OppgaveType.ENKELTPLASS_TIL_GODKJENNING),
            )
        }

        test("enkeltplass til godkjenning vises ikke når deltaker mangler") {
            val service = OppgaverService(database.api, personaliaService)

            MulighetsrommetTestDomain(
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
            ) {
                setTilBehandling(
                    GjennomforingDboFixtures.EnkelAmo.id,
                    TotrinnskontrollType.ENKELTPLASS_OKONOMI,
                    behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                )
            }.initialize(database.api)

            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.ENKELTPLASS_TIL_GODKJENNING),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(setOf(beslutterEnkeltplass)),
            ).shouldBeEmpty()
        }

        test("beslutter som har opprettet enkeltplass ser ikke oppgave") {
            val service = OppgaverService(database.api, personaliaService)

            MulighetsrommetTestDomain(
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
            ) {
                setTilBehandling(
                    GjennomforingDboFixtures.EnkelAmo.id,
                    TotrinnskontrollType.ENKELTPLASS_OKONOMI,
                    behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                )
            }.initialize(database.api)

            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.ENKELTPLASS_TIL_GODKJENNING),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.DonaldDuck.medRoller(
                    roller = setOf(beslutterEnkeltplass),
                ),
            ).shouldBeEmpty()
        }

        test("ansatt uten beslutter-rolle ser ikke oppgave") {
            val service = OppgaverService(database.api, personaliaService)

            MulighetsrommetTestDomain(
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
            ) {
                setTilBehandling(
                    GjennomforingDboFixtures.EnkelAmo.id,
                    TotrinnskontrollType.ENKELTPLASS_OKONOMI,
                    behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                )
            }.initialize(database.api)

            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.ENKELTPLASS_TIL_GODKJENNING),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    roller = setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK)),
                ),
            ).shouldBeEmpty()
        }

        test("beslutter uten tilgang til ansvarlig enhet ser ikke enkeltplass til godkjenning") {
            val service = OppgaverService(database.api, personaliaService)

            MulighetsrommetTestDomain(
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
            ) {
                setTilBehandling(
                    GjennomforingDboFixtures.EnkelAmo.id,
                    TotrinnskontrollType.ENKELTPLASS_OKONOMI,
                    behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                )
            }.initialize(database.api)

            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.ENKELTPLASS_TIL_GODKJENNING),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    roller = setOf(
                        NavAnsattRolle.kontorspesifikk(
                            Rolle.OKONOMI_BESLUTTER_ENKELTPLASS,
                            setOf(NavEnhetFixtures.Gjovik.enhetsnummer),
                        ),
                    ),
                ),
            ).shouldBeEmpty()
        }

        test("allerede godkjent enkeltplass gir ikke oppgave") {
            val service = OppgaverService(database.api, personaliaService)

            MulighetsrommetTestDomain(
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
            ) {
                setGodkjent(
                    GjennomforingDboFixtures.EnkelAmo.id,
                    TotrinnskontrollType.ENKELTPLASS_OKONOMI,
                    behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                    besluttetAv = NavAnsattFixture.MikkeMus.navIdent,
                )
            }.initialize(database.api)

            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.ENKELTPLASS_TIL_GODKJENNING),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    roller = setOf(beslutterEnkeltplass),
                ),
            ).shouldBeEmpty()
        }

        test("beslutter ser oppgave når enkeltplass er satt på vent") {
            val service = OppgaverService(database.api, personaliaService)

            MulighetsrommetTestDomain(
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
            ) {
                setPaVent(
                    GjennomforingDboFixtures.EnkelAmo.id,
                    TotrinnskontrollType.ENKELTPLASS_OKONOMI,
                    behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                    besluttetAv = NavAnsattFixture.MikkeMus.navIdent,
                )
            }.initialize(database.api)

            service.oppgaver(
                oppgavetyper = setOf(),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    roller = setOf(beslutterEnkeltplass),
                ),
            ) shouldMatchAllOppgaver listOf(
                PartialOppgave(GjennomforingDboFixtures.EnkelAmo.id, OppgaveType.ENKELTPLASS_SATT_PA_VENT),
            )
        }

        test("ansatt uten beslutter-rolle ser ikke satt-på-vent oppgave") {
            val service = OppgaverService(database.api, personaliaService)

            MulighetsrommetTestDomain(
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
            ) {
                setPaVent(
                    GjennomforingDboFixtures.EnkelAmo.id,
                    TotrinnskontrollType.ENKELTPLASS_OKONOMI,
                    behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                    besluttetAv = NavAnsattFixture.MikkeMus.navIdent,
                )
            }.initialize(database.api)

            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.ENKELTPLASS_SATT_PA_VENT),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.DonaldDuck.medRoller(setOf(saksbehandlerEnkeltplass)),
            ).shouldBeEmpty()
        }

        test("satt-på-vent enkeltplass vises ikke som til-godkjenning oppgave") {
            val service = OppgaverService(database.api, personaliaService)

            MulighetsrommetTestDomain(
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
            ) {
                setReturnert(
                    GjennomforingDboFixtures.EnkelAmo.id,
                    TotrinnskontrollType.ENKELTPLASS_OKONOMI,
                    behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                    besluttetAv = NavAnsattFixture.MikkeMus.navIdent,
                )
            }.initialize(database.api)

            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.ENKELTPLASS_TIL_GODKJENNING),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(setOf(beslutterEnkeltplass)),
            ).shouldBeEmpty()
        }

        test("beslutter ser oppgave for prisendring til godkjenning på enkeltplass") {
            val service = OppgaverService(database.api, personaliaService)

            MulighetsrommetTestDomain(
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
                deltakere = listOf(
                    DeltakerFixtures.createDeltaker(
                        id = UUID.randomUUID(),
                        gjennomforingId = GjennomforingDboFixtures.EnkelAmo.id,
                    ),
                ),
            ) {
                setGodkjent(
                    GjennomforingDboFixtures.EnkelAmo.id,
                    TotrinnskontrollType.ENKELTPLASS_OKONOMI,
                    behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                    besluttetAv = NavAnsattFixture.MikkeMus.navIdent,
                )
                setTilBehandling(
                    GjennomforingDboFixtures.EnkelAmo.id,
                    TotrinnskontrollType.ENKELTPLASS_PRISENDRING,
                    behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                )
            }.initialize(database.api)

            service.oppgaver(
                oppgavetyper = setOf(),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(setOf(beslutterEnkeltplass)),
            ) shouldMatchAllOppgaver listOf(
                PartialOppgave(GjennomforingDboFixtures.EnkelAmo.id, OppgaveType.ENKELTPLASS_TIL_GODKJENNING),
            )
        }

        test("beslutter ser oppgave for prisendring som er satt på vent") {
            val service = OppgaverService(database.api, personaliaService)

            MulighetsrommetTestDomain(
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
            ) {
                setGodkjent(
                    GjennomforingDboFixtures.EnkelAmo.id,
                    TotrinnskontrollType.ENKELTPLASS_OKONOMI,
                    behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                    besluttetAv = NavAnsattFixture.MikkeMus.navIdent,
                )
                setPaVent(
                    GjennomforingDboFixtures.EnkelAmo.id,
                    TotrinnskontrollType.ENKELTPLASS_PRISENDRING,
                    behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                    besluttetAv = NavAnsattFixture.MikkeMus.navIdent,
                )
            }.initialize(database.api)

            service.oppgaver(
                oppgavetyper = setOf(),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    roller = setOf(beslutterEnkeltplass),
                ),
            ) shouldMatchAllOppgaver listOf(
                PartialOppgave(GjennomforingDboFixtures.EnkelAmo.id, OppgaveType.ENKELTPLASS_SATT_PA_VENT),
            )
        }

        test("region-filter begrenser enkeltplass oppgaver til riktig region") {
            val service = OppgaverService(database.api, personaliaService)

            val enkeltplassInnlandet = GjennomforingDboFixtures.EnkelAmo.copy(
                ansvarligEnhet = NavEnhetFixtures.Innlandet.enhetsnummer,
            )
            val enkeltplassOslo = GjennomforingDboFixtures.EnkelAmo.copy(
                id = UUID.randomUUID(),
                ansvarligEnhet = NavEnhetFixtures.Oslo.enhetsnummer,
            )

            MulighetsrommetTestDomain(
                navEnheter = listOf(NavEnhetFixtures.Innlandet, NavEnhetFixtures.Gjovik, NavEnhetFixtures.Oslo),
                gjennomforinger = listOf(enkeltplassInnlandet, enkeltplassOslo),
                deltakere = listOf(
                    DeltakerFixtures.createDeltaker(
                        id = UUID.randomUUID(),
                        gjennomforingId = GjennomforingDboFixtures.EnkelAmo.id,
                    ),
                ),
            ) {
                setTilBehandling(
                    enkeltplassInnlandet.id,
                    TotrinnskontrollType.ENKELTPLASS_OKONOMI,
                    behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                )
                setTilBehandling(
                    enkeltplassOslo.id,
                    TotrinnskontrollType.ENKELTPLASS_OKONOMI,
                    behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                )
            }.initialize(database.api)

            service.oppgaver(
                oppgavetyper = setOf(),
                tiltakskoder = setOf(),
                navEnheter = setOf(NavEnhetFixtures.Innlandet.enhetsnummer),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(setOf(beslutterEnkeltplass)),
            ) shouldMatchAllOppgaver listOf(
                PartialOppgave(enkeltplassInnlandet.id, OppgaveType.ENKELTPLASS_TIL_GODKJENNING),
            )
        }
    }

    context("tilskuddsbehandlinger") {
        val beslutterEnkeltplass = NavAnsattRolle.kontorspesifikk(
            Rolle.OKONOMI_BESLUTTER_ENKELTPLASS,
            setOf(NavEnhetFixtures.Innlandet.enhetsnummer),
        )
        val saksbehandlerEnkeltplass = NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS)

        test("beslutter som ikke har opprettet behandling ser oppgave til godkjenning") {
            val service = OppgaverService(database.api, personaliaService)

            MulighetsrommetTestDomain(
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
            ) {
                queries.tilskuddBehandling.upsert(TilskuddFixtures.Behandling)
                setTilBehandling(
                    TilskuddFixtures.Behandling.id,
                    TotrinnskontrollType.TILSKUDD_OPPRETTELSE,
                    behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                )
            }.initialize(database.api)

            service.oppgaver(
                oppgavetyper = setOf(),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(setOf(beslutterEnkeltplass)),
            ) shouldMatchAllOppgaver listOf(
                PartialOppgave(TilskuddFixtures.Behandling.id, OppgaveType.TILSKUDDBEHANDLING_TIL_GODKJENNING),
            )
        }

        test("beslutter må ha tilgang til alle kostnadssteder for å se tilskuddsbehandling") {
            val service = OppgaverService(database.api, personaliaService)
            val behandling = TilskuddFixtures.Behandling.copy(
                tilskudd = listOf(
                    TilskuddFixtures.TilskuddVedtakInnvilgelse.copy(
                        kostnadssted = NavEnhetFixtures.Innlandet.enhetsnummer,
                    ),
                    TilskuddFixtures.TilskuddVedtakAvslag.copy(
                        kostnadssted = NavEnhetFixtures.Oslo.enhetsnummer,
                    ),
                ),
            )

            MulighetsrommetTestDomain(
                navEnheter = listOf(NavEnhetFixtures.Innlandet, NavEnhetFixtures.Gjovik, NavEnhetFixtures.Oslo),
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
            ) {
                queries.tilskuddBehandling.upsert(behandling)
                setTilBehandling(
                    behandling.id,
                    TotrinnskontrollType.TILSKUDD_OPPRETTELSE,
                    behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                )
            }.initialize(database.api)

            suspend fun oppgaverFor(roller: Set<NavAnsattRolle>) = service.oppgaver(
                oppgavetyper = setOf(OppgaveType.TILSKUDDBEHANDLING_TIL_GODKJENNING),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(roller),
            )

            oppgaverFor(
                setOf(
                    NavAnsattRolle.kontorspesifikk(
                        Rolle.OKONOMI_BESLUTTER_ENKELTPLASS,
                        setOf(NavEnhetFixtures.Oslo.enhetsnummer),
                    ),
                ),
            ).shouldBeEmpty()

            oppgaverFor(setOf(beslutterEnkeltplass)).shouldBeEmpty()

            oppgaverFor(
                setOf(
                    NavAnsattRolle.kontorspesifikk(
                        Rolle.OKONOMI_BESLUTTER_ENKELTPLASS,
                        setOf(NavEnhetFixtures.Innlandet.enhetsnummer, NavEnhetFixtures.Oslo.enhetsnummer),
                    ),
                ),
            ) shouldMatchAllOppgaver listOf(
                PartialOppgave(behandling.id, OppgaveType.TILSKUDDBEHANDLING_TIL_GODKJENNING),
            )
        }

        test("region-filter finner tilskuddsbehandling med treff på hvilket som helst vedtak") {
            val behandling = TilskuddFixtures.Behandling.copy(
                tilskudd = listOf(
                    TilskuddFixtures.TilskuddVedtakInnvilgelse.copy(kostnadssted = NavEnhetFixtures.Innlandet.enhetsnummer),
                    TilskuddFixtures.TilskuddVedtakAvslag.copy(kostnadssted = NavEnhetFixtures.Oslo.enhetsnummer),
                ),
            )
            MulighetsrommetTestDomain(
                navEnheter = listOf(NavEnhetFixtures.Innlandet, NavEnhetFixtures.Gjovik, NavEnhetFixtures.Oslo),
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
            ) {
                queries.tilskuddBehandling.upsert(behandling)
                setTilBehandling(
                    behandling.id,
                    TotrinnskontrollType.TILSKUDD_OPPRETTELSE,
                    behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                )
            }.initialize(database.api)

            val service = OppgaverService(database.api, personaliaService)
            val ansatt = NavAnsattFixture.MikkeMus.medRoller(
                setOf(
                    NavAnsattRolle.kontorspesifikk(
                        Rolle.OKONOMI_BESLUTTER_ENKELTPLASS,
                        setOf(NavEnhetFixtures.Innlandet.enhetsnummer, NavEnhetFixtures.Oslo.enhetsnummer),
                    ),
                ),
            )
            val forventet = listOf(PartialOppgave(behandling.id, OppgaveType.TILSKUDDBEHANDLING_TIL_GODKJENNING))
            forAll(
                row(emptySet(), forventet),
                row(setOf(NavEnhetFixtures.Innlandet.enhetsnummer), forventet),
                row(setOf(NavEnhetFixtures.Oslo.enhetsnummer), forventet),
                row(setOf(NavEnhetFixtures.Innlandet.enhetsnummer, NavEnhetFixtures.Oslo.enhetsnummer), forventet),
                row(setOf(NavEnhetFixtures.Gjovik.enhetsnummer), emptyList()),
            ) { navEnheter, forventedeOppgaver ->
                service.oppgaver(
                    oppgavetyper = setOf(OppgaveType.TILSKUDDBEHANDLING_TIL_GODKJENNING),
                    tiltakskoder = setOf(),
                    navEnheter = navEnheter,
                    arrangorer = setOf(),
                    ansatt = ansatt,
                ) shouldMatchAllOppgaver forventedeOppgaver
            }
        }

        test("beslutter som selv har opprettet behandling ser ikke oppgave") {
            val service = OppgaverService(database.api, personaliaService)

            MulighetsrommetTestDomain(
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
            ) {
                queries.tilskuddBehandling.upsert(TilskuddFixtures.Behandling)
                setTilBehandling(
                    TilskuddFixtures.Behandling.id,
                    TotrinnskontrollType.TILSKUDD_OPPRETTELSE,
                    behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                )
            }.initialize(database.api)

            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.TILSKUDDBEHANDLING_TIL_GODKJENNING),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.DonaldDuck.medRoller(setOf(beslutterEnkeltplass)),
            ).shouldBeEmpty()
        }

        test("saksbehandler for enkeltplasser ser returnert tilskuddsbehandling") {
            val service = OppgaverService(database.api, personaliaService)

            MulighetsrommetTestDomain(
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
            ) {
                queries.tilskuddBehandling.upsert(
                    TilskuddFixtures.Behandling.copy(
                        status = TilskuddBehandlingStatus.RETURNERT,
                    ),
                )
                setReturnert(
                    TilskuddFixtures.Behandling.id,
                    TotrinnskontrollType.TILSKUDD_OPPRETTELSE,
                    behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                    besluttetAv = NavAnsattFixture.MikkeMus.navIdent,
                )
            }.initialize(database.api)

            service.oppgaver(
                oppgavetyper = setOf(),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.DonaldDuck.medRoller(setOf(saksbehandlerEnkeltplass)),
            ) shouldMatchAllOppgaver listOf(
                PartialOppgave(TilskuddFixtures.Behandling.id, OppgaveType.TILSKUDDBEHANDLING_RETURNERT),
            )

            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.TILSKUDDBEHANDLING_RETURNERT),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.DonaldDuck.medRoller(setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK))),
            ).shouldBeEmpty()
        }

        test("ferdig behandlet tilskuddsbehandling gir ingen oppgave") {
            val service = OppgaverService(database.api, personaliaService)

            MulighetsrommetTestDomain(
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
            ) {
                queries.tilskuddBehandling.upsert(
                    TilskuddFixtures.Behandling.copy(
                        status = TilskuddBehandlingStatus.FERDIG_BEHANDLET,
                        tilskudd = listOf(TilskuddFixtures.TilskuddVedtakInnvilgelse),
                    ),
                )
                setGodkjent(
                    TilskuddFixtures.Behandling.id,
                    TotrinnskontrollType.TILSKUDD_OPPRETTELSE,
                    behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                    besluttetAv = NavAnsattFixture.MikkeMus.navIdent,
                )
            }.initialize(database.api)

            service.oppgaver(
                oppgavetyper = setOf(),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(setOf(beslutterEnkeltplass, saksbehandlerEnkeltplass)),
            ).shouldBeEmpty()
        }

        test("region-filter begrenser tilskuddsbehandling oppgaver") {
            val service = OppgaverService(database.api, personaliaService)

            val behandlingOslo = TilskuddFixtures.Behandling.copy(
                id = UUID.randomUUID(),
                tilskudd = listOf(
                    TilskuddFixtures.TilskuddVedtakInnvilgelse.copy(
                        id = UUID.randomUUID(),
                        kostnadssted = NavEnhetFixtures.Oslo.enhetsnummer,
                    ),
                ),
            )

            MulighetsrommetTestDomain(
                navEnheter = listOf(NavEnhetFixtures.Innlandet, NavEnhetFixtures.Gjovik, NavEnhetFixtures.Oslo),
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
            ) {
                queries.tilskuddBehandling.upsert(TilskuddFixtures.Behandling)
                setTilBehandling(
                    TilskuddFixtures.Behandling.id,
                    TotrinnskontrollType.TILSKUDD_OPPRETTELSE,
                    behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                )
                queries.tilskuddBehandling.upsert(behandlingOslo)
                setTilBehandling(
                    behandlingOslo.id,
                    TotrinnskontrollType.TILSKUDD_OPPRETTELSE,
                    behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                )
            }.initialize(database.api)

            service.oppgaver(
                oppgavetyper = setOf(),
                tiltakskoder = setOf(),
                navEnheter = setOf(NavEnhetFixtures.Innlandet.enhetsnummer),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(setOf(beslutterEnkeltplass)),
            ) shouldMatchAllOppgaver listOf(
                PartialOppgave(TilskuddFixtures.Behandling.id, OppgaveType.TILSKUDDBEHANDLING_TIL_GODKJENNING),
            )
        }

        test("arrangor-filter begrenser tilskuddsbehandling oppgaver") {
            val service = OppgaverService(database.api, personaliaService)

            val behandlingOslo = TilskuddFixtures.Behandling.copy(
                gjennomforingId = GjennomforingDboFixtures.EnkelFagOgYrke.id,
                id = UUID.randomUUID(),
                tilskudd = listOf(
                    TilskuddFixtures.TilskuddVedtakInnvilgelse.copy(id = UUID.randomUUID(), tilskuddId = UUID.randomUUID()),
                ),
            )

            MulighetsrommetTestDomain(
                navEnheter = listOf(NavEnhetFixtures.Innlandet, NavEnhetFixtures.Gjovik, NavEnhetFixtures.Oslo),
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo, GjennomforingDboFixtures.EnkelFagOgYrke),
            ) {
                queries.tilskuddBehandling.upsert(TilskuddFixtures.Behandling)
                setTilBehandling(
                    TilskuddFixtures.Behandling.id,
                    TotrinnskontrollType.TILSKUDD_OPPRETTELSE,
                    behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                )
                queries.tilskuddBehandling.upsert(behandlingOslo)
                setTilBehandling(
                    behandlingOslo.id,
                    TotrinnskontrollType.TILSKUDD_OPPRETTELSE,
                    behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                )
            }.initialize(database.api)

            service.oppgaver(
                oppgavetyper = setOf(),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(underenhet1.id),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(setOf(beslutterEnkeltplass)),
            ) shouldMatchAllOppgaver listOf(
                PartialOppgave(TilskuddFixtures.Behandling.id, OppgaveType.TILSKUDDBEHANDLING_TIL_GODKJENNING),
            )
        }
    }

    context("gjennomføringer") {
        test("oppgaver når aktive gjennomføringer mangler administrator") {
            MulighetsrommetTestDomain(
                ansatte = listOf(NavAnsattFixture.DonaldDuck, NavAnsattFixture.MikkeMus),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(
                    AFT1.copy(status = GjennomforingStatusType.GJENNOMFORES),
                    AFT1.copy(id = UUID.randomUUID(), status = GjennomforingStatusType.AVSLUTTET),
                    AFT1.copy(id = UUID.randomUUID(), status = GjennomforingStatusType.GJENNOMFORES),
                ),
            ) { domain ->
                queries.gjennomforing.setAdministratorer(
                    domain.gjennomforinger[2].id,
                    setOf(NavAnsattFixture.DonaldDuck.navIdent),
                )
            }.initialize(database.api)

            val service = OppgaverService(database.api, personaliaService)

            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.GJENNOMFORING_MANGLER_ADMINISTRATOR),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    roller = setOf(NavAnsattRolle.generell(Rolle.TILTAKSGJENNOMFORINGER_SKRIV)),
                ),
            ) shouldMatchAllOppgaver listOf(
                PartialOppgave(
                    AFT1.id,
                    OppgaveType.GJENNOMFORING_MANGLER_ADMINISTRATOR,
                ),
            )

            service.oppgaver(
                oppgavetyper = setOf(OppgaveType.GJENNOMFORING_MANGLER_ADMINISTRATOR),
                tiltakskoder = setOf(),
                navEnheter = setOf(),
                arrangorer = setOf(),
                ansatt = NavAnsattFixture.MikkeMus.medRoller(
                    roller = emptySet(),
                ),
            ) shouldHaveSize 0
        }
    }
})

private data class PartialOppgave(val id: UUID, val type: OppgaveType)

private infix fun Collection<Oppgave>.shouldMatchAllOppgaver(expectedOppgaver: List<PartialOppgave>) {
    expectedOppgaver.forEach { expected ->
        shouldHaveSingleElement { oppgave ->
            oppgave.id == expected.id && oppgave.type == expected.type
        }
    }
    this.size shouldBe expectedOppgaver.size
}
