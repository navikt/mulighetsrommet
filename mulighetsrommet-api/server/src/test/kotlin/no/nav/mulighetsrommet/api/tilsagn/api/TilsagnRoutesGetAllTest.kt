package no.nav.mulighetsrommet.api.tilsagn.api

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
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
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnStatus
import no.nav.mulighetsrommet.api.withTestApplication
import no.nav.mulighetsrommet.database.kotest.extensions.ApiDatabaseTestListener
import no.nav.mulighetsrommet.ktor.createMockEngine
import no.nav.mulighetsrommet.model.DataElement
import no.nav.security.mock.oauth2.MockOAuth2Server
import java.util.UUID

class TilsagnRoutesGetAllTest : FunSpec({
    val database = extension(ApiDatabaseTestListener())
    val oauth = MockOAuth2Server()

    beforeSpec { oauth.start() }
    afterSpec { oauth.shutdown() }

    val generellRolle = EntraGroupNavAnsattRolleMapping(UUID.randomUUID(), Rolle.TILTAKADMINISTRASJON_GENERELL)
    val okonomiLesRolle = EntraGroupNavAnsattRolleMapping(UUID.randomUUID(), Rolle.OKONOMI_LES)
    val ansatt = NavAnsattFixture.DonaldDuck
    val tilsagn = TilsagnFixtures.Tilsagn1
    val domain = MulighetsrommetTestDomain(
        ansatte = listOf(ansatt),
        avtaler = listOf(AvtaleFixtures.AFT),
        gjennomforinger = listOf(GjennomforingDboFixtures.AFT1),
        tilsagn = listOf(tilsagn),
    ) {
        setTilsagnStatus(tilsagn, TilsagnStatus.GODKJENT)
    }

    beforeEach { domain.initialize(database.api) }
    afterEach { database.truncateAll() }

    fun appConfig(avvistGrunn: String) = ApplicationConfigTest.copy(
        auth = createAuthConfig(oauth, roles = setOf(okonomiLesRolle, generellRolle)),
        engine = createMockEngine {
            mockPdlEmptyResult()
            mockTilgangsmaskinenForbidden(avvistGrunn)
        },
    )

    test("filtrer tilsagn på kostnadssteder sammen med eksisterende filtre") {
        database.api.session {
            queries.tilsagn.upsert(
                TilsagnFixtures.Tilsagn2.copy(kostnadssted = no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures.Gjovik.enhetsnummer),
            )
        }

        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val navAnsattClaims = getAnsattClaims(ansatt, setOf(okonomiLesRolle, generellRolle))
            val token = oauth.issueToken(claims = navAnsattClaims).serialize()

            val cases = listOf(
                "" to listOf("A-2025/1-1", "A-2025/1-2"),
                "kostnadssteder=0400" to listOf("A-2025/1-1"),
                "kostnadssteder=0502" to listOf("A-2025/1-2"),
                "kostnadssteder=0400&kostnadssteder=0502" to listOf("A-2025/1-1", "A-2025/1-2"),
                "kostnadssteder=0400&kostnadssteder=0400" to listOf("A-2025/1-1"),
                "kostnadssteder=9999" to emptyList(),
                "kostnadssteder=0400&statuser=GODKJENT&gjennomforingId=${GjennomforingDboFixtures.AFT1.id}" to listOf("A-2025/1-1"),
                "kostnadssteder=0502&statuser=GODKJENT" to emptyList(),
                "kostnadssteder=0400&gjennomforingId=${UUID.fromString("00000000-0000-0000-0000-000000000000")}" to emptyList(),
            )

            cases.forEach { (query, expected) ->
                val response = client.get("/api/tiltaksadministrasjon/tilsagn?$query") {
                    bearerAuth(token)
                }
                response.status shouldBe HttpStatusCode.OK
                val body = response.body<PaginatedDataDrivenTableResponse>()
                body.pagination.totalCount shouldBe expected.size
                body.table.rows.map { it.cells["bestillingsnummer"] }.toSet() shouldBe expected.map { DataElement.text(it) }.toSet()
            }

            val invalidResponse = client.get("/api/tiltaksadministrasjon/tilsagn?kostnadssteder=invalid") {
                bearerAuth(token)
            }
            invalidResponse.status shouldBe HttpStatusCode.BadRequest
        }
    }
})
