package no.nav.mulighetsrommet.api.utbetaling.api

import arrow.core.getOrElse
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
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
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import no.nav.mulighetsrommet.admin.aarsakerbegrunnelse.AarsakerOgBegrunnelseRequest
import no.nav.mulighetsrommet.admin.navansatt.EntraGroupNavAnsattRolleMapping
import no.nav.mulighetsrommet.api.ApplicationConfigTest
import no.nav.mulighetsrommet.api.clients.pdl.PdlGradering
import no.nav.mulighetsrommet.api.createAuthConfig
import no.nav.mulighetsrommet.api.domain.navansatt.Rolle
import no.nav.mulighetsrommet.api.domain.personalia.Gradering
import no.nav.mulighetsrommet.api.domain.testing.fixture.AvtaleFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.DeltakerFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavAnsattFixture
import no.nav.mulighetsrommet.api.fixtures.MulighetsrommetTestDomain
import no.nav.mulighetsrommet.api.fixtures.TilsagnFixtures
import no.nav.mulighetsrommet.api.fixtures.UtbetalingFixtures
import no.nav.mulighetsrommet.api.getAnsattClaims
import no.nav.mulighetsrommet.api.mockAmtDeltakerPersonalia
import no.nav.mulighetsrommet.api.mockKontoregisterOrganisasjon
import no.nav.mulighetsrommet.api.mockPdlEmptyResult
import no.nav.mulighetsrommet.api.mockTilgangsmaskinenForbidden
import no.nav.mulighetsrommet.api.navansatt.ktor.NavAnsattManglerTilgang
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures.AFT1
import no.nav.mulighetsrommet.api.responses.ValidationError
import no.nav.mulighetsrommet.api.utbetaling.model.DeltakelseDeltakelsesprosentPerioder
import no.nav.mulighetsrommet.api.utbetaling.model.DeltakelsesprosentPeriode
import no.nav.mulighetsrommet.api.utbetaling.model.SatsPeriode
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningFastSatsPerBenyttetPlassPerManed
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningOutputDeltakelse
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingLinjeReturnertAarsak
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingStatusAarsak
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingStatusType
import no.nav.mulighetsrommet.api.withTestApplication
import no.nav.mulighetsrommet.database.kotest.extensions.ApiDatabaseTestListener
import no.nav.mulighetsrommet.ktor.createMockEngine
import no.nav.mulighetsrommet.model.DeltakerStatusType
import no.nav.mulighetsrommet.model.NOK
import no.nav.mulighetsrommet.model.NavEnhetNummer
import no.nav.mulighetsrommet.model.Periode
import no.nav.mulighetsrommet.model.Valuta
import no.nav.mulighetsrommet.validation.FieldError
import no.nav.security.mock.oauth2.MockOAuth2Server
import java.time.LocalDate
import java.util.UUID

class UtbetalingRoutesTest : FunSpec({
    val database = extension(ApiDatabaseTestListener())

    val ansatt = NavAnsattFixture.DonaldDuck
    val domain = MulighetsrommetTestDomain(
        ansatte = listOf(ansatt),
        avtaler = listOf(AvtaleFixtures.AFT),
        gjennomforinger = listOf(AFT1),
        tilsagn = listOf(TilsagnFixtures.Tilsagn1),
        utbetalinger = listOf(UtbetalingFixtures.utbetaling1),
        utbetalingLinjer = listOf(UtbetalingFixtures.utbetalingLinje1),
    )

    val oauth = MockOAuth2Server()

    beforeSpec {
        oauth.start()
        domain.initialize(database.api)
    }

    afterSpec {
        oauth.shutdown()
    }

    val generellRolle = EntraGroupNavAnsattRolleMapping(
        UUID.randomUUID(),
        Rolle.TILTAKADMINISTRASJON_GENERELL,
    )
    val saksbehandlerGruppetiltakRolle = EntraGroupNavAnsattRolleMapping(
        UUID.randomUUID(),
        Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK,
    )
    val attestantGruppetiltakRolle = EntraGroupNavAnsattRolleMapping(
        UUID.randomUUID(),
        Rolle.OKONOMI_ATTESTANT_GRUPPETILTAK,
    )
    val enkeltplassSaksbehandlerRolle = EntraGroupNavAnsattRolleMapping(
        UUID.randomUUID(),
        Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS,
    )

    fun appConfig() = ApplicationConfigTest.copy(
        auth = createAuthConfig(
            oauth,
            roles = setOf(
                generellRolle,
                saksbehandlerGruppetiltakRolle,
                attestantGruppetiltakRolle,
                enkeltplassSaksbehandlerRolle,
            ),
        ),
        engine = createMockEngine {
            mockKontoregisterOrganisasjon()
        },
    )

    context("hent utbetalinger for gjennomføring") {
        val korrigering = UtbetalingFixtures.utbetaling2.copy(
            status = UtbetalingStatusType.TIL_BEHANDLING,
            korreksjonGjelderUtbetalingId = UtbetalingFixtures.utbetaling1.id,
            korreksjonBegrunnelse = "Fordi",
        )

        test("filtrerer og paginerer utbetalinger") {
            MulighetsrommetTestDomain(utbetalinger = listOf(korrigering)).initialize(database.api)

            withTestApplication(appConfig()) {
                val navAnsattClaims = getAnsattClaims(ansatt, setOf(generellRolle))
                val token = oauth.issueToken(claims = navAnsattClaims).serialize()
                val url = "/api/tiltaksadministrasjon/utbetaling?gjennomforingId=${AFT1.id}"

                val cases = listOf(
                    "" to setOf(UtbetalingFixtures.utbetaling1.id, korrigering.id),
                    "statuser=VENTER_PA_ARRANGOR" to setOf(UtbetalingFixtures.utbetaling1.id),
                    "statuser=KLAR_TIL_BEHANDLING" to setOf(korrigering.id),
                    "typer=KORRIGERING" to setOf(korrigering.id),
                    "typer=INNSENDING&typer=INVESTERING" to setOf(UtbetalingFixtures.utbetaling1.id),
                    "kostnadssteder=0400" to setOf(UtbetalingFixtures.utbetaling1.id),
                    "kostnadssteder=0502" to emptySet(),
                    "kostnadssteder=0400&typer=KORRIGERING" to emptySet(),
                )

                cases.forEach { (query, expected) ->
                    val response = client.get("$url&$query") {
                        bearerAuth(token)
                    }
                    response.status shouldBe HttpStatusCode.OK
                    val body = response.body<UtbetalingerResponse>()
                    body.pagination.totalCount shouldBe expected.size
                    body.data.map { it.id }.toSet() shouldBe expected
                }

                client.get("/api/tiltaksadministrasjon/utbetaling/kostnadssteder?gjennomforingId=${AFT1.id}") {
                    bearerAuth(token)
                }.should {
                    it.status shouldBe HttpStatusCode.OK
                    it.body<List<NavEnhetNummer>>() shouldBe listOf(NavEnhetNummer("0400"))
                }

                val paginertResponse = client.get("$url&page=2&size=1") {
                    bearerAuth(token)
                }
                paginertResponse.status shouldBe HttpStatusCode.OK
                paginertResponse.body<UtbetalingerResponse>().should {
                    it.pagination.totalCount shouldBe 2
                    it.data.map { it.id } shouldBe listOf(UtbetalingFixtures.utbetaling1.id)
                }

                val invalidResponse = client.get("$url&statuser=UGYLDIG") {
                    bearerAuth(token)
                }
                invalidResponse.status shouldBe HttpStatusCode.BadRequest
            }
        }
    }

    context("opprett utbetaling") {
        test("403 Forbidden uten saksbehandler-tilgang") {
            withTestApplication(appConfig()) {
                val id = UUID.randomUUID()
                val navAnsattClaims = getAnsattClaims(ansatt, setOf(generellRolle, attestantGruppetiltakRolle))

                val response = client.post("/api/tiltaksadministrasjon/utbetaling/opprett") {
                    bearerAuth(oauth.issueToken(claims = navAnsattClaims).serialize())
                    contentType(ContentType.Application.Json)
                    setBody(
                        UtbetalingRequest(
                            id = id,
                            gjennomforingId = AFT1.id,
                            periodeStart = LocalDate.now(),
                            periodeSlutt = LocalDate.now().plusDays(1),
                            pris = ValutaBelopRequest(150, Valuta.NOK),
                        ),
                    )
                }

                response.status shouldBe HttpStatusCode.Forbidden
                response.body<JsonObject>()["missingRoles"]!!.jsonArray
                    .map { it.jsonPrimitive.content }
                    .toSet() shouldBe setOf(
                    Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK.visningsnavn,
                    Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS.visningsnavn,
                )
            }
        }

        test("403 Forbidden når saksbehandlerrollen ikke gjelder gjennomføringstypen") {
            withTestApplication(appConfig()) {
                val id = UUID.randomUUID()
                val navAnsattClaims = getAnsattClaims(ansatt, setOf(generellRolle, enkeltplassSaksbehandlerRolle))

                val expected = NavAnsattManglerTilgang(
                    missingRoles = setOf(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK),
                    title = "Du mangler tilgang til utbetalingen",
                )

                val response = client.post("/api/tiltaksadministrasjon/utbetaling/opprett") {
                    bearerAuth(oauth.issueToken(claims = navAnsattClaims).serialize())
                    contentType(ContentType.Application.Json)
                    setBody(
                        UtbetalingRequest(
                            id = id,
                            gjennomforingId = AFT1.id,
                            periodeStart = LocalDate.now(),
                            periodeSlutt = LocalDate.now().plusDays(1),
                            pris = ValutaBelopRequest(150, Valuta.NOK),
                            journalpostId = "123",
                        ),
                    )
                }

                response.status shouldBe HttpStatusCode.Forbidden
                val body = response.body<JsonObject>()
                body["type"]?.jsonPrimitive?.content shouldBe expected.type
                body["title"]?.jsonPrimitive?.content shouldBe expected.title
                body["missingRoles"]?.jsonArray?.get(0)?.jsonPrimitive?.content shouldBe expected.missingRoles.first().visningsnavn
            }
        }

        test("validerer felles påkrevde felter") {
            withTestApplication(appConfig()) {
                val id = UUID.randomUUID()
                val navAnsattClaims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerGruppetiltakRolle))

                val response = client.post("/api/tiltaksadministrasjon/utbetaling/opprett") {
                    bearerAuth(oauth.issueToken(claims = navAnsattClaims).serialize())
                    contentType(ContentType.Application.Json)
                    setBody(
                        UtbetalingRequest(
                            id = id,
                            gjennomforingId = AFT1.id,
                            korrigererUtbetaling = UtbetalingFixtures.utbetaling1.id,
                            korreksjonBegrunnelse = "Gyldig begrunnelse",
                        ),
                    )
                }

                response.status shouldBe HttpStatusCode.BadRequest
                response.body<ValidationError>().errors shouldContainExactlyInAnyOrder listOf(
                    FieldError("/periodeStart", "Periodestart må være satt"),
                    FieldError("/periodeSlutt", "Periodeslutt må være satt"),
                    FieldError("/pris/belop", "Beløp må være positivt"),
                )
            }
        }

        test("validerer anskaffelse-spesifikke felter") {
            withTestApplication(appConfig()) {
                val id = UUID.randomUUID()
                val navAnsattClaims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerGruppetiltakRolle))

                val response = client.post("/api/tiltaksadministrasjon/utbetaling/opprett") {
                    bearerAuth(oauth.issueToken(claims = navAnsattClaims).serialize())
                    contentType(ContentType.Application.Json)
                    setBody(
                        UtbetalingRequest(
                            id = id,
                            gjennomforingId = AFT1.id,
                            periodeStart = LocalDate.now(),
                            periodeSlutt = LocalDate.now().plusDays(1),
                            pris = ValutaBelopRequest(150, Valuta.NOK),
                            utbetalingsDato = LocalDate.now(),
                            journalpostId = "foo",
                        ),
                    )
                }

                response.status shouldBe HttpStatusCode.BadRequest
                response.body<ValidationError>().errors shouldContainExactlyInAnyOrder listOf(
                    FieldError(pointer = "/journalpostId", detail = "Feil format på Journalpost-ID: foo"),
                )
            }
        }

        test("validerer korrigering-spesifikke felter") {
            withTestApplication(appConfig()) {
                val id = UUID.randomUUID()
                val navAnsattClaims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerGruppetiltakRolle))

                val response = client.post("/api/tiltaksadministrasjon/utbetaling/opprett") {
                    bearerAuth(oauth.issueToken(claims = navAnsattClaims).serialize())
                    contentType(ContentType.Application.Json)
                    setBody(
                        UtbetalingRequest(
                            id = id,
                            gjennomforingId = AFT1.id,
                            korrigererUtbetaling = UtbetalingFixtures.utbetaling1.id,
                            periodeStart = LocalDate.now(),
                            periodeSlutt = LocalDate.now().plusDays(1),
                            pris = ValutaBelopRequest(150, Valuta.NOK),
                        ),
                    )
                }

                response.status shouldBe HttpStatusCode.BadRequest
                response.body<ValidationError>().errors shouldContainExactlyInAnyOrder listOf(
                    FieldError(
                        "/korreksjonBegrunnelse",
                        "Begrunnelse for korreksjon må være minst 10 tegn",
                    ),
                )
            }
        }

        test("Skal returnere 201 med saksbehandler-tilgang") {
            withTestApplication(appConfig()) {
                val id = UUID.randomUUID()
                val navAnsattClaims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerGruppetiltakRolle))

                val response = client.post("/api/tiltaksadministrasjon/utbetaling/opprett") {
                    bearerAuth(oauth.issueToken(claims = navAnsattClaims).serialize())
                    contentType(ContentType.Application.Json)
                    setBody(
                        UtbetalingRequest(
                            id = id,
                            gjennomforingId = AFT1.id,
                            periodeStart = LocalDate.now(),
                            periodeSlutt = LocalDate.now().plusDays(1),
                            pris = ValutaBelopRequest(150, Valuta.NOK),
                            utbetalingsDato = LocalDate.now(),
                            journalpostId = "123",
                        ),
                    )
                }

                response.status shouldBe HttpStatusCode.Created
            }
        }
    }

    context("godkjenn utbetaling") {
        test("403 Forbidden uten beslutter-tilgang") {
            withTestApplication(appConfig()) {
                val id = UtbetalingFixtures.utbetalingLinje1.id
                val navAnsattClaims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerGruppetiltakRolle))

                val response = client.post("/api/tiltaksadministrasjon/utbetalingslinjer/$id/godkjenn") {
                    bearerAuth(oauth.issueToken(claims = navAnsattClaims).serialize())
                }

                response.status shouldBe HttpStatusCode.Forbidden
                response.body<JsonObject>()["missingRoles"]!!.jsonArray
                    .map { it.jsonPrimitive.content }
                    .toSet() shouldBe setOf(
                    Rolle.OKONOMI_ATTESTANT_GRUPPETILTAK.visningsnavn,
                    Rolle.OKONOMI_BESLUTTER_ENKELTPLASS.visningsnavn,
                )
            }
        }
    }

    context("returner utbetaling") {
        test("403 forbidden uten saksbehandler- eller attestant-tilgang") {
            withTestApplication(appConfig()) {
                val id = UtbetalingFixtures.utbetalingLinje1.id
                val navAnsattClaims = getAnsattClaims(ansatt, setOf(generellRolle))

                val response = client.post("/api/tiltaksadministrasjon/utbetalingslinjer/$id/returner") {
                    bearerAuth(oauth.issueToken(claims = navAnsattClaims).serialize())
                    setBody(AarsakerOgBegrunnelseRequest(listOf(UtbetalingLinjeReturnertAarsak.FEIL_BELOP), null))
                }

                response.status shouldBe HttpStatusCode.Forbidden
                response.body<JsonObject>()["missingRoles"]!!.jsonArray
                    .map { it.jsonPrimitive.content }
                    .toSet() shouldBe setOf(
                    Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK.visningsnavn,
                    Rolle.OKONOMI_ATTESTANT_GRUPPETILTAK.visningsnavn,
                    Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS.visningsnavn,
                    Rolle.OKONOMI_BESLUTTER_ENKELTPLASS.visningsnavn,
                )
            }
        }

        test("400 bad request når utbetalingen kan ikke er til godkjenning") {
            withTestApplication(appConfig()) {
                val id = UtbetalingFixtures.utbetalingLinje1.id
                val navAnsattClaims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerGruppetiltakRolle))

                val response = client.post("/api/tiltaksadministrasjon/utbetalingslinjer/$id/returner") {
                    bearerAuth(oauth.issueToken(claims = navAnsattClaims).serialize())
                    setBody(AarsakerOgBegrunnelseRequest(listOf(UtbetalingLinjeReturnertAarsak.FEIL_BELOP), null))
                }

                response.status shouldBe HttpStatusCode.BadRequest
                response.body<ValidationError>().errors shouldBe listOf(
                    FieldError.of("Utbetalingen kan ikke returneres"),
                )
            }
        }
    }

    context("opprett utbetalingslinjer") {
        test("normaliserer blank avvikskommentar og beholder tilsagn-ID fra nullbeløpslinje") {
            val inkludertTilsagnId = TilsagnFixtures.Tilsagn1.id
            val nullbelopsTilsagnId = UUID.fromString("00000000-0000-0000-0000-000000000123")
            val request = OpprettUtbetalingLinjerRequest(
                utbetalingId = UtbetalingFixtures.utbetaling1.id,
                utbetalingLinjer = listOf(
                    UtbetalingLinjeRequest(
                        id = UUID.fromString("00000000-0000-0000-0000-000000000001"),
                        tilsagnId = inkludertTilsagnId,
                        pris = ValutaBelopRequest(100, Valuta.NOK),
                        gjorOppTilsagn = false,
                    ),
                    UtbetalingLinjeRequest(
                        id = UUID.fromString("00000000-0000-0000-0000-000000000002"),
                        tilsagnId = nullbelopsTilsagnId,
                        pris = ValutaBelopRequest(0, Valuta.NOK),
                        gjorOppTilsagn = false,
                    ),
                ),
                kommentarAvvik = "   ",
            )

            val validated = request.validate().getOrElse { error("Uventet valideringsfeil: $it") }

            Json.parseToJsonElement(Json.encodeToString(request)).jsonObject.keys shouldBe setOf(
                "utbetalingId",
                "utbetalingLinjer",
                "kommentarAvvik",
            )
            validated.kommentarAvvik shouldBe null
            validated.linjer.map { it.tilsagnId } shouldBe listOf(inkludertTilsagnId)
        }

        test("tom liste gir feil om manglende utbetalingslinjer") {
            withTestApplication(appConfig()) {
                val navAnsattClaims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerGruppetiltakRolle))

                val response = client.put("/api/tiltaksadministrasjon/utbetalingslinjer") {
                    bearerAuth(oauth.issueToken(claims = navAnsattClaims).serialize())
                    contentType(ContentType.Application.Json)
                    setBody(
                        OpprettUtbetalingLinjerRequest(
                            utbetalingId = UtbetalingFixtures.utbetaling1.id,
                            utbetalingLinjer = emptyList(),
                            kommentarAvvik = null,
                        ),
                    )
                }

                response.status shouldBe HttpStatusCode.BadRequest
                response.body<ValidationError>().errors shouldContainExactlyInAnyOrder listOf(
                    FieldError("/utbetalingLinjer", "Utbetalingslinjer mangler"),
                )
            }
        }

        test("liste med kun nullbeløp gir feil om manglende utbetalingslinjer") {
            withTestApplication(appConfig()) {
                val navAnsattClaims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerGruppetiltakRolle))

                val response = client.put("/api/tiltaksadministrasjon/utbetalingslinjer") {
                    bearerAuth(oauth.issueToken(claims = navAnsattClaims).serialize())
                    contentType(ContentType.Application.Json)
                    setBody(
                        OpprettUtbetalingLinjerRequest(
                            utbetalingId = UtbetalingFixtures.utbetaling1.id,
                            utbetalingLinjer = listOf(
                                UtbetalingLinjeRequest(
                                    id = UUID.randomUUID(),
                                    tilsagnId = TilsagnFixtures.Tilsagn1.id,
                                    pris = ValutaBelopRequest(belop = 0, valuta = Valuta.NOK),
                                    gjorOppTilsagn = false,
                                ),
                            ),
                            kommentarAvvik = null,
                        ),
                    )
                }

                response.status shouldBe HttpStatusCode.BadRequest
                response.body<ValidationError>().errors shouldContainExactlyInAnyOrder listOf(
                    FieldError("/utbetalingLinjer", "Utbetalingslinjer mangler"),
                )
            }
        }

        test("negativt beløp gir valideringsfeil") {
            withTestApplication(appConfig()) {
                val navAnsattClaims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerGruppetiltakRolle))

                val response = client.put("/api/tiltaksadministrasjon/utbetalingslinjer") {
                    bearerAuth(oauth.issueToken(claims = navAnsattClaims).serialize())
                    contentType(ContentType.Application.Json)
                    setBody(
                        OpprettUtbetalingLinjerRequest(
                            utbetalingId = UtbetalingFixtures.utbetaling1.id,
                            utbetalingLinjer = listOf(
                                UtbetalingLinjeRequest(
                                    id = UUID.randomUUID(),
                                    tilsagnId = TilsagnFixtures.Tilsagn1.id,
                                    pris = ValutaBelopRequest(belop = -100, valuta = Valuta.NOK),
                                    gjorOppTilsagn = false,
                                ),
                            ),
                            kommentarAvvik = null,
                        ),
                    )
                }

                response.status shouldBe HttpStatusCode.BadRequest
                response.body<ValidationError>().errors shouldContainExactlyInAnyOrder listOf(
                    FieldError("/utbetalingLinjer/0/pris/belop", "Beløp må være positivt"),
                )
            }
        }
    }

    context("personvern i beregning") {
        val deltakerMedAdvarsel = DeltakerFixtures.createDeltaker(
            gjennomforingId = AFT1.id,
            status = DeltakerStatusType.HAR_SLUTTET,
            sluttDato = LocalDate.now().plusYears(1),
        )

        val beregningPeriode = Periode.forMonthOf(LocalDate.of(2024, 8, 1))

        val utbetalingMedAdvarsel = UtbetalingFixtures.utbetaling1.copy(
            id = UUID.randomUUID(),
            beregning = UtbetalingBeregningFastSatsPerBenyttetPlassPerManed(
                input = UtbetalingBeregningFastSatsPerBenyttetPlassPerManed.Input(
                    satser = setOf(SatsPeriode(periode = beregningPeriode, sats = 20205.NOK)),
                    stengt = setOf(),
                    deltakelser = setOf(
                        DeltakelseDeltakelsesprosentPerioder(
                            deltakelseId = deltakerMedAdvarsel.id,
                            perioder = listOf(DeltakelsesprosentPeriode(beregningPeriode, 100.0)),
                        ),
                    ),
                ),
                output = UtbetalingBeregningFastSatsPerBenyttetPlassPerManed.Output(
                    pris = 20205.NOK,
                    deltakelser = setOf(
                        UtbetalingBeregningOutputDeltakelse(
                            deltakerMedAdvarsel.id,
                            setOf(
                                UtbetalingBeregningOutputDeltakelse.BeregnetPeriode(
                                    beregningPeriode,
                                    1.0,
                                    20205.NOK,
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )

        fun appConfigMedTilgangsmaskinAvvist() = appConfig().copy(
            engine = createMockEngine {
                mockKontoregisterOrganisasjon()
                mockPdlEmptyResult()
                mockAmtDeltakerPersonalia(gradering = PdlGradering.UGRADERT)
                mockTilgangsmaskinenForbidden(avvistGrunn = "AVVIST_SKJERMING")
            },
        )

        test("personalia er maskert i beregningen når NavAnsatt mangler tilgang til skjermet deltaker") {
            MulighetsrommetTestDomain(
                utbetalinger = listOf(utbetalingMedAdvarsel),
                deltakere = listOf(deltakerMedAdvarsel),
            ).initialize(database.api)

            withTestApplication(appConfigMedTilgangsmaskinAvvist()) {
                val navAnsattClaims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerGruppetiltakRolle))

                val response = client.get(
                    "/api/tiltaksadministrasjon/utbetaling/${utbetalingMedAdvarsel.id}/beregning",
                ) {
                    bearerAuth(oauth.issueToken(claims = navAnsattClaims).serialize())
                }

                response.status shouldBe HttpStatusCode.OK

                val body = response.body<UtbetalingBeregningDto>()
                body.deltakere.shouldHaveSize(1)
                body.advarsler.shouldHaveSize(1)

                val deltaker = body.deltakere.first()
                deltaker.navn shouldBe "Skjermet"
                deltaker.norskIdent.shouldBeNull()
                deltaker.geografiskEnhet.shouldBeNull()
                deltaker.gradering shouldBe Gradering.SKJERMING

                val advarsel = body.advarsler.first()
                advarsel.deltakerId shouldBe deltakerMedAdvarsel.id
                advarsel.navn shouldBe "Skjermet"
                advarsel.norskIdent.shouldBeNull()
            }
        }

        test("personalia er maskert i beregningen når NavAnsatt mangler tilgang til adressebeskyttet deltaker") {
            val config = appConfig().copy(
                engine = createMockEngine {
                    mockKontoregisterOrganisasjon()
                    mockPdlEmptyResult()
                    mockAmtDeltakerPersonalia(gradering = PdlGradering.STRENGT_FORTROLIG)
                    mockTilgangsmaskinenForbidden(avvistGrunn = "AVVIST_STRENGT_FORTROLIG_ADRESSE")
                },
            )

            MulighetsrommetTestDomain(
                utbetalinger = listOf(utbetalingMedAdvarsel),
                deltakere = listOf(deltakerMedAdvarsel),
            ).initialize(database.api)

            withTestApplication(config) {
                val navAnsattClaims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerGruppetiltakRolle))

                val response =
                    client.get("/api/tiltaksadministrasjon/utbetaling/${utbetalingMedAdvarsel.id}/beregning") {
                        bearerAuth(oauth.issueToken(claims = navAnsattClaims).serialize())
                    }

                response.status shouldBe HttpStatusCode.OK

                val body = response.body<UtbetalingBeregningDto>()
                body.deltakere.shouldHaveSize(1)
                body.advarsler.shouldHaveSize(1)

                val deltaker = body.deltakere.first()
                deltaker.navn shouldBe "Adressebeskyttet"
                deltaker.norskIdent.shouldBeNull()
                deltaker.geografiskEnhet.shouldBeNull()
                deltaker.gradering shouldBe Gradering.STRENGT_FORTROLIG_ADRESSE

                val advarsel = body.advarsler.first()
                advarsel.deltakerId shouldBe deltakerMedAdvarsel.id
                advarsel.navn shouldBe "Adressebeskyttet"
                advarsel.norskIdent.shouldBeNull()
            }
        }
    }

    context("avbrytelse") {
        context("send til avbrytelse") {
            val abrytelseUrl = { id: UUID -> "/api/tiltaksadministrasjon/utbetaling/$id/avbryt" }
            test("krever saksbehandlerrolle for gruppetiltak") {
                withTestApplication(appConfig()) {
                    val navAnsattClaims = getAnsattClaims(ansatt, setOf(generellRolle))
                    client.put(abrytelseUrl(UUID.randomUUID())) {
                        bearerAuth(oauth.issueToken(claims = navAnsattClaims).serialize())
                        setBody(
                            AarsakerOgBegrunnelseRequest<UtbetalingStatusAarsak>(
                                aarsaker = emptyList(),
                                begrunnelse = null,
                            ),
                        )
                    }.status shouldBe HttpStatusCode.Forbidden
                }
            }

            test("skal validere begrunnelsen for en avbrytelse") {
                MulighetsrommetTestDomain(
                    utbetalinger = listOf(UtbetalingFixtures.utbetaling1),
                ).initialize(database.api)

                withTestApplication(appConfig()) {
                    val navAnsattClaims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerGruppetiltakRolle))
                    val response = client.put(abrytelseUrl(UtbetalingFixtures.utbetaling1.id)) {
                        bearerAuth(oauth.issueToken(claims = navAnsattClaims).serialize())
                        setBody(
                            AarsakerOgBegrunnelseRequest<UtbetalingStatusAarsak>(
                                aarsaker = emptyList(),
                                begrunnelse = null,
                            ),
                        )
                    }
                    response.status shouldBe HttpStatusCode.BadRequest
                    response.body<ValidationError>().errors shouldContainExactlyInAnyOrder listOf(
                        FieldError("/aarsaker", "Du må velge minst én årsak"),
                    )
                }
            }

            test("skal kunne sende til godkjenning") {
                MulighetsrommetTestDomain(
                    utbetalinger = listOf(UtbetalingFixtures.utbetaling1),
                ).initialize(database.api)

                withTestApplication(appConfig()) {
                    val navAnsattClaims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerGruppetiltakRolle))
                    val response = client.put(abrytelseUrl(UtbetalingFixtures.utbetaling1.id)) {
                        bearerAuth(oauth.issueToken(claims = navAnsattClaims).serialize())
                        setBody(
                            AarsakerOgBegrunnelseRequest(
                                aarsaker = listOf(UtbetalingStatusAarsak.ANNET),
                                begrunnelse = "Avtalt avbrytelse",
                            ),
                        )
                    }
                    response.status shouldBe HttpStatusCode.OK
                }
            }
        }

        context("godkjenn avbrytelse") {
            val godkjennAbrytelseUrl = { id: UUID -> "/api/tiltaksadministrasjon/utbetaling/$id/avbryt/godkjenn" }

            test("krever attestantrolle") {
                withTestApplication(appConfig()) {
                    val navAnsattClaims = getAnsattClaims(ansatt, setOf(generellRolle))
                    client.put(godkjennAbrytelseUrl(UUID.randomUUID())) {
                        bearerAuth(oauth.issueToken(claims = navAnsattClaims).serialize())
                    }.status shouldBe HttpStatusCode.Forbidden
                }
            }
        }

        context("avslå avbrytelse") {
            val avslaAbrytelseUrl = { id: UUID -> "/api/tiltaksadministrasjon/utbetaling/$id/avbryt/avsla" }

            test("krever saksbehandlerrolle for gruppetiltak") {
                withTestApplication(appConfig()) {
                    val navAnsattClaims = getAnsattClaims(ansatt, setOf(generellRolle))
                    client.put(avslaAbrytelseUrl(UUID.randomUUID())) {
                        bearerAuth(oauth.issueToken(claims = navAnsattClaims).serialize())
                        setBody(
                            AarsakerOgBegrunnelseRequest<UtbetalingStatusAarsak>(
                                aarsaker = emptyList(),
                                begrunnelse = null,
                            ),
                        )
                    }.status shouldBe HttpStatusCode.Forbidden
                }
            }

            test("skal validere begrunnelsen for et avslag") {
                MulighetsrommetTestDomain(
                    utbetalinger = listOf(UtbetalingFixtures.utbetaling1),
                ).initialize(database.api)

                withTestApplication(appConfig()) {
                    val navAnsattClaims = getAnsattClaims(ansatt, setOf(generellRolle, saksbehandlerGruppetiltakRolle))
                    val response = client.put(avslaAbrytelseUrl(UtbetalingFixtures.utbetaling1.id)) {
                        bearerAuth(oauth.issueToken(claims = navAnsattClaims).serialize())
                        setBody(
                            AarsakerOgBegrunnelseRequest<UtbetalingStatusAarsak>(
                                aarsaker = emptyList(),
                                begrunnelse = null,
                            ),
                        )
                    }
                    response.status shouldBe HttpStatusCode.BadRequest
                    response.body<ValidationError>().errors shouldContainExactlyInAnyOrder listOf(
                        FieldError("/aarsaker", "Du må velge minst én årsak"),
                    )
                }
            }
        }
    }
})
