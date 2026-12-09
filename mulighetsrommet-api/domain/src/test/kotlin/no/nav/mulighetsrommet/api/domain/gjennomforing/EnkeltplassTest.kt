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
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.Totrinnskontroll
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollError
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollStatus
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollType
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

    context("settOkonomiPaVent") {
        test("setter økonomi på vent og returnerer oppdatert enkeltplass") {
            val enkeltplass = Enkeltplass(gjennomforing, okonomi)

            val endring = enkeltplass.settOkonomiPaVent(okonomi.id, besluttetAv, "Trenger mer informasjon").shouldBeRight()

            val paVent = endring.okonomi.shouldNotBeNull()
            paVent.id shouldBe UUID.fromString("74ae4c11-58cf-4fc7-8fa4-b37c4ee61a03")
            paVent.status shouldBe TotrinnskontrollStatus.SATT_PA_VENT
            paVent.behandling shouldBe okonomi.behandling
            paVent.beslutning.shouldNotBeNull().utfortAv shouldBe besluttetAv
            paVent.beslutning.begrunnelse shouldBe "Trenger mer informasjon"
            endring.hentTotrinnskontroll(okonomi.id) shouldBe paVent
            endring.hentPrismodell(okonomi.id) shouldBe gjennomforing.prismodell
            endring.gjennomforing shouldBe gjennomforing
            endring.prisendring.shouldBeNull()
        }

        test("setter prisendring på vent uten å endre godkjent økonomi eller gjeldende pris") {
            val enkeltplass = Enkeltplass(gjennomforing, godkjentOkonomi, prisendring)

            val endring = enkeltplass.settOkonomiPaVent(prisendring.totrinnskontroll.id, besluttetAv, null).shouldBeRight()

            val oppdatertPrisendring = endring.prisendring.shouldNotBeNull()
            oppdatertPrisendring.totrinnskontroll.status shouldBe TotrinnskontrollStatus.SATT_PA_VENT
            oppdatertPrisendring.totrinnskontroll.beslutning.shouldNotBeNull().begrunnelse.shouldBeNull()
            oppdatertPrisendring.prismodell shouldBe prisendring.prismodell
            endring.hentTotrinnskontroll(prisendring.totrinnskontroll.id) shouldBe oppdatertPrisendring.totrinnskontroll
            endring.hentPrismodell(prisendring.totrinnskontroll.id) shouldBe prisendring.prismodell
            endring.okonomi shouldBe godkjentOkonomi
            endring.gjennomforing shouldBe gjennomforing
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

        test("beholder totrinnskontrollens regler for allerede besluttet økonomi og prisendring") {
            forAll(
                row(TotrinnskontrollStatus.GODKJENT),
                row(TotrinnskontrollStatus.RETURNERT),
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

        test("en returnert prisendring overtar ikke beslutningen av økonomi") {
            val returnert = prisendring.copy(
                totrinnskontroll = prisendring.totrinnskontroll.copy(
                    status = TotrinnskontrollStatus.RETURNERT,
                    beslutning = beslutning,
                ),
            )
            val enkeltplass = Enkeltplass(gjennomforing, okonomi, returnert)

            val endring = enkeltplass.settOkonomiPaVent(okonomi.id, besluttetAv, null).shouldBeRight()

            endring.okonomi.shouldNotBeNull().status shouldBe TotrinnskontrollStatus.SATT_PA_VENT
            endring.prisendring shouldBe returnert
            endring.hentTotrinnskontroll(okonomi.id) shouldBe endring.okonomi
            endring.hentPrismodell(okonomi.id) shouldBe gjennomforing.prismodell
        }
    }

    test("finner prisendringens kontroll og pris etter id også etter beslutning") {
        forAll(
            row(TotrinnskontrollStatus.GODKJENT),
            row(TotrinnskontrollStatus.RETURNERT),
            row(TotrinnskontrollStatus.SATT_PA_VENT),
        ) { status ->
            val besluttetPrisendring = prisendring.copy(
                totrinnskontroll = prisendring.totrinnskontroll.copy(status = status, beslutning = beslutning),
            )
            val enkeltplass = Enkeltplass(gjennomforing, godkjentOkonomi, besluttetPrisendring)

            enkeltplass.hentTotrinnskontroll(prisendring.totrinnskontroll.id) shouldBe besluttetPrisendring.totrinnskontroll
            enkeltplass.hentPrismodell(prisendring.totrinnskontroll.id) shouldBe prisendring.prismodell
            enkeltplass.hentTotrinnskontroll(okonomi.id) shouldBe godkjentOkonomi
            enkeltplass.hentPrismodell(okonomi.id) shouldBe gjennomforing.prismodell
        }
    }

    context("eierskap") {
        test("økonomi og prisendring må tilhøre enkeltplassen og ha riktig kontrolltype") {
            forAll(
                row(okonomi.copy(entityId = UUID.randomUUID()), null),
                row(okonomi.copy(type = TotrinnskontrollType.ENKELTPLASS_PRISENDRING), null),
                row(okonomi, prisendring.copy(totrinnskontroll = prisendring.totrinnskontroll.copy(entityId = UUID.randomUUID()))),
                row(okonomi, prisendring.copy(totrinnskontroll = okonomi)),
                row(okonomi, prisendring.copy(prismodell = gjennomforing.prismodell)),
            ) { ugyldigOkonomi, ugyldigPrisendring ->
                shouldThrow<IllegalArgumentException> {
                    Enkeltplass(gjennomforing, ugyldigOkonomi, ugyldigPrisendring)
                }
            }
        }
    }
})
