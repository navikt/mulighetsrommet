package no.nav.tiltak.historikk.kafka.consumers

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.encodeToJsonElement
import no.nav.amt.model.AmtDeltakerEksternV1Dto
import no.nav.mulighetsrommet.database.kotest.extensions.FlywayDatabaseTestListener
import no.nav.mulighetsrommet.model.DeltakerStatusType
import no.nav.tiltak.historikk.TestFixtures
import no.nav.tiltak.historikk.databaseConfig
import no.nav.tiltak.historikk.db.TiltakshistorikkDatabase
import no.nav.tiltak.historikk.model.KometDeltaker
import no.nav.tiltak.historikk.replikering.KometDeltakerReplikering
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

class ReplikerAmtDeltakerEksternV1KafkaConsumerTest : FunSpec({
    val database = extension(FlywayDatabaseTestListener(databaseConfig))

    val amtDeltakerEksternV1 = AmtDeltakerEksternV1Dto(
        id = TestFixtures.Deltaker.GruppeAmo.id,
        gjennomforingId = TestFixtures.Gjennomforing.GruppeAmo.id,
        personIdent = "10101010100",
        startDato = null,
        sluttDato = null,
        status = AmtDeltakerEksternV1Dto.StatusDto(
            type = DeltakerStatusType.VENTER_PA_OPPSTART,
            tekst = "Venter på oppstart",
            aarsak = AmtDeltakerEksternV1Dto.AarsakDto(null, null),
            opprettetTidspunkt = LocalDateTime.of(2022, 1, 1, 0, 0),
        ),
        registrertTidspunkt = LocalDateTime.of(2022, 1, 1, 0, 0),
        endretTidspunkt = LocalDateTime.of(2022, 1, 1, 0, 0),
        kilde = AmtDeltakerEksternV1Dto.Kilde.KOMET,
        innhold = null,
        navVeileder = null,
        deltakelsesmengder = listOf(
            AmtDeltakerEksternV1Dto.DeltakelsesmengdeDto(
                deltakelsesprosent = 50f,
                dagerPerUke = 2.5f,
                gyldigFraDato = LocalDate.of(2022, 1, 1),
                opprettetTidspunkt = LocalDateTime.of(2022, 1, 1, 0, 0),
            ),
        ),
        deltakelsesprosent = 50f,
        dagerPerUke = 2.5f,
    )

    context("consume deltakere") {
        val db = TiltakshistorikkDatabase(database.db)

        val deltakerConsumer = ReplikerAmtDeltakerEksternV1KafkaConsumer(KometDeltakerReplikering(db))

        beforeEach {
            db.session {
                queries.tiltakstype.upsert(TestFixtures.Tiltakstype.GruppeAmo)
                queries.virksomhet.upsert(TestFixtures.Virksomhet.Arrangor)
                queries.gjennomforing.upsert(TestFixtures.Gjennomforing.GruppeAmo)
            }
        }

        afterEach {
            database.truncateAll()
        }

        test("normaliserer deltakerens tidsstempler før lagring og sammenligning") {
            val deltaker = amtDeltakerEksternV1.copy(
                status = amtDeltakerEksternV1.status.copy(
                    opprettetTidspunkt = LocalDateTime.parse("2025-01-01T10:00:00.123456789"),
                ),
                registrertTidspunkt = LocalDateTime.parse("2025-01-01T10:00:00.123456789"),
                endretTidspunkt = LocalDateTime.parse("2025-01-02T11:00:00.987654789"),
            )
            deltakerConsumer.consume(deltaker.id, Json.encodeToJsonElement(deltaker))

            db.session {
                val lagret = queries.kometDeltaker.get(deltaker.id).shouldNotBeNull()
                lagret.statusOpprettetTidspunkt shouldBe LocalDateTime.parse("2025-01-01T10:00:00.123456")
                lagret.opprettetTidspunkt shouldBe LocalDateTime.parse("2025-01-01T10:00:00.123456")
                lagret.oppdatertTidspunkt shouldBe LocalDateTime.parse("2025-01-02T11:00:00.987654")
            }

            val oppdatertDeltaker = deltaker.copy(
                startDato = LocalDate.of(2025, 2, 1),
                endretTidspunkt = LocalDateTime.parse("2025-01-02T11:00:00.987654001"),
            )
            deltakerConsumer.consume(deltaker.id, Json.encodeToJsonElement(oppdatertDeltaker))

            db.session {
                queries.kometDeltaker.get(deltaker.id)?.startDato shouldBe LocalDate.of(2025, 2, 1)
            }
        }

        test("delete deltakere for tombstone messages") {
            db.session {
                queries.kometDeltaker.upsertKometDeltaker(TestFixtures.Deltaker.GruppeAmo)
            }

            deltakerConsumer.consume(amtDeltakerEksternV1.id, JsonNull)

            db.session {
                queries.kometDeltaker.get(amtDeltakerEksternV1.id).shouldBeNull()
            }
        }

        test("hopper over deltaker hvis innkommende endretTidspunkt er eldre enn lagret") {
            db.session {
                queries.kometDeltaker.upsertKometDeltaker(TestFixtures.Deltaker.GruppeAmo)
            }

            val utdatertDeltaker = amtDeltakerEksternV1.copy(
                endretTidspunkt = LocalDateTime.of(2021, 12, 31, 0, 0),
                startDato = LocalDate.of(2025, 1, 1),
            )
            deltakerConsumer.consume(utdatertDeltaker.id, Json.encodeToJsonElement(utdatertDeltaker))

            db.session {
                val lagret = queries.kometDeltaker.get(amtDeltakerEksternV1.id).shouldNotBeNull()
                lagret.startDato.shouldBeNull()
                lagret.oppdatertTidspunkt shouldBe LocalDateTime.parse("2022-01-01T00:00:00")
            }
        }

        test("oppdaterer deltaker hvis innkommende endretTidspunkt er nyere enn lagret") {
            db.session {
                queries.kometDeltaker.upsertKometDeltaker(TestFixtures.Deltaker.GruppeAmo)
            }

            val oppdatertDeltaker = amtDeltakerEksternV1.copy(
                endretTidspunkt = LocalDateTime.of(2022, 1, 2, 0, 0),
                startDato = LocalDate.of(2025, 1, 1),
            )
            deltakerConsumer.consume(oppdatertDeltaker.id, Json.encodeToJsonElement(oppdatertDeltaker))

            db.session {
                queries.kometDeltaker.get(amtDeltakerEksternV1.id)?.startDato shouldBe LocalDate.of(2025, 1, 1)
            }
        }

        test("sletter feilregistrert deltaker selv om meldingen er eldre enn lagret") {
            db.session {
                queries.kometDeltaker.upsertKometDeltaker(TestFixtures.Deltaker.GruppeAmo)
            }

            val feilregistrertDeltaker1 = amtDeltakerEksternV1.copy(
                endretTidspunkt = LocalDateTime.of(2021, 12, 31, 0, 0),
                status = AmtDeltakerEksternV1Dto.StatusDto(
                    type = DeltakerStatusType.FEILREGISTRERT,
                    tekst = "Feilregistrert",
                    aarsak = AmtDeltakerEksternV1Dto.AarsakDto(null, null),
                    opprettetTidspunkt = LocalDateTime.of(2021, 12, 31, 0, 0),
                ),
            )
            deltakerConsumer.consume(feilregistrertDeltaker1.id, Json.encodeToJsonElement(feilregistrertDeltaker1))

            db.session {
                queries.kometDeltaker.get(feilregistrertDeltaker1.id).shouldBeNull()
            }
        }

        test("lagrer gjeldende deltakelsesmengde og alle deltakelsesmengder, inkludert fremtidige") {
            val deltaker = amtDeltakerEksternV1.copy(
                deltakelsesmengder = listOf(
                    AmtDeltakerEksternV1Dto.DeltakelsesmengdeDto(
                        deltakelsesprosent = 100f,
                        dagerPerUke = 5f,
                        gyldigFraDato = LocalDate.of(2025, 3, 1),
                        opprettetTidspunkt = LocalDateTime.of(2025, 1, 15, 12, 0),
                    ),
                    AmtDeltakerEksternV1Dto.DeltakelsesmengdeDto(
                        deltakelsesprosent = 75f,
                        dagerPerUke = null,
                        gyldigFraDato = LocalDate.of(2025, 2, 1),
                        opprettetTidspunkt = LocalDateTime.of(2025, 1, 15, 12, 0),
                    ),
                ),
                deltakelsesprosent = 75f,
                dagerPerUke = null,
            )

            deltakerConsumer.consume(deltaker.id, Json.encodeToJsonElement(deltaker))

            db.session {
                val lagret = queries.kometDeltaker.get(deltaker.id).shouldNotBeNull()
                lagret.deltakelsesprosent shouldBe 75f
                lagret.dagerPerUke.shouldBeNull()
                lagret.deltakelsesmengder shouldBe listOf(
                    KometDeltaker.Deltakelsesmengde(
                        deltakelsesprosent = 75f,
                        dagerPerUke = null,
                        gyldigFraDato = LocalDate.of(2025, 2, 1),
                        opprettetTidspunkt = Instant.parse("2025-01-15T11:00:00Z"),
                    ),
                    KometDeltaker.Deltakelsesmengde(
                        deltakelsesprosent = 100f,
                        dagerPerUke = 5f,
                        gyldigFraDato = LocalDate.of(2025, 3, 1),
                        opprettetTidspunkt = Instant.parse("2025-01-15T11:00:00Z"),
                    ),
                )
            }
        }

        test("erstatter lagrede deltakelsesmengder ved oppdatering") {
            deltakerConsumer.consume(amtDeltakerEksternV1.id, Json.encodeToJsonElement(amtDeltakerEksternV1))

            val oppdatertDeltaker = amtDeltakerEksternV1.copy(
                endretTidspunkt = LocalDateTime.of(2022, 1, 2, 0, 0),
                deltakelsesmengder = listOf(
                    AmtDeltakerEksternV1Dto.DeltakelsesmengdeDto(
                        deltakelsesprosent = 80f,
                        dagerPerUke = 4f,
                        gyldigFraDato = LocalDate.of(2022, 1, 2),
                        opprettetTidspunkt = LocalDateTime.of(2022, 1, 2, 0, 0),
                    ),
                ),
                deltakelsesprosent = 80f,
                dagerPerUke = 4f,
            )
            deltakerConsumer.consume(oppdatertDeltaker.id, Json.encodeToJsonElement(oppdatertDeltaker))

            db.session {
                queries.kometDeltaker.get(amtDeltakerEksternV1.id).shouldNotBeNull().deltakelsesmengder shouldBe listOf(
                    KometDeltaker.Deltakelsesmengde(
                        deltakelsesprosent = 80f,
                        dagerPerUke = 4f,
                        gyldigFraDato = LocalDate.of(2022, 1, 2),
                        opprettetTidspunkt = Instant.parse("2022-01-01T23:00:00Z"),
                    ),
                )
            }
        }

        test("lagrer ikke gjeldende deltakelsesmengde når deltakelsesmengder mangler") {
            val deltaker = amtDeltakerEksternV1.copy(
                deltakelsesmengder = listOf(),
                deltakelsesprosent = 75f,
                dagerPerUke = 3f,
            )

            deltakerConsumer.consume(deltaker.id, Json.encodeToJsonElement(deltaker))

            db.session {
                val lagret = queries.kometDeltaker.get(deltaker.id).shouldNotBeNull()
                lagret.deltakelsesprosent.shouldBeNull()
                lagret.dagerPerUke.shouldBeNull()
                lagret.deltakelsesmengder.shouldBeEmpty()
            }
        }
    }
})
