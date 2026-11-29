package no.nav.mulighetsrommet.admin.deltaker

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.should
import io.kotest.matchers.shouldBe
import no.nav.mulighetsrommet.admin.testing.TestAdminDatabase
import no.nav.mulighetsrommet.api.domain.testing.fixture.DeltakerFixtures
import no.nav.mulighetsrommet.model.DeltakerStatusType
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

class ReplikerDeltakerUseCaseTest : FunSpec({
    test("lagrer ny deltaker") {
        val db = TestAdminDatabase()
        val replikerDeltaker = ReplikerDeltakerUseCase(db)

        val deltaker = DeltakerFixtures.createDeltaker(gjennomforingId = UUID.randomUUID())

        replikerDeltaker.execute(ReplikerDeltaker(deltaker.id, deltaker))
            .shouldBe(ReplikerDeltakerResultat.Lagret(deltaker.gjennomforingId))

        db.repository.deltaker.get(deltaker.id).shouldNotBeNull().should {
            it.id shouldBe deltaker.id
        }
    }

    test("sletter deltaker ved tombstone (deltaker = null)") {
        val db = TestAdminDatabase()
        val eksisterende = DeltakerFixtures.createDeltaker(gjennomforingId = UUID.randomUUID())
        db.repository.deltaker.save(eksisterende)

        val replikerDeltaker = ReplikerDeltakerUseCase(db)

        replikerDeltaker.execute(ReplikerDeltaker(eksisterende.id, null))
            .shouldBe(ReplikerDeltakerResultat.Slettet(eksisterende.gjennomforingId))

        db.repository.deltaker.get(eksisterende.id).shouldBeNull()
    }

    test("tombstone på deltaker som ikke finnes fra før gir ingen endring") {
        val db = TestAdminDatabase()
        val replikerDeltaker = ReplikerDeltakerUseCase(db)

        replikerDeltaker.execute(ReplikerDeltaker(UUID.randomUUID(), null))
            .shouldBe(ReplikerDeltakerResultat.IngenEndring)
    }

    test("sletter deltaker med status FEILREGISTRERT") {
        val db = TestAdminDatabase()
        val eksisterende = DeltakerFixtures.createDeltaker(gjennomforingId = UUID.randomUUID())
        db.repository.deltaker.save(eksisterende)

        val feilregistrert = eksisterende.registrerStatus(DeltakerStatusType.FEILREGISTRERT)

        val replikerDeltaker = ReplikerDeltakerUseCase(db)

        replikerDeltaker.execute(ReplikerDeltaker(eksisterende.id, feilregistrert))
            .shouldBe(ReplikerDeltakerResultat.Slettet(feilregistrert.gjennomforingId))

        db.repository.deltaker.get(eksisterende.id).shouldBeNull()
    }

    test("overskriver deltaker når tidspunkt for endring er eldre enn det som er lagret i databasen") {
        val db = TestAdminDatabase()

        val nyereEndring = Instant.parse("2023-03-01T00:00:00Z")
        val eldreEndring = Instant.parse("2023-02-01T00:00:00Z")

        val id = UUID.randomUUID()
        val lagretDeltaker = DeltakerFixtures.createDeltaker(
            id = id,
            gjennomforingId = UUID.randomUUID(),
            status = DeltakerStatusType.DELTAR,
            endretTidspunkt = nyereEndring,
        )
        db.repository.deltaker.save(lagretDeltaker)

        val eldreDeltaker = lagretDeltaker.registrerStatus(
            type = DeltakerStatusType.AVBRUTT,
            endretTidspunkt = eldreEndring,
        )

        val replikerDeltaker = ReplikerDeltakerUseCase(db)

        replikerDeltaker.execute(ReplikerDeltaker(id, eldreDeltaker))
            .shouldBe(ReplikerDeltakerResultat.Lagret(lagretDeltaker.gjennomforingId))

        db.repository.deltaker.get(id).shouldNotBeNull().should {
            it.status.type shouldBe DeltakerStatusType.AVBRUTT
            it.endretTidspunkt shouldBe Instant.parse("2023-02-01T00:00:00Z")
        }
    }

    test("gjør ingenting når deltaker er uendret") {
        val db = TestAdminDatabase()
        val deltaker = DeltakerFixtures.createDeltaker(gjennomforingId = UUID.randomUUID())
        db.repository.deltaker.save(deltaker)

        val replikerDeltaker = ReplikerDeltakerUseCase(db)

        replikerDeltaker.execute(ReplikerDeltaker(deltaker.id, deltaker))
            .shouldBe(ReplikerDeltakerResultat.IngenEndring)
    }

    test("oppdaterer deltaker når tidspunkt for endring er likt, men innholdet er endret") {
        val db = TestAdminDatabase()

        val id = UUID.randomUUID()
        val endretTidspunkt = Instant.parse("2023-03-01T00:00:00Z")
        val deltaker = DeltakerFixtures.createDeltaker(
            id = id,
            gjennomforingId = UUID.randomUUID(),
            status = DeltakerStatusType.DELTAR,
            endretTidspunkt = endretTidspunkt,
        )
        db.repository.deltaker.save(deltaker)

        val oppdatertDeltaker = deltaker.registrerStatus(DeltakerStatusType.AVBRUTT)

        val replikerDeltaker = ReplikerDeltakerUseCase(db)

        replikerDeltaker.execute(ReplikerDeltaker(id, oppdatertDeltaker))
            .shouldBe(ReplikerDeltakerResultat.Lagret(oppdatertDeltaker.gjennomforingId))

        db.repository.deltaker.get(id).shouldNotBeNull().should {
            it.status.type shouldBe DeltakerStatusType.AVBRUTT
        }
    }

    test("korrigerer deltaker med tidsstempel mindre enn tre sekunder eldre") {
        val db = TestAdminDatabase()
        val lagret = DeltakerFixtures.createDeltaker(
            gjennomforingId = UUID.randomUUID(),
            startDato = LocalDate.of(2025, 1, 1),
            sluttDato = LocalDate.of(2025, 3, 1),
            endretTidspunkt = Instant.parse("2025-01-02T11:00:03Z"),
        )
        db.repository.deltaker.save(lagret)
        val korrigert = lagret.registrerStatus(
            DeltakerStatusType.AVBRUTT,
            endretTidspunkt = Instant.parse("2025-01-02T11:00:00.000001Z"),
        )

        ReplikerDeltakerUseCase(db).execute(ReplikerDeltaker(korrigert.id, korrigert))
            .shouldBe(ReplikerDeltakerResultat.Lagret(lagret.gjennomforingId))

        db.repository.deltaker.get(lagret.id).shouldNotBeNull().should {
            it.status.type shouldBe DeltakerStatusType.AVBRUTT
            it.endretTidspunkt shouldBe Instant.parse("2025-01-02T11:00:00.000001Z")
        }
    }

    test("korrigerer deltaker med tidsstempel nøyaktig tre sekunder eldre og ignorerer identisk replay") {
        val db = TestAdminDatabase()
        val lagret = DeltakerFixtures.createDeltaker(
            gjennomforingId = UUID.randomUUID(),
            startDato = LocalDate.of(2025, 1, 1),
            sluttDato = LocalDate.of(2025, 3, 1),
            endretTidspunkt = Instant.parse("2025-01-02T11:00:03Z"),
        )
        db.repository.deltaker.save(lagret)
        val korrigert = lagret.registrerStatus(
            DeltakerStatusType.AVBRUTT,
            endretTidspunkt = Instant.parse("2025-01-02T11:00:00Z"),
        )
        val service = ReplikerDeltakerUseCase(db)

        service.execute(ReplikerDeltaker(korrigert.id, korrigert))
            .shouldBe(ReplikerDeltakerResultat.Lagret(lagret.gjennomforingId))

        db.repository.deltaker.get(lagret.id).shouldNotBeNull().should {
            it.status.type shouldBe DeltakerStatusType.AVBRUTT
            it.endretTidspunkt shouldBe Instant.parse("2025-01-02T11:00:00Z")
        }

        service.execute(ReplikerDeltaker(korrigert.id, korrigert))
            .shouldBe(ReplikerDeltakerResultat.IngenEndring)

        val nyere = korrigert.registrerStatus(
            DeltakerStatusType.FULLFORT,
            endretTidspunkt = Instant.parse("2025-01-02T11:00:04Z"),
        )
        service.execute(ReplikerDeltaker(nyere.id, nyere))
            .shouldBe(ReplikerDeltakerResultat.Lagret(lagret.gjennomforingId))

        db.repository.deltaker.get(lagret.id).shouldNotBeNull().should {
            it.status.type shouldBe DeltakerStatusType.FULLFORT
            it.endretTidspunkt shouldBe Instant.parse("2025-01-02T11:00:04Z")
        }
    }

    test("oppdaterer deltaker når innkommende tidsstempel er mer enn tre sekunder eldre") {
        val db = TestAdminDatabase()
        val lagret = DeltakerFixtures.createDeltaker(
            gjennomforingId = UUID.randomUUID(),
            startDato = LocalDate.of(2025, 1, 1),
            sluttDato = LocalDate.of(2025, 3, 1),
            endretTidspunkt = Instant.parse("2025-01-02T11:00:03.000001Z"),
        )
        db.repository.deltaker.save(lagret)
        val eldre = lagret.registrerStatus(
            DeltakerStatusType.AVBRUTT,
            endretTidspunkt = Instant.parse("2025-01-02T11:00:00Z"),
        )

        ReplikerDeltakerUseCase(db).execute(ReplikerDeltaker(eldre.id, eldre))
            .shouldBe(ReplikerDeltakerResultat.Lagret(lagret.gjennomforingId))

        db.repository.deltaker.get(lagret.id).shouldNotBeNull().should {
            it.status.type shouldBe DeltakerStatusType.AVBRUTT
            it.endretTidspunkt shouldBe Instant.parse("2025-01-02T11:00:00Z")
        }
    }
})
