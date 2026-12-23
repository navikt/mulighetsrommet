package no.nav.mulighetsrommet.api.persistence.gjennomforing

import io.kotest.assertions.arrow.core.shouldBeRight
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.data.forAll
import io.kotest.data.row
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.should
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeTypeOf
import no.nav.mulighetsrommet.api.domain.gjennomforing.Enkeltplass
import no.nav.mulighetsrommet.api.domain.opplaring.Bransje
import no.nav.mulighetsrommet.api.domain.opplaring.ForerkortKlasse
import no.nav.mulighetsrommet.api.domain.opplaring.Kurstype
import no.nav.mulighetsrommet.api.domain.opplaring.OpplaringKategorisering
import no.nav.mulighetsrommet.api.domain.opplaring.Sertifisering
import no.nav.mulighetsrommet.api.domain.testing.fixture.EnkeltplassFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavAnsattFixture
import no.nav.mulighetsrommet.api.domain.testing.fixture.PrismodellFixtures
import no.nav.mulighetsrommet.api.domain.tiltak.Prismodell
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.Totrinnskontroll
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollBehandling
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollBeslutning
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollStatus
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollType
import no.nav.mulighetsrommet.api.persistence.AdminTestDomain
import no.nav.mulighetsrommet.api.persistence.SqlAdminDatabaseTestListener
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures.EnkelAmo
import no.nav.mulighetsrommet.model.NOK
import no.nav.mulighetsrommet.model.Tiltaksadministrasjon
import no.nav.mulighetsrommet.model.Valuta
import java.sql.SQLException
import java.util.UUID

class SqlEnkeltplassRepositoryTest : FunSpec({
    val database = extension(SqlAdminDatabaseTestListener())
    val behandletAv = NavAnsattFixture.DonaldDuck.navIdent
    val besluttetAv = NavAnsattFixture.MikkeMus.navIdent
    val okonomi = Totrinnskontroll.opprett(
        id = UUID.fromString("74ae4c11-58cf-4fc7-8fa4-b37c4ee61a03"),
        entityId = EnkelAmo.id,
        type = TotrinnskontrollType.ENKELTPLASS_OKONOMI,
        behandletAv = behandletAv,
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
            val eksisterende = repository.enkeltplass.getOrError(EnkelAmo.id)
            val ny = eksisterende.copy(
                gjennomforing = eksisterende.gjennomforing.copy(id = id, navn = "Ny enkeltplass"),
                prismodell = PrismodellFixtures.AnskaffetEnkeltplass.copy(
                    id = UUID.randomUUID(),
                    totalbelop = 3000.NOK,
                ),
                okonomi = nyOkonomi,
            )

            repository.enkeltplass.save(ny)

            val lagret = repository.enkeltplass.getOrError(id)
            lagret.gjennomforing.navn shouldBe "Ny enkeltplass"
            lagret.prismodell.shouldBeTypeOf<Prismodell.AnskaffetEnkeltplass>().totalbelop shouldBe 3000.NOK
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
                prismodell = PrismodellFixtures.AnskaffetEnkeltplass.copy(totalbelop = 9000.NOK),
                okonomi = null,
            )

            shouldThrow<IllegalArgumentException> { repository.enkeltplass.save(ugyldig) }
                .message shouldBe "Totrinnskontroll for økonomi kan ikke fjernes fra en enkeltplass"

            repository.enkeltplass.getOrError(EnkelAmo.id) shouldBe enkeltplass
            totrinnskontroll.getById(okonomi.id) shouldBe okonomi
        }
    }

    test("lagrer og henter opplæringskategorisering") {
        database.runAndRollback {
            val enkeltplass = repository.enkeltplass.getOrError(EnkelAmo.id)
            val endring = enkeltplass.endreInnhold(
                OpplaringKategorisering(
                    bransje = Bransje.Kode.KONTORARBEID,
                    forerkort = setOf(ForerkortKlasse.Kode.B),
                    sertifiseringer = setOf(Sertifisering(konseptId = 1234, label = "Truckførerkurs")),
                ),
            )

            repository.enkeltplass.save(endring.enkeltplass)

            repository.enkeltplass.getOrError(EnkelAmo.id).opplaring shouldBe OpplaringKategorisering(
                kurstype = Kurstype.Kode.BRANSJE_OG_YRKESRETTET,
                bransje = Bransje.Kode.KONTORARBEID,
                forerkort = setOf(ForerkortKlasse.Kode.B),
                sertifiseringer = setOf(Sertifisering(konseptId = 1234, label = "Truckførerkurs")),
            )
        }
    }

    test("avviser fjerning av opplæringskategorisering") {
        database.runAndRollback {
            val enkeltplass = repository.enkeltplass.getOrError(EnkelAmo.id)
                .endreInnhold(OpplaringKategorisering(bransje = Bransje.Kode.KONTORARBEID))
                .enkeltplass
            repository.enkeltplass.save(enkeltplass)

            shouldThrow<IllegalArgumentException> { repository.enkeltplass.save(enkeltplass.copy(opplaring = null)) }
                .message shouldBe "Opplæringskategorisering kan ikke fjernes fra en enkeltplass"

            repository.enkeltplass.getOrError(EnkelAmo.id) shouldBe enkeltplass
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
            val endring = enkeltplass
                .settOkonomiPaVent(TotrinnskontrollBeslutning(okonomi.id, besluttetAv, "Mangler dokumentasjon"))
                .shouldBeRight()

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
            val endring = enkeltplass
                .settOkonomiPaVent(
                    TotrinnskontrollBeslutning(prisendring.totrinnskontroll.id, besluttetAv, "Feil pris"),
                )
                .shouldBeRight()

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

    test("lagrer erstattet økonomi som returnert historikk ved påfølgende prisendringer") {
        forAll(
            row(okonomi),
            row(okonomi.settPaVent(besluttetAv, "Trenger mer informasjon").shouldBeRight()),
        ) { tilBeslutning ->
            database.runAndRollback {
                val enkeltplass = repository.enkeltplass.getOrError(EnkelAmo.id).copy(okonomi = tilBeslutning)
                repository.enkeltplass.save(enkeltplass)
                val andreBehandling = TotrinnskontrollBehandling(
                    id = UUID.fromString("74ae4c11-58cf-4fc7-8fa4-b37c4ee61a07"),
                    behandletAv = behandletAv,
                    begrunnelse = "Korrigert pris",
                )
                val endring = enkeltplass.endrePrisinformasjon(
                    PrismodellFixtures.AnskaffetEnkeltplass.copy(totalbelop = 5000.NOK),
                    andreBehandling,
                ).shouldBeRight()

                repository.enkeltplass.save(endring.enkeltplass)

                val lagret = repository.enkeltplass.getOrError(EnkelAmo.id)
                val returnert = lagret.historikk.single()
                returnert.id shouldBe tilBeslutning.id
                returnert.status shouldBe TotrinnskontrollStatus.RETURNERT
                returnert.behandling shouldBe tilBeslutning.behandling
                val beslutning = returnert.beslutning.shouldNotBeNull()
                beslutning.utfortAv shouldBe behandletAv
                beslutning.begrunnelse.shouldBeNull()
                val nyOkonomi = lagret.okonomi.shouldNotBeNull()
                nyOkonomi.id shouldBe andreBehandling.id
                nyOkonomi.status shouldBe TotrinnskontrollStatus.TIL_BEHANDLING

                val tredjeBehandling = TotrinnskontrollBehandling(
                    id = UUID.fromString("74ae4c11-58cf-4fc7-8fa4-b37c4ee61a09"),
                    behandletAv = behandletAv,
                )
                val nesteEndring = lagret.endrePrisinformasjon(
                    PrismodellFixtures.AnskaffetEnkeltplass.copy(totalbelop = 6000.NOK),
                    tredjeBehandling,
                ).shouldBeRight()

                repository.enkeltplass.save(nesteEndring.enkeltplass)

                val oppdatert = repository.enkeltplass.getOrError(EnkelAmo.id)
                val sisteOkonomi = oppdatert.okonomi.shouldNotBeNull()
                sisteOkonomi.id shouldBe tredjeBehandling.id
                sisteOkonomi.status shouldBe TotrinnskontrollStatus.TIL_BEHANDLING
                val historikk = oppdatert.historikk.associateBy { it.id }
                historikk.keys shouldBe setOf(tilBeslutning.id, andreBehandling.id)
                historikk.getValue(tilBeslutning.id) shouldBe returnert
                historikk.getValue(andreBehandling.id).should {
                    it.status shouldBe TotrinnskontrollStatus.RETURNERT
                    it.behandling shouldBe nyOkonomi.behandling
                    it.beslutning.shouldNotBeNull().utfortAv shouldBe behandletAv
                }
            }
        }
    }

    test("erstatter prisendring og rydder gammel pris uten å miste kontrollhistorikken") {
        forAll(
            row(prisendring),
            row(
                prisendring.copy(
                    totrinnskontroll = prisendring.totrinnskontroll
                        .settPaVent(besluttetAv, "Trenger mer informasjon").shouldBeRight(),
                ),
            ),
        ) { ventende ->
            database.runAndRollback {
                val enkeltplass = repository.enkeltplass.getOrError(EnkelAmo.id).copy(
                    okonomi = godkjentOkonomi,
                    prisendring = ventende,
                )
                repository.enkeltplass.save(enkeltplass)
                val nyPris = PrismodellFixtures.AnskaffetEnkeltplass.copy(
                    id = UUID.fromString("74ae4c11-58cf-4fc7-8fa4-b37c4ee61a08"),
                    totalbelop = 4500.NOK,
                )
                val behandling = TotrinnskontrollBehandling(
                    id = UUID.fromString("74ae4c11-58cf-4fc7-8fa4-b37c4ee61a07"),
                    behandletAv = behandletAv,
                )
                val endring = enkeltplass.endrePrisinformasjon(nyPris, behandling).shouldBeRight()

                repository.enkeltplass.save(endring.enkeltplass)

                val lagret = repository.enkeltplass.getOrError(EnkelAmo.id)
                val nyPrisendring = lagret.prisendring.shouldNotBeNull()
                nyPrisendring.prismodell shouldBe nyPris
                nyPrisendring.totrinnskontroll.id shouldBe behandling.id
                nyPrisendring.totrinnskontroll.status shouldBe TotrinnskontrollStatus.TIL_BEHANDLING
                lagret.gjennomforing shouldBe enkeltplass.gjennomforing
                lagret.okonomi shouldBe godkjentOkonomi
                val returnert = lagret.historikk.single()
                returnert.id shouldBe ventende.totrinnskontroll.id
                returnert.status shouldBe TotrinnskontrollStatus.RETURNERT
                returnert.behandling shouldBe ventende.totrinnskontroll.behandling
                val beslutning = returnert.beslutning.shouldNotBeNull()
                beslutning.utfortAv shouldBe behandletAv
                beslutning.begrunnelse.shouldBeNull()
                shouldThrow<SQLException> { repository.prismodell.getOrError(ventende.prismodell.id) }
            }
        }
    }

    test("lagrer automatisk returnert prisendring uten å endre godkjent økonomi") {
        database.runAndRollback {
            val enkeltplass = repository.enkeltplass.getOrError(EnkelAmo.id).copy(okonomi = godkjentOkonomi)
            repository.enkeltplass.save(enkeltplass)
            val behandling = TotrinnskontrollBehandling(
                id = UUID.fromString("74ae4c11-58cf-4fc7-8fa4-b37c4ee61a07"),
                behandletAv = behandletAv,
                begrunnelse = "Endret finansiering",
            )
            val endring = enkeltplass.endrePrisinformasjon(
                Prismodell.IngenKostnader(
                    id = UUID.fromString("74ae4c11-58cf-4fc7-8fa4-b37c4ee61a08"),
                    valuta = Valuta.NOK,
                    prisbetingelser = "Ingen kostnader",
                ),
                behandling,
            ).shouldBeRight()

            repository.enkeltplass.save(endring.enkeltplass)

            val lagret = repository.enkeltplass.getOrError(EnkelAmo.id)
            lagret.gjennomforing shouldBe enkeltplass.gjennomforing
            lagret.okonomi shouldBe godkjentOkonomi
            lagret.prisendring.shouldBeNull()
            val returnert = lagret.historikk.single()
            returnert.id shouldBe behandling.id
            returnert.status shouldBe TotrinnskontrollStatus.RETURNERT
            returnert.behandling.utfortAv shouldBe behandletAv
            returnert.behandling.begrunnelse shouldBe "Endret finansiering"
            val beslutning = returnert.beslutning.shouldNotBeNull()
            beslutning.utfortAv shouldBe Tiltaksadministrasjon
            beslutning.begrunnelse shouldBe "Kan ikke endre prismodelltype etter at økonomien er godkjent"
        }
    }

    test("godkjent prisendring blir gjeldende økonomi og pris") {
        database.runAndRollback {
            val enkeltplass = repository.enkeltplass.getOrError(EnkelAmo.id).copy(
                okonomi = godkjentOkonomi,
                prisendring = prisendring,
            )
            repository.enkeltplass.save(enkeltplass)
            val endring = enkeltplass
                .godkjennOkonomi(TotrinnskontrollBeslutning(prisendring.totrinnskontroll.id, besluttetAv))
                .shouldBeRight()

            repository.enkeltplass.save(endring.enkeltplass)

            val lagret = repository.enkeltplass.getOrError(EnkelAmo.id)
            lagret.prismodell shouldBe prisendring.prismodell
            lagret.okonomi.shouldNotBeNull().should {
                it.id shouldBe prisendring.totrinnskontroll.id
                it.status shouldBe TotrinnskontrollStatus.GODKJENT
                it.behandling shouldBe prisendring.totrinnskontroll.behandling
                it.beslutning.shouldNotBeNull().utfortAv shouldBe besluttetAv
            }
            lagret.prisendring.shouldBeNull()
            lagret.historikk shouldBe setOf(godkjentOkonomi)
            repository.prismodell.getOrError(prisendring.prismodell.id) shouldBe prisendring.prismodell
            shouldThrow<SQLException> { repository.prismodell.getOrError(enkeltplass.prismodell.id) }
        }
    }

    test("oppdaterer gjeldende prismodell uten å endre prisendringen") {
        database.runAndRollback {
            val enkeltplass = repository.enkeltplass.getOrError(EnkelAmo.id).copy(
                okonomi = godkjentOkonomi,
                prisendring = prisendring,
            )
            repository.enkeltplass.save(enkeltplass)

            val oppdatertPris = PrismodellFixtures.AnskaffetEnkeltplass.copy(
                totalbelop = 3500.NOK,
            )
            repository.enkeltplass.save(enkeltplass.copy(prismodell = oppdatertPris))

            val lagret = repository.enkeltplass.getOrError(EnkelAmo.id)
            lagret.prismodell.id shouldBe enkeltplass.prismodell.id
            lagret.prismodell.shouldBeTypeOf<Prismodell.AnskaffetEnkeltplass>().totalbelop shouldBe 3500.NOK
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
            repository.enkeltplass.save(enkeltplass.copy(prismodell = nyPris))

            val lagret = repository.enkeltplass.getOrError(EnkelAmo.id)
            lagret.prismodell shouldBe nyPris
            lagret.okonomi shouldBe godkjentOkonomi
            lagret.prisendring shouldBe prisendring
            shouldThrow<SQLException> { repository.prismodell.getOrError(enkeltplass.prismodell.id) }
        }
    }

    test("fjerner utgått prisendring og prismodell men beholder kontrollhistorikken") {
        forAll(
            row(prisendring),
            row(
                prisendring.copy(
                    totrinnskontroll = prisendring.totrinnskontroll.settPaVent(besluttetAv).shouldBeRight(),
                ),
            ),
        ) { ventende ->
            database.runAndRollback {
                val enkeltplass = repository.enkeltplass.getOrError(EnkelAmo.id).copy(
                    okonomi = godkjentOkonomi,
                    prisendring = ventende,
                )
                repository.enkeltplass.save(enkeltplass)
                val endring = enkeltplass.tilbakekall(ventende.totrinnskontroll.id, behandletAv).shouldBeRight()

                repository.enkeltplass.save(endring.enkeltplass)

                val lagret = repository.enkeltplass.getOrError(EnkelAmo.id)
                lagret.prisendring.shouldBeNull()
                lagret.okonomi shouldBe godkjentOkonomi
                lagret.gjennomforing shouldBe enkeltplass.gjennomforing
                val returnert = lagret.historikk.single()
                returnert.id shouldBe ventende.totrinnskontroll.id
                returnert.status shouldBe TotrinnskontrollStatus.RETURNERT
                returnert.behandling shouldBe ventende.totrinnskontroll.behandling
                returnert.beslutning.shouldNotBeNull().utfortAv shouldBe behandletAv
                shouldThrow<SQLException> { repository.prismodell.getOrError(ventende.prismodell.id) }
            }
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
            val nyereReturnert = Totrinnskontroll.opprett(
                id = UUID.randomUUID(),
                entityId = EnkelAmo.id,
                type = TotrinnskontrollType.ENKELTPLASS_OKONOMI,
                behandletAv = behandletAv,
            ).returner(besluttetAv).shouldBeRight()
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
