package no.nav.mulighetsrommet.api.tilsagn.api

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.should
import io.kotest.matchers.shouldBe
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import no.nav.mulighetsrommet.admin.navansatt.EntraGroupNavAnsattRolleMapping
import no.nav.mulighetsrommet.api.ApplicationConfigTest
import no.nav.mulighetsrommet.api.clients.pdl.PdlGradering
import no.nav.mulighetsrommet.api.createAuthConfig
import no.nav.mulighetsrommet.api.domain.navansatt.Rolle
import no.nav.mulighetsrommet.api.domain.testing.fixture.AvtaleFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.DeltakerFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavAnsattFixture
import no.nav.mulighetsrommet.api.fixtures.MulighetsrommetTestDomain
import no.nav.mulighetsrommet.api.fixtures.TilsagnFixtures
import no.nav.mulighetsrommet.api.fixtures.setTilsagnStatus
import no.nav.mulighetsrommet.api.getAnsattClaims
import no.nav.mulighetsrommet.api.mockAmtDeltakerPersonalia
import no.nav.mulighetsrommet.api.mockPdlEmptyResult
import no.nav.mulighetsrommet.api.mockTilgangsmaskinenForbidden
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures
import no.nav.mulighetsrommet.api.tilsagn.db.TilsagnDbo
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnStatus
import no.nav.mulighetsrommet.api.withTestApplication
import no.nav.mulighetsrommet.database.kotest.extensions.ApiDatabaseTestListener
import no.nav.mulighetsrommet.ktor.createMockEngine
import no.nav.security.mock.oauth2.MockOAuth2Server
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

class TilsagnRoutesGetTest : FunSpec({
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
    val deltaker = DeltakerFixtures.createDeltaker(
        gjennomforingId = GjennomforingDboFixtures.AFT1.id,
        startDato = LocalDate.of(2025, 1, 1),
        sluttDato = LocalDate.of(2025, 3, 31),
        endretTidspunkt = Instant.parse("2025-01-01T00:00:00Z"),
    )
    val tilsagn = TilsagnFixtures.Tilsagn1.copy(
        deltakere = listOf(
            TilsagnDbo.Deltaker(
                deltakerId = deltaker.id,
                innholdAnnet = "Viktig innhold",
            ),
        ),
    )
    val enkeltplassTilsagn = TilsagnFixtures.createTilsagn(
        gjennomforingId = GjennomforingDboFixtures.EnkelAmo.id,
        lopenummer = 3,
    )
    val domain = MulighetsrommetTestDomain(
        ansatte = listOf(ansatt, NavAnsattFixture.FetterAnton),
        avtaler = listOf(AvtaleFixtures.AFT),
        gjennomforinger = listOf(GjennomforingDboFixtures.AFT1, GjennomforingDboFixtures.EnkelAmo),
        tilsagn = listOf(tilsagn),
        deltakere = listOf(deltaker),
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
            mockAmtDeltakerPersonalia(gradering = PdlGradering.UGRADERT)
            mockTilgangsmaskinenForbidden(avvistGrunn)
        },
    )

    test("getTilsagn gir tilgang til gruppetiltak med OKONOMI_LES") {
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, okonomiLesRolle))
            val response = client.get("/api/tiltaksadministrasjon/tilsagn/${tilsagn.id}") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
            }

            response.status shouldBe HttpStatusCode.OK
            response.body<TilsagnDetaljerDto>().tilsagn.id shouldBe tilsagn.id
        }
    }

    test("getTilsagn gir tilgang til gruppetiltak med OKONOMI_SAKSBEHANDLER_GRUPPETILTAK") {
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerGruppetiltakRolle))
            val response = client.get("/api/tiltaksadministrasjon/tilsagn/${tilsagn.id}") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
            }

            response.status shouldBe HttpStatusCode.OK
            response.body<TilsagnDetaljerDto>().tilsagn.id shouldBe tilsagn.id
        }
    }

    test("getTilsagn gir tilgang til gruppetiltak med OKONOMI_BESLUTTER_GRUPPETILTAK") {
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, beslutterGruppetiltakRolle))
            val response = client.get("/api/tiltaksadministrasjon/tilsagn/${tilsagn.id}") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
            }

            response.status shouldBe HttpStatusCode.OK
            response.body<TilsagnDetaljerDto>().tilsagn.id shouldBe tilsagn.id
        }
    }

    test("getTilsagn gir tilgang til enkeltplass med OKONOMI_LES") {
        database.api.transaction {
            queries.tilsagn.upsert(enkeltplassTilsagn)
            setTilsagnStatus(enkeltplassTilsagn, TilsagnStatus.GODKJENT)
        }
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, okonomiLesRolle))
            val response = client.get("/api/tiltaksadministrasjon/tilsagn/${enkeltplassTilsagn.id}") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
            }

            response.status shouldBe HttpStatusCode.OK
            response.body<TilsagnDetaljerDto>().tilsagn.id shouldBe enkeltplassTilsagn.id
        }
    }

    test("getTilsagn gir tilgang til enkeltplass med OKONOMI_SAKSBEHANDLER_ENKELTPLASS") {
        database.api.transaction {
            queries.tilsagn.upsert(enkeltplassTilsagn)
            setTilsagnStatus(enkeltplassTilsagn, TilsagnStatus.GODKJENT)
        }
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerEnkeltplassRolle))
            val response = client.get("/api/tiltaksadministrasjon/tilsagn/${enkeltplassTilsagn.id}") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
            }

            response.status shouldBe HttpStatusCode.OK
            response.body<TilsagnDetaljerDto>().tilsagn.id shouldBe enkeltplassTilsagn.id
        }
    }

    test("getTilsagn gir tilgang til enkeltplass med OKONOMI_BESLUTTER_ENKELTPLASS") {
        database.api.transaction {
            queries.tilsagn.upsert(enkeltplassTilsagn)
            setTilsagnStatus(enkeltplassTilsagn, TilsagnStatus.GODKJENT)
        }
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, beslutterEnkeltplassRolle))
            val response = client.get("/api/tiltaksadministrasjon/tilsagn/${enkeltplassTilsagn.id}") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
            }

            response.status shouldBe HttpStatusCode.OK
            response.body<TilsagnDetaljerDto>().tilsagn.id shouldBe enkeltplassTilsagn.id
        }
    }

    test("getTilsagn returnerer tilgangsproblem for gruppetiltak uten økonomirolle") {
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle))
            val response = client.get("/api/tiltaksadministrasjon/tilsagn/${tilsagn.id}") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
            }

            response.status shouldBe HttpStatusCode.Forbidden
            val problem = response.body<JsonObject>()
            problem["type"]?.jsonPrimitive?.content shouldBe "mangler-tilgang"
            problem["title"]?.jsonPrimitive?.content shouldBe "Du mangler lesetilgang til tilsagnet"
            problem["status"]?.jsonPrimitive?.content shouldBe "403"
            problem["missingRoles"]?.jsonArray
                ?.map { it.jsonPrimitive.content }
                ?.toSet() shouldBe setOf(
                Rolle.OKONOMI_LES.visningsnavn,
                Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK.visningsnavn,
                Rolle.OKONOMI_BESLUTTER_GRUPPETILTAK.visningsnavn,
                Rolle.OKONOMI_ATTESTANT_GRUPPETILTAK.visningsnavn,
            )
        }
    }

    test("getTilsagn returnerer tilgangsproblem for gruppetiltak med saksbehandlerrolle for enkeltplass") {
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerEnkeltplassRolle))
            val response = client.get("/api/tiltaksadministrasjon/tilsagn/${tilsagn.id}") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
            }

            response.status shouldBe HttpStatusCode.Forbidden
            val problem = response.body<JsonObject>()
            problem["type"]?.jsonPrimitive?.content shouldBe "mangler-tilgang"
            problem["title"]?.jsonPrimitive?.content shouldBe "Du mangler lesetilgang til tilsagnet"
            problem["status"]?.jsonPrimitive?.content shouldBe "403"
            problem["missingRoles"]?.jsonArray
                ?.map { it.jsonPrimitive.content }
                ?.toSet() shouldBe setOf(
                Rolle.OKONOMI_LES.visningsnavn,
                Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK.visningsnavn,
                Rolle.OKONOMI_BESLUTTER_GRUPPETILTAK.visningsnavn,
                Rolle.OKONOMI_ATTESTANT_GRUPPETILTAK.visningsnavn,
            )
        }
    }

    test("getTilsagn returnerer tilgangsproblem for gruppetiltak med beslutterrolle for enkeltplass") {
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, beslutterEnkeltplassRolle))
            val response = client.get("/api/tiltaksadministrasjon/tilsagn/${tilsagn.id}") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
            }

            response.status shouldBe HttpStatusCode.Forbidden
            val problem = response.body<JsonObject>()
            problem["type"]?.jsonPrimitive?.content shouldBe "mangler-tilgang"
            problem["title"]?.jsonPrimitive?.content shouldBe "Du mangler lesetilgang til tilsagnet"
            problem["status"]?.jsonPrimitive?.content shouldBe "403"
            problem["missingRoles"]?.jsonArray
                ?.map { it.jsonPrimitive.content }
                ?.toSet() shouldBe setOf(
                Rolle.OKONOMI_LES.visningsnavn,
                Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK.visningsnavn,
                Rolle.OKONOMI_BESLUTTER_GRUPPETILTAK.visningsnavn,
                Rolle.OKONOMI_ATTESTANT_GRUPPETILTAK.visningsnavn,
            )
        }
    }

    test("getTilsagn returnerer tilgangsproblem for enkeltplass uten økonomirolle") {
        database.api.transaction {
            queries.tilsagn.upsert(enkeltplassTilsagn)
            setTilsagnStatus(enkeltplassTilsagn, TilsagnStatus.GODKJENT)
        }
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle))
            val response = client.get("/api/tiltaksadministrasjon/tilsagn/${enkeltplassTilsagn.id}") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
            }

            response.status shouldBe HttpStatusCode.Forbidden
            val problem = response.body<JsonObject>()
            problem["type"]?.jsonPrimitive?.content shouldBe "mangler-tilgang"
            problem["title"]?.jsonPrimitive?.content shouldBe "Du mangler lesetilgang til tilsagnet"
            problem["status"]?.jsonPrimitive?.content shouldBe "403"
            problem["missingRoles"]?.jsonArray
                ?.map { it.jsonPrimitive.content }
                ?.toSet() shouldBe setOf(
                Rolle.OKONOMI_LES.visningsnavn,
                Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS.visningsnavn,
                Rolle.OKONOMI_BESLUTTER_ENKELTPLASS.visningsnavn,
            )
        }
    }

    test("getTilsagn returnerer tilgangsproblem for enkeltplass med saksbehandlerrolle for gruppetiltak") {
        database.api.transaction {
            queries.tilsagn.upsert(enkeltplassTilsagn)
            setTilsagnStatus(enkeltplassTilsagn, TilsagnStatus.GODKJENT)
        }
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerGruppetiltakRolle))
            val response = client.get("/api/tiltaksadministrasjon/tilsagn/${enkeltplassTilsagn.id}") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
            }

            response.status shouldBe HttpStatusCode.Forbidden
            val problem = response.body<JsonObject>()
            problem["type"]?.jsonPrimitive?.content shouldBe "mangler-tilgang"
            problem["title"]?.jsonPrimitive?.content shouldBe "Du mangler lesetilgang til tilsagnet"
            problem["status"]?.jsonPrimitive?.content shouldBe "403"
            problem["missingRoles"]?.jsonArray
                ?.map { it.jsonPrimitive.content }
                ?.toSet() shouldBe setOf(
                Rolle.OKONOMI_LES.visningsnavn,
                Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS.visningsnavn,
                Rolle.OKONOMI_BESLUTTER_ENKELTPLASS.visningsnavn,
            )
        }
    }

    test("getTilsagn returnerer tilgangsproblem for enkeltplass med beslutterrolle for gruppetiltak") {
        database.api.transaction {
            queries.tilsagn.upsert(enkeltplassTilsagn)
            setTilsagnStatus(enkeltplassTilsagn, TilsagnStatus.GODKJENT)
        }
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, beslutterGruppetiltakRolle))
            val response = client.get("/api/tiltaksadministrasjon/tilsagn/${enkeltplassTilsagn.id}") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
            }

            response.status shouldBe HttpStatusCode.Forbidden
            val problem = response.body<JsonObject>()
            problem["type"]?.jsonPrimitive?.content shouldBe "mangler-tilgang"
            problem["title"]?.jsonPrimitive?.content shouldBe "Du mangler lesetilgang til tilsagnet"
            problem["status"]?.jsonPrimitive?.content shouldBe "403"
            problem["missingRoles"]?.jsonArray
                ?.map { it.jsonPrimitive.content }
                ?.toSet() shouldBe setOf(
                Rolle.OKONOMI_LES.visningsnavn,
                Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS.visningsnavn,
                Rolle.OKONOMI_BESLUTTER_ENKELTPLASS.visningsnavn,
            )
        }
    }

    test("personalia blir skjermet i TilsagnDeltakerDto når man ikke har tilgang") {
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val navAnsattClaims = getAnsattClaims(ansatt, setOf(okonomiLesRolle, generellRolle))

            val response = client.get("/api/tiltaksadministrasjon/tilsagn/${tilsagn.id}") {
                bearerAuth(oauth.issueToken(claims = navAnsattClaims).serialize())
            }

            response.status shouldBe HttpStatusCode.OK
            val body = response.body<TilsagnDetaljerDto>()
            body.deltakere.first { it.deltakerId == deltaker.id } should {
                it.norskIdent.shouldBeNull()
                it.navn shouldBe "Skjermet"
                it.innholdAnnet.shouldNotBeNull()
            }
        }
    }

    test("personalia viser 'Adressebeskyttet' i TilsagnDeltakerDto ved AVVIST_FORTROLIG_ADRESSE") {
        withTestApplication(appConfig("AVVIST_FORTROLIG_ADRESSE")) {
            val navAnsattClaims = getAnsattClaims(ansatt, setOf(okonomiLesRolle, generellRolle))

            val response = client.get("/api/tiltaksadministrasjon/tilsagn/${tilsagn.id}") {
                bearerAuth(oauth.issueToken(claims = navAnsattClaims).serialize())
            }

            response.status shouldBe HttpStatusCode.OK

            val body = response.body<TilsagnDetaljerDto>()
            body.deltakere.first { it.deltakerId == deltaker.id } should {
                it.norskIdent.shouldBeNull()
                it.navn shouldBe "Adressebeskyttet"
            }
        }
    }
})
