package no.nav.mulighetsrommet.api.arrangorflate.api

import io.kotest.assertions.shouldFail
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.comparables.shouldBeGreaterThan
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.should
import io.kotest.matchers.shouldBe
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.get
import io.ktor.http.ContentDisposition
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.server.testing.ApplicationTestBuilder
import no.nav.mulighetsrommet.api.arrangorflate.ArrangorflateTestUtils
import no.nav.mulighetsrommet.api.arrangorflate.dto.ArrangorflateTiltakRadDto
import no.nav.mulighetsrommet.api.domain.testing.fixture.AvtaleFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavAnsattFixture
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.TiltakstypeFixtures
import no.nav.mulighetsrommet.api.fixtures.MulighetsrommetTestDomain
import no.nav.mulighetsrommet.api.fixtures.setTilsagnStatus
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures
import no.nav.mulighetsrommet.api.responses.PaginatedResponse
import no.nav.mulighetsrommet.api.responses.ValidationError
import no.nav.mulighetsrommet.api.tilsagn.db.TilsagnDbo
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnStatus
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnType
import no.nav.mulighetsrommet.api.utbetaling.model.Tilskuddstype
import no.nav.mulighetsrommet.api.withTestApplication
import no.nav.mulighetsrommet.database.kotest.extensions.ApiDatabaseTestListener
import no.nav.mulighetsrommet.featuretoggle.model.FeatureToggle
import no.nav.mulighetsrommet.featuretoggle.service.FeatureToggleService
import no.nav.mulighetsrommet.model.Periode
import no.nav.mulighetsrommet.model.Tiltakskode
import no.nav.mulighetsrommet.validation.FieldError
import no.nav.security.mock.oauth2.MockOAuth2Server
import org.koin.ktor.ext.getKoin
import java.time.LocalDate
import java.util.UUID

class ArrangorflateOpprettKravRoutesTest : FunSpec({
    val database = extension(ApiDatabaseTestListener())

    val identMedTilgang = ArrangorflateTestUtils.identMedTilgang
    val underenhet = ArrangorflateTestUtils.underenhet
    val orgnr = underenhet.organisasjonsnummer.value

    val deltaker = ArrangorflateTestUtils.createTestDeltaker()
    val tilsagn = ArrangorflateTestUtils.createTestTilsagn().copy(type = TilsagnType.INVESTERING)
    val aftGjennomforing = GjennomforingDboFixtures.AFT1
    // TODO: gjør det tydligere i testene hvilke prismodeller som gjelder per gjennomføring
    val oppfolgingGjennomforing = GjennomforingDboFixtures.Oppfolging1
    val arrGjennomforing = GjennomforingDboFixtures.ArbeidsrettetRehabilitering
    val annetTilsagn = ArrangorflateTestUtils.createTestTilsagn().copy(
        id = UUID.fromString("00000000-0000-0000-0000-000000000010"),
        gjennomforingId = arrGjennomforing.id,
        bestillingsnummer = "A-2025/2-1",
    )

    val domain = MulighetsrommetTestDomain(
        navEnheter = listOf(NavEnhetFixtures.Innlandet, NavEnhetFixtures.Gjovik),
        ansatte = listOf(NavAnsattFixture.DonaldDuck, NavAnsattFixture.MikkeMus),
        tiltakstyper = listOf(
            TiltakstypeFixtures.AFT,
            TiltakstypeFixtures.Oppfolging,
            TiltakstypeFixtures.ArbeidsrettetRehabilitering,
        ),
        deltakere = listOf(deltaker),
        arrangorer = listOf(ArrangorflateTestUtils.hovedenhet, ArrangorflateTestUtils.underenhet),
        tilsagn = listOf(tilsagn, annetTilsagn),
        gjennomforinger = listOf(
            aftGjennomforing,
            oppfolgingGjennomforing,
            arrGjennomforing,
        ),
        avtaler = listOf(
            AvtaleFixtures.AFT, // Forhåndsgodkjent
            AvtaleFixtures.oppfolging, // Avtalt pris per time oppfølging
            AvtaleFixtures.ARR, // Annen avtalt pris
        ),
    ) {
        setTilsagnStatus(tilsagn, TilsagnStatus.GODKJENT)
    }

    val oauth = MockOAuth2Server()

    beforeSpec {
        oauth.start()
    }

    beforeEach {
        domain.initialize(database.api)
    }

    afterEach {
        database.truncateAll()
    }

    afterSpec {
        oauth.shutdown()
    }

    val tiltaksoversiktUrl = "/api/arrangorflate/tiltaksoversikt"

    test("skal kunne få gjennomføringstabellen med litt data") {
        withTestApplication(ArrangorflateTestUtils.appConfig(oauth)) {
            val response = client.get(tiltaksoversiktUrl) {
                bearerAuth(oauth.issueToken(claims = mapOf("pid" to identMedTilgang.value)).serialize())
            }

            response.status shouldBe HttpStatusCode.OK
            val body = response.body<PaginatedResponse<ArrangorflateTiltakRadDto>>()
            body.shouldNotBeNull()
            body.data.size shouldBeGreaterThan 0
        }
    }

    test("Avtalt pris per time oppfølging får liste av tilgjengelige perioder") {
        withTestApplication(ArrangorflateTestUtils.appConfig(oauth)) {
            val response =
                client.get("/api/arrangorflate/arrangor/$orgnr/gjennomforing/${oppfolgingGjennomforing.id}/opprett-krav") {
                    bearerAuth(oauth.issueToken(claims = mapOf("pid" to identMedTilgang.value)).serialize())
                }

            response.status shouldBe HttpStatusCode.OK
            val data = response.body<OpprettKravData>()
            when (data.innsendingSteg.datoVelger) {
                is DatoVelger.DatoSelect ->
                    data.innsendingSteg.datoVelger.periodeForslag.isNotEmpty()

                is DatoVelger.DatoRange ->
                    shouldFail { "Skal vise en liste av perioder for timespris innsending" }
            }
        }
    }

    test("Annen avtalt pris skal kunne velge fritt i datovelger") {
        val config = ArrangorflateTestUtils.appConfig(oauth)
        withTestApplication(config) {
            val response =
                client.get("/api/arrangorflate/arrangor/$orgnr/gjennomforing/${arrGjennomforing.id}/opprett-krav") {
                    bearerAuth(oauth.issueToken(claims = mapOf("pid" to identMedTilgang.value)).serialize())
                }

            response.status shouldBe HttpStatusCode.OK
            val data = response.body<OpprettKravData>()
            when (data.innsendingSteg.datoVelger) {
                is DatoVelger.DatoSelect ->
                    shouldFail { "Annen avtalt pris skal ha start- og sluttdato datepicker" }

                is DatoVelger.DatoRange ->
                    // skal være slutt dato for konfigurert tilsagnsperiode
                    data.innsendingSteg.datoVelger.maksSluttdato shouldBe config.okonomi.gyldigTilsagnPeriode[Tiltakskode.ARBEIDSRETTET_REHABILITERING]!!.slutt
            }
        }
    }

    test("Investeringskrav skal bare kunne velge fra forrige utbetalingsperiode") {
        withTestApplication(ArrangorflateTestUtils.appConfig(oauth)) {
            val response =
                client.get("/api/arrangorflate/arrangor/$orgnr/gjennomforing/${aftGjennomforing.id}/opprett-krav") {
                    bearerAuth(oauth.issueToken(claims = mapOf("pid" to identMedTilgang.value)).serialize())
                }

            response.status shouldBe HttpStatusCode.OK
            val data = response.body<OpprettKravData>()
            when (data.innsendingSteg.datoVelger) {
                is DatoVelger.DatoSelect ->
                    shouldFail { "Investeringer skal ha start- og sluttdato datepicker" }

                is DatoVelger.DatoRange ->
                    data.innsendingSteg.datoVelger.maksSluttdato shouldBe LocalDate.now() // Eksklusiv maks dato
            }
        }
    }

    test("opprett krav om utbetaling (med vedlegg)") {
        withTestApplication(ArrangorflateTestUtils.appConfig(oauth)) {
            val gjennomforingId = GjennomforingDboFixtures.AFT1.id
            val response = client.submitFormWithBinaryData(
                url = "/api/arrangorflate/arrangor/$orgnr/gjennomforing/$gjennomforingId/opprett-krav",
                formData = formData {
                    append("id", UUID.randomUUID().toString())
                    append("periodeStart", "2024-01-01")
                    append("periodeSlutt", "2024-02-01")
                    append("periodeType", "Eksklusiv")
                    append("kidNummer", "006402710013")
                    append("belop", 1000)
                    append(
                        key = "vedlegg",
                        value = "PDF_CONTENT".toByteArray(),
                        headers = headersOf(
                            HttpHeaders.ContentDisposition to listOf(
                                ContentDisposition.File.withParameter(
                                    ContentDisposition.Parameters.FileName,
                                    "test.pdf",
                                ).toString(),
                            ),
                            HttpHeaders.ContentType to listOf(ContentType.Application.Pdf.toString()),
                        ),
                    )
                },
            ) {
                bearerAuth(oauth.issueToken(claims = mapOf("pid" to identMedTilgang.value)).serialize())
            }

            response.status shouldBe HttpStatusCode.OK

            database.run {
                queries.utbetaling.getByGjennomforing(gjennomforingId).shouldHaveSize(1).first().should {
                    it.periode shouldBe Periode.forMonthOf(LocalDate.of(2024, 1, 1))
                    it.beregning.output.pris.belop shouldBe 1000
                    it.tilskuddstype shouldBe Tilskuddstype.TILTAK_INVESTERINGER
                    it.innsending.shouldNotBeNull().valgteTilsagn shouldBe emptySet()
                }
            }
        }
    }

    context("opprett krav med valgte tilsagn") {
        val id = UUID.fromString("00000000-0000-0000-0000-000000000012")
        val tilsagnMedDeltaker = tilsagn.copy(
            deltakere = listOf(TilsagnDbo.Deltaker(deltakerId = deltaker.id, innholdAnnet = null)),
        )

        fun withTilsagnsvalg(enabled: Boolean, test: suspend ApplicationTestBuilder.() -> Unit) {
            withTestApplication(
                ArrangorflateTestUtils.appConfig(oauth),
                additionalConfiguration = {
                    getKoin().declare<FeatureToggleService>(object : FeatureToggleService {
                        override fun isEnabled(feature: FeatureToggle): Boolean = feature == FeatureToggle.ARRANGORFLATE_VELG_TILSAGN && enabled
                    })
                },
                test = test,
            )
        }

        suspend fun HttpClient.opprettKrav(valgteTilsagn: List<String>) = submitFormWithBinaryData(
            url = "/api/arrangorflate/arrangor/$orgnr/gjennomforing/${aftGjennomforing.id}/opprett-krav",
            formData = formData {
                append("id", id.toString())
                append("periodeStart", "2024-01-01")
                append("periodeSlutt", "2024-02-01")
                append("periodeType", "Eksklusiv")
                append("belop", 1000)
                valgteTilsagn.forEach { append("valgteTilsagn", it) }
                append(
                    key = "vedlegg",
                    value = "PDF_CONTENT".toByteArray(),
                    headers = headersOf(
                        HttpHeaders.ContentDisposition to listOf(
                            ContentDisposition.File.withParameter(
                                ContentDisposition.Parameters.FileName,
                                "test.pdf",
                            ).toString(),
                        ),
                        HttpHeaders.ContentType to listOf(ContentType.Application.Pdf.toString()),
                    ),
                )
            },
        ) {
            bearerAuth(oauth.issueToken(claims = mapOf("pid" to identMedTilgang.value)).serialize())
        }

        test("krever valg når et tilgjengelig tilsagn har deltakere selv uten periodeoverlapp") {
            database.run {
                queries.tilsagn.upsert(tilsagnMedDeltaker)
                setTilsagnStatus(tilsagnMedDeltaker, TilsagnStatus.GODKJENT)
            }
            withTilsagnsvalg(enabled = true) {
                val response = client.opprettKrav(emptyList())

                response.status shouldBe HttpStatusCode.BadRequest
                response.body<ValidationError>().errors shouldBe listOf(
                    FieldError("/valgteTilsagn", "Du må velge minst ett tilsagn"),
                )
                database.run {
                    queries.utbetaling.getByGjennomforing(aftGjennomforing.id) shouldBe emptyList()
                    queries.utbetaling.get(id) shouldBe null
                }
            }
        }

        test("godtar et valgt tilgjengelig tilsagn med deltakere uten periodeoverlapp") {
            database.run {
                queries.tilsagn.upsert(tilsagnMedDeltaker)
                setTilsagnStatus(tilsagnMedDeltaker, TilsagnStatus.GODKJENT)
            }
            withTilsagnsvalg(enabled = true) {
                val response = client.opprettKrav(listOf(tilsagn.id.toString()))

                response.status shouldBe HttpStatusCode.OK
                database.run {
                    queries.utbetaling.getByGjennomforing(aftGjennomforing.id).shouldHaveSize(1).single()
                        .innsending.shouldNotBeNull().valgteTilsagn shouldBe setOf(tilsagn.id)
                }
            }
        }

        test("tillater tomt valg med deltakere når tilsagnsvalg er deaktivert") {
            database.run {
                queries.tilsagn.upsert(tilsagnMedDeltaker)
                setTilsagnStatus(tilsagnMedDeltaker, TilsagnStatus.GODKJENT)
            }
            withTilsagnsvalg(enabled = false) {
                val response = client.opprettKrav(emptyList())

                response.status shouldBe HttpStatusCode.OK
                database.run {
                    queries.utbetaling.getByGjennomforing(aftGjennomforing.id).shouldHaveSize(1).single()
                        .innsending.shouldNotBeNull().valgteTilsagn shouldBe emptySet()
                }
            }
        }

        test("tillater tomt valg når ingen tilgjengelige tilsagn har deltakere") {
            withTilsagnsvalg(enabled = true) {
                val response = client.opprettKrav(emptyList())

                response.status shouldBe HttpStatusCode.OK
                database.run {
                    queries.utbetaling.getByGjennomforing(aftGjennomforing.id).shouldHaveSize(1).single()
                        .innsending.shouldNotBeNull().valgteTilsagn shouldBe emptySet()
                }
            }
        }

        test("tilsagn med feil type utløser ikke krav om valg") {
            val utilgjengeligTilsagn = tilsagnMedDeltaker.copy(type = TilsagnType.TILSAGN)
            database.run {
                queries.tilsagn.upsert(utilgjengeligTilsagn)
                setTilsagnStatus(utilgjengeligTilsagn, TilsagnStatus.GODKJENT)
            }
            withTilsagnsvalg(enabled = true) {
                val response = client.opprettKrav(emptyList())

                response.status shouldBe HttpStatusCode.OK
                database.run {
                    queries.utbetaling.getByGjennomforing(aftGjennomforing.id).shouldHaveSize(1).single()
                        .innsending.shouldNotBeNull().valgteTilsagn shouldBe emptySet()
                }
            }
        }

        test("avviser godkjent tilsagn med feil type for gjennomføringens prismodell") {
            val utilgjengeligTilsagn = tilsagn.copy(type = TilsagnType.TILSAGN)
            database.run {
                queries.tilsagn.upsert(utilgjengeligTilsagn)
                setTilsagnStatus(utilgjengeligTilsagn, TilsagnStatus.GODKJENT)
            }
            withTilsagnsvalg(enabled = true) {
                val response = client.opprettKrav(listOf(tilsagn.id.toString()))

                response.status shouldBe HttpStatusCode.BadRequest
                response.body<ValidationError>().errors shouldBe listOf(
                    FieldError("/valgteTilsagn", "Du kan bare velge tilsagn som hører til denne gjennomføringen"),
                )
                database.run {
                    queries.utbetaling.get(id) shouldBe null
                }
            }
        }

        test("avviser tilsagn som ikke er godkjent") {
            database.run {
                setTilsagnStatus(tilsagn, TilsagnStatus.ANNULLERT)
            }
            withTilsagnsvalg(enabled = true) {
                val response = client.opprettKrav(listOf(tilsagn.id.toString()))

                response.status shouldBe HttpStatusCode.BadRequest
                response.body<ValidationError>().errors shouldBe listOf(
                    FieldError("/valgteTilsagn", "Du kan bare velge tilsagn som hører til denne gjennomføringen"),
                )
                database.run {
                    queries.utbetaling.get(id) shouldBe null
                }
            }
        }

        test("lagrer valgte tilsagn fra gjennomføringen") {
            withTestApplication(ArrangorflateTestUtils.appConfig(oauth)) {
                val response = client.opprettKrav(listOf(tilsagn.id.toString()))

                response.status shouldBe HttpStatusCode.OK
                database.run {
                    queries.utbetaling.getByGjennomforing(aftGjennomforing.id).shouldHaveSize(1).single()
                        .innsending.shouldNotBeNull().valgteTilsagn shouldBe setOf(tilsagn.id)
                }
            }
        }

        test("leser gjentatte multipart-felt og lagrer duplikater kun én gang") {
            withTestApplication(ArrangorflateTestUtils.appConfig(oauth)) {
                val response = client.opprettKrav(listOf(tilsagn.id.toString(), tilsagn.id.toString()))

                response.status shouldBe HttpStatusCode.OK
                database.run {
                    queries.utbetaling.getByGjennomforing(aftGjennomforing.id).shouldHaveSize(1).single()
                        .innsending.shouldNotBeNull().valgteTilsagn shouldBe setOf(tilsagn.id)
                }
            }
        }

        test("avviser ukjent tilsagn") {
            withTestApplication(ArrangorflateTestUtils.appConfig(oauth)) {
                val response = client.opprettKrav(listOf("00000000-0000-0000-0000-000000000011"))

                response.status shouldBe HttpStatusCode.BadRequest
                response.body<ValidationError>().errors shouldBe listOf(
                    FieldError("/valgteTilsagn", "Du kan bare velge tilsagn som hører til denne gjennomføringen"),
                )
                database.run {
                    queries.utbetaling.getByGjennomforing(aftGjennomforing.id) shouldBe emptyList()
                    queries.utbetaling.get(id) shouldBe null
                }
            }
        }

        test("avviser tilsagn fra en annen gjennomføring hos samme arrangør") {
            withTestApplication(ArrangorflateTestUtils.appConfig(oauth)) {
                val response = client.opprettKrav(listOf(annetTilsagn.id.toString()))

                response.status shouldBe HttpStatusCode.BadRequest
                response.body<ValidationError>().errors shouldBe listOf(
                    FieldError("/valgteTilsagn", "Du kan bare velge tilsagn som hører til denne gjennomføringen"),
                )
                database.run {
                    queries.utbetaling.getByGjennomforing(aftGjennomforing.id) shouldBe emptyList()
                    queries.utbetaling.get(id) shouldBe null
                }
            }
        }

        test("avviser blanding av tilsagn fra egen og annen gjennomføring") {
            withTestApplication(ArrangorflateTestUtils.appConfig(oauth)) {
                val response = client.opprettKrav(listOf(tilsagn.id.toString(), annetTilsagn.id.toString()))

                response.status shouldBe HttpStatusCode.BadRequest
                response.body<ValidationError>().errors shouldBe listOf(
                    FieldError("/valgteTilsagn", "Du kan bare velge tilsagn som hører til denne gjennomføringen"),
                )
                database.run {
                    queries.utbetaling.getByGjennomforing(aftGjennomforing.id) shouldBe emptyList()
                    queries.utbetaling.get(id) shouldBe null
                }
            }
        }

        test("avviser ugyldig UUID med feltfeil") {
            withTestApplication(ArrangorflateTestUtils.appConfig(oauth)) {
                val response = client.opprettKrav(listOf("ugyldig-uuid"))

                response.status shouldBe HttpStatusCode.BadRequest
                response.body<ValidationError>().errors shouldBe listOf(
                    FieldError("/valgteTilsagn", "Tilsagns-ID-en har feil format"),
                )
                database.run {
                    queries.utbetaling.getByGjennomforing(aftGjennomforing.id) shouldBe emptyList()
                    queries.utbetaling.get(id) shouldBe null
                }
            }
        }
    }
})
