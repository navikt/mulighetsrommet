package no.nav.mulighetsrommet.api.tilsagn.api

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import no.nav.mulighetsrommet.admin.aarsakerbegrunnelse.AarsakerOgBegrunnelseRequest
import no.nav.mulighetsrommet.admin.navansatt.EntraGroupNavAnsattRolleMapping
import no.nav.mulighetsrommet.api.ApplicationConfigTest
import no.nav.mulighetsrommet.api.createAuthConfig
import no.nav.mulighetsrommet.api.domain.navansatt.Rolle
import no.nav.mulighetsrommet.api.domain.testing.fixture.AvtaleFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavAnsattFixture
import no.nav.mulighetsrommet.api.fixtures.MulighetsrommetTestDomain
import no.nav.mulighetsrommet.api.fixtures.TilsagnFixtures
import no.nav.mulighetsrommet.api.fixtures.setTilsagnStatus
import no.nav.mulighetsrommet.api.getAnsattClaims
import no.nav.mulighetsrommet.api.mockPdlEmptyResult
import no.nav.mulighetsrommet.api.mockTilgangsmaskinenForbidden
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures
import no.nav.mulighetsrommet.api.responses.ValidationError
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnStatus
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnStatusAarsak
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnType
import no.nav.mulighetsrommet.api.withTestApplication
import no.nav.mulighetsrommet.database.kotest.extensions.ApiDatabaseTestListener
import no.nav.mulighetsrommet.ktor.createMockEngine
import no.nav.security.mock.oauth2.MockOAuth2Server
import java.util.UUID

class TilsagnRoutesBehandlingTest : FunSpec({
    val database = extension(ApiDatabaseTestListener())
    val oauth = MockOAuth2Server()

    beforeSpec { oauth.start() }
    afterSpec { oauth.shutdown() }

    val generellRolle = EntraGroupNavAnsattRolleMapping(UUID.randomUUID(), Rolle.TILTAKADMINISTRASJON_GENERELL)
    val okonomiLesRolle = EntraGroupNavAnsattRolleMapping(UUID.randomUUID(), Rolle.OKONOMI_LES)
    val saksbehandlerEnkeltplassRolle = EntraGroupNavAnsattRolleMapping(UUID.randomUUID(), Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS)
    val beslutterEnkeltplassRolle = EntraGroupNavAnsattRolleMapping(UUID.randomUUID(), Rolle.OKONOMI_BESLUTTER_ENKELTPLASS)
    val saksbehandlerGruppetiltakRolle = EntraGroupNavAnsattRolleMapping(UUID.randomUUID(), Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK)
    val beslutterGruppetiltakRolle = EntraGroupNavAnsattRolleMapping(UUID.randomUUID(), Rolle.OKONOMI_BESLUTTER_GRUPPETILTAK)
    val ansatt = NavAnsattFixture.DonaldDuck
    val tilsagn = TilsagnFixtures.Tilsagn1
    val enkeltplassTilsagn = TilsagnFixtures.createTilsagn(
        gjennomforingId = GjennomforingDboFixtures.EnkelAmo.id,
        lopenummer = 3,
    )
    val domain = MulighetsrommetTestDomain(
        ansatte = listOf(ansatt, NavAnsattFixture.FetterAnton),
        avtaler = listOf(AvtaleFixtures.AFT),
        gjennomforinger = listOf(GjennomforingDboFixtures.AFT1, GjennomforingDboFixtures.EnkelAmo),
        tilsagn = listOf(tilsagn),
    ) {
        setTilsagnStatus(tilsagn, TilsagnStatus.GODKJENT)
    }

    beforeEach { domain.initialize(database.api) }
    afterEach { database.truncateAll() }

    fun appConfig(avvistGrunn: String) = ApplicationConfigTest.copy(
        auth = createAuthConfig(
            oauth,
            roles = setOf(
                okonomiLesRolle,
                generellRolle,
                saksbehandlerEnkeltplassRolle,
                beslutterEnkeltplassRolle,
                saksbehandlerGruppetiltakRolle,
                beslutterGruppetiltakRolle,
            ),
        ),
        engine = createMockEngine {
            mockPdlEmptyResult()
            mockTilgangsmaskinenForbidden(avvistGrunn)
        },
    )

    test("returnerTilsagn returnerer tilgangsproblem for gruppetiltak uten økonomirolle") {
        database.api.transaction {
            setTilsagnStatus(tilsagn, TilsagnStatus.TIL_GODKJENNING)
        }
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle))
            val response = client.post("/api/tiltaksadministrasjon/tilsagn/${tilsagn.id}/returner") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
                contentType(ContentType.Application.Json)
                setBody(
                    AarsakerOgBegrunnelseRequest(
                        aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP),
                        begrunnelse = null,
                    ),
                )
            }

            response.status shouldBe HttpStatusCode.Forbidden
            val problem = response.body<JsonObject>()
            problem["type"]?.jsonPrimitive?.content shouldBe "mangler-tilgang"
            problem["title"]?.jsonPrimitive?.content shouldBe "Du kan ikke returnere tilsagnet fordi du mangler tilgang"
            problem["status"]?.jsonPrimitive?.content shouldBe "403"
            problem["missingRoles"]?.jsonArray
                ?.map { it.jsonPrimitive.content }
                ?.toSet() shouldBe setOf(
                Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK.visningsnavn,
                Rolle.OKONOMI_BESLUTTER_GRUPPETILTAK.visningsnavn,
            )
        }
        database.api.session {
            queries.tilsagn.getOrError(tilsagn.id).status shouldBe TilsagnStatus.TIL_GODKJENNING
        }
    }

    test("returnerTilsagn returnerer tilgangsproblem for gruppetiltak med kun lesetilgang") {
        database.api.transaction {
            setTilsagnStatus(tilsagn, TilsagnStatus.TIL_GODKJENNING)
        }
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, okonomiLesRolle))
            val response = client.post("/api/tiltaksadministrasjon/tilsagn/${tilsagn.id}/returner") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
                contentType(ContentType.Application.Json)
                setBody(AarsakerOgBegrunnelseRequest(aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP), begrunnelse = null))
            }
            response.status shouldBe HttpStatusCode.Forbidden
            val problem = response.body<JsonObject>()
            problem["type"]?.jsonPrimitive?.content shouldBe "mangler-tilgang"
            problem["title"]?.jsonPrimitive?.content shouldBe "Du kan ikke returnere tilsagnet fordi du mangler tilgang"
            problem["status"]?.jsonPrimitive?.content shouldBe "403"
            problem["missingRoles"]?.jsonArray?.map { it.jsonPrimitive.content }?.toSet() shouldBe setOf(
                Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK.visningsnavn,
                Rolle.OKONOMI_BESLUTTER_GRUPPETILTAK.visningsnavn,
            )
        }
        database.api.session {
            queries.tilsagn.getOrError(tilsagn.id).status shouldBe TilsagnStatus.TIL_GODKJENNING
        }
    }

    test("returnerTilsagn returnerer tilgangsproblem for gruppetiltak med saksbehandlerrolle for enkeltplass") {
        database.api.transaction {
            setTilsagnStatus(tilsagn, TilsagnStatus.TIL_GODKJENNING)
        }
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerEnkeltplassRolle))
            val response = client.post("/api/tiltaksadministrasjon/tilsagn/${tilsagn.id}/returner") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
                contentType(ContentType.Application.Json)
                setBody(AarsakerOgBegrunnelseRequest(aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP), begrunnelse = null))
            }
            response.status shouldBe HttpStatusCode.Forbidden
            val problem = response.body<JsonObject>()
            problem["type"]?.jsonPrimitive?.content shouldBe "mangler-tilgang"
            problem["title"]?.jsonPrimitive?.content shouldBe "Du kan ikke returnere tilsagnet fordi du mangler tilgang"
            problem["status"]?.jsonPrimitive?.content shouldBe "403"
            problem["missingRoles"]?.jsonArray?.map { it.jsonPrimitive.content }?.toSet() shouldBe setOf(
                Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK.visningsnavn,
                Rolle.OKONOMI_BESLUTTER_GRUPPETILTAK.visningsnavn,
            )
        }
        database.api.session {
            queries.tilsagn.getOrError(tilsagn.id).status shouldBe TilsagnStatus.TIL_GODKJENNING
        }
    }

    test("returnerTilsagn returnerer tilgangsproblem for gruppetiltak med beslutterrolle for enkeltplass") {
        database.api.transaction {
            setTilsagnStatus(tilsagn, TilsagnStatus.TIL_GODKJENNING)
        }
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, beslutterEnkeltplassRolle))
            val response = client.post("/api/tiltaksadministrasjon/tilsagn/${tilsagn.id}/returner") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
                contentType(ContentType.Application.Json)
                setBody(AarsakerOgBegrunnelseRequest(aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP), begrunnelse = null))
            }
            response.status shouldBe HttpStatusCode.Forbidden
            val problem = response.body<JsonObject>()
            problem["type"]?.jsonPrimitive?.content shouldBe "mangler-tilgang"
            problem["title"]?.jsonPrimitive?.content shouldBe "Du kan ikke returnere tilsagnet fordi du mangler tilgang"
            problem["status"]?.jsonPrimitive?.content shouldBe "403"
            problem["missingRoles"]?.jsonArray?.map { it.jsonPrimitive.content }?.toSet() shouldBe setOf(
                Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK.visningsnavn,
                Rolle.OKONOMI_BESLUTTER_GRUPPETILTAK.visningsnavn,
            )
        }
        database.api.session {
            queries.tilsagn.getOrError(tilsagn.id).status shouldBe TilsagnStatus.TIL_GODKJENNING
        }
    }

    test("returnerTilsagn returnerer tilgangsproblem for enkeltplass uten økonomirolle") {
        database.api.transaction {
            queries.tilsagn.upsert(enkeltplassTilsagn)
            setTilsagnStatus(enkeltplassTilsagn, TilsagnStatus.TIL_GODKJENNING)
        }
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle))
            val response = client.post("/api/tiltaksadministrasjon/tilsagn/${enkeltplassTilsagn.id}/returner") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
                contentType(ContentType.Application.Json)
                setBody(
                    AarsakerOgBegrunnelseRequest(
                        aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP),
                        begrunnelse = null,
                    ),
                )
            }

            response.status shouldBe HttpStatusCode.Forbidden
            val problem = response.body<JsonObject>()
            problem["type"]?.jsonPrimitive?.content shouldBe "mangler-tilgang"
            problem["title"]?.jsonPrimitive?.content shouldBe "Du kan ikke returnere tilsagnet fordi du mangler tilgang"
            problem["status"]?.jsonPrimitive?.content shouldBe "403"
            problem["missingRoles"]?.jsonArray
                ?.map { it.jsonPrimitive.content }
                ?.toSet() shouldBe setOf(
                Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS.visningsnavn,
                Rolle.OKONOMI_BESLUTTER_ENKELTPLASS.visningsnavn,
            )
        }
        database.api.session {
            queries.tilsagn.getOrError(enkeltplassTilsagn.id).status shouldBe TilsagnStatus.TIL_GODKJENNING
        }
    }

    test("returnerTilsagn returnerer tilgangsproblem for enkeltplass med kun lesetilgang") {
        database.api.transaction {
            queries.tilsagn.upsert(enkeltplassTilsagn)
            setTilsagnStatus(enkeltplassTilsagn, TilsagnStatus.TIL_GODKJENNING)
        }
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, okonomiLesRolle))
            val response = client.post("/api/tiltaksadministrasjon/tilsagn/${enkeltplassTilsagn.id}/returner") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
                contentType(ContentType.Application.Json)
                setBody(AarsakerOgBegrunnelseRequest(aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP), begrunnelse = null))
            }
            response.status shouldBe HttpStatusCode.Forbidden
            val problem = response.body<JsonObject>()
            problem["type"]?.jsonPrimitive?.content shouldBe "mangler-tilgang"
            problem["title"]?.jsonPrimitive?.content shouldBe "Du kan ikke returnere tilsagnet fordi du mangler tilgang"
            problem["status"]?.jsonPrimitive?.content shouldBe "403"
            problem["missingRoles"]?.jsonArray?.map { it.jsonPrimitive.content }?.toSet() shouldBe setOf(
                Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS.visningsnavn,
                Rolle.OKONOMI_BESLUTTER_ENKELTPLASS.visningsnavn,
            )
        }
        database.api.session {
            queries.tilsagn.getOrError(enkeltplassTilsagn.id).status shouldBe TilsagnStatus.TIL_GODKJENNING
        }
    }

    test("returnerTilsagn returnerer tilgangsproblem for enkeltplass med saksbehandlerrolle for gruppetiltak") {
        database.api.transaction {
            queries.tilsagn.upsert(enkeltplassTilsagn)
            setTilsagnStatus(enkeltplassTilsagn, TilsagnStatus.TIL_GODKJENNING)
        }
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerGruppetiltakRolle))
            val response = client.post("/api/tiltaksadministrasjon/tilsagn/${enkeltplassTilsagn.id}/returner") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
                contentType(ContentType.Application.Json)
                setBody(AarsakerOgBegrunnelseRequest(aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP), begrunnelse = null))
            }
            response.status shouldBe HttpStatusCode.Forbidden
            val problem = response.body<JsonObject>()
            problem["type"]?.jsonPrimitive?.content shouldBe "mangler-tilgang"
            problem["title"]?.jsonPrimitive?.content shouldBe "Du kan ikke returnere tilsagnet fordi du mangler tilgang"
            problem["status"]?.jsonPrimitive?.content shouldBe "403"
            problem["missingRoles"]?.jsonArray?.map { it.jsonPrimitive.content }?.toSet() shouldBe setOf(
                Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS.visningsnavn,
                Rolle.OKONOMI_BESLUTTER_ENKELTPLASS.visningsnavn,
            )
        }
        database.api.session {
            queries.tilsagn.getOrError(enkeltplassTilsagn.id).status shouldBe TilsagnStatus.TIL_GODKJENNING
        }
    }

    test("returnerTilsagn returnerer tilgangsproblem for enkeltplass med beslutterrolle for gruppetiltak") {
        database.api.transaction {
            queries.tilsagn.upsert(enkeltplassTilsagn)
            setTilsagnStatus(enkeltplassTilsagn, TilsagnStatus.TIL_GODKJENNING)
        }
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, beslutterGruppetiltakRolle))
            val response = client.post("/api/tiltaksadministrasjon/tilsagn/${enkeltplassTilsagn.id}/returner") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
                contentType(ContentType.Application.Json)
                setBody(AarsakerOgBegrunnelseRequest(aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP), begrunnelse = null))
            }
            response.status shouldBe HttpStatusCode.Forbidden
            val problem = response.body<JsonObject>()
            problem["type"]?.jsonPrimitive?.content shouldBe "mangler-tilgang"
            problem["title"]?.jsonPrimitive?.content shouldBe "Du kan ikke returnere tilsagnet fordi du mangler tilgang"
            problem["status"]?.jsonPrimitive?.content shouldBe "403"
            problem["missingRoles"]?.jsonArray?.map { it.jsonPrimitive.content }?.toSet() shouldBe setOf(
                Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS.visningsnavn,
                Rolle.OKONOMI_BESLUTTER_ENKELTPLASS.visningsnavn,
            )
        }
        database.api.session {
            queries.tilsagn.getOrError(enkeltplassTilsagn.id).status shouldBe TilsagnStatus.TIL_GODKJENNING
        }
    }

    test("opplæringstilskudd kan ikke opprettes manuelt") {
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerEnkeltplassRolle))
            val request = TilsagnFixtures.TilsagnRequest1.copy(
                id = UUID.randomUUID(),
                gjennomforingId = GjennomforingDboFixtures.EnkelAmo.id,
                type = TilsagnType.TILSKUDD_TIL_OPPLAERING,
            )
            val response = client.put("/api/tiltaksadministrasjon/tilsagn") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
                contentType(ContentType.Application.Json)
                setBody(request)
            }

            response.status shouldBe HttpStatusCode.BadRequest
            response.body<ValidationError>().errors.first().detail shouldBe "Tilskudd til opplæring kan ikke opprettes manuelt"
        }
    }

    test("opprett tilsagn for enkeltplass avvises når ansatt har saksbehandlerrolle for gruppetiltak") {
        val request = TilsagnFixtures.TilsagnRequest1.copy(
            id = UUID.randomUUID(),
            gjennomforingId = GjennomforingDboFixtures.EnkelAmo.id,
        )

        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerGruppetiltakRolle))
            val response = client.put("/api/tiltaksadministrasjon/tilsagn") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
                contentType(ContentType.Application.Json)
                setBody(request)
            }

            response.status shouldBe HttpStatusCode.Forbidden
            val problem = response.body<JsonObject>()
            problem["type"]?.jsonPrimitive?.content shouldBe "mangler-tilgang"
            problem["title"]?.jsonPrimitive?.content shouldBe "Du mangler tilgang til tilsagnet"
            problem["status"]?.jsonPrimitive?.content shouldBe "403"
            problem["missingRoles"]?.jsonArray
                ?.map { it.jsonPrimitive.content }
                ?.toSet() shouldBe setOf(Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS.visningsnavn)
        }

        database.api.session {
            queries.tilsagn.get(request.id!!) shouldBe null
        }
    }

    test("til-annullering avvises når ansatt mangler saksbehandlerrolle") {
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle))
            val response = client.post("/api/tiltaksadministrasjon/tilsagn/${tilsagn.id}/til-annullering") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
                contentType(ContentType.Application.Json)
                setBody(
                    AarsakerOgBegrunnelseRequest<TilsagnStatusAarsak>(
                        aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP),
                        begrunnelse = null,
                    ),
                )
            }

            response.status shouldBe HttpStatusCode.Forbidden
            val problem = response.body<JsonObject>()
            problem["type"]?.jsonPrimitive?.content shouldBe "mangler-tilgang"
            problem["title"]?.jsonPrimitive?.content shouldBe "Du mangler tilgang til tilsagnet"
            problem["status"]?.jsonPrimitive?.content shouldBe "403"
            problem["missingRoles"]?.jsonArray
                ?.map { it.jsonPrimitive.content }
                ?.toSet() shouldBe setOf(
                Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK.visningsnavn,
            )
        }

        database.api.session {
            queries.tilsagn.getOrError(tilsagn.id).status shouldBe TilsagnStatus.GODKJENT
        }
    }

    test("gjor-opp avvises når ansatt mangler saksbehandlerrolle") {
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle))
            val response = client.post("/api/tiltaksadministrasjon/tilsagn/${tilsagn.id}/gjor-opp") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
                contentType(ContentType.Application.Json)
                setBody(
                    AarsakerOgBegrunnelseRequest<TilsagnStatusAarsak>(
                        aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP),
                        begrunnelse = null,
                    ),
                )
            }
            response.status shouldBe HttpStatusCode.Forbidden
            val problem = response.body<JsonObject>()
            problem["type"]?.jsonPrimitive?.content shouldBe "mangler-tilgang"
            problem["title"]?.jsonPrimitive?.content shouldBe "Du mangler tilgang til tilsagnet"
            problem["status"]?.jsonPrimitive?.content shouldBe "403"
            problem["missingRoles"]?.jsonArray?.map { it.jsonPrimitive.content }?.toSet() shouldBe setOf(
                Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK.visningsnavn,
            )
        }

        database.api.session {
            queries.tilsagn.getOrError(tilsagn.id).status shouldBe TilsagnStatus.GODKJENT
        }
    }

    test("til-annullering for enkeltplass avvises når ansatt har saksbehandlerrolle for gruppetiltak") {
        database.api.transaction {
            queries.tilsagn.upsert(enkeltplassTilsagn)
            setTilsagnStatus(enkeltplassTilsagn, TilsagnStatus.GODKJENT)
        }

        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerGruppetiltakRolle))
            val response = client.post("/api/tiltaksadministrasjon/tilsagn/${enkeltplassTilsagn.id}/til-annullering") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
                contentType(ContentType.Application.Json)
                setBody(
                    AarsakerOgBegrunnelseRequest<TilsagnStatusAarsak>(
                        aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP),
                        begrunnelse = "Feil beløp",
                    ),
                )
            }

            response.status shouldBe HttpStatusCode.Forbidden
            val problem = response.body<JsonObject>()
            problem["type"]?.jsonPrimitive?.content shouldBe "mangler-tilgang"
            problem["title"]?.jsonPrimitive?.content shouldBe "Du mangler tilgang til tilsagnet"
            problem["status"]?.jsonPrimitive?.content shouldBe "403"
            problem["missingRoles"]?.jsonArray
                ?.map { it.jsonPrimitive.content }
                ?.toSet() shouldBe setOf(Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS.visningsnavn)
        }

        database.api.session {
            queries.tilsagn.getOrError(enkeltplassTilsagn.id).status shouldBe TilsagnStatus.GODKJENT
        }
    }

    test("gjor-opp for enkeltplass avvises når ansatt har saksbehandlerrolle for gruppetiltak") {
        database.api.transaction {
            queries.tilsagn.upsert(enkeltplassTilsagn)
            setTilsagnStatus(enkeltplassTilsagn, TilsagnStatus.GODKJENT)
        }
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerGruppetiltakRolle))
            val response = client.post("/api/tiltaksadministrasjon/tilsagn/${enkeltplassTilsagn.id}/gjor-opp") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
                contentType(ContentType.Application.Json)
                setBody(
                    AarsakerOgBegrunnelseRequest<TilsagnStatusAarsak>(
                        aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP),
                        begrunnelse = "Feil beløp",
                    ),
                )
            }
            response.status shouldBe HttpStatusCode.Forbidden
            val problem = response.body<JsonObject>()
            problem["type"]?.jsonPrimitive?.content shouldBe "mangler-tilgang"
            problem["title"]?.jsonPrimitive?.content shouldBe "Du mangler tilgang til tilsagnet"
            problem["status"]?.jsonPrimitive?.content shouldBe "403"
            problem["missingRoles"]?.jsonArray?.map { it.jsonPrimitive.content }?.toSet() shouldBe setOf(
                Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS.visningsnavn,
            )
        }
        database.api.session {
            queries.tilsagn.getOrError(enkeltplassTilsagn.id).status shouldBe TilsagnStatus.GODKJENT
        }
    }

    test("til-annullering for gruppetiltak avvises når ansatt har saksbehandlerrolle for enkeltplass") {
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerEnkeltplassRolle))
            val response = client.post("/api/tiltaksadministrasjon/tilsagn/${tilsagn.id}/til-annullering") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
                contentType(ContentType.Application.Json)
                setBody(
                    AarsakerOgBegrunnelseRequest<TilsagnStatusAarsak>(
                        aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP),
                        begrunnelse = "Feil beløp",
                    ),
                )
            }

            response.status shouldBe HttpStatusCode.Forbidden
            val problem = response.body<JsonObject>()
            problem["type"]?.jsonPrimitive?.content shouldBe "mangler-tilgang"
            problem["title"]?.jsonPrimitive?.content shouldBe "Du mangler tilgang til tilsagnet"
            problem["status"]?.jsonPrimitive?.content shouldBe "403"
            problem["missingRoles"]?.jsonArray
                ?.map { it.jsonPrimitive.content }
                ?.toSet() shouldBe setOf(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK.visningsnavn)
        }

        database.api.session {
            queries.tilsagn.getOrError(tilsagn.id).status shouldBe TilsagnStatus.GODKJENT
        }
    }

    test("gjor-opp for gruppetiltak avvises når ansatt har saksbehandlerrolle for enkeltplass") {
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerEnkeltplassRolle))
            val response = client.post("/api/tiltaksadministrasjon/tilsagn/${tilsagn.id}/gjor-opp") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
                contentType(ContentType.Application.Json)
                setBody(
                    AarsakerOgBegrunnelseRequest<TilsagnStatusAarsak>(
                        aarsaker = listOf(TilsagnStatusAarsak.FEIL_BELOP),
                        begrunnelse = "Feil beløp",
                    ),
                )
            }
            response.status shouldBe HttpStatusCode.Forbidden
            val problem = response.body<JsonObject>()
            problem["type"]?.jsonPrimitive?.content shouldBe "mangler-tilgang"
            problem["title"]?.jsonPrimitive?.content shouldBe "Du mangler tilgang til tilsagnet"
            problem["status"]?.jsonPrimitive?.content shouldBe "403"
            problem["missingRoles"]?.jsonArray?.map { it.jsonPrimitive.content }?.toSet() shouldBe setOf(
                Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK.visningsnavn,
            )
        }
        database.api.session {
            queries.tilsagn.getOrError(tilsagn.id).status shouldBe TilsagnStatus.GODKJENT
        }
    }

    test("slett tilsagn avvises når ansatt mangler saksbehandlerrolle") {
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle))
            val response = client.delete("/api/tiltaksadministrasjon/tilsagn/${tilsagn.id}") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
            }

            response.status shouldBe HttpStatusCode.Forbidden
            val problem = response.body<JsonObject>()
            problem["type"]?.jsonPrimitive?.content shouldBe "mangler-tilgang"
            problem["title"]?.jsonPrimitive?.content shouldBe "Du mangler tilgang til tilsagnet"
            problem["status"]?.jsonPrimitive?.content shouldBe "403"
            problem["missingRoles"]?.jsonArray
                ?.map { it.jsonPrimitive.content }
                ?.toSet() shouldBe setOf(
                Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK.visningsnavn,
            )
        }

        database.api.session {
            queries.tilsagn.getOrError(tilsagn.id).status shouldBe TilsagnStatus.GODKJENT
        }
    }

    test("slett tilsagn for enkeltplass avvises når ansatt har saksbehandlerrolle for gruppetiltak") {
        database.api.transaction {
            queries.tilsagn.upsert(enkeltplassTilsagn)
            setTilsagnStatus(enkeltplassTilsagn, TilsagnStatus.RETURNERT)
        }

        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerGruppetiltakRolle))
            val response = client.delete("/api/tiltaksadministrasjon/tilsagn/${enkeltplassTilsagn.id}") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
            }

            response.status shouldBe HttpStatusCode.Forbidden
            val problem = response.body<JsonObject>()
            problem["type"]?.jsonPrimitive?.content shouldBe "mangler-tilgang"
            problem["title"]?.jsonPrimitive?.content shouldBe "Du mangler tilgang til tilsagnet"
            problem["status"]?.jsonPrimitive?.content shouldBe "403"
            problem["missingRoles"]?.jsonArray
                ?.map { it.jsonPrimitive.content }
                ?.toSet() shouldBe setOf(Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS.visningsnavn)
        }

        database.api.session {
            queries.tilsagn.getOrError(enkeltplassTilsagn.id).status shouldBe TilsagnStatus.RETURNERT
        }
    }

    test("godkjenn tilsagn for gruppetiltak avvises når ansatt mangler beslutterrolle") {
        database.api.transaction {
            setTilsagnStatus(tilsagn, TilsagnStatus.TIL_GODKJENNING)
        }

        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(NavAnsattFixture.FetterAnton, setOf(generellRolle))
            val response = client.post("/api/tiltaksadministrasjon/tilsagn/${tilsagn.id}/godkjenn") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
            }

            response.status shouldBe HttpStatusCode.Forbidden
            val problem = response.body<JsonObject>()
            problem["type"]?.jsonPrimitive?.content shouldBe "mangler-tilgang"
            problem["title"]?.jsonPrimitive?.content shouldBe "Du mangler kontorspesifikk tilgang til tilsagnet"
            problem["status"]?.jsonPrimitive?.content shouldBe "403"
            problem["missingRoles"]?.jsonArray
                ?.map { it.jsonPrimitive.content }
                ?.toSet() shouldBe setOf(Rolle.OKONOMI_BESLUTTER_GRUPPETILTAK.visningsnavn)
        }

        database.api.session {
            queries.tilsagn.getOrError(tilsagn.id).status shouldBe TilsagnStatus.TIL_GODKJENNING
        }
    }

    test("godkjenn tilsagn for enkeltplass avvises når ansatt mangler beslutterrolle") {
        database.api.transaction {
            queries.tilsagn.upsert(enkeltplassTilsagn)
            setTilsagnStatus(enkeltplassTilsagn, TilsagnStatus.TIL_GODKJENNING)
        }

        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(NavAnsattFixture.FetterAnton, setOf(generellRolle))
            val response = client.post("/api/tiltaksadministrasjon/tilsagn/${enkeltplassTilsagn.id}/godkjenn") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
            }

            response.status shouldBe HttpStatusCode.Forbidden
            val problem = response.body<JsonObject>()
            problem["type"]?.jsonPrimitive?.content shouldBe "mangler-tilgang"
            problem["title"]?.jsonPrimitive?.content shouldBe "Du mangler kontorspesifikk tilgang til tilsagnet"
            problem["status"]?.jsonPrimitive?.content shouldBe "403"
            problem["missingRoles"]?.jsonArray
                ?.map { it.jsonPrimitive.content }
                ?.toSet() shouldBe setOf(Rolle.OKONOMI_BESLUTTER_ENKELTPLASS.visningsnavn)
        }

        database.api.session {
            queries.tilsagn.getOrError(enkeltplassTilsagn.id).status shouldBe TilsagnStatus.TIL_GODKJENNING
        }
    }
})
