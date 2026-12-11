package no.nav.mulighetsrommet.api.persistence.deltaker

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import no.nav.mulighetsrommet.api.domain.deltaker.Deltakelsesmengde
import no.nav.mulighetsrommet.api.domain.deltaker.NavVeileder
import no.nav.mulighetsrommet.api.domain.testing.fixture.AvtaleFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.DeltakerFixtures
import no.nav.mulighetsrommet.api.persistence.AdminTestDomain
import no.nav.mulighetsrommet.api.persistence.SqlAdminDatabaseTestListener
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures
import no.nav.mulighetsrommet.model.DeltakerStatusType
import no.nav.mulighetsrommet.model.NavEnhetNummer
import no.nav.mulighetsrommet.model.NavIdent
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

class DeltakerQueriesTest : FunSpec({
    val database = extension(SqlAdminDatabaseTestListener())

    val domain = AdminTestDomain(
        avtaler = listOf(AvtaleFixtures.oppfolging),
        gjennomforinger = listOf(
            GjennomforingDboFixtures.Oppfolging1,
            GjennomforingDboFixtures.Oppfolging1.copy(id = UUID.randomUUID()),
        ),
    )

    val opprettetTidspunkt = Instant.parse("2023-03-01T00:00:00Z")
    val mengdeOpprettetTidspunkt = Instant.parse("2023-03-01T00:00:00Z")

    val deltaker1 = DeltakerFixtures.createDeltaker(
        id = UUID.randomUUID(),
        gjennomforingId = domain.gjennomforinger[0].id,
        endretTidspunkt = opprettetTidspunkt,
        status = DeltakerStatusType.VENTER_PA_OPPSTART,
        innhold = null,
        veileder = NavVeileder(
            navIdent = NavIdent("B123456"),
            enhetsnummer = NavEnhetNummer("0200"),
        ),
    )

    val deltaker2 = DeltakerFixtures.createDeltaker(
        id = UUID.randomUUID(),
        gjennomforingId = domain.gjennomforinger[1].id,
        endretTidspunkt = opprettetTidspunkt,
        status = DeltakerStatusType.VENTER_PA_OPPSTART,
        innhold = "Noe innhold",
        veileder = null,
    )

    test("CRUD") {
        database.runAndRollback {
            domain.initialize()

            repository.deltaker.save(deltaker1)
            repository.deltaker.save(deltaker2)

            repository.deltaker.get(deltaker1.id) shouldBe deltaker1
            repository.deltaker.get(deltaker2.id) shouldBe deltaker2

            val avsluttetDeltaker2 = deltaker2.registrerStatus(
                type = DeltakerStatusType.HAR_SLUTTET,
                endretTidspunkt = Instant.parse("2023-03-02T00:00:00Z"),
            )
            repository.deltaker.save(avsluttetDeltaker2)

            repository.deltaker.get(deltaker1.id) shouldBe deltaker1
            repository.deltaker.get(deltaker2.id) shouldBe avsluttetDeltaker2

            repository.deltaker.delete(deltaker1.id)

            repository.deltaker.get(deltaker1.id) shouldBe null
            repository.deltaker.get(deltaker2.id) shouldBe avsluttetDeltaker2
        }
    }

    test("deltakelsesmengder blir overskrevet og hentet i riktig rekkefølge") {
        database.runAndRollback {
            domain.initialize()

            val deltakerMedEnMengde = DeltakerFixtures.createDeltakerMedDeltakelsesmengder(
                id = deltaker1.id,
                gjennomforingId = deltaker1.gjennomforingId,
                deltakelsesmengder = listOf(
                    Deltakelsesmengde(
                        gyldigFra = LocalDate.of(2023, 3, 1),
                        deltakelsesprosent = 100f,
                        dagerPerUke = null,
                        opprettetTidspunkt = mengdeOpprettetTidspunkt,
                    ),
                ),
            )
            repository.deltaker.save(deltakerMedEnMengde)

            repository.deltaker.get(deltaker1.id).shouldNotBeNull().deltakelsesmengder.shouldContainExactly(
                deltakerMedEnMengde.deltakelsesmengder,
            )

            val deltakerMedToMengder = DeltakerFixtures.createDeltakerMedDeltakelsesmengder(
                id = deltaker1.id,
                gjennomforingId = deltaker1.gjennomforingId,
                deltakelsesmengder = listOf(
                    Deltakelsesmengde(
                        gyldigFra = LocalDate.of(2023, 3, 10),
                        deltakelsesprosent = null,
                        dagerPerUke = 1f,
                        opprettetTidspunkt = mengdeOpprettetTidspunkt,
                    ),
                    Deltakelsesmengde(
                        gyldigFra = LocalDate.of(2023, 3, 5),
                        deltakelsesprosent = 100f,
                        dagerPerUke = null,
                        opprettetTidspunkt = mengdeOpprettetTidspunkt,
                    ),
                ),
            )
            repository.deltaker.save(deltakerMedToMengder)

            repository.deltaker.get(deltaker1.id).shouldNotBeNull().deltakelsesmengder.shouldContainExactly(
                listOf(
                    Deltakelsesmengde(LocalDate.of(2023, 3, 5), 100f, null, mengdeOpprettetTidspunkt),
                    Deltakelsesmengde(LocalDate.of(2023, 3, 10), null, 1f, mengdeOpprettetTidspunkt),
                ),
            )

            repository.deltaker.delete(deltaker1.id)
            repository.deltaker.get(deltaker1.id) shouldBe null
        }
    }

    test("get by gjennomforing") {
        database.runAndRollback {
            domain.initialize()

            repository.deltaker.save(deltaker1)
            repository.deltaker.save(deltaker2)

            repository.deltaker
                .getByGjennomforing(domain.gjennomforinger[0].id)
                .shouldContainExactly(deltaker1)

            repository.deltaker
                .getByGjennomforing(domain.gjennomforinger[1].id)
                .shouldContainExactly(deltaker2)
        }
    }

    test("gjeldende deltakelsesmengde lagres og kan fjernes uavhengig av deltakelsesmengder") {
        database.runAndRollback {
            domain.initialize()
            val deltaker = DeltakerFixtures.createDeltaker(
                id = deltaker1.id,
                gjennomforingId = deltaker1.gjennomforingId,
                deltakelsesprosent = 62.5f,
                dagerPerUke = 2.5f,
            )

            repository.deltaker.save(deltaker)

            val lagret = repository.deltaker.getByGjennomforing(deltaker.gjennomforingId).single()
            lagret.deltakelsesprosent shouldBe 62.5f
            lagret.dagerPerUke shouldBe 2.5f

            repository.deltaker.save(deltaker1)

            val oppdatert = repository.deltaker.get(deltaker.id).shouldNotBeNull()
            oppdatert.deltakelsesprosent shouldBe null
            oppdatert.dagerPerUke shouldBe null
        }
    }
})
