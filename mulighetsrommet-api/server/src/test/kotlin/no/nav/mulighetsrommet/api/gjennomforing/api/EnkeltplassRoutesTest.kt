package no.nav.mulighetsrommet.api.gjennomforing.api

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import no.nav.mulighetsrommet.admin.navansatt.EntraGroupNavAnsattRolleMapping
import no.nav.mulighetsrommet.api.ApplicationConfigTest
import no.nav.mulighetsrommet.api.createAuthConfig
import no.nav.mulighetsrommet.api.domain.navansatt.Rolle
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavAnsattFixture
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures
import no.nav.mulighetsrommet.api.fixtures.MulighetsrommetTestDomain
import no.nav.mulighetsrommet.api.getAnsattClaims
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures
import no.nav.mulighetsrommet.api.withTestApplication
import no.nav.mulighetsrommet.database.kotest.extensions.ApiDatabaseTestListener
import no.nav.security.mock.oauth2.MockOAuth2Server
import java.util.UUID

class EnkeltplassRoutesTest : FunSpec({
    val database = extension(ApiDatabaseTestListener())
    val oauth = MockOAuth2Server()
    val ansatt = NavAnsattFixture.DonaldDuck
    val gjennomforing = GjennomforingDboFixtures.EnkelAmo
    val generellRolle = EntraGroupNavAnsattRolleMapping(UUID.randomUUID(), Rolle.TILTAKADMINISTRASJON_GENERELL)
    val saksbehandlerRolle = EntraGroupNavAnsattRolleMapping(UUID.randomUUID(), Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS)
    val beslutterRolle = EntraGroupNavAnsattRolleMapping(
        UUID.randomUUID(),
        Rolle.OKONOMI_BESLUTTER_ENKELTPLASS,
        kostnadssteder = setOf(NavEnhetFixtures.Gjovik.enhetsnummer),
    )
    val config = ApplicationConfigTest.copy(
        auth = createAuthConfig(oauth, roles = setOf(generellRolle, saksbehandlerRolle, beslutterRolle)),
    )
    val base = "/api/tiltaksadministrasjon/enkeltplasser"

    beforeSpec {
        oauth.start()
    }

    afterSpec {
        oauth.shutdown()
    }

    beforeEach {
        MulighetsrommetTestDomain(
            ansatte = listOf(ansatt),
            gjennomforinger = listOf(gjennomforing),
        ).initialize(database.api)
    }

    afterEach {
        database.truncateAll()
    }

    test("getEnkeltplassHandlinger returnerer tilgangsproblem når bruker mangler generell tilgang") {
        withTestApplication(config) {
            val claims = getAnsattClaims(ansatt, setOf(saksbehandlerRolle))
            val response = client.get("$base/handlinger") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
            }

            response.status shouldBe HttpStatusCode.Forbidden
            val problem = response.body<JsonObject>()
            problem["type"]?.jsonPrimitive?.content shouldBe "mangler-tilgang"
            problem["title"]?.jsonPrimitive?.content shouldBe "Mangler tilgang til ressurs"
            problem["status"]?.jsonPrimitive?.content shouldBe "403"
            problem["missingRoles"]?.jsonArray
                ?.map { it.jsonPrimitive.content }
                ?.toSet() shouldBe setOf(Rolle.TILTAKADMINISTRASJON_GENERELL.visningsnavn)
        }
    }

    val postRoutes = listOf(
        Triple("finnArenaEnkeltplass", "migrering/sok", saksbehandlerRolle),
        Triple("migrerEnkeltplass", "${gjennomforing.id}/migrer", saksbehandlerRolle),
        Triple("godkjennOkonomi", "${gjennomforing.id}/godkjenn-okonomi", beslutterRolle),
        Triple("settOkonomiPaVent", "${gjennomforing.id}/sett-pa-vent-okonomi", beslutterRolle),
    )

    postRoutes.forEach { (operation, path, rolle) ->
        test("$operation returnerer tilgangsproblem når bruker mangler generell tilgang") {
            withTestApplication(config) {
                val claims = getAnsattClaims(ansatt, setOf(rolle))
                val response = client.post("$base/$path") {
                    bearerAuth(oauth.issueToken(claims = claims).serialize())
                }

                response.status shouldBe HttpStatusCode.Forbidden
                val problem = response.body<JsonObject>()
                problem["type"]?.jsonPrimitive?.content shouldBe "mangler-tilgang"
                problem["title"]?.jsonPrimitive?.content shouldBe "Mangler tilgang til ressurs"
                problem["status"]?.jsonPrimitive?.content shouldBe "403"
                problem["missingRoles"]?.jsonArray
                    ?.map { it.jsonPrimitive.content }
                    ?.toSet() shouldBe setOf(Rolle.TILTAKADMINISTRASJON_GENERELL.visningsnavn)
            }
        }
    }

    postRoutes.forEach { (operation, path, rolle) ->
        test("$operation returnerer tilgangsproblem når bruker mangler ${rolle.rolle}") {
            withTestApplication(config) {
                val claims = getAnsattClaims(ansatt, setOf(generellRolle))
                val response = client.post("$base/$path") {
                    bearerAuth(oauth.issueToken(claims = claims).serialize())
                }
                response.status shouldBe HttpStatusCode.Forbidden
                val problem = response.body<JsonObject>()
                problem["type"]?.jsonPrimitive?.content shouldBe "mangler-tilgang"
                problem["title"]?.jsonPrimitive?.content shouldBe "Mangler tilgang til ressurs"
                problem["status"]?.jsonPrimitive?.content shouldBe "403"
                problem["missingRoles"]?.jsonArray
                    ?.map { it.jsonPrimitive.content }
                    ?.toSet() shouldBe setOf(rolle.rolle.visningsnavn)
            }
        }
    }

    test("godkjennOkonomi returnerer tilgangsproblem med rolle når beslutter mangler tilgang til ansvarlig kontor") {
        withTestApplication(config) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, beslutterRolle))
            val response = client.post("$base/${gjennomforing.id}/godkjenn-okonomi") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
                contentType(ContentType.Application.Json)
                setBody(GodkjennOkonomiRequest(UUID.randomUUID()))
            }

            response.status shouldBe HttpStatusCode.Forbidden
            val problem = response.body<JsonObject>()
            problem["type"]?.jsonPrimitive?.content shouldBe "mangler-tilgang"
            problem["title"]?.jsonPrimitive?.content shouldBe
                "Du mangler kontorspesifikk tilgang til å beslutte økonomi for enkeltplassen"
            problem["status"]?.jsonPrimitive?.content shouldBe "403"
            problem["missingRoles"]?.jsonArray
                ?.map { it.jsonPrimitive.content }
                ?.toSet() shouldBe setOf(Rolle.OKONOMI_BESLUTTER_ENKELTPLASS.visningsnavn)
        }
    }

    test("settOkonomiPaVent returnerer tilgangsproblem med rolle når beslutter mangler tilgang til ansvarlig kontor") {
        withTestApplication(config) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, beslutterRolle))
            val response = client.post("$base/${gjennomforing.id}/sett-pa-vent-okonomi") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
                contentType(ContentType.Application.Json)
                setBody(SettPaVentOkonomiRequest(totrinnskontrollId = UUID.randomUUID()))
            }

            response.status shouldBe HttpStatusCode.Forbidden
            val problem = response.body<JsonObject>()
            problem["type"]?.jsonPrimitive?.content shouldBe "mangler-tilgang"
            problem["title"]?.jsonPrimitive?.content shouldBe
                "Du mangler kontorspesifikk tilgang til å beslutte økonomi for enkeltplassen"
            problem["status"]?.jsonPrimitive?.content shouldBe "403"
            problem["missingRoles"]?.jsonArray
                ?.map { it.jsonPrimitive.content }
                ?.toSet() shouldBe setOf(Rolle.OKONOMI_BESLUTTER_ENKELTPLASS.visningsnavn)
        }
    }
})
