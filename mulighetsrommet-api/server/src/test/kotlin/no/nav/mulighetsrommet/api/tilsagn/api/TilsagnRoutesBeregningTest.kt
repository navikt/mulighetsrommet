package no.nav.mulighetsrommet.api.tilsagn.api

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
import no.nav.mulighetsrommet.api.domain.testing.fixture.AvtaleFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.DeltakerFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavAnsattFixture
import no.nav.mulighetsrommet.api.fixtures.MulighetsrommetTestDomain
import no.nav.mulighetsrommet.api.fixtures.TilsagnFixtures
import no.nav.mulighetsrommet.api.getAnsattClaims
import no.nav.mulighetsrommet.api.mockPdlEmptyResult
import no.nav.mulighetsrommet.api.mockTilgangsmaskinenForbidden
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures
import no.nav.mulighetsrommet.api.tilsagn.model.BeregnTilsagnRequest
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnDefaultsRequest
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnDeltakerRequest
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnRequest
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnType
import no.nav.mulighetsrommet.api.withTestApplication
import no.nav.mulighetsrommet.database.kotest.extensions.ApiDatabaseTestListener
import no.nav.mulighetsrommet.ktor.createMockEngine
import no.nav.mulighetsrommet.model.NavEnhetNummer
import no.nav.mulighetsrommet.model.ProblemDetail
import no.nav.security.mock.oauth2.MockOAuth2Server
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

class TilsagnRoutesBeregningTest : FunSpec({
    val database = extension(ApiDatabaseTestListener())
    val oauth = MockOAuth2Server()

    beforeSpec { oauth.start() }
    afterSpec { oauth.shutdown() }

    val generellRolle = EntraGroupNavAnsattRolleMapping(UUID.randomUUID(), Rolle.TILTAKADMINISTRASJON_GENERELL)
    val saksbehandlerEnkeltplassRolle = EntraGroupNavAnsattRolleMapping(UUID.randomUUID(), Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS)
    val saksbehandlerGruppetiltakRolle = EntraGroupNavAnsattRolleMapping(UUID.randomUUID(), Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK)
    val ansatt = NavAnsattFixture.DonaldDuck
    val tilsagn = TilsagnFixtures.Tilsagn1
    val deltaker = DeltakerFixtures.createDeltaker(
        id = UUID.fromString("10000000-0000-0000-0000-000000000001"),
        gjennomforingId = GjennomforingDboFixtures.AFT1.id,
        startDato = LocalDate.of(2025, 1, 1),
        sluttDato = LocalDate.of(2025, 3, 31),
        endretTidspunkt = Instant.parse("2025-01-01T00:00:00Z"),
    )
    val domain = MulighetsrommetTestDomain(
        ansatte = listOf(ansatt),
        avtaler = listOf(AvtaleFixtures.AFT),
        gjennomforinger = listOf(GjennomforingDboFixtures.AFT1, GjennomforingDboFixtures.EnkelAmo),
        tilsagn = listOf(tilsagn),
        deltakere = listOf(deltaker),
    )

    beforeEach { domain.initialize(database.api) }
    afterEach { database.truncateAll() }

    fun appConfig(avvistGrunn: String) = ApplicationConfigTest.copy(
        auth = createAuthConfig(oauth, roles = setOf(generellRolle, saksbehandlerEnkeltplassRolle, saksbehandlerGruppetiltakRolle)),
        engine = createMockEngine {
            mockPdlEmptyResult()
            mockTilgangsmaskinenForbidden(avvistGrunn)
        },
    )

    test("standardverdier avvises for manuelt opplæringstilskudd") {
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerEnkeltplassRolle))
            val request = TilsagnDefaultsRequest(
                gjennomforingId = GjennomforingDboFixtures.EnkelAmo.id,
                type = TilsagnType.TILSKUDD_TIL_OPPLAERING,
            )
            val response = client.post("/api/tiltaksadministrasjon/tilsagn/defaults") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
                contentType(ContentType.Application.Json)
                setBody(request)
            }

            response.status shouldBe HttpStatusCode.BadRequest
            response.body<ProblemDetail>().detail shouldBe "Tilskudd til opplæring kan ikke opprettes manuelt"
        }
    }

    test("standardverdier for annen avtalt pris returnerer innholdet til valgt deltaker") {
        val gjennomforing = GjennomforingDboFixtures.GruppeAmo1
        val deltakerMedInnhold = DeltakerFixtures.createDeltaker(
            id = UUID.fromString("20000000-0000-0000-0000-000000000001"),
            gjennomforingId = gjennomforing.id,
            startDato = LocalDate.of(2025, 1, 1),
            sluttDato = LocalDate.of(2025, 3, 31),
            endretTidspunkt = Instant.parse("2025-01-01T00:00:00Z"),
            innhold = "Viktig innhold",
        )
        MulighetsrommetTestDomain(
            avtaler = listOf(AvtaleFixtures.gruppeAmo),
            gjennomforinger = listOf(gjennomforing),
            deltakere = listOf(deltakerMedInnhold),
        ).initialize(database.api)

        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerGruppetiltakRolle))
            val request = TilsagnDefaultsRequest(
                gjennomforingId = gjennomforing.id,
                type = TilsagnType.TILSAGN,
                periodeStart = "2025-01-01",
                periodeSlutt = "2025-03-31",
                deltaker = deltakerMedInnhold.id,
            )
            val response = client.post("/api/tiltaksadministrasjon/tilsagn/defaults") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
                contentType(ContentType.Application.Json)
                setBody(request)
            }

            response.status shouldBe HttpStatusCode.OK
            response.body<TilsagnRequest>().apply {
                periodeStart shouldBe "2025-01-01"
                periodeSlutt shouldBe "2025-03-31"
                kostnadssted shouldBe NavEnhetNummer("0400")
                deltakere shouldBe listOf(
                    TilsagnDeltakerRequest(deltakerId = deltakerMedInnhold.id, innholdAnnet = "Viktig innhold"),
                )
            }
        }
    }

    test("standardverdier for annen avtalt pris returnerer null som innhold for valgt deltaker uten innhold") {
        val gjennomforing = GjennomforingDboFixtures.GruppeAmo1
        val deltakerUtenInnhold = DeltakerFixtures.createDeltaker(
            id = UUID.fromString("20000000-0000-0000-0000-000000000002"),
            gjennomforingId = gjennomforing.id,
            startDato = LocalDate.of(2025, 1, 1),
            sluttDato = LocalDate.of(2025, 3, 31),
            endretTidspunkt = Instant.parse("2025-01-01T00:00:00Z"),
        )
        MulighetsrommetTestDomain(
            avtaler = listOf(AvtaleFixtures.gruppeAmo),
            gjennomforinger = listOf(gjennomforing),
            deltakere = listOf(deltakerUtenInnhold),
        ).initialize(database.api)

        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerGruppetiltakRolle))
            val request = TilsagnDefaultsRequest(
                gjennomforingId = gjennomforing.id,
                type = TilsagnType.TILSAGN,
                periodeStart = "2025-01-01",
                periodeSlutt = "2025-03-31",
                deltaker = deltakerUtenInnhold.id,
            )
            val response = client.post("/api/tiltaksadministrasjon/tilsagn/defaults") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
                contentType(ContentType.Application.Json)
                setBody(request)
            }

            response.status shouldBe HttpStatusCode.OK
            response.body<TilsagnRequest>().apply {
                periodeStart shouldBe "2025-01-01"
                periodeSlutt shouldBe "2025-03-31"
                kostnadssted shouldBe NavEnhetNummer("0400")
                deltakere shouldBe listOf(
                    TilsagnDeltakerRequest(deltakerId = deltakerUtenInnhold.id, innholdAnnet = null),
                )
            }
        }
    }

    test("standardverdier for annen avtalt pris returnerer tom deltakerliste uten deltaker") {
        val gjennomforing = GjennomforingDboFixtures.GruppeAmo1
        MulighetsrommetTestDomain(
            avtaler = listOf(AvtaleFixtures.gruppeAmo),
            gjennomforinger = listOf(gjennomforing),
        ).initialize(database.api)

        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerGruppetiltakRolle))
            val request = TilsagnDefaultsRequest(
                gjennomforingId = gjennomforing.id,
                type = TilsagnType.TILSAGN,
                periodeStart = "2025-01-01",
                periodeSlutt = "2025-03-31",
            )
            val response = client.post("/api/tiltaksadministrasjon/tilsagn/defaults") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
                contentType(ContentType.Application.Json)
                setBody(request)
            }

            response.status shouldBe HttpStatusCode.OK
            response.body<TilsagnRequest>().apply {
                periodeStart shouldBe "2025-01-01"
                periodeSlutt shouldBe "2025-03-31"
                kostnadssted shouldBe NavEnhetNummer("0400")
                deltakere shouldBe emptyList()
            }
        }
    }

    test("standardverdier avvises for ukjent deltaker") {
        val ukjentDeltakerId = UUID.fromString("30000000-0000-0000-0000-000000000001")
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerEnkeltplassRolle))
            val request = TilsagnDefaultsRequest(
                gjennomforingId = GjennomforingDboFixtures.EnkelAmo.id,
                type = TilsagnType.TILSAGN,
                deltaker = ukjentDeltakerId,
            )
            val response = client.post("/api/tiltaksadministrasjon/tilsagn/defaults") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
                contentType(ContentType.Application.Json)
                setBody(request)
            }

            response.status shouldBe HttpStatusCode.BadRequest
            response.body<ProblemDetail>().detail shouldBe "Ugyldig deltaker=$ukjentDeltakerId"
        }
    }

    test("standardverdier avvises for deltaker fra en annen gjennomføring") {
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerEnkeltplassRolle))
            val request = TilsagnDefaultsRequest(
                gjennomforingId = GjennomforingDboFixtures.EnkelAmo.id,
                type = TilsagnType.TILSAGN,
                deltaker = deltaker.id,
            )
            val response = client.post("/api/tiltaksadministrasjon/tilsagn/defaults") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
                contentType(ContentType.Application.Json)
                setBody(request)
            }

            response.status shouldBe HttpStatusCode.BadRequest
            response.body<ProblemDetail>().detail shouldBe "Ugyldig deltaker=${deltaker.id}"
        }
    }

    test("standardverdier for tilsagn avvises når ansatt mangler saksbehandlerrolle") {
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle))
            val response = client.get("/api/tiltaksadministrasjon/tilsagn/${tilsagn.id}/defaults") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
            }

            response.status shouldBe HttpStatusCode.Forbidden
            val problem = response.body<JsonObject>()
            problem["type"]?.jsonPrimitive?.content shouldBe "mangler-tilgang"
            problem["title"]?.jsonPrimitive?.content shouldBe "Mangler tilgang til ressurs"
            problem["status"]?.jsonPrimitive?.content shouldBe "403"
            problem["missingRoles"]?.jsonArray
                ?.map { it.jsonPrimitive.content }
                ?.toSet() shouldBe setOf(
                Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK.visningsnavn,
                Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS.visningsnavn,
            )
        }
    }

    test("valgbare-deltakere avvises når ansatt mangler saksbehandlerrolle") {
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle))
            val response = client.post("/api/tiltaksadministrasjon/tilsagn/valgbare-deltakere") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
                contentType(ContentType.Application.Json)
                setBody(TilsagnDeltakereRequest(gjennomforingId = GjennomforingDboFixtures.AFT1.id))
            }

            response.status shouldBe HttpStatusCode.Forbidden
            val problem = response.body<JsonObject>()
            problem["type"]?.jsonPrimitive?.content shouldBe "mangler-tilgang"
            problem["title"]?.jsonPrimitive?.content shouldBe "Mangler tilgang til ressurs"
            problem["status"]?.jsonPrimitive?.content shouldBe "403"
            problem["missingRoles"]?.jsonArray
                ?.map { it.jsonPrimitive.content }
                ?.toSet() shouldBe setOf(
                Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK.visningsnavn,
                Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS.visningsnavn,
            )
        }
    }

    test("beregn avvises når ansatt mangler saksbehandlerrolle") {
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle))
            val response = client.post("/api/tiltaksadministrasjon/tilsagn/beregn") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
                contentType(ContentType.Application.Json)
                setBody(
                    BeregnTilsagnRequest(
                        gjennomforingId = GjennomforingDboFixtures.AFT1.id,
                        beregning = TilsagnFixtures.TilsagnRequest1.beregning,
                    ),
                )
            }

            response.status shouldBe HttpStatusCode.Forbidden
            val problem = response.body<JsonObject>()
            problem["type"]?.jsonPrimitive?.content shouldBe "mangler-tilgang"
            problem["title"]?.jsonPrimitive?.content shouldBe "Mangler tilgang til ressurs"
            problem["status"]?.jsonPrimitive?.content shouldBe "403"
            problem["missingRoles"]?.jsonArray
                ?.map { it.jsonPrimitive.content }
                ?.toSet() shouldBe setOf(
                Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK.visningsnavn,
                Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS.visningsnavn,
            )
        }
    }
})
