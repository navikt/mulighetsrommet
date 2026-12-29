package no.nav.tiltak.historikk

import com.diffplug.selfie.coroutines.expectSelfie
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType

class ApplicationTest : FunSpec({

    test("OpenAPI er tilgjengelig uten autentisering og beskriver kun historikk-endepunktet") {
        val openApiSpec = withTestApplication {
            val response = client.get("/swagger/openapi.json")

            response.status shouldBe HttpStatusCode.OK
            response.contentType()?.withoutParameters() shouldBe ContentType.Application.Json

            response.bodyAsText().prettyPrintJson()
        }
        expectSelfie(openApiSpec).toMatchDisk()
    }

    test("Swagger UI er tilgjengelig uten autentisering og laster OpenAPI-spesifikasjonen") {
        withTestApplication {
            val response = client.get("/swagger")

            response.status shouldBe HttpStatusCode.OK
            response.contentType()?.withoutParameters() shouldBe ContentType.Text.Html
            val html = response.bodyAsText()
            html.shouldContain("SwaggerUIBundle")
            html.shouldContain("url: '/swagger/openapi.json'")
        }
    }

    test("Historikk krever autentisering") {
        withTestApplication {
            client.post("/api/v1/historikk").status shouldBe HttpStatusCode.Unauthorized
        }
    }

    context("liveness") {
        test("should respond with 200 OK") {
            withTestApplication {
                val response = client.get("/internal/liveness")

                response.status shouldBe HttpStatusCode.OK
            }
        }
    }

    context("readiness") {
        test("should respond with 200 OK") {
            withTestApplication {
                val response = client.get("/internal/readiness")

                response.status shouldBe HttpStatusCode.OK
            }
        }
    }
})
