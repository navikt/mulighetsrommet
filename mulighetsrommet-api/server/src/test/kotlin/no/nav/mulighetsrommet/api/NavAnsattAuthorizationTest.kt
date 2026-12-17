package no.nav.mulighetsrommet.api

import io.kotest.core.spec.style.FunSpec
import io.kotest.data.forAll
import io.kotest.data.row
import io.kotest.matchers.shouldBe
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import no.nav.mulighetsrommet.admin.navansatt.EntraGroupNavAnsattRolleMapping
import no.nav.mulighetsrommet.api.domain.navansatt.Rolle
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavAnsattFixture
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures
import no.nav.mulighetsrommet.api.fixtures.MulighetsrommetTestDomain
import no.nav.mulighetsrommet.api.navansatt.ktor.authorize
import no.nav.mulighetsrommet.api.plugins.AuthProvider
import no.nav.mulighetsrommet.api.plugins.authenticate
import no.nav.mulighetsrommet.database.kotest.extensions.ApiDatabaseTestListener
import no.nav.security.mock.oauth2.MockOAuth2Server
import java.util.UUID

class NavAnsattAuthorizationTest : FunSpec({
    val database = extension(ApiDatabaseTestListener())

    val oauth = MockOAuth2Server()

    val domain = MulighetsrommetTestDomain(
        ansatte = listOf(NavAnsattFixture.DonaldDuck),
        norgEnheter = listOf(NavEnhetFixtures.Innlandet),
        arrangorer = listOf(),
    )

    beforeSpec {
        oauth.start()
        domain.initialize(database.api)
    }

    afterSpec {
        oauth.shutdown()
    }

    val teamMulighetsrommet = EntraGroupNavAnsattRolleMapping(
        UUID.randomUUID(),
        Rolle.TEAM_MULIGHETSROMMET,
    )
    val generell = EntraGroupNavAnsattRolleMapping(
        UUID.randomUUID(),
        Rolle.TILTAKADMINISTRASJON_GENERELL,
    )
    val saksbehandlerGruppetiltak = EntraGroupNavAnsattRolleMapping(
        UUID.randomUUID(),
        Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK,
    )
    val attestantGruppetiltak = EntraGroupNavAnsattRolleMapping(
        UUID.randomUUID(),
        Rolle.OKONOMI_ATTESTANT_GRUPPETILTAK,
    )

    test("user needs the correct role to access route for authorized role") {
        val config = ApplicationConfigTest.copy(
            auth = createAuthConfig(oauth, roles = setOf(teamMulighetsrommet, generell)),
        )

        withTestApplication(config, additionalConfiguration = {
            routing {
                authenticate(AuthProvider.NAV_ANSATT_WITH_ROLES) {
                    authorize(Rolle.TEAM_MULIGHETSROMMET) {
                        get("route") { call.respond(HttpStatusCode.OK) }
                    }
                }
            }
        }) {
            forAll(
                row(setOf(), HttpStatusCode.Unauthorized),
                row(setOf(generell), HttpStatusCode.Forbidden),
                row(setOf(teamMulighetsrommet), HttpStatusCode.OK),
            ) { roles, responseStatusCode ->
                val request = oauth.createRequestWithAnsattClaims(NavAnsattFixture.DonaldDuck, roles)
                client.get("/route", request).status shouldBe responseStatusCode
            }
        }
    }

    test("user needs all roles to access route with multiple authorized roles") {
        val config = ApplicationConfigTest.copy(
            auth = createAuthConfig(oauth, roles = setOf(teamMulighetsrommet, generell)),
        )

        withTestApplication(config, additionalConfiguration = {
            routing {
                authenticate(AuthProvider.NAV_ANSATT_WITH_ROLES) {
                    authorize(allOf = setOf(Rolle.TILTAKADMINISTRASJON_GENERELL, Rolle.TEAM_MULIGHETSROMMET)) {
                        get("multiple") { call.respond(HttpStatusCode.OK) }
                    }
                }
            }
        }) {
            forAll(
                row(setOf(teamMulighetsrommet), HttpStatusCode.Forbidden),
                row(setOf(teamMulighetsrommet, generell), HttpStatusCode.OK),
            ) { roles, responseStatusCode ->
                val request = oauth.createRequestWithAnsattClaims(NavAnsattFixture.DonaldDuck, roles)
                client.get("/multiple", request).status shouldBe responseStatusCode
            }
        }
    }

    test("user needs at least one of roles to access route with multiple authorized roles") {
        val config = ApplicationConfigTest.copy(
            auth = createAuthConfig(oauth, roles = setOf(teamMulighetsrommet, generell, saksbehandlerGruppetiltak)),
        )

        withTestApplication(config, additionalConfiguration = {
            routing {
                authenticate(AuthProvider.NAV_ANSATT_WITH_ROLES) {
                    authorize(anyOf = setOf(Rolle.TILTAKADMINISTRASJON_GENERELL, Rolle.TEAM_MULIGHETSROMMET)) {
                        get("multiple") { call.respond(HttpStatusCode.OK) }
                    }
                }
            }
        }) {
            forAll(
                row(setOf(teamMulighetsrommet), HttpStatusCode.OK),
                row(setOf(teamMulighetsrommet, generell), HttpStatusCode.OK),
                row(setOf(generell), HttpStatusCode.OK),
                row(setOf(saksbehandlerGruppetiltak), HttpStatusCode.Forbidden),
            ) { roles, responseStatusCode ->
                val request = oauth.createRequestWithAnsattClaims(NavAnsattFixture.DonaldDuck, roles)
                client.get("/multiple", request).status shouldBe responseStatusCode
            }
        }
    }

    test("user needs all roles to access route with nested authorization blocks") {
        val config = ApplicationConfigTest.copy(
            auth = createAuthConfig(oauth, roles = setOf(teamMulighetsrommet, generell, saksbehandlerGruppetiltak)),
        )

        withTestApplication(config, additionalConfiguration = {
            routing {
                authenticate(AuthProvider.NAV_ANSATT_WITH_ROLES) {
                    authorize(Rolle.TEAM_MULIGHETSROMMET) {
                        authorize(Rolle.TILTAKADMINISTRASJON_GENERELL) {
                            route("very") {
                                route("nested") {
                                    authorize(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK) {
                                        get("route") { call.respond(HttpStatusCode.OK) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }) {
            forAll(
                row(setOf(teamMulighetsrommet), HttpStatusCode.Forbidden),
                row(setOf(teamMulighetsrommet, generell), HttpStatusCode.Forbidden),
                row(setOf(teamMulighetsrommet, generell, saksbehandlerGruppetiltak), HttpStatusCode.OK),
            ) { roles, responseStatusCode ->
                val request = oauth.createRequestWithAnsattClaims(NavAnsattFixture.DonaldDuck, roles)
                client.get("/very/nested/route", request).status shouldBe responseStatusCode
            }
        }
    }

    test("user needs required roles to access route with nested authorization blocks") {
        val config = ApplicationConfigTest.copy(
            auth = createAuthConfig(
                oauth,
                roles = setOf(teamMulighetsrommet, generell, saksbehandlerGruppetiltak, attestantGruppetiltak),
            ),
        )

        withTestApplication(config, additionalConfiguration = {
            routing {
                authenticate(AuthProvider.NAV_ANSATT_WITH_ROLES) {
                    authorize(allOf = setOf(Rolle.TEAM_MULIGHETSROMMET, Rolle.TILTAKADMINISTRASJON_GENERELL)) {
                        authorize(
                            anyOf = setOf(
                                Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK,
                                Rolle.OKONOMI_ATTESTANT_GRUPPETILTAK,
                            ),
                        ) {
                            get("route") { call.respond(HttpStatusCode.OK) }
                        }
                    }
                }
            }
        }) {
            forAll(
                row(setOf(teamMulighetsrommet), HttpStatusCode.Forbidden),
                row(setOf(teamMulighetsrommet, generell), HttpStatusCode.Forbidden),
                row(setOf(teamMulighetsrommet, generell, saksbehandlerGruppetiltak), HttpStatusCode.OK),
                row(setOf(teamMulighetsrommet, generell, attestantGruppetiltak), HttpStatusCode.OK),
                row(setOf(attestantGruppetiltak, generell), HttpStatusCode.Forbidden),
            ) { roles, responseStatusCode ->
                val request = oauth.createRequestWithAnsattClaims(NavAnsattFixture.DonaldDuck, roles)
                client.get("/route", request).status shouldBe responseStatusCode
            }
        }
    }
})
