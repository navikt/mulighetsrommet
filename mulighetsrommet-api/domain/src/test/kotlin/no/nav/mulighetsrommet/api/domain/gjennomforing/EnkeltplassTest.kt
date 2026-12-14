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

            val (endret, hendelser) = enkeltplass.settOkonomiPaVent(okonomi.id, besluttetAv, "Trenger mer informasjon").shouldBeRight()

            val paVent = endret.okonomi.shouldNotBeNull()
            paVent.id shouldBe UUID.fromString("74ae4c11-58cf-4fc7-8fa4-b37c4ee61a03")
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
