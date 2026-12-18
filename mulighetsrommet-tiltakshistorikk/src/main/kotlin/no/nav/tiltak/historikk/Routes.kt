package no.nav.tiltak.historikk

import io.ktor.http.HttpStatusCode
import io.ktor.openapi.OpenApiDoc
import io.ktor.openapi.OpenApiInfo
import io.ktor.openapi.jsonSchema
import io.ktor.server.application.install
import io.ktor.server.plugins.swagger.swaggerUI
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.application
import io.ktor.server.routing.delete
import io.ktor.server.routing.openapi.OpenApiDocSource
import io.ktor.server.routing.openapi.describe
import io.ktor.server.routing.openapi.findSecuritySchemes
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.route
import io.ktor.server.util.getValue
import io.ktor.utils.io.ExperimentalKtorApi
import no.nav.mulighetsrommet.database.Database
import no.nav.mulighetsrommet.kafka.KafkaConsumerOrchestrator
import no.nav.mulighetsrommet.maam.Maam
import no.nav.tiltak.historikk.plugins.AuthProvider
import no.nav.tiltak.historikk.plugins.authenticate
import no.nav.tiltak.historikk.replikering.ArenaDeltakerReplikering
import no.nav.tiltak.historikk.replikering.ArenaGjennomforingReplikering
import no.nav.tiltak.historikk.service.TiltakshistorikkService
import java.util.UUID

@OptIn(ExperimentalKtorApi::class)
fun Route.tiltakshistorikkRoutes(
    kafka: KafkaConsumerOrchestrator,
    db: Database,
    tiltakshistorikk: TiltakshistorikkService,
    arenaDeltakere: ArenaDeltakerReplikering,
    arenaGjennomforinger: ArenaGjennomforingReplikering,
) {
    val api = authenticate(AuthProvider.TILTAKSHISTORIKK_READ) {
        route("/api/v1/historikk") {
            post {
                val request = call.receive<TiltakshistorikkV1Request>()

                val response: TiltakshistorikkV1Response = tiltakshistorikk.getTiltakshistorikk(request)

                call.respond(response)
            }.describe {
                summary = "Hent tiltakshistorikk"
                description = """
                    Henter tiltakshistorikk for ett eller flere fødselsnummer oppgitt i `identer`.
                    Resultatet er en samlet liste med deltakelser fra Arena, tiltak hos arrangør fra Team Komet
                    og tiltak hos arbeidsgiver fra Team Tiltak, der feltet `type` angir deltakelsestypen.
                    For komplett historikk per bruker så må konsumenten hente alle historiske identer fra PDL
                    og inkludere dem i forespørselen.
                """.trimIndent()
                requestBody {
                    required = true
                    schema = jsonSchema<TiltakshistorikkV1Request>()
                }
                responses {
                    HttpStatusCode.OK {
                        description = "Tiltakshistorikk for de oppgitte identene."
                        schema = jsonSchema<TiltakshistorikkV1Response>()
                    }
                    HttpStatusCode.Unauthorized {
                        description = "Mangler gyldig tilgang."
                    }
                }
            }
        }

        route("/api/v2/historikk") {
            post {
                val request = call.receive<TiltakshistorikkV2Request>()

                val response: TiltakshistorikkV2Response = tiltakshistorikk.getTiltakshistorikk(request)

                call.respond(response)
            }.describe {
                summary = "Hent tiltakshistorikk"
                description = """
                    Henter tiltakshistorikk for ett eller flere fødselsnummer oppgitt i `identer`.
                    Resultatet er en samlet liste med deltakelser fra Arena, tiltak hos arrangør,
                    tiltak hos arbeidsgiver og ekspertbistand, der feltet `type` angir deltakelsestypen.
                    For komplett historikk per bruker så må konsumenten hente alle historiske identer fra PDL
                    og inkludere dem i forespørselen.
                """.trimIndent()
                requestBody {
                    required = true
                    schema = jsonSchema<TiltakshistorikkV2Request>()
                }
                responses {
                    HttpStatusCode.OK {
                        description = "Tiltakshistorikk for de oppgitte identene."
                        schema = jsonSchema<TiltakshistorikkV2Response>()
                    }
                    HttpStatusCode.Unauthorized {
                        description = "Mangler gyldig tilgang."
                    }
                }
            }
        }
    }

    authenticate(AuthProvider.TILTAKSHISTORIKK_WRITE) {
        route("/api/v1/intern/arena") {
            put("/gjennomforing") {
                val dbo = call.receive<TiltakshistorikkArenaGjennomforing>()

                arenaGjennomforinger.upsert(dbo)
                    .onRight {
                        call.respond(HttpStatusCode.OK)
                    }
                    .onLeft {
                        call.respond(
                            HttpStatusCode.BadRequest,
                            "Klarte ikke utlede virksomhet fra for orgnr=${dbo.arrangorOrganisasjonsnummer}",
                        )
                    }
            }

            delete("/gjennomforing/{id}") {
                val id: UUID by call.parameters

                arenaGjennomforinger.delete(id)

                call.respond(HttpStatusCode.OK)
            }

            put("/deltaker") {
                val dbo = call.receive<TiltakshistorikkArenaDeltaker>()

                arenaDeltakere.upsert(dbo)

                call.respond(HttpStatusCode.OK)
            }

            delete("/deltaker/{id}") {
                val id: UUID by call.parameters

                arenaDeltakere.delete(id)

                call.respond(HttpStatusCode.OK)
            }
        }
    }

    authenticate(AuthProvider.TEAM_MULIGHETSROMMET) {
        route("/maam") {
            install(Maam) {
                database = { db }
                kafka(orchestrator = { kafka }) {
                    consumers()
                    failedRecords()
                }
            }
        }
    }

    val source = OpenApiDocSource.Routing(
        securitySchemes = {
            findSecuritySchemes().filterKeys { it == AuthProvider.TILTAKSHISTORIKK_READ.name }
        },
        routes = { api.descendants() },
    )
    val document = source.read(
        application,
        OpenApiDoc(info = OpenApiInfo("Tiltakshistorikk", "v1")),
    )
    swaggerUI("/swagger") {
        this.source = document
        remotePath = "openapi.json"
    }
}
