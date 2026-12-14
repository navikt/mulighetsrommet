package no.nav.mulighetsrommet.api.domain.gjennomforing

import io.kotest.assertions.arrow.core.shouldBeLeft
import io.kotest.assertions.arrow.core.shouldBeRight
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.data.forAll
import io.kotest.data.row
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import no.nav.mulighetsrommet.api.domain.testing.fixture.EnkeltplassFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavAnsattFixture
import no.nav.mulighetsrommet.api.domain.tiltak.Prismodell
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.Totrinnskontroll
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollError
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollStatus
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollType
import no.nav.mulighetsrommet.model.NOK
import no.nav.mulighetsrommet.model.Tiltaksadministrasjon
import no.nav.mulighetsrommet.model.Valuta
import java.time.Instant
import java.util.UUID

class EnkeltplassTest : FunSpec({
    val gjennomforing = EnkeltplassFixtures.gjennomforing
    val okonomi = EnkeltplassFixtures.okonomi
    val prisendring = EnkeltplassFixtures.prisendring
    val besluttetAv = NavAnsattFixture.MikkeMus.navIdent
    val beslutning = Totrinnskontroll.Beslutning(
        utfortAv = besluttetAv,
        tidspunkt = Instant.parse("2026-01-02T10:00:00Z"),
        begrunnelse = null,
        aarsaker = emptyList(),
    )
    val godkjentOkonomi = okonomi.copy(status = TotrinnskontrollStatus.GODKJENT, beslutning = beslutning)
    val tilbaketrukket = Totrinnskontroll.Beslutning(
        utfortAv = NavAnsattFixture.DonaldDuck.navIdent,
        tidspunkt = Instant.parse("2026-01-02T10:00:00Z"),
        begrunnelse = null,
        aarsaker = emptyList(),
    )

    context("sendOkonomiTilGodkjenning") {
        val nyKontrollId = UUID.fromString("74ae4c11-58cf-4fc7-8fa4-b37c4ee61a07")
        val behandletAv = NavAnsattFixture.DonaldDuck.navIdent

        test("sender økonomi til godkjenning for ny enkeltplass") {
            val enkeltplass = Enkeltplass(gjennomforing, null)

            val (endret, hendelser) = enkeltplass.sendOkonomiTilGodkjenning(nyKontrollId, behandletAv, "Skolepenger")
                .shouldBeRight()

            val tilGodkjenning = endret.okonomi.shouldNotBeNull()
            tilGodkjenning.id shouldBe nyKontrollId
            tilGodkjenning.entityId shouldBe gjennomforing.id
            tilGodkjenning.type shouldBe TotrinnskontrollType.ENKELTPLASS_OKONOMI
            tilGodkjenning.status shouldBe TotrinnskontrollStatus.TIL_BEHANDLING
            tilGodkjenning.behandling.utfortAv shouldBe behandletAv
            tilGodkjenning.behandling.begrunnelse shouldBe "Skolepenger"
            tilGodkjenning.beslutning.shouldBeNull()
            endret.gjennomforing shouldBe gjennomforing
            endret.prisendring.shouldBeNull()
            endret.historikk shouldBe emptySet()
            hendelser shouldBe listOf(
                EnkeltplassHendelse.OkonomiSendtTilGodkjenning(tilGodkjenning, gjennomforing.prismodell),
            )
        }

        test("gjør ingenting når samme innsending behandles på nytt") {
            val ventende = okonomi.copy(status = TotrinnskontrollStatus.SATT_PA_VENT, beslutning = beslutning)
            val returnert = okonomi.copy(status = TotrinnskontrollStatus.RETURNERT, beslutning = tilbaketrukket)

            forAll(
                row(Enkeltplass(gjennomforing, okonomi)),
                row(Enkeltplass(gjennomforing, ventende)),
                row(Enkeltplass(gjennomforing, godkjentOkonomi, prisendring)),
                row(Enkeltplass(gjennomforing, okonomi.copy(id = nyKontrollId), historikk = setOf(returnert))),
            ) { enkeltplass ->
                val (endret, hendelser) = enkeltplass.sendOkonomiTilGodkjenning(okonomi.id, behandletAv, null)
                    .shouldBeRight()

                endret shouldBe enkeltplass
                hendelser shouldBe emptyList()
            }
        }

        test("avviser ny innsending når økonomi allerede er sendt til godkjenning") {
            forAll(
                row(okonomi),
                row(okonomi.copy(status = TotrinnskontrollStatus.SATT_PA_VENT, beslutning = beslutning)),
                row(okonomi.copy(status = TotrinnskontrollStatus.RETURNERT, beslutning = tilbaketrukket)),
                row(godkjentOkonomi),
            ) { eksisterende ->
                Enkeltplass(gjennomforing, eksisterende)
                    .sendOkonomiTilGodkjenning(nyKontrollId, behandletAv, null)
                    .shouldBeLeft(EnkeltplassError.OkonomiAlleredeSendtTilGodkjenning)
            }
        }
    }

    context("endrePrisinformasjon") {
        val nyKontrollId = UUID.fromString("74ae4c11-58cf-4fc7-8fa4-b37c4ee61a07")
        val behandletAv = NavAnsattFixture.DonaldDuck.navIdent
        val nyPris = Prismodell.AnskaffetEnkeltplass(
            id = UUID.fromString("74ae4c11-58cf-4fc7-8fa4-b37c4ee61a08"),
            valuta = Valuta.NOK,
            totalbelop = 3000.NOK,
        )

        test("endrer pris og returnerer økonomi som er til beslutning") {
            forAll(
                row(okonomi),
                row(okonomi.copy(status = TotrinnskontrollStatus.SATT_PA_VENT, beslutning = beslutning)),
            ) { tilBeslutning ->
                val enkeltplass = Enkeltplass(gjennomforing, tilBeslutning)

                val (endret, hendelser) = enkeltplass.endrePrisinformasjon(nyKontrollId, nyPris, behandletAv, "Ny pris")
                    .shouldBeRight()

                val tilGodkjenning = endret.okonomi.shouldNotBeNull()
                tilGodkjenning.id shouldBe nyKontrollId
                tilGodkjenning.type shouldBe TotrinnskontrollType.ENKELTPLASS_OKONOMI
                tilGodkjenning.status shouldBe TotrinnskontrollStatus.TIL_BEHANDLING
                tilGodkjenning.behandling.utfortAv shouldBe behandletAv
                tilGodkjenning.behandling.begrunnelse shouldBe "Ny pris"
                val returnert = endret.historikk.single()
                returnert.id shouldBe tilBeslutning.id
                returnert.status shouldBe TotrinnskontrollStatus.RETURNERT
                returnert.beslutning.shouldNotBeNull().utfortAv shouldBe behandletAv
                endret.gjennomforing shouldBe gjennomforing.copy(prismodell = nyPris)
                endret.prisendring.shouldBeNull()
                hendelser shouldBe listOf(
                    EnkeltplassHendelse.OkonomiReturnert(returnert, gjennomforing.prismodell),
                    EnkeltplassHendelse.OkonomiEndret(tilGodkjenning, nyPris),
                )
            }
        }

        test("endrer pris for returnert økonomi uten å returnere den på nytt") {
            val returnert = okonomi.copy(status = TotrinnskontrollStatus.RETURNERT, beslutning = tilbaketrukket)
            val enkeltplass = Enkeltplass(gjennomforing, returnert)

            val (endret, hendelser) = enkeltplass.endrePrisinformasjon(nyKontrollId, nyPris, behandletAv, null)
                .shouldBeRight()

            val tilGodkjenning = endret.okonomi.shouldNotBeNull()
            tilGodkjenning.id shouldBe nyKontrollId
            tilGodkjenning.status shouldBe TotrinnskontrollStatus.TIL_BEHANDLING
            endret.historikk shouldBe setOf(returnert)
            endret.gjennomforing shouldBe gjennomforing.copy(prismodell = nyPris)
            hendelser shouldBe listOf(EnkeltplassHendelse.OkonomiEndret(tilGodkjenning, nyPris))
        }

        test("sender prisendring til godkjenning når økonomien er godkjent") {
            val enkeltplass = Enkeltplass(gjennomforing, godkjentOkonomi)

            val (endret, hendelser) = enkeltplass.endrePrisinformasjon(nyKontrollId, nyPris, behandletAv, "Ny pris")
                .shouldBeRight()

            val nyPrisendring = endret.prisendring.shouldNotBeNull()
            nyPrisendring.prismodell shouldBe nyPris
            nyPrisendring.totrinnskontroll.id shouldBe nyKontrollId
            nyPrisendring.totrinnskontroll.type shouldBe TotrinnskontrollType.ENKELTPLASS_PRISENDRING
            nyPrisendring.totrinnskontroll.status shouldBe TotrinnskontrollStatus.TIL_BEHANDLING
            nyPrisendring.totrinnskontroll.behandling.utfortAv shouldBe behandletAv
            nyPrisendring.totrinnskontroll.behandling.begrunnelse shouldBe "Ny pris"
            endret.gjennomforing shouldBe gjennomforing
            endret.okonomi shouldBe godkjentOkonomi
            endret.historikk shouldBe emptySet()
            hendelser shouldBe listOf(
                EnkeltplassHendelse.PrisendringSendtTilGodkjenning(nyPrisendring.totrinnskontroll, nyPris),
            )
        }

        test("ny prisendring returnerer ventende prisendring") {
            val enkeltplass = Enkeltplass(gjennomforing, godkjentOkonomi, prisendring)

            val (endret, hendelser) = enkeltplass.endrePrisinformasjon(nyKontrollId, nyPris, behandletAv, null)
                .shouldBeRight()

            val nyPrisendring = endret.prisendring.shouldNotBeNull()
            nyPrisendring.totrinnskontroll.id shouldBe nyKontrollId
            nyPrisendring.prismodell shouldBe nyPris
            val returnert = endret.historikk.single()
            returnert.id shouldBe prisendring.totrinnskontroll.id
            returnert.status shouldBe TotrinnskontrollStatus.RETURNERT
            returnert.beslutning.shouldNotBeNull().utfortAv shouldBe behandletAv
            endret.gjennomforing shouldBe gjennomforing
            endret.okonomi shouldBe godkjentOkonomi
            hendelser shouldBe listOf(
                EnkeltplassHendelse.PrisendringReturnert(returnert, prisendring.prismodell),
                EnkeltplassHendelse.PrisendringSendtTilGodkjenning(nyPrisendring.totrinnskontroll, nyPris),
            )
        }

        test("returnerer prisendring som endrer prismodelltype etter at økonomien er godkjent") {
            val ingenKostnader = Prismodell.IngenKostnader(
                id = UUID.fromString("74ae4c11-58cf-4fc7-8fa4-b37c4ee61a08"),
                valuta = Valuta.NOK,
                prisbetingelser = "Ingen kostnader",
            )
            val enkeltplass = Enkeltplass(gjennomforing, godkjentOkonomi, prisendring)

            val (endret, hendelser) = enkeltplass.endrePrisinformasjon(nyKontrollId, ingenKostnader, behandletAv, null)
                .shouldBeRight()

            val avvist = endret.historikk.single()
            avvist.id shouldBe nyKontrollId
            avvist.type shouldBe TotrinnskontrollType.ENKELTPLASS_PRISENDRING
            avvist.status shouldBe TotrinnskontrollStatus.RETURNERT
            avvist.behandling.utfortAv shouldBe behandletAv
            avvist.beslutning.shouldNotBeNull().utfortAv shouldBe Tiltaksadministrasjon
            avvist.beslutning.shouldNotBeNull().begrunnelse shouldBe "Kan ikke endre prismodelltype etter at økonomien er godkjent"
            endret.gjennomforing shouldBe gjennomforing
            endret.okonomi shouldBe godkjentOkonomi
            endret.prisendring shouldBe prisendring
            hendelser shouldBe listOf(EnkeltplassHendelse.PrisendringReturnert(avvist, ingenKostnader))
        }

        test("gjør ingenting når samme endring behandles på nytt") {
            val returnert = okonomi.copy(status = TotrinnskontrollStatus.RETURNERT, beslutning = tilbaketrukket)

            forAll(
                row(Enkeltplass(gjennomforing, okonomi), okonomi.id),
                row(Enkeltplass(gjennomforing, godkjentOkonomi, prisendring), prisendring.totrinnskontroll.id),
                row(Enkeltplass(gjennomforing, okonomi.copy(id = nyKontrollId), historikk = setOf(returnert)), okonomi.id),
            ) { enkeltplass, kontrollId ->
                val (endret, hendelser) = enkeltplass.endrePrisinformasjon(kontrollId, nyPris, behandletAv, null)
                    .shouldBeRight()

                endret shouldBe enkeltplass
                hendelser shouldBe emptyList()
            }
        }

        test("avviser endring før økonomi er sendt til godkjenning") {
            Enkeltplass(gjennomforing, null).endrePrisinformasjon(nyKontrollId, nyPris, behandletAv, null)
                .shouldBeLeft(EnkeltplassError.OkonomiIkkeSendtTilGodkjenning)
        }
    }

    context("tilbakekall") {
        val behandletAv = NavAnsattFixture.DonaldDuck.navIdent

        test("trekker tilbake økonomi som er til beslutning") {
            forAll(
                row(okonomi),
                row(okonomi.copy(status = TotrinnskontrollStatus.SATT_PA_VENT, beslutning = beslutning)),
            ) { tilBeslutning ->
                val enkeltplass = Enkeltplass(gjennomforing, tilBeslutning)

                val (endret, hendelser) = enkeltplass.tilbakekall(okonomi.id, behandletAv).shouldBeRight()

                val tilbakekalt = endret.okonomi.shouldNotBeNull()
                tilbakekalt.id shouldBe tilBeslutning.id
                tilbakekalt.status shouldBe TotrinnskontrollStatus.RETURNERT
                tilbakekalt.beslutning.shouldNotBeNull().utfortAv shouldBe behandletAv
                endret.gjennomforing shouldBe gjennomforing
                endret.prisendring.shouldBeNull()
                endret.historikk shouldBe emptySet()
                hendelser shouldBe listOf(EnkeltplassHendelse.OkonomiTilbakekalt(tilbakekalt, gjennomforing.prismodell))
            }
        }

        test("trekker tilbake ventende prisendring") {
            val enkeltplass = Enkeltplass(gjennomforing, godkjentOkonomi, prisendring)

            val (endret, hendelser) = enkeltplass.tilbakekall(prisendring.totrinnskontroll.id, behandletAv)
                .shouldBeRight()

            val tilbakekalt = endret.historikk.single()
            tilbakekalt.id shouldBe prisendring.totrinnskontroll.id
            tilbakekalt.status shouldBe TotrinnskontrollStatus.RETURNERT
            tilbakekalt.beslutning.shouldNotBeNull().utfortAv shouldBe behandletAv
            endret.gjennomforing shouldBe gjennomforing
            endret.okonomi shouldBe godkjentOkonomi
            endret.prisendring.shouldBeNull()
            hendelser shouldBe listOf(EnkeltplassHendelse.PrisendringTilbakekalt(tilbakekalt, prisendring.prismodell))
        }

        test("avviser tilbaketrekking av avsluttet totrinnskontroll") {
            val returnertOkonomi = okonomi.copy(status = TotrinnskontrollStatus.RETURNERT, beslutning = tilbaketrukket)
            val returnertPrisendring = prisendring.totrinnskontroll.copy(
                status = TotrinnskontrollStatus.RETURNERT,
                beslutning = tilbaketrukket,
            )

            forAll(
                row(Enkeltplass(gjennomforing, godkjentOkonomi), okonomi.id, TotrinnskontrollStatus.GODKJENT),
                row(Enkeltplass(gjennomforing, returnertOkonomi), okonomi.id, TotrinnskontrollStatus.RETURNERT),
                row(
                    Enkeltplass(gjennomforing, godkjentOkonomi, historikk = setOf(returnertPrisendring)),
                    returnertPrisendring.id,
                    TotrinnskontrollStatus.RETURNERT,
                ),
            ) { enkeltplass, kontrollId, status ->
                enkeltplass.tilbakekall(kontrollId, Tiltaksadministrasjon)
                    .shouldBeLeft(EnkeltplassError.Totrinnskontroll(TotrinnskontrollError.AlleredeBesluttet(status)))
            }
        }

        test("gjør ingenting når totrinnskontrollen er ukjent") {
            val ukjentId = UUID.fromString("74ae4c11-58cf-4fc7-8fa4-b37c4ee61a07")

            forAll(
                row(Enkeltplass(gjennomforing, null)),
                row(Enkeltplass(gjennomforing, okonomi)),
                row(Enkeltplass(gjennomforing, godkjentOkonomi, prisendring)),
            ) { enkeltplass ->
                val (endret, hendelser) = enkeltplass.tilbakekall(ukjentId, behandletAv).shouldBeRight()

                endret shouldBe enkeltplass
                hendelser shouldBe emptyList()
            }
        }
    }

    context("godkjennOkonomi") {
        test("godkjenner økonomi som er til beslutning") {
            forAll(
                row(okonomi),
                row(okonomi.copy(status = TotrinnskontrollStatus.SATT_PA_VENT, beslutning = beslutning)),
            ) { tilBeslutning ->
                val enkeltplass = Enkeltplass(gjennomforing, tilBeslutning)

                val (endret, hendelser) = enkeltplass.godkjennOkonomi(okonomi.id, besluttetAv).shouldBeRight()

                val godkjent = endret.okonomi.shouldNotBeNull()
                godkjent.id shouldBe tilBeslutning.id
                godkjent.status shouldBe TotrinnskontrollStatus.GODKJENT
                godkjent.behandling shouldBe okonomi.behandling
                godkjent.beslutning.shouldNotBeNull().utfortAv shouldBe besluttetAv
                endret.gjennomforing shouldBe gjennomforing
                endret.prisendring.shouldBeNull()
                endret.historikk shouldBe emptySet()
                hendelser shouldBe listOf(EnkeltplassHendelse.OkonomiGodkjent(godkjent, gjennomforing.prismodell))
            }
        }

        test("godkjent prisendring blir gjeldende økonomi og pris") {
            val enkeltplass = Enkeltplass(gjennomforing, godkjentOkonomi, prisendring)

            val (endret, hendelser) = enkeltplass.godkjennOkonomi(prisendring.totrinnskontroll.id, besluttetAv).shouldBeRight()

            val godkjent = endret.okonomi.shouldNotBeNull()
            godkjent.id shouldBe prisendring.totrinnskontroll.id
            godkjent.status shouldBe TotrinnskontrollStatus.GODKJENT
            godkjent.beslutning.shouldNotBeNull().utfortAv shouldBe besluttetAv
            endret.gjennomforing shouldBe gjennomforing.copy(prismodell = prisendring.prismodell)
            endret.prisendring.shouldBeNull()
            endret.historikk shouldBe setOf(godkjentOkonomi)
            hendelser shouldBe listOf(EnkeltplassHendelse.PrisendringGodkjent(godkjent, prisendring.prismodell))
        }

        test("avviser beslutning når økonomi ikke er sendt til godkjenning") {
            Enkeltplass(gjennomforing, null).godkjennOkonomi(okonomi.id, besluttetAv)
                .shouldBeLeft(EnkeltplassError.OkonomiIkkeSendtTilGodkjenning)
        }

        test("avviser utdatert grunnlag både for økonomi og prisendring") {
            forAll(
                row(Enkeltplass(gjennomforing, okonomi), prisendring.totrinnskontroll.id),
                row(Enkeltplass(gjennomforing, godkjentOkonomi, prisendring), okonomi.id),
            ) { enkeltplass, utdatertId ->
                enkeltplass.godkjennOkonomi(utdatertId, besluttetAv)
                    .shouldBeLeft(EnkeltplassError.GrunnlagEndret)
            }
        }

        test("avviser forslag som er trukket tilbake") {
            val returnertOkonomi = okonomi.copy(status = TotrinnskontrollStatus.RETURNERT, beslutning = tilbaketrukket)
            val returnertPrisendring = prisendring.totrinnskontroll.copy(
                status = TotrinnskontrollStatus.RETURNERT,
                beslutning = tilbaketrukket,
            )
            val nyPrisendring = prisendring.copy(
                totrinnskontroll = prisendring.totrinnskontroll.copy(id = UUID.fromString("74ae4c11-58cf-4fc7-8fa4-b37c4ee61a06")),
            )

            forAll(
                row(Enkeltplass(gjennomforing, returnertOkonomi), okonomi.id),
                row(Enkeltplass(gjennomforing, godkjentOkonomi, historikk = setOf(returnertPrisendring)), returnertPrisendring.id),
                row(Enkeltplass(gjennomforing, godkjentOkonomi, nyPrisendring, setOf(returnertPrisendring)), returnertPrisendring.id),
            ) { enkeltplass, tilbaketrukketId ->
                enkeltplass.godkjennOkonomi(tilbaketrukketId, besluttetAv)
                    .shouldBeLeft(EnkeltplassError.ForslagTrukketTilbake)
            }
        }

        test("avviser økonomi som allerede er godkjent") {
            Enkeltplass(gjennomforing, godkjentOkonomi).godkjennOkonomi(okonomi.id, besluttetAv)
                .shouldBeLeft(
                    EnkeltplassError.Totrinnskontroll(
                        TotrinnskontrollError.AlleredeBesluttet(TotrinnskontrollStatus.GODKJENT),
                    ),
                )
        }

        test("behandler kan ikke godkjenne egen økonomi") {
            Enkeltplass(gjennomforing, okonomi).godkjennOkonomi(okonomi.id, NavAnsattFixture.DonaldDuck.navIdent)
                .shouldBeLeft(EnkeltplassError.Totrinnskontroll(TotrinnskontrollError.KanIkkeBesluttesAvBehandler))
        }
    }

    context("settOkonomiPaVent") {
        test("setter økonomi på vent og returnerer oppdatert enkeltplass") {
            val enkeltplass = Enkeltplass(gjennomforing, okonomi)

            val (endret, hendelser) = enkeltplass.settOkonomiPaVent(okonomi.id, besluttetAv, "Trenger mer informasjon").shouldBeRight()

            val paVent = endret.okonomi.shouldNotBeNull()
            paVent.id shouldBe okonomi.id
            paVent.status shouldBe TotrinnskontrollStatus.SATT_PA_VENT
            paVent.behandling shouldBe okonomi.behandling
            paVent.beslutning.shouldNotBeNull().utfortAv shouldBe besluttetAv
            paVent.beslutning.begrunnelse shouldBe "Trenger mer informasjon"
            endret.gjennomforing shouldBe gjennomforing
            endret.prisendring.shouldBeNull()
            hendelser shouldBe listOf(EnkeltplassHendelse.OkonomiSattPaVent(paVent, gjennomforing.prismodell))
        }

        test("setter prisendring på vent uten å endre godkjent økonomi eller gjeldende pris") {
            val enkeltplass = Enkeltplass(gjennomforing, godkjentOkonomi, prisendring)

            val (endret, hendelser) = enkeltplass.settOkonomiPaVent(prisendring.totrinnskontroll.id, besluttetAv, null).shouldBeRight()

            val oppdatertPrisendring = endret.prisendring.shouldNotBeNull()
            oppdatertPrisendring.totrinnskontroll.status shouldBe TotrinnskontrollStatus.SATT_PA_VENT
            oppdatertPrisendring.totrinnskontroll.beslutning.shouldNotBeNull().begrunnelse.shouldBeNull()
            oppdatertPrisendring.prismodell shouldBe prisendring.prismodell
            endret.okonomi shouldBe godkjentOkonomi
            endret.gjennomforing shouldBe gjennomforing
            hendelser shouldBe listOf(
                EnkeltplassHendelse.PrisendringSattPaVent(oppdatertPrisendring.totrinnskontroll, prisendring.prismodell),
            )
        }

        test("avviser beslutning når økonomi ikke er sendt til godkjenning") {
            Enkeltplass(gjennomforing, null).settOkonomiPaVent(okonomi.id, besluttetAv, null)
                .shouldBeLeft(EnkeltplassError.OkonomiIkkeSendtTilGodkjenning)
        }

        test("avviser utdatert grunnlag både for økonomi og prisendring") {
            forAll(
                row(Enkeltplass(gjennomforing, okonomi), prisendring.totrinnskontroll.id),
                row(Enkeltplass(gjennomforing, godkjentOkonomi, prisendring), okonomi.id),
            ) { enkeltplass, utdatertId ->
                enkeltplass.settOkonomiPaVent(utdatertId, besluttetAv, null)
                    .shouldBeLeft(EnkeltplassError.GrunnlagEndret)
            }
        }

        test("avviser å sette forslag som er trukket tilbake på vent") {
            val returnertOkonomi = okonomi.copy(status = TotrinnskontrollStatus.RETURNERT, beslutning = tilbaketrukket)

            Enkeltplass(gjennomforing, returnertOkonomi).settOkonomiPaVent(okonomi.id, besluttetAv, null)
                .shouldBeLeft(EnkeltplassError.ForslagTrukketTilbake)
        }

        test("beholder totrinnskontrollens regler for allerede besluttet økonomi og prisendring") {
            forAll(
                row(TotrinnskontrollStatus.GODKJENT),
                row(TotrinnskontrollStatus.SATT_PA_VENT),
            ) { status ->
                val besluttetOkonomi = okonomi.copy(status = status, beslutning = beslutning)
                Enkeltplass(gjennomforing, besluttetOkonomi).settOkonomiPaVent(okonomi.id, besluttetAv, null)
                    .shouldBeLeft(EnkeltplassError.Totrinnskontroll(TotrinnskontrollError.AlleredeBesluttet(status)))
            }

            val paVent = prisendring.copy(
                totrinnskontroll = prisendring.totrinnskontroll.copy(
                    status = TotrinnskontrollStatus.SATT_PA_VENT,
                    beslutning = beslutning,
                ),
            )
            Enkeltplass(gjennomforing, godkjentOkonomi, paVent)
                .settOkonomiPaVent(paVent.totrinnskontroll.id, besluttetAv, null)
                .shouldBeLeft(
                    EnkeltplassError.Totrinnskontroll(
                        TotrinnskontrollError.AlleredeBesluttet(TotrinnskontrollStatus.SATT_PA_VENT),
                    ),
                )
        }
    }

    context("opprettGodkjentOkonomi") {
        val nyKontrollId = UUID.fromString("74ae4c11-58cf-4fc7-8fa4-b37c4ee61a07")
        val behandletAv = NavAnsattFixture.DonaldDuck.navIdent

        test("oppretter økonomi som godkjennes av systemet") {
            val enkeltplass = Enkeltplass(gjennomforing, null)

            val (endret, hendelser) = enkeltplass.opprettGodkjentOkonomi(nyKontrollId, behandletAv, "Overført")
                .shouldBeRight()

            val godkjent = endret.okonomi.shouldNotBeNull()
            godkjent.id shouldBe nyKontrollId
            godkjent.entityId shouldBe gjennomforing.id
            godkjent.type shouldBe TotrinnskontrollType.ENKELTPLASS_OKONOMI
            godkjent.status shouldBe TotrinnskontrollStatus.GODKJENT
            godkjent.behandling.utfortAv shouldBe behandletAv
            godkjent.behandling.begrunnelse shouldBe "Overført"
            godkjent.beslutning.shouldNotBeNull().utfortAv shouldBe Tiltaksadministrasjon
            endret.gjennomforing shouldBe gjennomforing
            endret.prisendring.shouldBeNull()
            endret.historikk shouldBe emptySet()
            hendelser shouldBe listOf(EnkeltplassHendelse.OkonomiOpprettet(godkjent, gjennomforing.prismodell))
        }

        test("avviser opprettelse når økonomi allerede finnes") {
            forAll(
                row(okonomi),
                row(okonomi.copy(status = TotrinnskontrollStatus.SATT_PA_VENT, beslutning = beslutning)),
                row(okonomi.copy(status = TotrinnskontrollStatus.RETURNERT, beslutning = tilbaketrukket)),
                row(godkjentOkonomi),
            ) { eksisterende ->
                Enkeltplass(gjennomforing, eksisterende)
                    .opprettGodkjentOkonomi(nyKontrollId, behandletAv, null)
                    .shouldBeLeft(EnkeltplassError.OkonomiAlleredeSendtTilGodkjenning)
            }
        }
    }

    context("avbrytGodkjenningHvisNodvendig") {
        val ventendeOkonomi = okonomi.copy(status = TotrinnskontrollStatus.SATT_PA_VENT, beslutning = beslutning)
        val ventendePrisendring = prisendring.copy(
            totrinnskontroll = prisendring.totrinnskontroll.copy(
                status = TotrinnskontrollStatus.SATT_PA_VENT,
                beslutning = beslutning,
            ),
        )

        test("returnerer økonomi til godkjenning når enkeltplassen avbrytes") {
            forAll(
                row(GjennomforingEnkeltplassStatus.IkkeAktuell, okonomi),
                row(GjennomforingEnkeltplassStatus.AvbruttUtkast, okonomi),
                row(GjennomforingEnkeltplassStatus.Feilregistrert, okonomi),
                row(GjennomforingEnkeltplassStatus.IkkeAktuell, ventendeOkonomi),
            ) { status, ventende ->
                val avbrutt = gjennomforing.copy(status = status)
                val enkeltplass = Enkeltplass(avbrutt, ventende)

                val (endret, hendelser) = enkeltplass.avbrytGodkjenningHvisNodvendig().shouldBeRight()

                val returnert = endret.okonomi.shouldNotBeNull()
                returnert.id shouldBe okonomi.id
                returnert.status shouldBe TotrinnskontrollStatus.RETURNERT
                returnert.beslutning.shouldNotBeNull().utfortAv shouldBe Tiltaksadministrasjon
                endret.gjennomforing shouldBe avbrutt
                endret.historikk shouldBe emptySet()
                hendelser shouldBe listOf(EnkeltplassHendelse.OkonomiReturnert(returnert, gjennomforing.prismodell))
            }
        }

        test("returnerer prisendring og beholder godkjent økonomi når enkeltplassen avbrytes") {
            forAll(
                row(prisendring),
                row(ventendePrisendring),
            ) { ventende ->
                val avbrutt = gjennomforing.copy(status = GjennomforingEnkeltplassStatus.IkkeAktuell)
                val enkeltplass = Enkeltplass(avbrutt, godkjentOkonomi, ventende)

                val (endret, hendelser) = enkeltplass.avbrytGodkjenningHvisNodvendig().shouldBeRight()

                val returnert = endret.historikk.single()
                returnert.id shouldBe prisendring.totrinnskontroll.id
                returnert.status shouldBe TotrinnskontrollStatus.RETURNERT
                returnert.beslutning.shouldNotBeNull().utfortAv shouldBe Tiltaksadministrasjon
                endret.okonomi shouldBe godkjentOkonomi
                endret.prisendring.shouldBeNull()
                endret.gjennomforing shouldBe avbrutt
                hendelser shouldBe listOf(EnkeltplassHendelse.PrisendringReturnert(returnert, prisendring.prismodell))
            }
        }

        test("gjør ingenting når enkeltplassen ikke avbrytes") {
            forAll(
                row(GjennomforingEnkeltplassStatus.UtkastTilPamelding),
                row(GjennomforingEnkeltplassStatus.SoktInn),
                row(GjennomforingEnkeltplassStatus.VenterPaOppstart),
                row(GjennomforingEnkeltplassStatus.Deltar),
                row(GjennomforingEnkeltplassStatus.Fullfort),
                row(GjennomforingEnkeltplassStatus.Avbrutt),
            ) { status ->
                val enkeltplass = Enkeltplass(gjennomforing.copy(status = status), okonomi)

                val (endret, hendelser) = enkeltplass.avbrytGodkjenningHvisNodvendig().shouldBeRight()

                endret shouldBe enkeltplass
                hendelser shouldBe emptyList()
            }
        }

        test("gjør ingenting når ingen godkjenning venter") {
            val avbrutt = gjennomforing.copy(status = GjennomforingEnkeltplassStatus.IkkeAktuell)

            forAll(
                row(Enkeltplass(avbrutt, null)),
                row(Enkeltplass(avbrutt, godkjentOkonomi)),
                row(Enkeltplass(avbrutt, okonomi.copy(status = TotrinnskontrollStatus.RETURNERT, beslutning = tilbaketrukket))),
            ) { enkeltplass ->
                val (endret, hendelser) = enkeltplass.avbrytGodkjenningHvisNodvendig().shouldBeRight()

                endret shouldBe enkeltplass
                hendelser shouldBe emptyList()
            }
        }
    }

    context("eierskap") {
        test("økonomi og prisendring må tilhøre enkeltplassen og ha riktig kontrolltype") {
            forAll(
                row(okonomi.copy(entityId = UUID.randomUUID()), null),
                row(godkjentOkonomi, prisendring.copy(totrinnskontroll = prisendring.totrinnskontroll.copy(entityId = UUID.randomUUID()))),
                row(godkjentOkonomi, prisendring.copy(totrinnskontroll = prisendring.totrinnskontroll.copy(type = TotrinnskontrollType.ENKELTPLASS_OKONOMI))),
                row(godkjentOkonomi, prisendring.copy(totrinnskontroll = godkjentOkonomi)),
                row(godkjentOkonomi, prisendring.copy(prismodell = gjennomforing.prismodell)),
            ) { ugyldigOkonomi, ugyldigPrisendring ->
                shouldThrow<IllegalArgumentException> {
                    Enkeltplass(gjennomforing, ugyldigOkonomi, ugyldigPrisendring)
                }
            }
        }

        test("historikken må tilhøre enkeltplassen og ikke inneholde aktive kontroller") {
            forAll(
                row(okonomi.copy(id = UUID.randomUUID(), entityId = UUID.randomUUID())),
                row(godkjentOkonomi),
                row(prisendring.totrinnskontroll),
            ) { ugyldigHistorikk ->
                shouldThrow<IllegalArgumentException> {
                    Enkeltplass(gjennomforing, godkjentOkonomi, prisendring, setOf(ugyldigHistorikk))
                }
            }
        }
    }

    context("prisendring") {
        test("prisendring krever godkjent økonomi") {
            forAll(
                row(null),
                row(okonomi),
                row(okonomi.copy(status = TotrinnskontrollStatus.SATT_PA_VENT, beslutning = beslutning)),
                row(okonomi.copy(status = TotrinnskontrollStatus.RETURNERT, beslutning = beslutning)),
            ) { ikkeGodkjentOkonomi ->
                shouldThrow<IllegalArgumentException> {
                    Enkeltplass(gjennomforing, ikkeGodkjentOkonomi, prisendring)
                }
            }
        }

        test("prisendring må være til beslutning") {
            forAll(
                row(TotrinnskontrollStatus.GODKJENT),
                row(TotrinnskontrollStatus.RETURNERT),
            ) { status ->
                val besluttet = prisendring.copy(
                    totrinnskontroll = prisendring.totrinnskontroll.copy(status = status, beslutning = beslutning),
                )
                shouldThrow<IllegalArgumentException> {
                    Enkeltplass(gjennomforing, godkjentOkonomi, besluttet)
                }
            }
        }

        test("godkjent prisendring kan bli gjeldende økonomi") {
            val godkjentPrisendring = prisendring.totrinnskontroll.copy(
                status = TotrinnskontrollStatus.GODKJENT,
                beslutning = beslutning,
            )

            val enkeltplass = Enkeltplass(
                gjennomforing = gjennomforing.copy(prismodell = prisendring.prismodell),
                okonomi = godkjentPrisendring,
                historikk = setOf(godkjentOkonomi),
            )

            enkeltplass.okonomi shouldBe godkjentPrisendring
            enkeltplass.gjennomforing.prismodell shouldBe prisendring.prismodell
        }
    }
})
