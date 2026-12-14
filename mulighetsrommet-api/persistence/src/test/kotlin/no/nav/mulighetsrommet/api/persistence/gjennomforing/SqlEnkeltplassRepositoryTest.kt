package no.nav.mulighetsrommet.api.persistence.gjennomforing

import io.kotest.assertions.arrow.core.shouldBeRight
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeTypeOf
import no.nav.mulighetsrommet.api.domain.gjennomforing.Enkeltplass
import no.nav.mulighetsrommet.api.domain.testing.fixture.EnkeltplassFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavAnsattFixture
import no.nav.mulighetsrommet.api.domain.testing.fixture.PrismodellFixtures
import no.nav.mulighetsrommet.api.domain.tiltak.Prismodell
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.Totrinnskontroll
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollStatus
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollType
import no.nav.mulighetsrommet.api.persistence.AdminTestDomain
import no.nav.mulighetsrommet.api.persistence.SqlAdminDatabaseTestListener
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures.EnkelAmo
import no.nav.mulighetsrommet.model.NOK
import java.sql.SQLException
import java.time.Instant
import java.util.UUID

class SqlEnkeltplassRepositoryTest : FunSpec({
    val database = extension(SqlAdminDatabaseTestListener())
    val behandletAv = NavAnsattFixture.DonaldDuck.navIdent
    val besluttetAv = NavAnsattFixture.MikkeMus.navIdent
    val okonomi = Totrinnskontroll(
        id = UUID.fromString("74ae4c11-58cf-4fc7-8fa4-b37c4ee61a03"),
        entityId = EnkelAmo.id,
        type = TotrinnskontrollType.ENKELTPLASS_OKONOMI,
        status = TotrinnskontrollStatus.TIL_BEHANDLING,
        behandling = Totrinnskontroll.Behandling(
            utfortAv = behandletAv,
            tidspunkt = Instant.parse("2026-01-01T10:00:00Z"),
            begrunnelse = "Skolepenger",
            aarsaker = emptyList(),
        ),
        beslutning = null,
    )
    val godkjentOkonomi = okonomi.godkjenn(besluttetAv).shouldBeRight()
    val prisendring = Enkeltplass.Prisendring(
        prismodell = EnkeltplassFixtures.prisendring.prismodell,
        totrinnskontroll = Totrinnskontroll.opprett(
            id = UUID.fromString("74ae4c11-58cf-4fc7-8fa4-b37c4ee61a05"),
            entityId = EnkelAmo.id,
            type = TotrinnskontrollType.ENKELTPLASS_PRISENDRING,
            behandletAv = behandletAv,
        ),
    )

    beforeSpec {
        database.run {
            AdminTestDomain(gjennomforinger = listOf(EnkelAmo)).initialize()
        }
    }

    test("lagrer ny enkeltplass med prismodell og økonomi gjennom samlet repository") {
        database.runAndRollback {
            val id = UUID.randomUUID()
            val nyOkonomi = Totrinnskontroll.opprett(
                id = UUID.randomUUID(),
                entityId = id,
                type = TotrinnskontrollType.ENKELTPLASS_OKONOMI,
                behandletAv = behandletAv,
            )
            val ny = repository.enkeltplass.getOrError(EnkelAmo.id).copy(
                gjennomforing = repository.gjennomforing.getGjennomforingEnkeltplassOrError(EnkelAmo.id).copy(
                    id = id,
                    navn = "Ny enkeltplass",
                    prismodell = PrismodellFixtures.AnskaffetEnkeltplass.copy(
                        id = UUID.randomUUID(),
                        totalbelop = 3000.NOK,
                    ),
                ),
                okonomi = nyOkonomi,
            )

            repository.enkeltplass.save(ny)

            val lagret = repository.enkeltplass.getOrError(id)
            lagret.gjennomforing.navn shouldBe "Ny enkeltplass"
            lagret.gjennomforing.prismodell.shouldBeTypeOf<Prismodell.AnskaffetEnkeltplass>().totalbelop shouldBe 3000.NOK
            lagret.okonomi shouldBe nyOkonomi
            lagret.prisendring.shouldBeNull()
            lagret.historikk.shouldBeEmpty()
            kafkaProducerRecord.getRecords(10).shouldBeEmpty()
        }
    }

    test("avviser fjerning av økonomi før andre endringer lagres") {
        database.runAndRollback {
            val enkeltplass = repository.enkeltplass.getOrError(EnkelAmo.id).copy(okonomi = okonomi)
            repository.enkeltplass.save(enkeltplass)
            val ugyldig = enkeltplass.copy(
                gjennomforing = enkeltplass.gjennomforing.copy(
                    navn = "Skal ikke lagres",
                    prismodell = PrismodellFixtures.AnskaffetEnkeltplass.copy(totalbelop = 9000.NOK),
                ),
                okonomi = null,
            )

            shouldThrow<IllegalArgumentException> { repository.enkeltplass.save(ugyldig) }
                .message shouldBe "Totrinnskontroll for økonomi kan ikke fjernes fra en enkeltplass"

            repository.enkeltplass.getOrError(EnkelAmo.id) shouldBe enkeltplass
            totrinnskontroll.getById(okonomi.id) shouldBe okonomi
        }
    }

    test("lagrer økonomi satt på vent uten å skrive om gjennomføring eller miste historiske kontroller") {
        database.runAndRollback {
            val tidligere = Totrinnskontroll.opprett(
                id = UUID.randomUUID(),
                entityId = EnkelAmo.id,
                type = TotrinnskontrollType.ENKELTPLASS_OKONOMI,
                behandletAv = behandletAv,
            ).returner(behandletAv).shouldBeRight()
            totrinnskontroll.upsert(tidligere)
            val enkeltplass = repository.enkeltplass.getOrError(EnkelAmo.id).copy(okonomi = okonomi)
            repository.enkeltplass.save(enkeltplass)
            val endring = enkeltplass.settOkonomiPaVent(okonomi.id, besluttetAv, "Mangler dokumentasjon").shouldBeRight()

            repository.enkeltplass.save(endring.enkeltplass)

            val lagret = repository.enkeltplass.getOrError(EnkelAmo.id)
            val paVent = lagret.okonomi.shouldNotBeNull()
            paVent.status shouldBe TotrinnskontrollStatus.SATT_PA_VENT
            paVent.beslutning.shouldNotBeNull().begrunnelse shouldBe "Mangler dokumentasjon"
            lagret.gjennomforing shouldBe enkeltplass.gjennomforing
            lagret.historikk shouldBe setOf(tidligere)
            kafkaProducerRecord.getRecords(10).shouldBeEmpty()
        }
    }

    test("lagrer prisendring satt på vent og beholder godkjent økonomi og gjeldende prismodell") {
        database.runAndRollback {
            val enkeltplass = repository.enkeltplass.getOrError(EnkelAmo.id).copy(
                okonomi = godkjentOkonomi,
                prisendring = prisendring,
            )
            repository.enkeltplass.save(enkeltplass)
            repository.enkeltplass.getOrError(EnkelAmo.id) shouldBe enkeltplass
            val endring = enkeltplass.settOkonomiPaVent(prisendring.totrinnskontroll.id, besluttetAv, "Feil pris").shouldBeRight()

            repository.enkeltplass.save(endring.enkeltplass)
            repository.enkeltplass.save(endring.enkeltplass)

            val lagret = repository.enkeltplass.getOrError(EnkelAmo.id)
            lagret.okonomi shouldBe godkjentOkonomi
            lagret.gjennomforing shouldBe enkeltplass.gjennomforing
            val lagretPrisendring = lagret.prisendring.shouldNotBeNull()
            lagretPrisendring.prismodell shouldBe prisendring.prismodell
            lagretPrisendring.totrinnskontroll.status shouldBe TotrinnskontrollStatus.SATT_PA_VENT
            lagretPrisendring.totrinnskontroll.beslutning.shouldNotBeNull().begrunnelse shouldBe "Feil pris"
            kafkaProducerRecord.getRecords(10).shouldBeEmpty()
        }
    }

    test("erstatter prisendring og rydder gammel pris uten å miste kontrollhistorikken") {
        database.runAndRollback {
            val enkeltplass = repository.enkeltplass.getOrError(EnkelAmo.id).copy(
                okonomi = godkjentOkonomi,
                prisendring = prisendring,
            )
            repository.enkeltplass.save(enkeltplass)
            val nyPrisendring = prisendring.copy(
                prismodell = PrismodellFixtures.AnskaffetEnkeltplass.copy(
                    id = UUID.randomUUID(),
                    totalbelop = 4500.NOK,
                ),
                totrinnskontroll = Totrinnskontroll.opprett(
                    id = UUID.randomUUID(),
                    entityId = EnkelAmo.id,
                    type = TotrinnskontrollType.ENKELTPLASS_PRISENDRING,
                    behandletAv = behandletAv,
                ),
            )

            repository.enkeltplass.save(
                enkeltplass.copy(prisendring = nyPrisendring, historikk = setOf(prisendring.totrinnskontroll)),
            )

            val lagret = repository.enkeltplass.getOrError(EnkelAmo.id)
            lagret.prisendring shouldBe nyPrisendring
            lagret.gjennomforing shouldBe enkeltplass.gjennomforing
            lagret.okonomi shouldBe godkjentOkonomi
            lagret.historikk shouldBe setOf(prisendring.totrinnskontroll)
            shouldThrow<SQLException> { repository.prismodell.getOrError(prisendring.prismodell.id) }
        }
    }

    test("godkjent prisendring blir gjeldende økonomi og pris") {
        database.runAndRollback {
            val enkeltplass = repository.enkeltplass.getOrError(EnkelAmo.id).copy(
                okonomi = godkjentOkonomi,
                prisendring = prisendring,
            )
            repository.enkeltplass.save(enkeltplass)
            val godkjentPrisendring = prisendring.totrinnskontroll.godkjenn(besluttetAv).shouldBeRight()
            val oppdatert = enkeltplass.copy(
                gjennomforing = enkeltplass.gjennomforing.copy(prismodell = prisendring.prismodell),
                okonomi = godkjentPrisendring,
                prisendring = null,
                historikk = setOf(godkjentOkonomi),
            )

            repository.enkeltplass.save(oppdatert)

            val lagret = repository.enkeltplass.getOrError(EnkelAmo.id)
            lagret.gjennomforing.prismodell shouldBe prisendring.prismodell
            lagret.okonomi shouldBe godkjentPrisendring
            lagret.prisendring.shouldBeNull()
            lagret.historikk shouldBe setOf(godkjentOkonomi)
            repository.prismodell.getOrError(prisendring.prismodell.id) shouldBe prisendring.prismodell
            shouldThrow<SQLException> { repository.prismodell.getOrError(enkeltplass.gjennomforing.prismodell.id) }
        }
    }

    test("oppdaterer gjeldende prismodell uten å endre prisendringen") {
        database.runAndRollback {
            val enkeltplass = repository.enkeltplass.getOrError(EnkelAmo.id).copy(
                okonomi = godkjentOkonomi,
                prisendring = prisendring,
            )
            repository.enkeltplass.save(enkeltplass)
            val oppdatertPris = enkeltplass.gjennomforing.prismodell.shouldBeTypeOf<Prismodell.AnskaffetEnkeltplass>()
                .copy(totalbelop = 3500.NOK)

            repository.enkeltplass.save(
                enkeltplass.copy(gjennomforing = enkeltplass.gjennomforing.copy(prismodell = oppdatertPris)),
            )

            val lagret = repository.enkeltplass.getOrError(EnkelAmo.id)
            lagret.gjennomforing.prismodell.id shouldBe enkeltplass.gjennomforing.prismodell.id
            lagret.gjennomforing.prismodell.shouldBeTypeOf<Prismodell.AnskaffetEnkeltplass>().totalbelop shouldBe 3500.NOK
            lagret.okonomi shouldBe godkjentOkonomi
            lagret.prisendring shouldBe prisendring
        }
    }

    test("erstatter gjeldende prismodell og fjerner utgått pris uten å endre prisendringen") {
        database.runAndRollback {
            val enkeltplass = repository.enkeltplass.getOrError(EnkelAmo.id).copy(
                okonomi = godkjentOkonomi,
                prisendring = prisendring,
            )
            repository.enkeltplass.save(enkeltplass)
            val nyPris = PrismodellFixtures.AnskaffetEnkeltplass.copy(
                id = UUID.randomUUID(),
                totalbelop = 6000.NOK,
            )

            repository.enkeltplass.save(
                enkeltplass.copy(gjennomforing = enkeltplass.gjennomforing.copy(prismodell = nyPris)),
            )

            val lagret = repository.enkeltplass.getOrError(EnkelAmo.id)
            lagret.gjennomforing.prismodell shouldBe nyPris
            lagret.okonomi shouldBe godkjentOkonomi
            lagret.prisendring shouldBe prisendring
            shouldThrow<SQLException> { repository.prismodell.getOrError(enkeltplass.gjennomforing.prismodell.id) }
        }
    }

    test("fjerner utgått prisendring og prismodell men beholder kontrollhistorikken") {
        database.runAndRollback {
            val enkeltplass = repository.enkeltplass.getOrError(EnkelAmo.id).copy(
                okonomi = godkjentOkonomi,
                prisendring = prisendring,
            )
            repository.enkeltplass.save(enkeltplass)

            repository.enkeltplass.save(
                enkeltplass.copy(prisendring = null, historikk = setOf(prisendring.totrinnskontroll)),
            )

            val lagret = repository.enkeltplass.getOrError(EnkelAmo.id)
            lagret.prisendring.shouldBeNull()
            lagret.okonomi shouldBe godkjentOkonomi
            lagret.gjennomforing shouldBe enkeltplass.gjennomforing
            lagret.historikk shouldBe setOf(prisendring.totrinnskontroll)
            shouldThrow<SQLException> { repository.prismodell.getOrError(prisendring.prismodell.id) }
        }
    }

    test("avviser at en kontroll forsvinner uten å bli flyttet til historikken") {
        database.runAndRollback {
            val enkeltplass = repository.enkeltplass.getOrError(EnkelAmo.id).copy(
                okonomi = godkjentOkonomi,
                prisendring = prisendring,
            )
            repository.enkeltplass.save(enkeltplass)

            shouldThrow<IllegalArgumentException> { repository.enkeltplass.save(enkeltplass.copy(prisendring = null)) }
                .message shouldBe "Totrinnskontroller kan ikke fjernes fra en enkeltplass"

            repository.enkeltplass.getOrError(EnkelAmo.id) shouldBe enkeltplass
        }
    }

    test("henter gjeldende økonomi fra referansen og ikke fra nyeste kontroll") {
        database.runAndRollback {
            val nyereReturnert = Totrinnskontroll(
                id = UUID.randomUUID(),
                entityId = EnkelAmo.id,
                type = TotrinnskontrollType.ENKELTPLASS_OKONOMI,
                status = TotrinnskontrollStatus.RETURNERT,
                behandling = Totrinnskontroll.Behandling(
                    utfortAv = behandletAv,
                    tidspunkt = Instant.parse("2026-02-01T10:00:00Z"),
                    begrunnelse = null,
                    aarsaker = emptyList(),
                ),
                beslutning = Totrinnskontroll.Beslutning(
                    utfortAv = besluttetAv,
                    tidspunkt = Instant.parse("2026-02-02T10:00:00Z"),
                    begrunnelse = null,
                    aarsaker = emptyList(),
                ),
            )
            val enkeltplass = repository.enkeltplass.getOrError(EnkelAmo.id).copy(
                okonomi = godkjentOkonomi,
                historikk = setOf(nyereReturnert),
            )

            repository.enkeltplass.save(enkeltplass)

            val lagret = repository.enkeltplass.getOrError(EnkelAmo.id)
            lagret.okonomi shouldBe godkjentOkonomi
            lagret.historikk shouldBe setOf(nyereReturnert)
        }
    }
})
