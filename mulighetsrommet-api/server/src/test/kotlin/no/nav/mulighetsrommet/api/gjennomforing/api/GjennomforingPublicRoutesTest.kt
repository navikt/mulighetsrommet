package no.nav.mulighetsrommet.api.gjennomforing.api

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeTypeOf
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import no.nav.mulighetsrommet.api.ApplicationConfigTest
import no.nav.mulighetsrommet.api.contracts.gjennomforing.TiltaksgjennomforingV2Dto
import no.nav.mulighetsrommet.api.createAuthConfig
import no.nav.mulighetsrommet.api.domain.testing.fixture.ArrangorFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.AvtaleFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavAnsattFixture
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures
import no.nav.mulighetsrommet.api.fixtures.MulighetsrommetTestDomain
import no.nav.mulighetsrommet.api.persistence.gjennomforing.GjennomforingArenaDataDbo
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures
import no.nav.mulighetsrommet.api.plugins.AppRoles
import no.nav.mulighetsrommet.api.withTestApplication
import no.nav.mulighetsrommet.database.kotest.extensions.ApiDatabaseTestListener
import no.nav.mulighetsrommet.model.TiltaksgjennomforingArenaDataDto
import no.nav.mulighetsrommet.model.Tiltaksnummer
import no.nav.security.mock.oauth2.MockOAuth2Server
import java.util.UUID

class GjennomforingPublicRoutesTest : FunSpec({
    val database = extension(ApiDatabaseTestListener())

    val oauth = MockOAuth2Server()

    val domain = MulighetsrommetTestDomain(
        navEnheter = listOf(NavEnhetFixtures.Innlandet, NavEnhetFixtures.Gjovik),
        ansatte = listOf(NavAnsattFixture.DonaldDuck),
        arrangorer = listOf(ArrangorFixtures.hovedenhet, ArrangorFixtures.underenhet1),
        avtaler = listOf(AvtaleFixtures.oppfolging),
        gjennomforinger = listOf(
            GjennomforingDboFixtures.Oppfolging1,
            GjennomforingDboFixtures.EnkelAmo,
            GjennomforingDboFixtures.ArenaArbeidsrettetRehabilitering,
            GjennomforingDboFixtures.ArenaEnkelAmo,
        ),
    )

    beforeSpec {
        oauth.start()

        domain.initialize(database.api)
    }

    afterSpec {
        oauth.shutdown()
    }

    fun appConfig() = ApplicationConfigTest.copy(
        auth = createAuthConfig(oauth, roles = setOf()),
    )

    context("getTiltaksgjennomforingV2") {
        val tiltakGruppeId = GjennomforingDboFixtures.Oppfolging1.id
        val tiltakGruppeArenaId = GjennomforingDboFixtures.ArenaArbeidsrettetRehabilitering.id
        val tiltakEnkeltplassId = GjennomforingDboFixtures.EnkelAmo.id
        val tiltakEnkeltplassArenaId = GjennomforingDboFixtures.ArenaEnkelAmo.id

        test("401 når påkrevde claims mangler fra token") {
            withTestApplication(appConfig()) {
                val response = client.get("/api/v2/tiltaksgjennomforinger/$tiltakGruppeId") {
                    bearerAuth(
                        oauth.issueToken(claims = withApplicationRoles()).serialize(),
                    )
                }

                response.status shouldBe HttpStatusCode.Unauthorized
            }
        }

        test("404 når gjennomføring ikke finnes") {
            withTestApplication(appConfig()) {
                val response = client.get("/api/v2/tiltaksgjennomforinger/${UUID.randomUUID()}") {
                    bearerAuth(
                        oauth.issueToken(claims = withApplicationRoles(AppRoles.READ_GJENNOMFORING)).serialize(),
                    )
                }

                response.status shouldBe HttpStatusCode.NotFound
            }
        }

        test("200 når gruppetiltak finnes") {
            withTestApplication(appConfig()) {
                val response = client.get("/api/v2/tiltaksgjennomforinger/$tiltakGruppeId") {
                    bearerAuth(
                        oauth.issueToken(claims = withApplicationRoles(AppRoles.READ_GJENNOMFORING)).serialize(),
                    )
                }

                response.status shouldBe HttpStatusCode.OK

                response.body<TiltaksgjennomforingV2Dto>()
                    .shouldBeTypeOf<TiltaksgjennomforingV2Dto.Gruppe>()
                    .id shouldBe tiltakGruppeId
            }
        }

        test("200 når enkeltplass finnes") {
            withTestApplication(appConfig()) {
                val response = client.get("/api/v2/tiltaksgjennomforinger/$tiltakEnkeltplassId") {
                    bearerAuth(
                        oauth.issueToken(claims = withApplicationRoles(AppRoles.READ_GJENNOMFORING)).serialize(),
                    )
                }

                response.status shouldBe HttpStatusCode.OK

                response.body<TiltaksgjennomforingV2Dto>()
                    .shouldBeTypeOf<TiltaksgjennomforingV2Dto.Enkeltplass>()
                    .id shouldBe tiltakEnkeltplassId
            }
        }

        test("200 når arena-gruppetiltak finnes") {
            withTestApplication(appConfig()) {
                val response = client.get("/api/v2/tiltaksgjennomforinger/$tiltakGruppeArenaId") {
                    bearerAuth(
                        oauth.issueToken(claims = withApplicationRoles(AppRoles.READ_GJENNOMFORING)).serialize(),
                    )
                }

                response.status shouldBe HttpStatusCode.OK

                response.body<TiltaksgjennomforingV2Dto>()
                    .shouldBeTypeOf<TiltaksgjennomforingV2Dto.Gruppe>()
                    .id shouldBe tiltakGruppeArenaId
            }
        }

        test("200 når arena-enkeltplass finnes") {
            withTestApplication(appConfig()) {
                val response = client.get("/api/v2/tiltaksgjennomforinger/$tiltakEnkeltplassArenaId") {
                    bearerAuth(
                        oauth.issueToken(claims = withApplicationRoles(AppRoles.READ_GJENNOMFORING)).serialize(),
                    )
                }

                response.status shouldBe HttpStatusCode.OK

                response.body<TiltaksgjennomforingV2Dto>()
                    .shouldBeTypeOf<TiltaksgjennomforingV2Dto.Enkeltplass>()
                    .id shouldBe tiltakEnkeltplassArenaId
            }
        }
    }

    context("getTiltaksgjennomforingArenadata") {
        val tiltakGruppeId = GjennomforingDboFixtures.Oppfolging1.id
        val tiltakEnkeltplassId = GjennomforingDboFixtures.EnkelAmo.id

        test("401 når påkrevde claims mangler fra token") {
            withTestApplication(appConfig()) {
                val response = client.get("/api/v1/tiltaksgjennomforinger/arenadata/$tiltakGruppeId") {
                    bearerAuth(
                        oauth.issueToken(claims = withApplicationRoles()).serialize(),
                    )
                }

                response.status shouldBe HttpStatusCode.Unauthorized
            }
        }

        test("404 når gjennomføring ikke finnes") {
            withTestApplication(appConfig()) {
                val response = client.get("/api/v1/tiltaksgjennomforinger/arenadata/${UUID.randomUUID()}") {
                    bearerAuth(
                        oauth.issueToken(claims = withApplicationRoles(AppRoles.READ_GJENNOMFORING)).serialize(),
                    )
                }

                response.status shouldBe HttpStatusCode.NotFound
            }
        }

        test("201 når tiltaksnummer mangler fra guppetiltak") {
            withTestApplication(appConfig()) {
                val response = client.get("/api/v1/tiltaksgjennomforinger/arenadata/$tiltakGruppeId") {
                    bearerAuth(
                        oauth.issueToken(claims = withApplicationRoles(AppRoles.READ_GJENNOMFORING)).serialize(),
                    )
                }

                response.status shouldBe HttpStatusCode.NoContent
            }
        }

        test("200 når tiltaksnummer finnes på guppetiltak") {
            database.run {
                queries.gjennomforing.setArenaData(
                    GjennomforingArenaDataDbo(tiltakGruppeId, tiltaksnummer = Tiltaksnummer("2024#123"), arenaAnsvarligEnhet = "0400"),
                )
            }

            withTestApplication(appConfig()) {
                val response = client.get("/api/v1/tiltaksgjennomforinger/arenadata/$tiltakGruppeId") {
                    bearerAuth(
                        oauth.issueToken(claims = withApplicationRoles(AppRoles.READ_GJENNOMFORING)).serialize(),
                    )
                }

                response.status shouldBe HttpStatusCode.OK
                response.body<TiltaksgjennomforingArenaDataDto>() shouldBe TiltaksgjennomforingArenaDataDto(
                    opprettetAar = 2024,
                    lopenr = 123,
                )
            }
        }

        test("204 når tiltaksnummer ikke finnes på enkeltplass") {
            withTestApplication(appConfig()) {
                val response = client.get("/api/v1/tiltaksgjennomforinger/arenadata/$tiltakEnkeltplassId") {
                    bearerAuth(
                        oauth.issueToken(claims = withApplicationRoles(AppRoles.READ_GJENNOMFORING)).serialize(),
                    )
                }

                response.status shouldBe HttpStatusCode.NoContent
            }
        }

        test("200 når tiltaksnummer finnes på enkeltplass") {
            database.run {
                queries.gjennomforing.setArenaData(
                    GjennomforingArenaDataDbo(tiltakEnkeltplassId, tiltaksnummer = Tiltaksnummer("2025#1"), arenaAnsvarligEnhet = "0400"),
                )
            }

            withTestApplication(appConfig()) {
                val response = client.get("/api/v1/tiltaksgjennomforinger/arenadata/$tiltakEnkeltplassId") {
                    bearerAuth(
                        oauth.issueToken(claims = withApplicationRoles(AppRoles.READ_GJENNOMFORING)).serialize(),
                    )
                }

                response.status shouldBe HttpStatusCode.OK
                response.body<TiltaksgjennomforingArenaDataDto>() shouldBe TiltaksgjennomforingArenaDataDto(
                    opprettetAar = 2025,
                    lopenr = 1,
                )
            }
        }
    }
})

private fun withApplicationRoles(roles: String? = null): Map<String, List<String>> = mapOf(
    "roles" to listOfNotNull(AppRoles.ACCESS_AS_APPLICATION, roles),
)
