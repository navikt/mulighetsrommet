package no.nav.mulighetsrommet.api.arrangorflate.api

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.should
import io.kotest.matchers.shouldBe
import io.ktor.client.call.body
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.contentType
import io.ktor.http.headersOf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotliquery.Query
import no.nav.mulighetsrommet.api.arrangorflate.ArrangorflateTestUtils
import no.nav.mulighetsrommet.api.arrangorflate.dto.ArrangorflateUtbetalingDto
import no.nav.mulighetsrommet.api.clients.pdl.PdlGradering
import no.nav.mulighetsrommet.api.mockAmtDeltakerPersonalia
import no.nav.mulighetsrommet.api.mockPdlEmptyResult
import no.nav.mulighetsrommet.api.responses.PaginatedResponse
import no.nav.mulighetsrommet.api.responses.ValidationError
import no.nav.mulighetsrommet.api.utbetaling.db.UtbetalingQueries
import no.nav.mulighetsrommet.api.utbetaling.model.Utbetaling
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingStatusType
import no.nav.mulighetsrommet.api.withTestApplication
import no.nav.mulighetsrommet.database.kotest.extensions.ApiDatabaseTestListener
import no.nav.mulighetsrommet.ktor.createMockEngine
import no.nav.mulighetsrommet.model.DataElement
import no.nav.mulighetsrommet.validation.FieldError
import no.nav.security.mock.oauth2.MockOAuth2Server

class ArrangorflateRoutesTest : FunSpec({
    val database = extension(ApiDatabaseTestListener())

    val deltaker = ArrangorflateTestUtils.createTestDeltaker()
    val tilsagn = ArrangorflateTestUtils.createTestTilsagn()
    val utbetaling = ArrangorflateTestUtils.createTestUtbetalingForhandsgodkjent(deltaker.id)

    val domain = ArrangorflateTestUtils.createTestDomain(
        deltaker = deltaker,
        tilsagn = tilsagn,
        utbetalinger = listOf(utbetaling),
    )

    val oauth = MockOAuth2Server()
    val identMedTilgang = ArrangorflateTestUtils.identMedTilgang

    beforeSpec {
        oauth.start()
    }

    beforeEach {
        domain.initialize(database.api)
    }

    afterEach {
        database.truncateAll()
    }

    afterSpec {
        oauth.shutdown()
    }

    test("401 Unauthorized uten pid i claims") {
        withTestApplication(ArrangorflateTestUtils.appConfig(oauth)) {
            val response = client.get("/api/arrangorflate/tilsagn") {
                bearerAuth(oauth.issueToken().serialize())
            }
            response.status shouldBe HttpStatusCode.Unauthorized
        }
    }

    test("403 med pid uten tilgang") {
        withTestApplication(ArrangorflateTestUtils.appConfig(oauth)) {
            val response = client.get("/api/arrangorflate/tilsagn") {
                bearerAuth(oauth.issueToken(claims = mapOf("pid" to "01010199922")).serialize())
            }

            response.status shouldBe HttpStatusCode.Forbidden
        }
    }

    test("200 med tilgang") {
        withTestApplication(ArrangorflateTestUtils.appConfig(oauth)) {
            val response = client.get("/api/arrangorflate/tilsagn") {
                bearerAuth(oauth.issueToken(claims = mapOf("pid" to identMedTilgang.value)).serialize())
                contentType(ContentType.Application.Json)
            }

            response.status shouldBe HttpStatusCode.OK
        }
    }

    test("403 hent tilsagn uten tilgang til bedrift") {
        withTestApplication(ArrangorflateTestUtils.appConfig(oauth)) {
            val response = client.get("/api/arrangorflate/tilsagn") {
                bearerAuth(oauth.issueToken(claims = mapOf("pid" to "01010199922")).serialize())
                contentType(ContentType.Application.Json)
            }
            response.status shouldBe HttpStatusCode.Forbidden
        }
    }

    test("200 hent tilsagn med tilgang til bedrift") {
        withTestApplication(ArrangorflateTestUtils.appConfig(oauth)) {
            val response = client.get("/api/arrangorflate/tilsagn") {
                bearerAuth(oauth.issueToken(claims = mapOf("pid" to identMedTilgang.value)).serialize())
                contentType(ContentType.Application.Json)
            }

            response.status shouldBe HttpStatusCode.OK

            response.body<PaginatedResponse<ArrangorflateTilsagnRadDto>>().data
                .single { it.id == tilsagn.id }
                .should {
                    it.kostnadssted.navn shouldBe "Nav Innlandet"
                    it.kostnadssted.enhetsnummer.value shouldBe "0400"
                }
        }
    }

    test("403 hent utbetaling uten tilgang til bedrift") {
        withTestApplication(ArrangorflateTestUtils.appConfig(oauth)) {
            val response = client.get("/api/arrangorflate/utbetaling/${utbetaling.id}") {
                bearerAuth(oauth.issueToken(claims = mapOf("pid" to "01010199922")).serialize())
                contentType(ContentType.Application.Json)
            }
            response.status shouldBe HttpStatusCode.Forbidden
        }
    }

    test("viser avvikskommentar etter ferdigbehandling og skjuler avvikskommentar under behandling") {
        val kommentarAvvik = "Nav ber om dokumentasjon på beløpet"
        val internBegrunnelse = "Intern vurdering av redusert beløp"
        database.run {
            queries.utbetaling.setKommentarAvvik(utbetaling.id, kommentarAvvik)
            queries.utbetaling.setBegrunnelseMindreBetalt(utbetaling.id, internBegrunnelse)
            queries.utbetaling.setStatus(utbetaling.id, UtbetalingStatusType.FERDIG_BEHANDLET)
        }

        withTestApplication(ArrangorflateTestUtils.appConfig(oauth)) {
            val httpClient = client
            suspend fun serializedDetailResponse(): String {
                val response = httpClient.get("/api/arrangorflate/utbetaling/${utbetaling.id}") {
                    bearerAuth(oauth.issueToken(claims = mapOf("pid" to identMedTilgang.value)).serialize())
                    contentType(ContentType.Application.Json)
                }
                response.status shouldBe HttpStatusCode.OK
                return response.bodyAsText()
            }

            val ferdigbehandletRespons = serializedDetailResponse()
            ferdigbehandletRespons.contains("Kommentar fra Nav") shouldBe true
            ferdigbehandletRespons.contains(kommentarAvvik) shouldBe true
            ferdigbehandletRespons.contains(internBegrunnelse) shouldBe false
            Json.parseToJsonElement(ferdigbehandletRespons).jsonObject.containsKey("kommentarAvvik") shouldBe false

            listOf(
                UtbetalingStatusType.TIL_GODKJENNING,
                UtbetalingStatusType.RETURNERT,
            ).forEach { status ->
                database.run { queries.utbetaling.setStatus(utbetaling.id, status) }
                val responsUnderBehandling = serializedDetailResponse()
                responsUnderBehandling.contains(kommentarAvvik) shouldBe false
                responsUnderBehandling.contains(internBegrunnelse) shouldBe false
            }
        }
    }

    test("pdf av utbetalingsdetaljer utelater avvikskommentar for ferdigbehandlet utbetaling") {
        val kommentarAvvik = "Avvikskommentar som ikke skal med i pdf"
        database.run {
            queries.utbetaling.setKommentarAvvik(utbetaling.id, kommentarAvvik)
            queries.utbetaling.setStatus(utbetaling.id, UtbetalingStatusType.FERDIG_BEHANDLET)
        }

        val pdfRequestBodies = mutableListOf<String>()
        val clientEngine = createMockEngine {
            ArrangorflateTestUtils.mockAltinnAuthorizedParties(this)
            post("/pdfgen/api/v1/genpdf/block-content/document") { request ->
                pdfRequestBodies.add((request.body as TextContent).text)
                respond(
                    content = "PDF".toByteArray(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Pdf.toString()),
                )
            }
        }

        withTestApplication(ArrangorflateTestUtils.appConfig(oauth, engine = clientEngine)) {
            val response = client.get("/api/arrangorflate/utbetaling/${utbetaling.id}/pdf") {
                bearerAuth(oauth.issueToken(claims = mapOf("pid" to identMedTilgang.value)).serialize())
            }

            response.status shouldBe HttpStatusCode.OK
            pdfRequestBodies.size shouldBe 1
            pdfRequestBodies.single().contains(kommentarAvvik) shouldBe false
            pdfRequestBodies.single().contains("Kommentar fra Nav") shouldBe false
        }
    }

    test("200 hent utbetaling") {
        withTestApplication(ArrangorflateTestUtils.appConfig(oauth)) {
            val response = client.get("/api/arrangorflate/utbetaling/${utbetaling.id}") {
                bearerAuth(oauth.issueToken(claims = mapOf("pid" to identMedTilgang.value)).serialize())
                contentType(ContentType.Application.Json)
            }

            response.status shouldBe HttpStatusCode.OK

            response.body<ArrangorflateUtbetalingDto>().should {
                it.id shouldBe utbetaling.id
            }
        }
    }

    test("400 ved feil updatedAt ved godkjenning av utbetaling") {
        withTestApplication(ArrangorflateTestUtils.appConfig(oauth)) {
            val response = client.post("/api/arrangorflate/utbetaling/${utbetaling.id}/godkjenn") {
                bearerAuth(oauth.issueToken(claims = mapOf("pid" to identMedTilgang.value)).serialize())
                contentType(ContentType.Application.Json)
                setBody(GodkjennUtbetaling(updatedAt = "2026-01-01T12:00:00.000000", kid = null))
            }

            response.status shouldBe HttpStatusCode.BadRequest
            response.body<ValidationError>().errors shouldBe listOf(
                FieldError.of("Informasjonen i kravet har endret seg. Vennligst se over på nytt."),
            )
        }
    }

    // TODO: flytt resten av godkjenning-testene til egen testklasse for ArrangorflateService
    test("riktig sjekksum ved godkjenning av utbetaling gir 200, og spawner journalforing task") {
        withTestApplication(ArrangorflateTestUtils.appConfig(oauth)) {
            val updatedAt = database.run {
                UtbetalingQueries(session).getOrError(utbetaling.id).updatedAt
            }
            val response = client.post("/api/arrangorflate/utbetaling/${utbetaling.id}/godkjenn") {
                bearerAuth(oauth.issueToken(claims = mapOf("pid" to identMedTilgang.value)).serialize())
                contentType(ContentType.Application.Json)
                setBody(GodkjennUtbetaling(updatedAt = updatedAt.toString(), kid = null))
            }
            response.status shouldBe HttpStatusCode.OK

            val count = database.run {
                session.single(Query("select count(*) from scheduled_tasks where task_name = 'JournalforUtbetaling'")) {
                    it.int("count")
                }
            }
            count shouldBe 1
        }
    }

    test("kan ikke godkjenne allerede godkjent utbetaling") {
        withTestApplication(ArrangorflateTestUtils.appConfig(oauth)) {
            val updatedAt = database.run {
                UtbetalingQueries(session).getOrError(utbetaling.id).updatedAt
            }
            var response = client.post("/api/arrangorflate/utbetaling/${utbetaling.id}/godkjenn") {
                bearerAuth(oauth.issueToken(claims = mapOf("pid" to identMedTilgang.value)).serialize())
                contentType(ContentType.Application.Json)
                setBody(GodkjennUtbetaling(updatedAt = updatedAt.toString(), kid = null))
            }
            response.status shouldBe HttpStatusCode.OK

            response = client.post("/api/arrangorflate/utbetaling/${utbetaling.id}/godkjenn") {
                bearerAuth(oauth.issueToken(claims = mapOf("pid" to identMedTilgang.value)).serialize())
                contentType(ContentType.Application.Json)
                setBody(GodkjennUtbetaling(updatedAt = updatedAt.toString(), kid = null))
            }
            response.status shouldBe HttpStatusCode.BadRequest
        }
    }

    test("feil mot dokark gir fortsatt 200 på godkjenn siden det skjer i en task") {
        val clientEngine = createMockEngine {
            ArrangorflateTestUtils.mockAltinnAuthorizedParties(this)

            post("/dokark/rest/journalpostapi/v1/journalpost") { _ ->
                respondError(HttpStatusCode.InternalServerError)
            }
        }

        val errorConfig = ArrangorflateTestUtils.appConfig(oauth, engine = clientEngine)

        withTestApplication(errorConfig) {
            val updatedAt = database.run {
                UtbetalingQueries(session).getOrError(utbetaling.id).updatedAt
            }
            val response = client.post("/api/arrangorflate/utbetaling/${utbetaling.id}/godkjenn") {
                bearerAuth(oauth.issueToken(claims = mapOf("pid" to identMedTilgang.value)).serialize())
                contentType(ContentType.Application.Json)
                setBody(GodkjennUtbetaling(updatedAt = updatedAt.toString(), kid = null))
            }
            response.status shouldBe HttpStatusCode.OK
        }
    }

    test("ikke lov å godkjenne når det finnes relevante forslag") {
        withTestApplication(ArrangorflateTestUtils.appConfig(oauth)) {
            val updatedAt = database.run {
                UtbetalingQueries(session).getOrError(utbetaling.id).updatedAt
            }
            database.run {
                queries.utbetaling.setBlokkeringer(utbetaling.id, setOf(Utbetaling.Blokkering.UBEHANDLET_FORSLAG))
            }
            val response = client.post("/api/arrangorflate/utbetaling/${utbetaling.id}/godkjenn") {
                bearerAuth(oauth.issueToken(claims = mapOf("pid" to identMedTilgang.value)).serialize())
                contentType(ContentType.Application.Json)
                setBody(GodkjennUtbetaling(updatedAt = updatedAt.toString(), kid = null))
            }

            response.status shouldBe HttpStatusCode.BadRequest
            response.body<ValidationError>().errors shouldBe listOf(
                FieldError.of("Det finnes advarsler på deltakere som påvirker utbetalingen. Disse må fikses før utbetalingen kan sendes inn."),
            )
        }
    }

    test("personalia er maskert i utbetaling beregning for FORTROLIG deltaker") {
        val clientEngine = createMockEngine {
            ArrangorflateTestUtils.mockAltinnAuthorizedParties(this)
            ArrangorflateTestUtils.mockNorg(this)
            mockPdlEmptyResult()
            mockAmtDeltakerPersonalia(gradering = PdlGradering.FORTROLIG)
        }

        val config = ArrangorflateTestUtils.appConfig(oauth, clientEngine)

        withTestApplication(config) {
            val response = client.get("/api/arrangorflate/utbetaling/${utbetaling.id}") {
                bearerAuth(oauth.issueToken(claims = mapOf("pid" to identMedTilgang.value)).serialize())
            }

            response.status shouldBe HttpStatusCode.OK
            val dto = response.body<ArrangorflateUtbetalingDto>()
            val table = dto.beregning.deltakelser.shouldNotBeNull()
            val navnColumnKey = table.columns.single { it.label == "Navn" }.key
            val fnrColumnKey = table.columns.single { it.label == "Fødselsnr." }.key

            table.rows.forEach { row ->
                row.cells[navnColumnKey] shouldBe DataElement.Text("Adressebeskyttet", null)
                row.cells[fnrColumnKey] shouldBe DataElement.Text(null, null)
            }

            dto.advarsler.forEach { advarsel ->
                advarsel.navn shouldBe "Adressebeskyttet"
                advarsel.norskIdent shouldBe null
            }
        }
    }
})
