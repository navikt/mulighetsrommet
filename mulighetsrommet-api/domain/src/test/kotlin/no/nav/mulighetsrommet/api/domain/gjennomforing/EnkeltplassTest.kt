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
import no.nav.mulighetsrommet.api.domain.gjennomforing.EnkeltplassHendelse.DeltakelseOppdatert.Endring
import no.nav.mulighetsrommet.api.domain.gjennomforing.EnkeltplassHendelse.Rolle.OKONOMI
import no.nav.mulighetsrommet.api.domain.gjennomforing.EnkeltplassHendelse.Rolle.PRISENDRING
import no.nav.mulighetsrommet.api.domain.opplaring.Bransje
import no.nav.mulighetsrommet.api.domain.opplaring.ForerkortKlasse
import no.nav.mulighetsrommet.api.domain.opplaring.Kurstype
import no.nav.mulighetsrommet.api.domain.opplaring.OpplaringKategorisering
import no.nav.mulighetsrommet.api.domain.testing.fixture.EnkeltplassFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavAnsattFixture
import no.nav.mulighetsrommet.api.domain.tiltak.Prismodell
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.Totrinnskontroll
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollBehandling
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollBeslutning
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollError
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollStatus
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollType
import no.nav.mulighetsrommet.model.DeltakerStatusType
import no.nav.mulighetsrommet.model.NOK
import no.nav.mulighetsrommet.model.Tiltaksadministrasjon
import no.nav.mulighetsrommet.model.Tiltakskode
import no.nav.mulighetsrommet.model.Tiltaksnummer
import no.nav.mulighetsrommet.model.Valuta
import java.time.LocalDate
import java.util.UUID

class EnkeltplassTest : FunSpec({
    val gjennomforing = EnkeltplassFixtures.gjennomforing
    val prismodell = EnkeltplassFixtures.prismodell
    val okonomi = EnkeltplassFixtures.okonomi
    val prisendring = EnkeltplassFixtures.prisendring
    val besluttetAv = NavAnsattFixture.MikkeMus.navIdent
    val ventendeOkonomi = okonomi.settPaVent(besluttetAv).shouldBeRight()
    val returnertOkonomi = okonomi.returner(NavAnsattFixture.DonaldDuck.navIdent).shouldBeRight()
    val godkjentOkonomi = okonomi.godkjenn(besluttetAv).shouldBeRight()
    val ventendePrisendring = prisendring.copy(
        totrinnskontroll = prisendring.totrinnskontroll.settPaVent(besluttetAv).shouldBeRight(),
    )
    val returnertPrisendring = prisendring.totrinnskontroll.returner(NavAnsattFixture.DonaldDuck.navIdent)
        .shouldBeRight()
    val godkjentPrisendring = prisendring.totrinnskontroll.godkjenn(besluttetAv).shouldBeRight()

    context("opprett") {
        val behandletAv = NavAnsattFixture.DonaldDuck.navIdent

        fun opprett(tiltakskode: Tiltakskode, opplaring: OpplaringKategorisering) = Enkeltplass.opprett(
            id = gjennomforing.id,
            tiltakskode = tiltakskode,
            navn = "Arbeidsmarkedsopplæring (enkeltplass)",
            arrangorId = gjennomforing.arrangorId,
            ansvarligEnhet = gjennomforing.ansvarligEnhet,
            prismodell = prismodell,
            opplaring = opplaring,
        )

        test("oppretter utkast til påmelding uten økonomi") {
            val (enkeltplass, hendelser) = opprett(
                Tiltakskode.ARBEIDSMARKEDSOPPLAERING,
                OpplaringKategorisering(bransje = Bransje.Kode.KONTORARBEID),
            )

            enkeltplass.gjennomforing shouldBe Enkeltplass.Gjennomforing(
                id = gjennomforing.id,
                tiltakskode = Tiltakskode.ARBEIDSMARKEDSOPPLAERING,
                artskontokode = Artskontokode.ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING,
                arrangorId = gjennomforing.arrangorId,
                ansvarligEnhet = gjennomforing.ansvarligEnhet,
                navn = "Arbeidsmarkedsopplæring (enkeltplass)",
                status = GjennomforingEnkeltplassStatus.UtkastTilPamelding,
                startDato = null,
                sluttDato = null,
                deltidsprosent = null,
                antallPlasser = 1,
                arena = null,
            )
            enkeltplass.prismodell shouldBe prismodell
            enkeltplass.okonomi.shouldBeNull()
            enkeltplass.prisendring.shouldBeNull()
            enkeltplass.historikk shouldBe emptySet()
            hendelser shouldBe listOf(EnkeltplassHendelse.Opprettet)
        }

        test("kurstype bestemmes av tiltakstypen") {
            val (enkeltplass) = opprett(
                Tiltakskode.ARBEIDSMARKEDSOPPLAERING,
                OpplaringKategorisering(kurstype = Kurstype.Kode.NORSKOPPLAERING, bransje = Bransje.Kode.KONTORARBEID),
            )

            enkeltplass.opplaring shouldBe OpplaringKategorisering(
                kurstype = Kurstype.Kode.BRANSJE_OG_YRKESRETTET,
                bransje = Bransje.Kode.KONTORARBEID,
            )
        }

        test("sender økonomi til godkjenning i samme endring som opprettelsen") {
            val (enkeltplass, hendelser) = opprett(Tiltakskode.ARBEIDSMARKEDSOPPLAERING, OpplaringKategorisering())
                .og { it.sendOkonomiTilGodkjenning(TotrinnskontrollBehandling(okonomi.id, behandletAv, "Skolepenger")) }
                .shouldBeRight()

            val tilGodkjenning = enkeltplass.okonomi.shouldNotBeNull()
            tilGodkjenning.id shouldBe okonomi.id
            tilGodkjenning.status shouldBe TotrinnskontrollStatus.TIL_BEHANDLING
            hendelser shouldBe listOf(
                EnkeltplassHendelse.Opprettet,
                EnkeltplassHendelse.SendtTilGodkjenning(OKONOMI, tilGodkjenning, prismodell),
            )
        }

        test("avbryter når kommandoen etter opprettelsen feiler") {
            opprett(Tiltakskode.ARBEIDSMARKEDSOPPLAERING, OpplaringKategorisering())
                .og { it.godkjennOkonomi(TotrinnskontrollBeslutning(okonomi.id, besluttetAv)) }
                .shouldBeLeft(EnkeltplassError.OkonomiIkkeSendtTilGodkjenning)
        }
    }

    context("sendOkonomiTilGodkjenning") {
        val nyKontrollId = UUID.fromString("74ae4c11-58cf-4fc7-8fa4-b37c4ee61a07")
        val behandletAv = NavAnsattFixture.DonaldDuck.navIdent

        test("sender økonomi til godkjenning for ny enkeltplass") {
            val enkeltplass = Enkeltplass(gjennomforing, prismodell, null)

            val (endret = enkeltplass, hendelser) = enkeltplass
                .sendOkonomiTilGodkjenning(TotrinnskontrollBehandling(nyKontrollId, behandletAv, "Skolepenger"))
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
                EnkeltplassHendelse.SendtTilGodkjenning(OKONOMI, tilGodkjenning, prismodell),
            )
        }

        test("gjør ingenting når samme innsending behandles på nytt") {
            val nyOkonomi = Totrinnskontroll.opprett(
                id = nyKontrollId,
                entityId = gjennomforing.id,
                type = TotrinnskontrollType.ENKELTPLASS_OKONOMI,
                behandletAv = behandletAv,
            )

            forAll(
                row(Enkeltplass(gjennomforing, prismodell, okonomi)),
                row(Enkeltplass(gjennomforing, prismodell, ventendeOkonomi)),
                row(Enkeltplass(gjennomforing, prismodell, godkjentOkonomi, prisendring)),
                row(Enkeltplass(gjennomforing, prismodell, nyOkonomi, historikk = setOf(returnertOkonomi))),
            ) { enkeltplass ->
                val (endret = enkeltplass, hendelser) = enkeltplass
                    .sendOkonomiTilGodkjenning(TotrinnskontrollBehandling(okonomi.id, behandletAv))
                    .shouldBeRight()

                endret shouldBe enkeltplass
                hendelser shouldBe emptyList()
            }
        }

        test("avviser ny innsending når økonomi allerede er sendt til godkjenning") {
            forAll(
                row(okonomi),
                row(ventendeOkonomi),
                row(returnertOkonomi),
                row(godkjentOkonomi),
            ) { eksisterende ->
                Enkeltplass(gjennomforing, prismodell, eksisterende)
                    .sendOkonomiTilGodkjenning(TotrinnskontrollBehandling(nyKontrollId, behandletAv))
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
                row(ventendeOkonomi),
            ) { tilBeslutning ->
                val enkeltplass = Enkeltplass(gjennomforing, prismodell, tilBeslutning)

                val (endret = enkeltplass, hendelser) = enkeltplass
                    .endrePrisinformasjon(nyPris, TotrinnskontrollBehandling(nyKontrollId, behandletAv, "Ny pris"))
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
                endret.prismodell shouldBe nyPris
                endret.prisendring.shouldBeNull()
                hendelser shouldBe listOf(
                    EnkeltplassHendelse.Returnert(OKONOMI, returnert, prismodell),
                    EnkeltplassHendelse.OkonomiEndret(tilGodkjenning, nyPris),
                )
            }
        }

        test("endrer pris for returnert økonomi uten å returnere den på nytt") {
            val enkeltplass = Enkeltplass(gjennomforing, prismodell, returnertOkonomi)

            val (endret = enkeltplass, hendelser) = enkeltplass
                .endrePrisinformasjon(nyPris, TotrinnskontrollBehandling(nyKontrollId, behandletAv))
                .shouldBeRight()

            val tilGodkjenning = endret.okonomi.shouldNotBeNull()
            tilGodkjenning.id shouldBe nyKontrollId
            tilGodkjenning.status shouldBe TotrinnskontrollStatus.TIL_BEHANDLING
            endret.historikk shouldBe setOf(returnertOkonomi)
            endret.prismodell shouldBe nyPris
            hendelser shouldBe listOf(EnkeltplassHendelse.OkonomiEndret(tilGodkjenning, nyPris))
        }

        test("sender prisendring til godkjenning når økonomien er godkjent") {
            val enkeltplass = Enkeltplass(gjennomforing, prismodell, godkjentOkonomi)

            val (endret = enkeltplass, hendelser) = enkeltplass
                .endrePrisinformasjon(nyPris, TotrinnskontrollBehandling(nyKontrollId, behandletAv, "Ny pris"))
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
                EnkeltplassHendelse.SendtTilGodkjenning(PRISENDRING, nyPrisendring.totrinnskontroll, nyPris),
            )
        }

        test("ny prisendring returnerer ventende prisendring") {
            val enkeltplass = Enkeltplass(gjennomforing, prismodell, godkjentOkonomi, prisendring)

            val (endret = enkeltplass, hendelser) = enkeltplass
                .endrePrisinformasjon(nyPris, TotrinnskontrollBehandling(nyKontrollId, behandletAv))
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
                EnkeltplassHendelse.Returnert(PRISENDRING, returnert, prisendring.prismodell),
                EnkeltplassHendelse.SendtTilGodkjenning(PRISENDRING, nyPrisendring.totrinnskontroll, nyPris),
            )
        }

        test("returnerer prisendring som endrer prismodelltype etter at økonomien er godkjent") {
            val ingenKostnader = Prismodell.IngenKostnader(
                id = UUID.fromString("74ae4c11-58cf-4fc7-8fa4-b37c4ee61a08"),
                valuta = Valuta.NOK,
                prisbetingelser = "Ingen kostnader",
            )
            val enkeltplass = Enkeltplass(gjennomforing, prismodell, godkjentOkonomi, prisendring)

            val (endret = enkeltplass, hendelser) = enkeltplass
                .endrePrisinformasjon(ingenKostnader, TotrinnskontrollBehandling(nyKontrollId, behandletAv))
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
            hendelser shouldBe listOf(EnkeltplassHendelse.Returnert(PRISENDRING, avvist, ingenKostnader))
        }

        test("gjør ingenting når samme endring behandles på nytt") {
            val nyOkonomi = Totrinnskontroll.opprett(
                id = nyKontrollId,
                entityId = gjennomforing.id,
                type = TotrinnskontrollType.ENKELTPLASS_OKONOMI,
                behandletAv = behandletAv,
            )

            forAll(
                row(Enkeltplass(gjennomforing, prismodell, okonomi), okonomi.id),
                row(
                    Enkeltplass(gjennomforing, prismodell, godkjentOkonomi, prisendring),
                    prisendring.totrinnskontroll.id,
                ),
                row(Enkeltplass(gjennomforing, prismodell, nyOkonomi, historikk = setOf(returnertOkonomi)), okonomi.id),
            ) { enkeltplass, kontrollId ->
                val (endret = enkeltplass, hendelser) = enkeltplass
                    .endrePrisinformasjon(nyPris, TotrinnskontrollBehandling(kontrollId, behandletAv))
                    .shouldBeRight()

                endret shouldBe enkeltplass
                hendelser shouldBe emptyList()
            }
        }

        test("avviser endring før økonomi er sendt til godkjenning") {
            Enkeltplass(gjennomforing, prismodell, null)
                .endrePrisinformasjon(nyPris, TotrinnskontrollBehandling(nyKontrollId, behandletAv))
                .shouldBeLeft(EnkeltplassError.OkonomiIkkeSendtTilGodkjenning)
        }
    }

    context("tilbakekall") {
        val behandletAv = NavAnsattFixture.DonaldDuck.navIdent

        test("trekker tilbake økonomi som er til beslutning") {
            forAll(
                row(okonomi),
                row(ventendeOkonomi),
            ) { tilBeslutning ->
                val enkeltplass = Enkeltplass(gjennomforing, prismodell, tilBeslutning)

                val (endret = enkeltplass, hendelser) = enkeltplass
                    .tilbakekall(okonomi.id, behandletAv).shouldBeRight()

                val tilbakekalt = endret.okonomi.shouldNotBeNull()
                tilbakekalt.id shouldBe tilBeslutning.id
                tilbakekalt.status shouldBe TotrinnskontrollStatus.RETURNERT
                tilbakekalt.beslutning.shouldNotBeNull().utfortAv shouldBe behandletAv
                endret.gjennomforing shouldBe gjennomforing
                endret.prisendring.shouldBeNull()
                endret.historikk shouldBe emptySet()
                hendelser shouldBe listOf(EnkeltplassHendelse.Tilbakekalt(OKONOMI, tilbakekalt, prismodell))
            }
        }

        test("trekker tilbake ventende prisendring") {
            val enkeltplass = Enkeltplass(gjennomforing, prismodell, godkjentOkonomi, prisendring)

            val (endret = enkeltplass, hendelser) = enkeltplass
                .tilbakekall(prisendring.totrinnskontroll.id, behandletAv)
                .shouldBeRight()

            val tilbakekalt = endret.historikk.single()
            tilbakekalt.id shouldBe prisendring.totrinnskontroll.id
            tilbakekalt.status shouldBe TotrinnskontrollStatus.RETURNERT
            tilbakekalt.beslutning.shouldNotBeNull().utfortAv shouldBe behandletAv
            endret.gjennomforing shouldBe gjennomforing
            endret.okonomi shouldBe godkjentOkonomi
            endret.prisendring.shouldBeNull()
            hendelser shouldBe listOf(EnkeltplassHendelse.Tilbakekalt(PRISENDRING, tilbakekalt, prisendring.prismodell))
        }

        test("avviser tilbaketrekking av avsluttet totrinnskontroll") {
            forAll(
                row(
                    Enkeltplass(gjennomforing, prismodell, godkjentOkonomi),
                    okonomi.id,
                    TotrinnskontrollStatus.GODKJENT,
                ),
                row(
                    Enkeltplass(gjennomforing, prismodell, returnertOkonomi),
                    okonomi.id,
                    TotrinnskontrollStatus.RETURNERT,
                ),
                row(
                    Enkeltplass(gjennomforing, prismodell, godkjentOkonomi, historikk = setOf(returnertPrisendring)),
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
                row(Enkeltplass(gjennomforing, prismodell, null)),
                row(Enkeltplass(gjennomforing, prismodell, okonomi)),
                row(Enkeltplass(gjennomforing, prismodell, godkjentOkonomi, prisendring)),
            ) { enkeltplass ->
                val (endret = enkeltplass, hendelser) = enkeltplass.tilbakekall(ukjentId, behandletAv).shouldBeRight()

                endret shouldBe enkeltplass
                hendelser shouldBe emptyList()
            }
        }
    }

    context("godkjennOkonomi") {
        test("godkjenner økonomi som er til beslutning") {
            forAll(
                row(okonomi),
                row(ventendeOkonomi),
            ) { tilBeslutning ->
                val enkeltplass = Enkeltplass(gjennomforing, prismodell, tilBeslutning)

                val (endret = enkeltplass, hendelser) = enkeltplass
                    .godkjennOkonomi(TotrinnskontrollBeslutning(okonomi.id, besluttetAv))
                    .shouldBeRight()

                val godkjent = endret.okonomi.shouldNotBeNull()
                godkjent.id shouldBe tilBeslutning.id
                godkjent.status shouldBe TotrinnskontrollStatus.GODKJENT
                godkjent.behandling shouldBe okonomi.behandling
                godkjent.beslutning.shouldNotBeNull().utfortAv shouldBe besluttetAv
                endret.gjennomforing shouldBe gjennomforing
                endret.prisendring.shouldBeNull()
                endret.historikk shouldBe emptySet()
                hendelser shouldBe listOf(EnkeltplassHendelse.Godkjent(OKONOMI, godkjent, prismodell))
            }
        }

        test("godkjent prisendring blir gjeldende økonomi og pris") {
            val enkeltplass = Enkeltplass(gjennomforing, prismodell, godkjentOkonomi, prisendring)

            val (endret = enkeltplass, hendelser) = enkeltplass
                .godkjennOkonomi(TotrinnskontrollBeslutning(prisendring.totrinnskontroll.id, besluttetAv))
                .shouldBeRight()

            val godkjent = endret.okonomi.shouldNotBeNull()
            godkjent.id shouldBe prisendring.totrinnskontroll.id
            godkjent.status shouldBe TotrinnskontrollStatus.GODKJENT
            godkjent.beslutning.shouldNotBeNull().utfortAv shouldBe besluttetAv
            endret.prismodell shouldBe prisendring.prismodell
            endret.prisendring.shouldBeNull()
            endret.historikk shouldBe setOf(godkjentOkonomi)
            hendelser shouldBe listOf(EnkeltplassHendelse.Godkjent(PRISENDRING, godkjent, prisendring.prismodell))
        }

        test("avviser beslutning når økonomi ikke er sendt til godkjenning") {
            Enkeltplass(gjennomforing, prismodell, null)
                .godkjennOkonomi(TotrinnskontrollBeslutning(okonomi.id, besluttetAv))
                .shouldBeLeft(EnkeltplassError.OkonomiIkkeSendtTilGodkjenning)
        }

        test("avviser utdatert grunnlag både for økonomi og prisendring") {
            forAll(
                row(Enkeltplass(gjennomforing, prismodell, okonomi), prisendring.totrinnskontroll.id),
                row(Enkeltplass(gjennomforing, prismodell, godkjentOkonomi, prisendring), okonomi.id),
            ) { enkeltplass, utdatertId ->
                enkeltplass.godkjennOkonomi(TotrinnskontrollBeslutning(utdatertId, besluttetAv))
                    .shouldBeLeft(EnkeltplassError.GrunnlagEndret)
            }
        }

        test("avviser forslag som er trukket tilbake") {
            val nyPrisendring = prisendring.copy(
                totrinnskontroll = Totrinnskontroll.opprett(
                    id = UUID.fromString("74ae4c11-58cf-4fc7-8fa4-b37c4ee61a06"),
                    entityId = gjennomforing.id,
                    type = TotrinnskontrollType.ENKELTPLASS_PRISENDRING,
                    behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                ),
            )

            forAll(
                row(Enkeltplass(gjennomforing, prismodell, returnertOkonomi), okonomi.id),
                row(
                    Enkeltplass(gjennomforing, prismodell, godkjentOkonomi, historikk = setOf(returnertPrisendring)),
                    returnertPrisendring.id,
                ),
                row(
                    Enkeltplass(gjennomforing, prismodell, godkjentOkonomi, nyPrisendring, setOf(returnertPrisendring)),
                    returnertPrisendring.id,
                ),
            ) { enkeltplass, tilbaketrukketId ->
                enkeltplass.godkjennOkonomi(TotrinnskontrollBeslutning(tilbaketrukketId, besluttetAv))
                    .shouldBeLeft(EnkeltplassError.ForslagTrukketTilbake)
            }
        }

        test("avviser økonomi som allerede er godkjent") {
            Enkeltplass(gjennomforing, prismodell, godkjentOkonomi)
                .godkjennOkonomi(TotrinnskontrollBeslutning(okonomi.id, besluttetAv))
                .shouldBeLeft(
                    EnkeltplassError.Totrinnskontroll(
                        TotrinnskontrollError.AlleredeBesluttet(TotrinnskontrollStatus.GODKJENT),
                    ),
                )
        }

        test("behandler kan ikke godkjenne egen økonomi") {
            Enkeltplass(gjennomforing, prismodell, okonomi)
                .godkjennOkonomi(TotrinnskontrollBeslutning(okonomi.id, NavAnsattFixture.DonaldDuck.navIdent))
                .shouldBeLeft(EnkeltplassError.Totrinnskontroll(TotrinnskontrollError.KanIkkeBesluttesAvBehandler))
        }
    }

    context("settOkonomiPaVent") {
        test("setter økonomi på vent og returnerer oppdatert enkeltplass") {
            val enkeltplass = Enkeltplass(gjennomforing, prismodell, okonomi)

            val (endret = enkeltplass, hendelser) = enkeltplass
                .settOkonomiPaVent(TotrinnskontrollBeslutning(okonomi.id, besluttetAv, "Trenger mer informasjon"))
                .shouldBeRight()

            val paVent = endret.okonomi.shouldNotBeNull()
            paVent.id shouldBe okonomi.id
            paVent.status shouldBe TotrinnskontrollStatus.SATT_PA_VENT
            paVent.behandling shouldBe okonomi.behandling
            paVent.beslutning.shouldNotBeNull().utfortAv shouldBe besluttetAv
            paVent.beslutning.begrunnelse shouldBe "Trenger mer informasjon"
            endret.gjennomforing shouldBe gjennomforing
            endret.prisendring.shouldBeNull()
            hendelser shouldBe listOf(EnkeltplassHendelse.SattPaVent(OKONOMI, paVent, prismodell))
        }

        test("setter prisendring på vent uten å endre godkjent økonomi eller gjeldende pris") {
            val enkeltplass = Enkeltplass(gjennomforing, prismodell, godkjentOkonomi, prisendring)

            val (endret = enkeltplass, hendelser) = enkeltplass
                .settOkonomiPaVent(TotrinnskontrollBeslutning(prisendring.totrinnskontroll.id, besluttetAv))
                .shouldBeRight()

            val oppdatertPrisendring = endret.prisendring.shouldNotBeNull()
            oppdatertPrisendring.totrinnskontroll.status shouldBe TotrinnskontrollStatus.SATT_PA_VENT
            oppdatertPrisendring.totrinnskontroll.beslutning.shouldNotBeNull().begrunnelse.shouldBeNull()
            oppdatertPrisendring.prismodell shouldBe prisendring.prismodell
            endret.okonomi shouldBe godkjentOkonomi
            endret.gjennomforing shouldBe gjennomforing
            hendelser shouldBe listOf(
                EnkeltplassHendelse.SattPaVent(
                    PRISENDRING,
                    oppdatertPrisendring.totrinnskontroll,
                    prisendring.prismodell,
                ),
            )
        }

        test("avviser beslutning når økonomi ikke er sendt til godkjenning") {
            Enkeltplass(gjennomforing, prismodell, null)
                .settOkonomiPaVent(TotrinnskontrollBeslutning(okonomi.id, besluttetAv))
                .shouldBeLeft(EnkeltplassError.OkonomiIkkeSendtTilGodkjenning)
        }

        test("avviser utdatert grunnlag både for økonomi og prisendring") {
            forAll(
                row(Enkeltplass(gjennomforing, prismodell, okonomi), prisendring.totrinnskontroll.id),
                row(Enkeltplass(gjennomforing, prismodell, godkjentOkonomi, prisendring), okonomi.id),
            ) { enkeltplass, utdatertId ->
                enkeltplass.settOkonomiPaVent(TotrinnskontrollBeslutning(utdatertId, besluttetAv))
                    .shouldBeLeft(EnkeltplassError.GrunnlagEndret)
            }
        }

        test("avviser å sette forslag som er trukket tilbake på vent") {
            Enkeltplass(gjennomforing, prismodell, returnertOkonomi)
                .settOkonomiPaVent(TotrinnskontrollBeslutning(okonomi.id, besluttetAv))
                .shouldBeLeft(EnkeltplassError.ForslagTrukketTilbake)
        }

        test("beholder totrinnskontrollens regler for allerede besluttet økonomi og prisendring") {
            forAll(
                row(godkjentOkonomi, TotrinnskontrollStatus.GODKJENT),
                row(ventendeOkonomi, TotrinnskontrollStatus.SATT_PA_VENT),
            ) { besluttetOkonomi, status ->
                Enkeltplass(gjennomforing, prismodell, besluttetOkonomi)
                    .settOkonomiPaVent(TotrinnskontrollBeslutning(okonomi.id, besluttetAv))
                    .shouldBeLeft(EnkeltplassError.Totrinnskontroll(TotrinnskontrollError.AlleredeBesluttet(status)))
            }

            Enkeltplass(gjennomforing, prismodell, godkjentOkonomi, ventendePrisendring)
                .settOkonomiPaVent(TotrinnskontrollBeslutning(ventendePrisendring.totrinnskontroll.id, besluttetAv))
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
            val enkeltplass = Enkeltplass(gjennomforing, prismodell, null)

            val (endret = enkeltplass, hendelser) = enkeltplass
                .opprettGodkjentOkonomi(TotrinnskontrollBehandling(nyKontrollId, behandletAv, "Overført"))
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
            hendelser shouldBe listOf(EnkeltplassHendelse.OkonomiOpprettet(godkjent, prismodell))
        }

        test("avviser opprettelse når økonomi allerede finnes") {
            forAll(
                row(okonomi),
                row(ventendeOkonomi),
                row(returnertOkonomi),
                row(godkjentOkonomi),
            ) { eksisterende ->
                Enkeltplass(gjennomforing, prismodell, eksisterende)
                    .opprettGodkjentOkonomi(TotrinnskontrollBehandling(nyKontrollId, behandletAv))
                    .shouldBeLeft(EnkeltplassError.OkonomiAlleredeSendtTilGodkjenning)
            }
        }
    }

    context("oppdaterFraDeltakelse") {
        val deltakelse = Enkeltplass.Deltakelse(
            status = DeltakerStatusType.SOKT_INN,
            startDato = null,
            sluttDato = null,
            deltakelsesprosent = 100.0,
        )

        test("oppdaterer periode, status og deltidsprosent fra deltakelsen") {
            val enkeltplass = Enkeltplass(gjennomforing, prismodell, okonomi)

            val (endret = enkeltplass, hendelser) = enkeltplass
                .oppdaterFraDeltakelse(
                    deltakelse.copy(
                        status = DeltakerStatusType.DELTAR,
                        startDato = LocalDate.of(2025, 1, 1),
                        sluttDato = LocalDate.of(2025, 6, 30),
                        deltakelsesprosent = 50.0,
                    ),
                )
                .shouldBeRight()

            endret.gjennomforing.status shouldBe GjennomforingEnkeltplassStatus.Deltar
            endret.gjennomforing.startDato shouldBe LocalDate.of(2025, 1, 1)
            endret.gjennomforing.sluttDato shouldBe LocalDate.of(2025, 6, 30)
            endret.gjennomforing.deltidsprosent shouldBe 50.0
            endret.okonomi shouldBe okonomi
            hendelser shouldBe listOf(
                EnkeltplassHendelse.DeltakelseOppdatert(setOf(Endring.PERIODE, Endring.STATUS, Endring.DELTIDSPROSENT)),
            )
        }

        test("registrerer kun det som er endret på deltakelsen") {
            forAll(
                row(deltakelse.copy(startDato = LocalDate.of(2025, 1, 1)), setOf(Endring.PERIODE)),
                row(deltakelse.copy(sluttDato = LocalDate.of(2025, 6, 30)), setOf(Endring.PERIODE)),
                row(deltakelse.copy(status = DeltakerStatusType.VENTER_PA_OPPSTART), setOf(Endring.STATUS)),
                row(deltakelse.copy(deltakelsesprosent = 50.0), setOf(Endring.DELTIDSPROSENT)),
            ) { oppdatert, endringer ->
                val (hendelser) = Enkeltplass(gjennomforing, prismodell, okonomi)
                    .oppdaterFraDeltakelse(oppdatert)
                    .shouldBeRight()

                hendelser shouldBe listOf(EnkeltplassHendelse.DeltakelseOppdatert(endringer))
            }
        }

        test("nullstiller periode og deltidsprosent når deltakelsen er feilregistrert") {
            val enkeltplass = Enkeltplass(
                gjennomforing.copy(startDato = LocalDate.of(2025, 1, 1), sluttDato = LocalDate.of(2025, 6, 30)),
                prismodell,
                null,
            )

            val (endret = enkeltplass, hendelser) = enkeltplass
                .oppdaterFraDeltakelse(
                    deltakelse.copy(
                        status = DeltakerStatusType.FEILREGISTRERT,
                        startDato = LocalDate.of(2025, 1, 1),
                        sluttDato = LocalDate.of(2025, 6, 30),
                        deltakelsesprosent = 100.0,
                    ),
                )
                .shouldBeRight()

            endret.gjennomforing.status shouldBe GjennomforingEnkeltplassStatus.Feilregistrert
            endret.gjennomforing.startDato.shouldBeNull()
            endret.gjennomforing.sluttDato.shouldBeNull()
            endret.gjennomforing.deltidsprosent.shouldBeNull()
            hendelser shouldBe listOf(
                EnkeltplassHendelse.DeltakelseOppdatert(setOf(Endring.PERIODE, Endring.STATUS, Endring.DELTIDSPROSENT)),
            )
        }

        test("gjør ingenting når deltakelsen ikke endrer enkeltplassen") {
            val feilregistrert = gjennomforing.copy(
                status = GjennomforingEnkeltplassStatus.Feilregistrert,
                deltidsprosent = null,
            )

            forAll(
                row(Enkeltplass(gjennomforing, prismodell, okonomi), deltakelse),
                row(
                    Enkeltplass(feilregistrert, prismodell, okonomi),
                    deltakelse.copy(status = DeltakerStatusType.FEILREGISTRERT, startDato = LocalDate.of(2025, 1, 1)),
                ),
            ) { enkeltplass, uendret ->
                val (endret = enkeltplass, hendelser) = enkeltplass.oppdaterFraDeltakelse(uendret).shouldBeRight()

                endret shouldBe enkeltplass
                hendelser shouldBe emptyList()
            }
        }

        test("returnerer økonomi til godkjenning når deltakelsen avbryter enkeltplassen") {
            val utenDeltidsprosent = gjennomforing.copy(deltidsprosent = null)

            forAll(
                row(DeltakerStatusType.IKKE_AKTUELL, GjennomforingEnkeltplassStatus.IkkeAktuell, okonomi),
                row(DeltakerStatusType.AVBRUTT_UTKAST, GjennomforingEnkeltplassStatus.AvbruttUtkast, okonomi),
                row(DeltakerStatusType.FEILREGISTRERT, GjennomforingEnkeltplassStatus.Feilregistrert, okonomi),
                row(DeltakerStatusType.IKKE_AKTUELL, GjennomforingEnkeltplassStatus.IkkeAktuell, ventendeOkonomi),
            ) { deltakerStatus, status, ventende ->
                val enkeltplass = Enkeltplass(utenDeltidsprosent, prismodell, ventende)

                val (endret = enkeltplass, hendelser) = enkeltplass
                    .oppdaterFraDeltakelse(deltakelse.copy(status = deltakerStatus, deltakelsesprosent = null))
                    .shouldBeRight()

                val returnert = endret.okonomi.shouldNotBeNull()
                returnert.id shouldBe okonomi.id
                returnert.status shouldBe TotrinnskontrollStatus.RETURNERT
                returnert.beslutning.shouldNotBeNull().utfortAv shouldBe Tiltaksadministrasjon
                endret.gjennomforing.status shouldBe status
                endret.historikk shouldBe emptySet()
                hendelser shouldBe listOf(
                    EnkeltplassHendelse.DeltakelseOppdatert(setOf(Endring.STATUS)),
                    EnkeltplassHendelse.Returnert(OKONOMI, returnert, prismodell),
                )
            }
        }

        test("returnerer prisendring og beholder godkjent økonomi når deltakelsen avbryter enkeltplassen") {
            forAll(
                row(prisendring),
                row(ventendePrisendring),
            ) { ventende ->
                val enkeltplass = Enkeltplass(gjennomforing, prismodell, godkjentOkonomi, ventende)

                val (endret = enkeltplass, hendelser) = enkeltplass
                    .oppdaterFraDeltakelse(deltakelse.copy(status = DeltakerStatusType.IKKE_AKTUELL))
                    .shouldBeRight()

                val returnert = endret.historikk.single()
                returnert.id shouldBe prisendring.totrinnskontroll.id
                returnert.status shouldBe TotrinnskontrollStatus.RETURNERT
                returnert.beslutning.shouldNotBeNull().utfortAv shouldBe Tiltaksadministrasjon
                endret.okonomi shouldBe godkjentOkonomi
                endret.prisendring.shouldBeNull()
                endret.gjennomforing.status shouldBe GjennomforingEnkeltplassStatus.IkkeAktuell
                hendelser shouldBe listOf(
                    EnkeltplassHendelse.DeltakelseOppdatert(setOf(Endring.STATUS)),
                    EnkeltplassHendelse.Returnert(PRISENDRING, returnert, prisendring.prismodell),
                )
            }
        }

        test("beholder økonomi når deltakelsen ikke avbryter enkeltplassen") {
            forAll(
                row(DeltakerStatusType.UTKAST_TIL_PAMELDING, GjennomforingEnkeltplassStatus.UtkastTilPamelding),
                row(DeltakerStatusType.VENTER_PA_OPPSTART, GjennomforingEnkeltplassStatus.VenterPaOppstart),
                row(DeltakerStatusType.DELTAR, GjennomforingEnkeltplassStatus.Deltar),
                row(DeltakerStatusType.FULLFORT, GjennomforingEnkeltplassStatus.Fullfort),
                row(DeltakerStatusType.AVBRUTT, GjennomforingEnkeltplassStatus.Avbrutt),
            ) { deltakerStatus, status ->
                val enkeltplass = Enkeltplass(gjennomforing, prismodell, okonomi)

                val (endret = enkeltplass, hendelser) = enkeltplass
                    .oppdaterFraDeltakelse(deltakelse.copy(status = deltakerStatus))
                    .shouldBeRight()

                endret.gjennomforing.status shouldBe status
                endret.okonomi shouldBe okonomi
                hendelser shouldBe listOf(EnkeltplassHendelse.DeltakelseOppdatert(setOf(Endring.STATUS)))
            }
        }

        test("beholder økonomi som ikke venter på godkjenning når deltakelsen avbryter enkeltplassen") {
            forAll(
                row(null),
                row(godkjentOkonomi),
                row(returnertOkonomi),
            ) { gjeldende ->
                val enkeltplass = Enkeltplass(gjennomforing, prismodell, gjeldende)

                val (endret = enkeltplass, hendelser) = enkeltplass
                    .oppdaterFraDeltakelse(deltakelse.copy(status = DeltakerStatusType.IKKE_AKTUELL))
                    .shouldBeRight()

                endret.okonomi shouldBe gjeldende
                endret.historikk shouldBe emptySet()
                hendelser shouldBe listOf(EnkeltplassHendelse.DeltakelseOppdatert(setOf(Endring.STATUS)))
            }
        }
    }

    context("settArenaData") {
        val arena = Gjennomforing.ArenaData(Tiltaksnummer("2025/1"), ansvarligNavEnhet = "0400")

        test("setter arena-data på gjennomføringen") {
            val enkeltplass = Enkeltplass(gjennomforing, prismodell, okonomi)

            val (endret = enkeltplass, hendelser) = enkeltplass.settArenaData(arena)

            endret.gjennomforing.arena shouldBe arena
            endret.okonomi shouldBe okonomi
            hendelser shouldBe listOf(EnkeltplassHendelse.ArenaDataOppdatert)
        }

        test("endrer ingenting når arena-data er uendret") {
            val enkeltplass = Enkeltplass(gjennomforing.copy(arena = arena), prismodell, okonomi)

            val (endret = enkeltplass, hendelser) = enkeltplass.settArenaData(arena)

            endret shouldBe enkeltplass
            hendelser shouldBe emptyList()
        }
    }

    context("endreInnhold") {
        test("setter opplæringskategorisering på enkeltplassen") {
            val enkeltplass = Enkeltplass(
                gjennomforing.copy(tiltakskode = Tiltakskode.ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING),
                prismodell,
                okonomi,
            )

            val (endret = enkeltplass, hendelser) = enkeltplass.endreInnhold(
                OpplaringKategorisering(
                    bransje = Bransje.Kode.KONTORARBEID,
                    forerkort = setOf(ForerkortKlasse.Kode.B),
                ),
            )

            endret.opplaring shouldBe OpplaringKategorisering(
                kurstype = Kurstype.Kode.BRANSJE_OG_YRKESRETTET,
                bransje = Bransje.Kode.KONTORARBEID,
                forerkort = setOf(ForerkortKlasse.Kode.B),
            )
            endret.okonomi shouldBe okonomi
            hendelser shouldBe listOf(EnkeltplassHendelse.InnholdEndret)
        }

        test("kurstype bestemmes av tiltakstypen") {
            forAll(
                row(Tiltakskode.STUDIESPESIALISERING, Kurstype.Kode.STUDIESPESIALISERING),
                row(Tiltakskode.ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING, Kurstype.Kode.BRANSJE_OG_YRKESRETTET),
                row(Tiltakskode.ARBEIDSMARKEDSOPPLAERING, Kurstype.Kode.BRANSJE_OG_YRKESRETTET),
                row(Tiltakskode.NORSKOPPLAERING_GRUNNLEGGENDE_FERDIGHETER_FOV, Kurstype.Kode.NORSKOPPLAERING),
                row(Tiltakskode.GRUPPE_ARBEIDSMARKEDSOPPLAERING, Kurstype.Kode.NORSKOPPLAERING),
                row(Tiltakskode.ENKELTPLASS_FAG_OG_YRKESOPPLAERING, null),
                row(Tiltakskode.FAG_OG_YRKESOPPLAERING, null),
            ) { tiltakskode, forventetKurstype ->
                val enkeltplass = Enkeltplass(gjennomforing.copy(tiltakskode = tiltakskode), prismodell, okonomi)

                val (endret = enkeltplass) = enkeltplass.endreInnhold(
                    OpplaringKategorisering(kurstype = Kurstype.Kode.NORSKOPPLAERING),
                )

                endret.opplaring?.kurstype shouldBe forventetKurstype
            }
        }

        test("endrer ingenting når innholdet er uendret") {
            val opplaring = OpplaringKategorisering(
                kurstype = Kurstype.Kode.BRANSJE_OG_YRKESRETTET,
                bransje = Bransje.Kode.KONTORARBEID,
            )
            val enkeltplass = Enkeltplass(
                gjennomforing = gjennomforing.copy(tiltakskode = Tiltakskode.ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING),
                prismodell = prismodell,
                okonomi = okonomi,
                opplaring = opplaring,
            )

            val (endret = enkeltplass, hendelser) = enkeltplass.endreInnhold(opplaring)

            endret shouldBe enkeltplass
            hendelser shouldBe emptyList()
        }

        test("kurstype som bestemmes av tiltakstypen regnes ikke som en endring") {
            val enkeltplass = Enkeltplass(
                gjennomforing = gjennomforing.copy(tiltakskode = Tiltakskode.STUDIESPESIALISERING),
                prismodell = prismodell,
                okonomi = okonomi,
                opplaring = OpplaringKategorisering(kurstype = Kurstype.Kode.STUDIESPESIALISERING),
            )

            val (endret = enkeltplass, hendelser) = enkeltplass.endreInnhold(
                OpplaringKategorisering(kurstype = Kurstype.Kode.NORSKOPPLAERING),
            )

            endret shouldBe enkeltplass
            hendelser shouldBe emptyList()
        }
    }

    context("eierskap") {
        test("økonomi og prisendring må tilhøre enkeltplassen og ha riktig kontrolltype") {
            val annenGjennomforingId = UUID.randomUUID()
            val fremmedOkonomi = Totrinnskontroll.opprett(
                id = okonomi.id,
                entityId = annenGjennomforingId,
                type = TotrinnskontrollType.ENKELTPLASS_OKONOMI,
                behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
            )
            val fremmedPrisendring = Totrinnskontroll.opprett(
                id = prisendring.totrinnskontroll.id,
                entityId = annenGjennomforingId,
                type = TotrinnskontrollType.ENKELTPLASS_PRISENDRING,
                behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
            )
            val prisendringMedFeilType = Totrinnskontroll.opprett(
                id = prisendring.totrinnskontroll.id,
                entityId = gjennomforing.id,
                type = TotrinnskontrollType.ENKELTPLASS_OKONOMI,
                behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
            )

            forAll(
                row(fremmedOkonomi, null),
                row(godkjentOkonomi, prisendring.copy(totrinnskontroll = fremmedPrisendring)),
                row(godkjentOkonomi, prisendring.copy(totrinnskontroll = prisendringMedFeilType)),
                row(godkjentOkonomi, prisendring.copy(totrinnskontroll = godkjentOkonomi)),
                row(godkjentOkonomi, prisendring.copy(prismodell = prismodell)),
            ) { ugyldigOkonomi, ugyldigPrisendring ->
                shouldThrow<IllegalArgumentException> {
                    Enkeltplass(gjennomforing, prismodell, ugyldigOkonomi, ugyldigPrisendring)
                }
            }
        }

        test("historikken må tilhøre enkeltplassen og ikke gjenbruke kontroll-ID-er") {
            forAll(
                row(
                    Totrinnskontroll.opprett(
                        id = UUID.randomUUID(),
                        entityId = UUID.randomUUID(),
                        type = TotrinnskontrollType.ENKELTPLASS_OKONOMI,
                        behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
                    ),
                ),
                row(godkjentOkonomi),
                row(prisendring.totrinnskontroll),
            ) { ugyldigHistorikk ->
                shouldThrow<IllegalArgumentException> {
                    Enkeltplass(gjennomforing, prismodell, godkjentOkonomi, prisendring, setOf(ugyldigHistorikk))
                }
            }
        }
    }

    context("prisendring") {
        test("prisendring krever godkjent økonomi") {
            forAll(
                row(null),
                row(okonomi),
                row(ventendeOkonomi),
                row(returnertOkonomi),
            ) { ikkeGodkjentOkonomi ->
                shouldThrow<IllegalArgumentException> {
                    Enkeltplass(gjennomforing, prismodell, ikkeGodkjentOkonomi, prisendring)
                }
            }
        }

        test("prisendring må være til beslutning") {
            forAll(
                row(godkjentPrisendring),
                row(returnertPrisendring),
            ) { besluttet ->
                shouldThrow<IllegalArgumentException> {
                    Enkeltplass(
                        gjennomforing,
                        prismodell,
                        godkjentOkonomi,
                        prisendring.copy(totrinnskontroll = besluttet),
                    )
                }
            }
        }

        test("godkjent prisendring kan bli gjeldende økonomi") {
            val enkeltplass = Enkeltplass(
                gjennomforing = gjennomforing,
                prismodell = prisendring.prismodell,
                okonomi = godkjentPrisendring,
                historikk = setOf(godkjentOkonomi),
            )

            enkeltplass.okonomi shouldBe godkjentPrisendring
            enkeltplass.prismodell shouldBe prisendring.prismodell
        }
    }
})
