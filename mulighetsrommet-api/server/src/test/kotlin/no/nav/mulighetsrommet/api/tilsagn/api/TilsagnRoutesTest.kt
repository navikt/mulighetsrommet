package no.nav.mulighetsrommet.api.tilsagn.api

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.should
import io.kotest.matchers.shouldBe
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import no.nav.mulighetsrommet.admin.navansatt.EntraGroupNavAnsattRolleMapping
import no.nav.mulighetsrommet.api.ApplicationConfigTest
import no.nav.mulighetsrommet.api.clients.pdl.PdlGradering
import no.nav.mulighetsrommet.api.clients.tilgangsmaskin.TilgangsmaskinResponse
import no.nav.mulighetsrommet.api.createAuthConfig
import no.nav.mulighetsrommet.api.domain.navansatt.Rolle
import no.nav.mulighetsrommet.api.domain.testing.fixture.AvtaleFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.DeltakerFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavAnsattFixture
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.PrismodellFixtures
import no.nav.mulighetsrommet.api.fixtures.MulighetsrommetTestDomain
import no.nav.mulighetsrommet.api.fixtures.TilsagnFixtures
import no.nav.mulighetsrommet.api.fixtures.setTilsagnStatus
import no.nav.mulighetsrommet.api.getAnsattClaims
import no.nav.mulighetsrommet.api.mockAmtDeltakerPersonalia
import no.nav.mulighetsrommet.api.mockPdlEmptyResult
import no.nav.mulighetsrommet.api.mockTilgangsmaskinenForbidden
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures
import no.nav.mulighetsrommet.api.responses.ValidationError
import no.nav.mulighetsrommet.api.tilsagn.db.TilsagnDbo
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnDefaultsRequest
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnDeltakerRequest
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnRequest
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnStatus
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnType
import no.nav.mulighetsrommet.api.withTestApplication
import no.nav.mulighetsrommet.database.kotest.extensions.ApiDatabaseTestListener
import no.nav.mulighetsrommet.ktor.createMockEngine
import no.nav.mulighetsrommet.ktor.respondJson
import no.nav.mulighetsrommet.model.DataElement
import no.nav.mulighetsrommet.model.NavEnhetNummer
import no.nav.mulighetsrommet.model.ProblemDetail
import no.nav.security.mock.oauth2.MockOAuth2Server
import java.util.UUID

class TilsagnRoutesTest : FunSpec({
    val database = extension(ApiDatabaseTestListener())

    val oauth = MockOAuth2Server()

    beforeSpec {
        oauth.start()
    }

    afterSpec {
        oauth.shutdown()
    }

    val generellRolle = EntraGroupNavAnsattRolleMapping(UUID.randomUUID(), Rolle.TILTAKADMINISTRASJON_GENERELL)
    val okonomiLesRolle = EntraGroupNavAnsattRolleMapping(UUID.randomUUID(), Rolle.OKONOMI_LES)
    val saksbehandlerRolle = EntraGroupNavAnsattRolleMapping(UUID.randomUUID(), Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS)

    val ansatt = NavAnsattFixture.DonaldDuck

    val deltaker = DeltakerFixtures.createDeltaker(
        gjennomforingId = GjennomforingDboFixtures.AFT1.id,
    )
    val tilsagn = TilsagnFixtures.Tilsagn1.copy(
        deltakere = listOf(
            TilsagnDbo.Deltaker(
                deltakerId = deltaker.id,
                innholdAnnet = "Viktig innhold",
            ),
        ),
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

    beforeEach {
        domain.initialize(database.api)
    }

    afterEach {
        database.truncateAll()
    }

    fun appConfig(avvistGrunn: String? = null) = ApplicationConfigTest.copy(
        auth = createAuthConfig(oauth, roles = setOf(okonomiLesRolle, generellRolle, saksbehandlerRolle)),
        engine = createMockEngine {
            mockPdlEmptyResult()
            mockAmtDeltakerPersonalia(gradering = PdlGradering.UGRADERT)
            if (avvistGrunn != null) {
                mockTilgangsmaskinenForbidden(avvistGrunn)
            } else {
                post("/tilgangsmaskin/api/v1/bulk/obo") {
                    respondJson(
                        TilgangsmaskinResponse(listOf(TilgangsmaskinResponse.Resultat("12345678901", 204))),
                        HttpStatusCode.MultiStatus,
                    )
                }
            }
        },
    )

    fun klargjorTilsagnPerDeltaker() {
        val prismodell = PrismodellFixtures.TilsagnPerDeltaker.copy(id = UUID.randomUUID())
        database.api.session {
            queries.prismodell.upsert(prismodell)
            queries.gjennomforing.upsert(GjennomforingDboFixtures.AFT1.copy(prismodellId = prismodell.id))
        }
    }

    test("tilsagnstabellen viser navn og fødselsnummer når den ansatte har tilgang") {
        klargjorTilsagnPerDeltaker()

        withTestApplication(appConfig()) {
            val claims = getAnsattClaims(ansatt, setOf(okonomiLesRolle, generellRolle))
            val response = client.get("/api/tiltaksadministrasjon/tilsagn?gjennomforingId=${deltaker.gjennomforingId}") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
            }

            response.status shouldBe HttpStatusCode.OK
            response.body<PaginatedDataDrivenTableResponse>().table.rows.single().cells["deltakere"] shouldBe
                DataElement.Personalia(navn = "Nordmann, Ola", norskIdent = "12345678901", gradering = null)
        }
    }

    test("tilsagnstabellen skjuler navn og fødselsnummer når tilgang til deltakeren er avvist") {
        klargjorTilsagnPerDeltaker()

        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(okonomiLesRolle, generellRolle))
            val response = client.get("/api/tiltaksadministrasjon/tilsagn?gjennomforingId=${deltaker.gjennomforingId}") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
            }

            response.status shouldBe HttpStatusCode.OK
            response.body<PaginatedDataDrivenTableResponse>().table.rows.single().cells["deltakere"] shouldBe
                DataElement.Personalia(navn = "Skjermet", norskIdent = null, gradering = DataElement.Personalia.Gradering.SKJERMING)
        }
    }

    test("tilsagnstabellen viser kun antall deltakere når den ansatte mangler økonomirolle") {
        klargjorTilsagnPerDeltaker()

        withTestApplication(appConfig()) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle))
            val response = client.get("/api/tiltaksadministrasjon/tilsagn?gjennomforingId=${deltaker.gjennomforingId}") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
            }

            response.status shouldBe HttpStatusCode.OK
            response.body<PaginatedDataDrivenTableResponse>().table.rows.single().cells["deltakere"] shouldBe
                DataElement.text("1 deltaker")
        }
    }

    test("filtrer tilsagn på kostnadssteder sammen med eksisterende filtre") {
        database.api.session {
            queries.tilsagn.upsert(
                TilsagnFixtures.Tilsagn2.copy(kostnadssted = NavEnhetFixtures.Gjovik.enhetsnummer),
            )
        }

        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val navAnsattClaims = getAnsattClaims(ansatt, setOf(okonomiLesRolle, generellRolle))
            val token = oauth.issueToken(claims = navAnsattClaims).serialize()

            val gjennomforingId = GjennomforingDboFixtures.AFT1.id
            val cases = listOf(
                "gjennomforingId=$gjennomforingId" to listOf("A-2025/1-1", "A-2025/1-2"),
                "gjennomforingId=$gjennomforingId&kostnadssteder=0400" to listOf("A-2025/1-1"),
                "gjennomforingId=$gjennomforingId&kostnadssteder=0502" to listOf("A-2025/1-2"),
                "gjennomforingId=$gjennomforingId&kostnadssteder=0400&kostnadssteder=0502" to listOf("A-2025/1-1", "A-2025/1-2"),
                "gjennomforingId=$gjennomforingId&kostnadssteder=0400&kostnadssteder=0400" to listOf("A-2025/1-1"),
                "gjennomforingId=$gjennomforingId&kostnadssteder=9999" to emptyList(),
                "gjennomforingId=$gjennomforingId&kostnadssteder=0400&statuser=GODKJENT" to listOf("A-2025/1-1"),
                "gjennomforingId=$gjennomforingId&kostnadssteder=0502&statuser=GODKJENT" to emptyList(),
                "kostnadssteder=0400&gjennomforingId=${UUID.randomUUID()}" to emptyList(),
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

            val invalidResponse = client.get("/api/tiltaksadministrasjon/tilsagn?gjennomforingId=$gjennomforingId&kostnadssteder=invalid") {
                bearerAuth(token)
            }
            invalidResponse.status shouldBe HttpStatusCode.BadRequest
        }
    }

    test("gjennomforingId er påkrevd for å hente tilsagn") {
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(okonomiLesRolle, generellRolle))
            val response = client.get("/api/tiltaksadministrasjon/tilsagn") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
            }

            response.status shouldBe HttpStatusCode.BadRequest
        }
    }

    test("ugyldig gjennomforingId avvises når man henter tilsagn") {
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(okonomiLesRolle, generellRolle))
            val response = client.get("/api/tiltaksadministrasjon/tilsagn?gjennomforingId=invalid") {
                bearerAuth(oauth.issueToken(claims = claims).serialize())
            }

            response.status shouldBe HttpStatusCode.BadRequest
        }
    }

    test("standardverdier for annen avtalt pris bruker periode og deltaker fra forespørselen") {
        val gjennomforing = GjennomforingDboFixtures.GruppeAmo1
        val deltakerMedInnhold = DeltakerFixtures.createDeltaker(
            gjennomforingId = gjennomforing.id,
            innhold = "Viktig innhold",
        )
        val deltakerUtenInnhold = DeltakerFixtures.createDeltaker(gjennomforingId = gjennomforing.id)
        MulighetsrommetTestDomain(
            avtaler = listOf(AvtaleFixtures.gruppeAmo),
            gjennomforinger = listOf(gjennomforing),
            deltakere = listOf(deltakerMedInnhold, deltakerUtenInnhold),
        ).initialize(database.api)

        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerRolle))
            val cases = listOf(
                deltakerMedInnhold.id to listOf(
                    TilsagnDeltakerRequest(deltakerId = deltakerMedInnhold.id, innholdAnnet = "Viktig innhold"),
                ),
                deltakerUtenInnhold.id to listOf(
                    TilsagnDeltakerRequest(deltakerId = deltakerUtenInnhold.id, innholdAnnet = null),
                ),
                null to emptyList(),
            )
            cases.forEach { (deltakerId, forventedeDeltakere) ->
                val request = TilsagnDefaultsRequest(
                    gjennomforingId = gjennomforing.id,
                    type = TilsagnType.TILSAGN,
                    periodeStart = "2025-01-01",
                    periodeSlutt = "2025-03-31",
                    deltaker = deltakerId,
                )
                val response = client.post("/api/tiltaksadministrasjon/tilsagn/defaults") {
                    bearerAuth(oauth.issueToken(claims = claims).serialize())
                    contentType(ContentType.Application.Json)
                    setBody(request)
                }

                response.status shouldBe HttpStatusCode.OK
                response.body<TilsagnRequest>().should {
                    it.periodeStart shouldBe "2025-01-01"
                    it.periodeSlutt shouldBe "2025-03-31"
                    it.kostnadssted.shouldBeNull()
                    it.deltakere shouldBe forventedeDeltakere
                }
            }
        }
    }

    test("standardverdier bruker oppgitt enhet som kostnadssted bare når enheten finnes i registeret") {
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerRolle))
            val cases = listOf(
                NavEnhetNummer("0502") to NavEnhetNummer("0502"),
                NavEnhetNummer("0400") to null,
            )
            val types = listOf(TilsagnType.TILSAGN, TilsagnType.EKSTRATILSAGN, TilsagnType.INVESTERING)

            cases.forEach { (ansvarligEnhet, forventetKostnadssted) ->
                database.api.session {
                    queries.gjennomforing.upsert(
                        GjennomforingDboFixtures.AFT1.copy(ansvarligEnhet = ansvarligEnhet),
                    )
                }

                types.forEach { type ->
                    val request = TilsagnDefaultsRequest(
                        gjennomforingId = GjennomforingDboFixtures.AFT1.id,
                        type = type,
                    )
                    val response = client.post("/api/tiltaksadministrasjon/tilsagn/defaults") {
                        bearerAuth(oauth.issueToken(claims = claims).serialize())
                        contentType(ContentType.Application.Json)
                        setBody(request)
                    }

                    response.status shouldBe HttpStatusCode.OK
                    response.body<TilsagnRequest>().kostnadssted shouldBe forventetKostnadssted
                }
            }

            klargjorTilsagnPerDeltaker()

            val kostnadsstedCases = listOf(
                NavEnhetNummer("0502") to NavEnhetNummer("0502"),
                NavEnhetNummer("0400") to null,
                NavEnhetNummer("9999") to null,
                null to null,
            )

            kostnadsstedCases.forEach { (kostnadssted, forventetKostnadssted) ->
                val response = client.post("/api/tiltaksadministrasjon/tilsagn/defaults") {
                    bearerAuth(oauth.issueToken(claims = claims).serialize())
                    contentType(ContentType.Application.Json)
                    setBody(
                        TilsagnDefaultsRequest(
                            gjennomforingId = GjennomforingDboFixtures.AFT1.id,
                            type = TilsagnType.TILSAGN,
                            kostnadssted = kostnadssted,
                        ),
                    )
                }

                response.status shouldBe HttpStatusCode.OK
                response.body<TilsagnRequest>().kostnadssted shouldBe forventetKostnadssted
            }
        }
    }

    test("standardverdier avvises for ukjent deltaker eller deltaker fra en annen gjennomføring") {
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerRolle))
            listOf(UUID.randomUUID(), deltaker.id).forEach { deltakerId ->
                val request = TilsagnDefaultsRequest(
                    gjennomforingId = GjennomforingDboFixtures.EnkelAmo.id,
                    type = TilsagnType.TILSAGN,
                    deltaker = deltakerId,
                )
                val response = client.post("/api/tiltaksadministrasjon/tilsagn/defaults") {
                    bearerAuth(oauth.issueToken(claims = claims).serialize())
                    contentType(ContentType.Application.Json)
                    setBody(request)
                }

                response.status shouldBe HttpStatusCode.BadRequest
                response.body<ProblemDetail>().detail shouldBe "Ugyldig deltaker=$deltakerId"
            }
        }
    }

    test("standardverdier avvises for manuelt opplæringstilskudd") {
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerRolle))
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

    test("opplæringstilskudd kan ikke opprettes manuelt") {
        withTestApplication(appConfig("AVVIST_SKJERMING")) {
            val claims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerRolle))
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
