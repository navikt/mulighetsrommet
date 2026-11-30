package no.nav.mulighetsrommet.api.persistence.endringshistorikk

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import no.nav.mulighetsrommet.admin.endringshistorikk.EndringshistorikkDto
import no.nav.mulighetsrommet.admin.endringshistorikk.EndringshistorikkType
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavAnsattFixture
import no.nav.mulighetsrommet.api.persistence.AdminTestDomain
import no.nav.mulighetsrommet.api.persistence.SqlAdminDatabaseTestListener
import no.nav.mulighetsrommet.model.Arena
import no.nav.mulighetsrommet.model.Tiltaksadministrasjon
import java.time.LocalDateTime
import java.util.UUID

class EndringshistorikkQueriesTest : FunSpec({
    val database = extension(SqlAdminDatabaseTestListener())

    test("opprett og les endringshistorikk sortert med nyeste endringer først") {
        database.runAndRollback {
            val id = UUID.randomUUID()

            queries.endringshistorikk.logEndring(
                EndringshistorikkType.AVTALE,
                operation = "OPPRETTET",
                agent = Arena,
                documentId = id,
                timestamp = LocalDateTime.of(2023, 1, 1, 9, 0, 0),
            ) { Json.parseToJsonElement("""{ "navn": "Ny avtale" }""") }

            queries.endringshistorikk.logEndring(
                EndringshistorikkType.AVTALE,
                operation = "ENDRET",
                agent = Tiltaksadministrasjon,
                documentId = id,
                timestamp = LocalDateTime.of(2023, 1, 2, 9, 0, 0),
            ) { Json.parseToJsonElement("""{ "navn": "Endret avtale" }""") }

            queries.endringshistorikk.logEndring(
                EndringshistorikkType.AVTALE,
                operation = "SLETTET",
                agent = Tiltaksadministrasjon,
                documentId = id,
                timestamp = LocalDateTime.of(2023, 1, 3, 9, 0, 0),
            ) { JsonNull }

            queries.endringshistorikk.getEndringshistorikk(EndringshistorikkType.AVTALE, id) shouldBe EndringshistorikkDto(
                entries = listOf(
                    EndringshistorikkDto.Entry(
                        id = id,
                        operation = "SLETTET",
                        editedAt = LocalDateTime.of(2023, 1, 3, 9, 0, 0),
                        editedBy = EndringshistorikkDto.Systembruker(navn = "System"),
                    ),
                    EndringshistorikkDto.Entry(
                        id = id,
                        operation = "ENDRET",
                        editedAt = LocalDateTime.of(2023, 1, 2, 9, 0, 0),
                        editedBy = EndringshistorikkDto.Systembruker(navn = "System"),
                    ),
                    EndringshistorikkDto.Entry(
                        id = id,
                        operation = "OPPRETTET",
                        editedAt = LocalDateTime.of(2023, 1, 1, 9, 0, 0),
                        editedBy = EndringshistorikkDto.Systembruker(navn = "Arena"),
                    ),
                ),
            )
        }
    }

    test("bruker i endringshistorikk blir utledet fra kjente Nav-ansatte") {
        val ansatt1 = NavAnsattFixture.DonaldDuck
        val ansatt2 = NavAnsattFixture.MikkeMus
        val domain = AdminTestDomain(ansatte = listOf(ansatt1, ansatt2))

        database.runAndRollback {
            domain.initialize()

            val id = UUID.randomUUID()

            queries.endringshistorikk.logEndring(
                EndringshistorikkType.AVTALE,
                operation = "OPPRETTET",
                agent = ansatt1.navIdent,
                documentId = id,
                timestamp = LocalDateTime.of(2023, 1, 1, 9, 0, 0),
            ) { Json.parseToJsonElement("""{ "navn": "Ny avtale" }""") }

            queries.endringshistorikk.logEndring(
                EndringshistorikkType.AVTALE,
                operation = "ENDRET",
                agent = ansatt2.navIdent,
                documentId = id,
                timestamp = LocalDateTime.of(2023, 1, 2, 9, 0, 0),
            ) { Json.parseToJsonElement("""{ "navn": "Endret avtale" }""") }

            queries.endringshistorikk.getEndringshistorikk(EndringshistorikkType.AVTALE, id) shouldBe EndringshistorikkDto(
                entries = listOf(
                    EndringshistorikkDto.Entry(
                        id = id,
                        operation = "ENDRET",
                        editedAt = LocalDateTime.of(2023, 1, 2, 9, 0, 0),
                        editedBy = EndringshistorikkDto.NavAnsatt(navIdent = "DD2", navn = "Mikke Mus"),
                    ),
                    EndringshistorikkDto.Entry(
                        id = id,
                        operation = "OPPRETTET",
                        editedAt = LocalDateTime.of(2023, 1, 1, 9, 0, 0),
                        editedBy = EndringshistorikkDto.NavAnsatt(navIdent = "DD1", navn = "Donald Duck"),
                    ),
                ),
            )
        }
    }

    test("opprett alle dokument klasser") {
        database.runAndRollback {
            val avtaleId = UUID.randomUUID()
            val tilsagnId = UUID.randomUUID()
            val gjennomforingId = UUID.randomUUID()
            val utbetalingId = UUID.randomUUID()

            queries.endringshistorikk.logEndring(
                EndringshistorikkType.AVTALE,
                operation = "OPPRETTET",
                agent = Arena,
                documentId = avtaleId,
                timestamp = LocalDateTime.of(2023, 1, 1, 9, 0, 0),
            ) { Json.parseToJsonElement("""{ "navn": "Ny avtale" }""") }

            queries.endringshistorikk.logEndring(
                EndringshistorikkType.TILSAGN,
                operation = "OPPRETTET",
                agent = Arena,
                documentId = tilsagnId,
                timestamp = LocalDateTime.of(2023, 1, 1, 9, 0, 0),
            ) { Json.parseToJsonElement("""{ "navn": "Nytt tilsagn" }""") }

            queries.endringshistorikk.logEndring(
                EndringshistorikkType.GJENNOMFORING,
                operation = "OPPRETTET",
                agent = Arena,
                documentId = gjennomforingId,
                timestamp = LocalDateTime.of(2023, 1, 1, 9, 0, 0),
            ) { Json.parseToJsonElement("""{ "navn": "Ny gjennomforing" }""") }

            queries.endringshistorikk.logEndring(
                EndringshistorikkType.UTBETALING,
                operation = "OPPRETTET",
                agent = Arena,
                documentId = utbetalingId,
                timestamp = LocalDateTime.of(2023, 1, 1, 9, 0, 0),
            ) { Json.parseToJsonElement("""{ "navn": "Ny utbetaling" }""") }

            queries.endringshistorikk.getEndringshistorikk(EndringshistorikkType.AVTALE, avtaleId).entries shouldHaveSize 1
            queries.endringshistorikk.getEndringshistorikk(EndringshistorikkType.TILSAGN, tilsagnId).entries shouldHaveSize 1
            queries.endringshistorikk.getEndringshistorikk(
                EndringshistorikkType.GJENNOMFORING,
                gjennomforingId,
            ).entries shouldHaveSize 1
            queries.endringshistorikk.getEndringshistorikk(
                EndringshistorikkType.UTBETALING,
                utbetalingId,
            ).entries shouldHaveSize 1
        }
    }

    test("samtidige endringer") {
        database.runAndRollback {
            val avtaleId = UUID.randomUUID()

            queries.endringshistorikk.logEndring(
                EndringshistorikkType.AVTALE,
                operation = "OPPRETTET",
                agent = Arena,
                documentId = avtaleId,
                timestamp = LocalDateTime.of(2023, 1, 1, 9, 0, 0),
            ) { Json.parseToJsonElement("""{ "navn": "Ny avtale" }""") }

            queries.endringshistorikk.logEndring(
                EndringshistorikkType.AVTALE,
                operation = "ENDRET",
                agent = Arena,
                documentId = avtaleId,
                timestamp = LocalDateTime.of(2023, 1, 1, 9, 0, 0),
            ) { Json.parseToJsonElement("""{ "navn": "Endret avtale" }""") }

            queries.endringshistorikk.getEndringshistorikk(EndringshistorikkType.AVTALE, avtaleId).entries shouldHaveSize 2
        }
    }

    test("slett endringshistorikk for dokument sletter bare riktig type og id") {
        database.runAndRollback {
            val id = UUID.randomUUID()
            val otherId = UUID.randomUUID()
            val timestamp = LocalDateTime.of(2023, 1, 1, 9, 0, 0)

            listOf(
                EndringshistorikkType.AVTALE to id,
                EndringshistorikkType.TILSAGN to id,
                EndringshistorikkType.AVTALE to otherId,
            ).forEach { (type, documentId) ->
                queries.endringshistorikk.logEndring(
                    type = type,
                    operation = "OPPRETTET",
                    agent = Arena,
                    documentId = documentId,
                    timestamp = timestamp,
                ) { JsonNull }
            }

            queries.endringshistorikk.deleteByDocumentId(EndringshistorikkType.AVTALE, id)

            queries.endringshistorikk.getEndringshistorikk(EndringshistorikkType.AVTALE, id).entries shouldHaveSize 0
            queries.endringshistorikk.getEndringshistorikk(EndringshistorikkType.TILSAGN, id).entries shouldHaveSize 1
            queries.endringshistorikk.getEndringshistorikk(EndringshistorikkType.AVTALE, otherId).entries shouldHaveSize 1
        }
    }
})
