package no.nav.tiltak.historikk.kafka.consumers

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.encodeToJsonElement
import no.nav.mulighetsrommet.database.kotest.extensions.FlywayDatabaseTestListener
import no.nav.mulighetsrommet.model.NorskIdent
import no.nav.mulighetsrommet.model.Organisasjonsnummer
import no.nav.tiltak.historikk.databaseConfig
import no.nav.tiltak.historikk.db.TiltakshistorikkDatabase
import no.nav.tiltak.historikk.kafka.dto.EkspertbistandDeltakelseDto
import no.nav.tiltak.historikk.model.EkspertbistandDeltakelse
import no.nav.tiltak.historikk.replikering.EkspertbistandDeltakelseReplikering
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

class ReplikerEkspertbistandDeltakelseKafkaConsumerTest : FunSpec({
    val database = extension(FlywayDatabaseTestListener(databaseConfig))

    context("consume ekspertbistand-deltakelser") {
        val db = TiltakshistorikkDatabase(database.db)
        val consumer = ReplikerEkspertbistandDeltakelseKafkaConsumer(EkspertbistandDeltakelseReplikering(db))

        val deltakelseId = UUID.fromString("1b3f6c2e-8f0a-4c55-9d43-2a7e6f1c9b10")
        val sistEndret = Instant.parse("2025-03-01T08:00:00Z")

        val melding = EkspertbistandDeltakelseDto(
            deltakelseId = deltakelseId,
            deltakerFnr = NorskIdent("24518549827"),
            virksomhetsnummer = "910825518",
            startDato = LocalDate.of(2025, 3, 1),
            sluttDato = LocalDate.of(2025, 6, 30),
            status = EkspertbistandDeltakelseDto.Status.GJENNOMFORES,
            opprettetTidspunkt = Instant.parse("2025-02-15T10:00:00Z"),
            sistEndret = sistEndret,
        )
        val organisasjonsnummer = Organisasjonsnummer(melding.virksomhetsnummer)

        afterEach {
            database.truncateAll()
        }

        test("lagrer deltakelse fra melding") {
            val json = Json.parseToJsonElement(
                """
                {
                  "deltakelseId": "1b3f6c2e-8f0a-4c55-9d43-2a7e6f1c9b10",
                  "deltakerFnr": "24518549827",
                  "virksomhetsnummer": "910825518",
                  "startDato": "2025-03-01",
                  "sluttDato": "2025-06-30",
                  "status": "KLAR_FOR_OPPSTART",
                  "opprettetTidspunkt": "2025-02-15T10:00:00Z",
                  "sistEndret": "2025-03-01T08:00:00Z",
                  "ukjentFelt": "ignoreres"
                }
                """.trimIndent(),
            )

            consumer.consume(deltakelseId, json)

            db.session {
                queries.ekspertbistandDeltakelse.get(deltakelseId) shouldBe EkspertbistandDeltakelse(
                    deltakelseId = deltakelseId,
                    norskIdent = NorskIdent("24518549827"),
                    organisasjonsnummer = Organisasjonsnummer("910825518"),
                    startDato = LocalDate.of(2025, 3, 1),
                    sluttDato = LocalDate.of(2025, 6, 30),
                    status = EkspertbistandDeltakelse.Status.KLAR_FOR_OPPSTART,
                    opprettetTidspunkt = Instant.parse("2025-02-15T10:00:00Z"),
                    oppdatertTidspunkt = Instant.parse("2025-03-01T08:00:00Z"),
                )
            }
        }

        test("sletter deltakelse ved tombstone-melding") {
            db.session {
                queries.ekspertbistandDeltakelse.upsert(melding.toEkspertbistandDeltakelse(organisasjonsnummer))
            }

            consumer.consume(deltakelseId, JsonNull)

            db.session {
                queries.ekspertbistandDeltakelse.get(deltakelseId).shouldBeNull()
            }
        }

        test("oppdaterer deltakelse hvis innkommende sistEndret er nyere enn lagret") {
            db.session {
                queries.ekspertbistandDeltakelse.upsert(melding.toEkspertbistandDeltakelse(organisasjonsnummer))
            }

            val oppdatertMelding = melding.copy(
                sistEndret = sistEndret.plusSeconds(1),
                status = EkspertbistandDeltakelseDto.Status.AVSLUTTET,
            )
            consumer.consume(deltakelseId, Json.encodeToJsonElement(oppdatertMelding))

            db.session {
                queries.ekspertbistandDeltakelse.get(deltakelseId)?.status shouldBe EkspertbistandDeltakelse.Status.AVSLUTTET
            }
        }

        test("oppdaterer deltakelse hvis innkommende sistEndret er lik lagret") {
            db.session {
                queries.ekspertbistandDeltakelse.upsert(melding.toEkspertbistandDeltakelse(organisasjonsnummer))
            }

            val oppdatertMelding = melding.copy(status = EkspertbistandDeltakelseDto.Status.AVBRUTT)
            consumer.consume(deltakelseId, Json.encodeToJsonElement(oppdatertMelding))

            db.session {
                queries.ekspertbistandDeltakelse.get(deltakelseId)?.status shouldBe EkspertbistandDeltakelse.Status.AVBRUTT
            }
        }

        test("hopper over deltakelse hvis innkommende sistEndret er eldre enn lagret") {
            db.session {
                queries.ekspertbistandDeltakelse.upsert(melding.toEkspertbistandDeltakelse(organisasjonsnummer))
            }

            val utdatertMelding = melding.copy(
                sistEndret = sistEndret.minusSeconds(1),
                status = EkspertbistandDeltakelseDto.Status.ANNULLERT,
            )
            consumer.consume(deltakelseId, Json.encodeToJsonElement(utdatertMelding))

            db.session {
                queries.ekspertbistandDeltakelse.get(deltakelseId)?.status shouldBe EkspertbistandDeltakelse.Status.GJENNOMFORES
            }
        }

        test("feiler hvis innkommende melding har et ugyldig virksomhetsnummer") {
            val melding = melding.copy(virksomhetsnummer = "")

            val exception = shouldThrow<IllegalStateException> {
                consumer.consume(deltakelseId, Json.encodeToJsonElement(melding))
            }
            exception.message shouldBe "Mottok ekspertbistand-deltakelse med ugyldig virksomhetsnummer: ''"

            db.session {
                queries.ekspertbistandDeltakelse.get(deltakelseId).shouldBeNull()
            }
        }

        test("normaliserer tidsstempler før lagring og sammenligning") {
            val melding = melding.copy(
                opprettetTidspunkt = Instant.parse("2025-02-15T10:00:00.123456789Z"),
                sistEndret = Instant.parse("2025-03-01T08:00:00.987654789Z"),
            )
            consumer.consume(deltakelseId, Json.encodeToJsonElement(melding))

            db.session {
                val lagret = queries.ekspertbistandDeltakelse.get(deltakelseId)
                lagret?.opprettetTidspunkt shouldBe Instant.parse("2025-02-15T10:00:00.123456Z")
                lagret?.oppdatertTidspunkt shouldBe Instant.parse("2025-03-01T08:00:00.987654Z")
            }

            val oppdatertMelding = melding.copy(
                status = EkspertbistandDeltakelseDto.Status.AVSLUTTET,
                sistEndret = Instant.parse("2025-03-01T08:00:00.987654001Z"),
            )
            consumer.consume(deltakelseId, Json.encodeToJsonElement(oppdatertMelding))

            db.session {
                queries.ekspertbistandDeltakelse.get(deltakelseId)?.status shouldBe EkspertbistandDeltakelse.Status.AVSLUTTET
            }
        }
    }
})
