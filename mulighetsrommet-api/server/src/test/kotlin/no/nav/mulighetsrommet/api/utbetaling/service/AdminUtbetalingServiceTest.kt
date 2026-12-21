package no.nav.mulighetsrommet.api.utbetaling.service

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import io.kotest.assertions.arrow.core.shouldBeLeft
import io.kotest.assertions.arrow.core.shouldBeRight
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.data.blocking.forAll
import io.kotest.data.row
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.should
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeTypeOf
import io.mockk.clearMocks
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import no.nav.common.kafka.util.KafkaUtils
import no.nav.mulighetsrommet.admin.aarsakerbegrunnelse.AarsakerOgBegrunnelseRequest
import no.nav.mulighetsrommet.admin.arrangor.BetalingsinformasjonQuery
import no.nav.mulighetsrommet.admin.endringshistorikk.EndringshistorikkType
import no.nav.mulighetsrommet.admin.journalpost.FormatJournalpostValidator
import no.nav.mulighetsrommet.admin.journalpost.ForventetBruker
import no.nav.mulighetsrommet.admin.journalpost.JournalpostValidator
import no.nav.mulighetsrommet.admin.journalpost.JournalpostValidator.JournalpostValideringError
import no.nav.mulighetsrommet.api.ApplicationConfigTest
import no.nav.mulighetsrommet.api.clients.saf.SafClient
import no.nav.mulighetsrommet.api.clients.saf.SafDokument
import no.nav.mulighetsrommet.api.clients.saf.SafDokumentvariant
import no.nav.mulighetsrommet.api.clients.saf.SafError
import no.nav.mulighetsrommet.api.clients.saf.SafJournalpost
import no.nav.mulighetsrommet.api.domain.arrangor.Betalingsinformasjon
import no.nav.mulighetsrommet.api.domain.navansatt.NavAnsattRolle
import no.nav.mulighetsrommet.api.domain.navansatt.Rolle
import no.nav.mulighetsrommet.api.domain.testing.fixture.ArrangorFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.AvtaleFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavAnsattFixture
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures.Gjovik
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures.Innlandet
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollStatus
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollType
import no.nav.mulighetsrommet.api.fixtures.MulighetsrommetTestDomain
import no.nav.mulighetsrommet.api.fixtures.TilsagnFixtures.Tilsagn1
import no.nav.mulighetsrommet.api.fixtures.TilsagnFixtures.Tilsagn2
import no.nav.mulighetsrommet.api.fixtures.TilsagnFixtures.createTilsagn
import no.nav.mulighetsrommet.api.fixtures.UtbetalingFixtures.utbetaling1
import no.nav.mulighetsrommet.api.fixtures.UtbetalingFixtures.utbetaling2
import no.nav.mulighetsrommet.api.fixtures.UtbetalingFixtures.utbetalingLinje1
import no.nav.mulighetsrommet.api.fixtures.UtbetalingFixtures.utbetalingLinje2
import no.nav.mulighetsrommet.api.fixtures.setTilsagnStatus
import no.nav.mulighetsrommet.api.fixtures.setUtbetalingLinjeStatus
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures.AFT1
import no.nav.mulighetsrommet.api.tilsagn.TilsagnService
import no.nav.mulighetsrommet.api.tilsagn.model.GyldigTilsagnPeriode
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningAnnenAvtaltPris
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnStatus
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.ArrangorReferanseType
import no.nav.mulighetsrommet.api.utbetaling.api.UtbetalingRequest
import no.nav.mulighetsrommet.api.utbetaling.api.UtbetalingVedleggDto
import no.nav.mulighetsrommet.api.utbetaling.api.ValutaBelopRequest
import no.nav.mulighetsrommet.api.utbetaling.model.OpprettUtbetalingLinje
import no.nav.mulighetsrommet.api.utbetaling.model.OpprettUtbetalingLinjer
import no.nav.mulighetsrommet.api.utbetaling.model.Tilskuddstype
import no.nav.mulighetsrommet.api.utbetaling.model.UpsertUtbetaling
import no.nav.mulighetsrommet.api.utbetaling.model.Utbetaling
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningFri
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingLinjeReturnertAarsak
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingLinjeStatus
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingStatusAarsak
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingStatusType
import no.nav.mulighetsrommet.database.kotest.extensions.ApiDatabaseTestListener
import no.nav.mulighetsrommet.kafka.KAFKA_CONSUMER_RECORD_PROCESSOR_SCHEDULED_AT
import no.nav.mulighetsrommet.model.GjennomforingStatusType
import no.nav.mulighetsrommet.model.JournalpostId
import no.nav.mulighetsrommet.model.Kontonummer
import no.nav.mulighetsrommet.model.NOK
import no.nav.mulighetsrommet.model.Periode
import no.nav.mulighetsrommet.model.Tiltaksadministrasjon
import no.nav.mulighetsrommet.model.Valuta
import no.nav.mulighetsrommet.model.ValutaBelop
import no.nav.mulighetsrommet.tokenprovider.AccessType
import no.nav.mulighetsrommet.validation.FieldError
import no.nav.tiltak.okonomi.FakturaStatusType
import no.nav.tiltak.okonomi.Fakturanummer
import no.nav.tiltak.okonomi.OkonomiBestillingMelding
import no.nav.tiltak.okonomi.toOkonomiPart
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

private val BESTILLING_TOPIC = ApplicationConfigTest.kafka.topics.okonomiBestillingTopic

class AdminUtbetalingServiceTest : FunSpec({
    val database = extension(ApiDatabaseTestListener())

    afterEach {
        database.truncateAll()
    }

    val umiddelbarUtbetaling = TidligstTidspunktForUtbetalingCalculator { _, _ -> null }
    val betalingsinformasjon: BetalingsinformasjonQuery = mockk()

    coEvery { betalingsinformasjon.execute(any()) } returns Betalingsinformasjon.BBan(
        kontonummer = Kontonummer("12345678901"),
        referanse = null,
    )

    fun createTilsagnService(): TilsagnService = TilsagnService(
        GyldigTilsagnPeriode(emptyMap()),
        db = database.api,
        navAnsattService = mockk(),
    )

    fun createInnerUtbetalingService(
        tilsagnService: TilsagnService = createTilsagnService(),
        tidligstTidspunktForUtbetaling: TidligstTidspunktForUtbetalingCalculator = umiddelbarUtbetaling,
    ): UtbetalingService = UtbetalingService(
        config = UtbetalingService.Config(
            tidligstTidspunktForUtbetaling = tidligstTidspunktForUtbetaling,
        ),
        tilsagnService = tilsagnService,
        betalingsinformasjon = betalingsinformasjon,
    )

    fun createUtbetalingService(
        tilsagnService: TilsagnService = createTilsagnService(),
        tidligstTidspunktForUtbetaling: TidligstTidspunktForUtbetalingCalculator = umiddelbarUtbetaling,
        journalpostValidator: JournalpostValidator = FormatJournalpostValidator,
        safClient: SafClient = mockk(),
    ): AdminUtbetalingService {
        val utbetalingService = createInnerUtbetalingService(tilsagnService, tidligstTidspunktForUtbetaling)
        return AdminUtbetalingService(
            db = database.api,
            utbetalingService = utbetalingService,
            journalpostValidator = journalpostValidator,
            safClient = safClient,
            today = { LocalDate.of(2025, 1, 10) },
        )
    }

    val saksbehandler = NavAnsattFixture.DonaldDuck.medRoller(
        setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK)),
    )
    val attestant = NavAnsattFixture.MikkeMus.medRoller(
        setOf(NavAnsattRolle.kontorspesifikk(Rolle.OKONOMI_ATTESTANT_GRUPPETILTAK, setOf(Innlandet.enhetsnummer))),
    )

    val enkeltplassSaksbehandler = NavAnsattFixture.FetterAnton.medRoller(
        setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS)),
    )
    val enkeltplassBeslutter = attestant.medRoller(
        setOf(NavAnsattRolle.kontorspesifikk(Rolle.OKONOMI_BESLUTTER_ENKELTPLASS, setOf(Innlandet.enhetsnummer))),
    )
    val enkeltplassUtbetaling = utbetaling2.copy(
        gjennomforingId = GjennomforingDboFixtures.EnkelAmo.id,
        status = UtbetalingStatusType.TIL_BEHANDLING,
        beregning = utbetaling1.beregning,
        periode = utbetaling1.periode,
    )
    val enkeltplassTilsagn = createTilsagn(
        gjennomforingId = GjennomforingDboFixtures.EnkelAmo.id,
        lopenummer = 5,
    )
    val enkeltplassLinje = utbetalingLinje1.copy(
        tilsagnId = enkeltplassTilsagn.id,
        utbetalingId = enkeltplassUtbetaling.id,
        fakturanummer = "${enkeltplassTilsagn.bestillingsnummer}-1",
    )

    val utbetalingsDato = LocalDate.of(2025, 1, 12)

    context("PDF-vedlegg") {
        val journalpostId = JournalpostId("453857496")
        val safClient = mockk<SafClient>()
        val service = createUtbetalingService(safClient = safClient)
        val journalpost = SafJournalpost(
            journalpostId = journalpostId.value,
            dokumenter = listOf(
                SafDokument(
                    dokumentInfoId = "111",
                    tittel = "Faktura",
                    dokumentvarianter = listOf(
                        SafDokumentvariant("ARKIV", "PDF", true),
                        SafDokumentvariant("ORIGINAL", "PDF", true),
                    ),
                ),
                SafDokument(
                    dokumentInfoId = "222",
                    tittel = "Vedlegg",
                    dokumentvarianter = listOf(
                        SafDokumentvariant("ARKIV", "PDF", true),
                        SafDokumentvariant("SLADDET", "PDF", true),
                    ),
                ),
                SafDokument(
                    dokumentInfoId = "333",
                    dokumentvarianter = listOf(SafDokumentvariant("ARKIV", "PDF", false)),
                ),
                SafDokument(
                    dokumentInfoId = "444",
                    dokumentvarianter = listOf(SafDokumentvariant("ORIGINAL", "DOCX", true)),
                ),
            ),
        )

        beforeEach {
            clearMocks(safClient)
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, enkeltplassSaksbehandler),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                utbetalinger = listOf(utbetaling1.copy(journalpostId = journalpostId)),
            ).initialize(database.api)
            coEvery {
                safClient.hentDokumenterForJournalpost(
                    journalpostId.value,
                    AccessType.M2M,
                )
            } returns journalpost.right()
        }

        test("lister hvert tilgjengelige PDF-dokument én gang uten å hente filene") {
            service.hentVedleggForUtbetaling(utbetaling1.id, AccessType.M2M).shouldBeRight(
                listOf(
                    UtbetalingVedleggDto("111", "Faktura", "ARKIV"),
                    UtbetalingVedleggDto("222", "Vedlegg", "SLADDET"),
                ),
            )
            coVerify(exactly = 0) { safClient.hentDokument(any(), any(), any(), any()) }
        }

        test("foretrekker sladdet PDF fra utbetalingens journalpost") {
            coEvery { safClient.hentDokument("453857496", "222", "SLADDET", AccessType.M2M) } returns byteArrayOf(
                1,
                2,
                3,
            ).right()

            service.hentVedleggPdf(utbetaling1.id, "222", AccessType.M2M)
                .shouldBeRight().toList() shouldBe listOf<Byte>(1, 2, 3)
            coVerify(exactly = 1) { safClient.hentDokument("453857496", "222", "SLADDET", AccessType.M2M) }
        }

        test("bruker innlogget brukers token til både metadata og dokument") {
            val accessType = AccessType.OBO.AzureAd("brukertoken")
            coEvery {
                safClient.hentDokumenterForJournalpost(
                    journalpostId.value,
                    accessType,
                )
            } returns journalpost.right()
            coEvery { safClient.hentDokument("453857496", "111", "ARKIV", accessType) } returns byteArrayOf(1).right()

            service.hentVedleggForUtbetaling(utbetaling1.id, accessType).shouldBeRight()
            service.hentVedleggPdf(utbetaling1.id, "111", accessType).shouldBeRight()

            coVerify(exactly = 2) { safClient.hentDokumenterForJournalpost("453857496", accessType) }
            coVerify(exactly = 1) { safClient.hentDokument("453857496", "111", "ARKIV", accessType) }
        }

        for (dokumentInfoId in listOf("999", "333", "444")) {
            test("avviser dokument $dokumentInfoId uten tilgjengelig PDF før filen hentes") {
                service.hentVedleggPdf(utbetaling1.id, dokumentInfoId, AccessType.M2M)
                    .shouldBeLeft().shouldBeTypeOf<UtbetalingError.NotFound>()
                coVerify(exactly = 0) { safClient.hentDokument(any(), any(), any(), any()) }
            }
        }

        test("returnerer tom liste når journalposten ikke har PDF-dokumenter") {
            coEvery {
                safClient.hentDokumenterForJournalpost(journalpostId.value, AccessType.M2M)
            } returns SafJournalpost(journalpostId.value).right()

            service.hentVedleggForUtbetaling(utbetaling1.id, AccessType.M2M)
                .shouldBeRight().shouldBeEmpty()
        }

        test("returnerer tom liste når ingen PDF-dokumenter er tilgjengelige") {
            coEvery {
                safClient.hentDokumenterForJournalpost(journalpostId.value, AccessType.M2M)
            } returns SafJournalpost(
                journalpostId.value,
                dokumenter = listOf(
                    SafDokument("333", dokumentvarianter = listOf(SafDokumentvariant("ARKIV", "PDF", false))),
                    SafDokument("444", dokumentvarianter = listOf(SafDokumentvariant("ORIGINAL", "DOCX", true))),
                ),
            ).right()

            service.hentVedleggForUtbetaling(utbetaling1.id, AccessType.M2M)
                .shouldBeRight().shouldBeEmpty()
        }

        test("returnerer tom liste når SAF nekter tilgang til journalposten") {
            coEvery {
                safClient.hentDokumenterForJournalpost(journalpostId.value, AccessType.M2M)
            } returns SafError.Forbidden.left()

            service.hentVedleggForUtbetaling(utbetaling1.id, AccessType.M2M)
                .shouldBeRight().shouldBeEmpty()
        }

        test("returnerer tom liste når utbetalingen ikke har journalpost") {
            val id = UUID.randomUUID()
            database.api.transaction { queries.utbetaling.upsert(utbetaling1.copy(id = id)) }

            service.hentVedleggForUtbetaling(id, AccessType.M2M)
                .shouldBeRight().shouldBeEmpty()
            coVerify(exactly = 0) { safClient.hentDokumenterForJournalpost(any(), any()) }
        }

        test("returnerer NotFound ved PDF-henting når utbetalingen ikke har journalpost") {
            val id = UUID.randomUUID()
            database.api.transaction { queries.utbetaling.upsert(utbetaling1.copy(id = id)) }

            service.hentVedleggPdf(id, "111", AccessType.M2M)
                .shouldBeLeft().shouldBeTypeOf<UtbetalingError.NotFound>()
            coVerify(exactly = 0) { safClient.hentDokument(any(), any(), any(), any()) }
        }
    }

    context("opprett og rediger utbetaling") {
        val upsert = UtbetalingRequest(
            id = UUID.randomUUID(),
            gjennomforingId = AFT1.id,
            periodeStart = LocalDate.of(2025, 1, 1),
            periodeSlutt = LocalDate.of(2025, 1, 31),
            journalpostId = "123123123",
            pris = ValutaBelopRequest(10, Valuta.NOK),
            referanse = null,
            utbetalingsDato = utbetalingsDato,
            kommentar = "Arrangør trenger penger",
        )

        beforeEach {
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                utbetalinger = listOf(utbetaling1.copy(status = UtbetalingStatusType.GENERERT)),
            ).initialize(database.api)
        }

        test("utbetaling blir opprettet med fri-beregning") {
            val service = createUtbetalingService()

            val utbetaling = service.opprettUtbetaling(
                request = upsert,
                agent = saksbehandler.navIdent,
            ).shouldBeRight()

            utbetaling.id.shouldNotBeNull()
            utbetaling.periode shouldBe Periode.forMonthOf(LocalDate.of(2025, 1, 1))
            utbetaling.beregning shouldBe UtbetalingBeregningFri.from(10.NOK)
        }

        test("samme utbetaling kan ikke opprettes to ganger") {
            val service = createUtbetalingService()

            service.opprettUtbetaling(upsert, saksbehandler.navIdent).shouldBeRight()

            service.opprettUtbetaling(upsert, saksbehandler.navIdent) shouldHaveValidationErrors listOf(
                FieldError.of("Utbetalingen er allerede opprettet"),
            )
        }

        test("journalpostId er påkrevd for norsk arrangør") {
            val service = createUtbetalingService()

            service.opprettUtbetaling(
                upsert.copy(journalpostId = null),
                saksbehandler.navIdent,
            ) shouldHaveValidationErrors listOf(
                FieldError("/journalpostId", "Journalpost-ID er påkrevd"),
            )
        }

        test("utbetalingsDato er påkrevd for norsk arrangør") {
            val service = createUtbetalingService()

            service.opprettUtbetaling(
                upsert.copy(utbetalingsDato = null),
                saksbehandler.navIdent,
            ) shouldBeLeft UtbetalingError.Valideringsfeil(
                listOf(
                    FieldError("/utbetalingsDato", "Utbetalingsdato er påkrevd"),
                ),
            )
        }

        test("journalpostId og utbetalingsDato er påkrevd for norsk arrangør") {
            val service = createUtbetalingService()

            service.opprettUtbetaling(
                upsert.copy(journalpostId = null, utbetalingsDato = null),
                saksbehandler.navIdent,
            ) shouldBeLeft UtbetalingError.Valideringsfeil(
                listOf(
                    FieldError("/utbetalingsDato", "Utbetalingsdato er påkrevd"),
                    FieldError("/journalpostId", "Journalpost-ID er påkrevd"),
                ),
            )
        }

        test("journalpostId er påkrevd ved redigering for norsk arrangør") {
            val service = createUtbetalingService()

            service.opprettUtbetaling(upsert, saksbehandler.navIdent).shouldBeRight()

            service.redigerUtbetaling(
                upsert.copy(journalpostId = null),
                saksbehandler.navIdent,
            ) shouldBeLeft UtbetalingError.Valideringsfeil(
                listOf(
                    FieldError("/journalpostId", "Journalpost-ID er påkrevd"),
                ),
            )
        }

        test("utbetalingsDato er påkrevd ved redigering for norsk arrangør") {
            val service = createUtbetalingService()

            service.opprettUtbetaling(upsert, saksbehandler.navIdent).shouldBeRight()

            service.redigerUtbetaling(
                upsert.copy(utbetalingsDato = null),
                saksbehandler.navIdent,
            ) shouldBeLeft UtbetalingError.Valideringsfeil(
                listOf(
                    FieldError("/utbetalingsDato", "Utbetalingsdato er påkrevd"),
                ),
            )
        }

        test("journalpostId og utbetalingsDato er påkrevd ved redigering for norsk arrangør") {
            val service = createUtbetalingService()

            service.opprettUtbetaling(upsert, saksbehandler.navIdent).shouldBeRight()

            service.redigerUtbetaling(
                upsert.copy(journalpostId = null, utbetalingsDato = null),
                saksbehandler.navIdent,
            ) shouldBeLeft UtbetalingError.Valideringsfeil(
                listOf(
                    FieldError("/utbetalingsDato", "Utbetalingsdato er påkrevd"),
                    FieldError("/journalpostId", "Journalpost-ID er påkrevd"),
                ),
            )
        }

        test("journalpostId er ikke påkrevd for utenlandsk arrangør") {
            val utenlandskArrangor = ArrangorFixtures.Utenlandsk.hovedenhet
            val gjennomforingMedUtenlandskArrangor = AFT1.copy(arrangorId = utenlandskArrangor.id)
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler),
                arrangorer = listOf(utenlandskArrangor),
                gjennomforinger = listOf(gjennomforingMedUtenlandskArrangor),
            ).initialize(database.api)

            val service = createUtbetalingService()

            service.opprettUtbetaling(
                upsert.copy(gjennomforingId = gjennomforingMedUtenlandskArrangor.id, journalpostId = null),
                saksbehandler.navIdent,
            ).shouldBeRight()
        }

        test("utbetalingsDato er ikke påkrevd for utenlandsk arrangør") {
            val utenlandskArrangor = ArrangorFixtures.Utenlandsk.hovedenhet
            val gjennomforingMedUtenlandskArrangor = AFT1.copy(arrangorId = utenlandskArrangor.id)
            MulighetsrommetTestDomain(
                arrangorer = listOf(utenlandskArrangor),
                gjennomforinger = listOf(gjennomforingMedUtenlandskArrangor),
                ansatte = listOf(saksbehandler),
            ).initialize(database.api)

            val service = createUtbetalingService()

            service.opprettUtbetaling(
                upsert.copy(gjennomforingId = gjennomforingMedUtenlandskArrangor.id, utbetalingsDato = null),
                saksbehandler.navIdent,
            ).shouldBeRight()
        }

        context("journalpostvalidering") {
            fun arrangorOrgnr(arrangorId: UUID) = database.api.session {
                repository.arrangor.get(arrangorId).organisasjonsnummer
            }

            test("journalpost som tilhører arrangøren godtas") {
                val journalpostValidator = mockk<JournalpostValidator>()
                coEvery {
                    journalpostValidator.validerJournalpost(any(), any(), any())
                } returns JournalpostId("123123123").right()
                val service = createUtbetalingService(
                    journalpostValidator = journalpostValidator,
                )

                service.opprettUtbetaling(upsert, saksbehandler.navIdent).shouldBeRight()

                val forventetBruker = ForventetBruker.Bedrift(arrangorOrgnr(AFT1.arrangorId))
                coVerify(exactly = 1) {
                    journalpostValidator.validerJournalpost(
                        journalpostId = "123123123",
                        forventetBruker = forventetBruker,
                        accessType = AccessType.M2M,
                    )
                }
            }

            test("feil fra journalpostvalidering gir valideringsfeil på journalpostId") {
                forAll(
                    row(
                        JournalpostValideringError.TilhorerAnnenVirksomhet,
                        "Journalposten tilhører en annen virksomhet",
                    ),
                    row(JournalpostValideringError.TilhorerPerson, "Journalposten tilhører en person"),
                    row(JournalpostValideringError.NotFound, "Fant ingen journalpost med id 123123123"),
                    row(JournalpostValideringError.SafError, "Klarte ikke å slå opp journalpost"),
                ) { error, melding ->
                    val journalpostValidator = mockk<JournalpostValidator>()
                    coEvery { journalpostValidator.validerJournalpost(any(), any(), any()) } returns error.left()
                    val service = createUtbetalingService(
                        journalpostValidator = journalpostValidator,
                    )

                    runBlocking {
                        service.opprettUtbetaling(upsert, saksbehandler.navIdent) shouldBeLeft
                            UtbetalingError.Valideringsfeil(listOf(FieldError("/journalpostId", melding)))
                    }
                }
            }
        }

        test("kan redigeres når den er til behandling") {
            val service = createUtbetalingService()

            service.opprettUtbetaling(
                upsert,
                saksbehandler.navIdent,
            ).shouldBeRight().status shouldBe UtbetalingStatusType.TIL_BEHANDLING

            val kommentar = "Arrangør trenger mer penger"
            val beregning = UtbetalingBeregningFri.from(ValutaBelop(100, Valuta.NOK))
            service.redigerUtbetaling(
                upsert.copy(kommentar = kommentar, pris = ValutaBelopRequest(100, Valuta.NOK)),
                saksbehandler.navIdent,
            ).shouldBeRight().should {
                it.kommentar shouldBe kommentar
                it.beregning shouldBe beregning
            }
        }

        test("kan ikke redigeres når utbetalingen er en innsending") {
            val service = createUtbetalingService()

            val innsending = UpsertUtbetaling.Innsending(
                id = upsert.id,
                gjennomforingId = upsert.gjennomforingId,
                periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
                beregning = UtbetalingBeregningFri.from(10.NOK),
                tilskuddstype = Tilskuddstype.TILTAK_DRIFTSTILSKUDD,
                referanse = null,
                valgteTilsagn = emptySet(),
            )
            val innerService = createInnerUtbetalingService()
            database.api.transaction {
                innerService.opprettUtbetaling(innsending, saksbehandler.navIdent)
            }.shouldBeRight().status shouldBe UtbetalingStatusType.TIL_BEHANDLING

            service.redigerUtbetaling(
                upsert,
                saksbehandler.navIdent,
            ) shouldHaveValidationErrors listOf(
                FieldError.of("Utbetalingen kan ikke redigeres"),
            )
        }

        test("kan ikke redigeres når den er generert") {
            val service = createUtbetalingService()

            service.redigerUtbetaling(
                upsert.copy(id = utbetaling1.id),
                saksbehandler.navIdent,
            ) shouldHaveValidationErrors listOf(
                FieldError.of("Utbetalingen kan ikke redigeres"),
            )
        }

        test("opprettelse for enkeltplass krever enkeltplass-saksbehandler") {
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, enkeltplassSaksbehandler),
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
            ).initialize(database.api)

            val enkeltplassUpsert = upsert.copy(gjennomforingId = GjennomforingDboFixtures.EnkelAmo.id, referanse = ArrangorReferanseType.KID, kidNummer = "116")
            val service = createUtbetalingService()

            service.opprettUtbetaling(enkeltplassUpsert, saksbehandler.navIdent).shouldBeLeft()
                .shouldBeTypeOf<UtbetalingError.ManglerTilgang>()

            service.opprettUtbetaling(enkeltplassUpsert, enkeltplassSaksbehandler.navIdent).shouldBeRight()
        }

        test("opprettelse sperres for enkeltplass med status som sperrer ny økonomi") {
            listOf(
                GjennomforingStatusType.ENKELTPLASS_IKKE_AKTUELL to "Ikke aktuell",
                GjennomforingStatusType.ENKELTPLASS_FEILREGISTRERT to "Feilregistrert",
            ).forEach { [status, beskrivelse] ->
                database.truncateAll()
                MulighetsrommetTestDomain(
                    ansatte = listOf(enkeltplassSaksbehandler),
                    gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo.copy(status = status)),
                ).initialize(database.api)

                val enkeltplassUpsert = upsert.copy(gjennomforingId = GjennomforingDboFixtures.EnkelAmo.id)
                val service = createUtbetalingService()
                service.opprettUtbetaling(enkeltplassUpsert, enkeltplassSaksbehandler.navIdent)
                    .shouldBeLeft() shouldBe UtbetalingError.Valideringsfeil(
                    listOf(FieldError.of("Kan ikke opprette utbetaling fordi deltakelsen har status $beskrivelse")),
                )
            }
        }

        test("enkeltplass-saksbehandler kan ikke opprette avtaleutbetaling") {
            MulighetsrommetTestDomain(
                ansatte = listOf(enkeltplassSaksbehandler),
            ).initialize(database.api)

            val service = createUtbetalingService()

            service.opprettUtbetaling(upsert, enkeltplassSaksbehandler.navIdent)
                .shouldBeLeft().shouldBeTypeOf<UtbetalingError.ManglerTilgang>()
        }

        test("redigering autoriseres mot lagret gjennomføring selv om forespørselen har en annen") {
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler),
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
                utbetalinger = listOf(enkeltplassUtbetaling),
            ).initialize(database.api)

            val service = createUtbetalingService()

            val redigerMedAnnenGjennomforing = upsert.copy(
                id = enkeltplassUtbetaling.id,
                gjennomforingId = AFT1.id,
            )

            service.redigerUtbetaling(
                redigerMedAnnenGjennomforing,
                saksbehandler.navIdent,
            ).shouldBeLeft().shouldBeTypeOf<UtbetalingError.ManglerTilgang>()
        }

        test("redigering kan ikke flytte utbetaling til en annen gjennomføring") {
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                utbetalinger = listOf(utbetaling1.copy(status = UtbetalingStatusType.TIL_BEHANDLING)),
            ).initialize(database.api)

            val service = createUtbetalingService()

            val redigerMedAnnenGjennomforing = upsert.copy(
                id = utbetaling1.id,
                gjennomforingId = GjennomforingDboFixtures.EnkelAmo.id,
            )

            service.redigerUtbetaling(
                redigerMedAnnenGjennomforing,
                saksbehandler.navIdent,
            ) shouldHaveValidationErrors listOf(
                FieldError.of("Utbetalingen kan ikke flyttes til en annen gjennomføring"),
            )
        }
    }

    context("opprett og rediger korreksjon") {
        val upsert = UtbetalingRequest(
            id = UUID.randomUUID(),
            gjennomforingId = AFT1.id,
            periodeStart = LocalDate.of(2025, 1, 1),
            periodeSlutt = LocalDate.of(2025, 1, 31),
            korrigererUtbetaling = utbetaling1.id,
            korreksjonBegrunnelse = "Feilutbetaling",
            pris = ValutaBelopRequest(10, Valuta.NOK),
        )

        beforeEach {
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                utbetalinger = listOf(
                    utbetaling1.copy(status = UtbetalingStatusType.FERDIG_BEHANDLET),
                    utbetaling2.copy(status = UtbetalingStatusType.GENERERT),
                ),
            ).initialize(database.api)
        }

        test("korreksjon autoriseres mot gjennomføringen til originalutbetalingen") {
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, enkeltplassSaksbehandler),
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
                utbetalinger = listOf(enkeltplassUtbetaling.copy(status = UtbetalingStatusType.FERDIG_BEHANDLET)),
            ).initialize(database.api)

            val service = createUtbetalingService()

            val korreksjon = upsert.copy(korrigererUtbetaling = enkeltplassUtbetaling.id, referanse = ArrangorReferanseType.FAKTURANUMMER, fakturanummer = "INV-116")

            service.opprettUtbetaling(korreksjon, saksbehandler.navIdent)
                .shouldBeLeft().shouldBeTypeOf<UtbetalingError.ManglerTilgang>()

            service.opprettUtbetaling(korreksjon, enkeltplassSaksbehandler.navIdent).shouldBeRight()
        }

        test("korreksjon sperres for feilregistrert enkeltplass") {
            val feilregistrertEnkeltplass = GjennomforingDboFixtures.EnkelAmo.copy(
                status = GjennomforingStatusType.ENKELTPLASS_FEILREGISTRERT,
            )
            val originalutbetaling = enkeltplassUtbetaling.copy(status = UtbetalingStatusType.FERDIG_BEHANDLET)
            MulighetsrommetTestDomain(
                ansatte = listOf(enkeltplassSaksbehandler),
                gjennomforinger = listOf(feilregistrertEnkeltplass),
                utbetalinger = listOf(originalutbetaling),
            ).initialize(database.api)

            val korreksjon = upsert.copy(
                gjennomforingId = feilregistrertEnkeltplass.id,
                korrigererUtbetaling = originalutbetaling.id,
            )
            createUtbetalingService().opprettUtbetaling(korreksjon, enkeltplassSaksbehandler.navIdent)
                .shouldBeLeft() shouldBe UtbetalingError.Valideringsfeil(
                listOf(FieldError.of("Kan ikke opprette utbetaling fordi deltakelsen har status Feilregistrert")),
            )
        }

        test("korreksjon må gjelde for en eksisterende utbetaling") {
            val service = createUtbetalingService()

            service.opprettUtbetaling(
                request = upsert.copy(korrigererUtbetaling = UUID.randomUUID()),
                agent = saksbehandler.navIdent,
            ) shouldHaveValidationErrors listOf(
                FieldError.of("Utbetaling som skal korrigeres eksisterer ikke"),
            )
        }

        test("korreksjon kan ikke opprettes for genererte utbetalinger") {
            val service = createUtbetalingService()

            service.opprettUtbetaling(
                request = upsert.copy(korrigererUtbetaling = utbetaling2.id),
                agent = saksbehandler.navIdent,
            ) shouldHaveValidationErrors listOf(
                FieldError.of("Utbetaling kan ikke korrigeres når den har status GENERERT"),
            )
        }

        test("korreksjon kan opprettes og redigeres") {
            val service = createUtbetalingService()

            service.opprettUtbetaling(
                request = upsert,
                agent = saksbehandler.navIdent,
            ).shouldBeRight().korreksjon shouldBe Utbetaling.Korreksjon(
                gjelderUtbetalingId = utbetaling1.id,
                begrunnelse = "Feilutbetaling",
            )

            service.redigerUtbetaling(
                request = upsert.copy(korreksjonBegrunnelse = "Fordi det ble feil"),
                agent = saksbehandler.navIdent,
            ).shouldBeRight().korreksjon shouldBe Utbetaling.Korreksjon(
                gjelderUtbetalingId = utbetaling1.id,
                begrunnelse = "Fordi det ble feil",
            )
        }
    }

    context("behandling av utbetaling") {
        test("gruppetiltak-saksbehandler kan ikke sende enkeltplassutbetaling til godkjenning") {
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler),
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
                utbetalinger = listOf(enkeltplassUtbetaling),
            ).initialize(database.api)

            val service = createUtbetalingService()
            val opprett = createOpprettUtbetalingLinjer(enkeltplassUtbetaling.id, emptyList())

            service.sendTilGodkjenning(opprett, saksbehandler.navIdent).shouldBeLeft()
                .shouldBeTypeOf<UtbetalingError.ManglerTilgang>()
        }

        test("gruppetiltak-attestant kan ikke godkjenne enkeltplassutbetaling") {
            MulighetsrommetTestDomain(
                ansatte = listOf(attestant),
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
                tilsagn = listOf(enkeltplassTilsagn),
                utbetalinger = listOf(enkeltplassUtbetaling.copy(status = UtbetalingStatusType.TIL_GODKJENNING)),
                utbetalingLinjer = listOf(enkeltplassLinje),
            ) {
                setUtbetalingLinjeStatus(enkeltplassLinje, UtbetalingLinjeStatus.TIL_GODKJENNING)
            }.initialize(database.api)

            val service = createUtbetalingService()

            service.godkjennUtbetalingLinje(enkeltplassLinje.id, attestant.navIdent)
                .shouldBeLeft().shouldBeTypeOf<UtbetalingError.ManglerTilgang>()
        }

        test("lagrer, erstatter og sletter avvikskommentar ved innsending") {
            val utbetaling = utbetaling1.copy(
                status = UtbetalingStatusType.TIL_BEHANDLING,
            )
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(Tilsagn1),
                utbetalinger = listOf(utbetaling),
            ) {
                setTilsagnStatus(Tilsagn1, TilsagnStatus.GODKJENT)
            }.initialize(database.api)
            database.api.transaction {
                queries.utbetaling.setKommentarAvvik(utbetaling.id, "Opprinnelig kommentar")
                queries.utbetaling.setBegrunnelseMindreBetalt(utbetaling.id, "Historisk begrunnelse")
            }
            val service = createUtbetalingService()
            val linje = createUtbetalingLinje(Tilsagn1.id)

            service.sendTilGodkjenning(
                createOpprettUtbetalingLinjer(utbetaling.id, listOf(linje), kommentarAvvik = "Ny kommentar"),
                saksbehandler.navIdent,
            ).shouldBeRight().kommentarAvvik shouldBe "Ny kommentar"
            database.run {
                queries.utbetaling.getOrError(utbetaling.id).should {
                    it.kommentarAvvik shouldBe "Ny kommentar"
                    it.begrunnelseMindreBetalt shouldBe "Historisk begrunnelse"
                }
            }

            database.api.transaction {
                queries.utbetaling.setStatus(utbetaling.id, UtbetalingStatusType.TIL_BEHANDLING)
            }
            service.sendTilGodkjenning(
                createOpprettUtbetalingLinjer(utbetaling.id, listOf(linje), kommentarAvvik = null),
                saksbehandler.navIdent,
            ).shouldBeRight()
            database.run { queries.utbetaling.getOrError(utbetaling.id).kommentarAvvik } shouldBe null
        }

        test("avvist innsending beholder avvikskommentar og eksisterende linjer") {
            val utbetaling = utbetaling1.copy(
                status = UtbetalingStatusType.TIL_BEHANDLING,
            )
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(Tilsagn1),
                utbetalinger = listOf(utbetaling),
                utbetalingLinjer = listOf(utbetalingLinje1),
            ) {
                setTilsagnStatus(Tilsagn1, TilsagnStatus.GODKJENT)
            }.initialize(database.api)
            database.api.transaction {
                queries.utbetaling.setKommentarAvvik(utbetaling.id, "Behold denne kommentaren")
                queries.utbetaling.setBegrunnelseMindreBetalt(utbetaling.id, "Historisk begrunnelse")
            }
            val service = createUtbetalingService()
            val ugyldigLinje = createUtbetalingLinje(Tilsagn1.id, 0.NOK)

            service.sendTilGodkjenning(
                createOpprettUtbetalingLinjer(
                    utbetaling.id,
                    listOf(ugyldigLinje),
                    kommentarAvvik = "Skal ikke lagres",
                ),
                saksbehandler.navIdent,
            ) shouldHaveValidationErrors listOf(
                FieldError.of("Totalt beløp må være større enn 0"),
            )

            database.run {
                queries.utbetaling.getOrError(utbetaling.id).should {
                    it.kommentarAvvik shouldBe "Behold denne kommentaren"
                    it.begrunnelseMindreBetalt shouldBe "Historisk begrunnelse"
                }
                queries.utbetalingLinje.getByUtbetalingId(utbetaling.id).map { it.id } shouldBe listOf(utbetalingLinje1.id)
            }
        }

        test("enkeltplass-beslutter kan godkjenne enkeltplassutbetaling") {
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, enkeltplassBeslutter),
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
                tilsagn = listOf(enkeltplassTilsagn),
                utbetalinger = listOf(enkeltplassUtbetaling.copy(status = UtbetalingStatusType.TIL_GODKJENNING)),
                utbetalingLinjer = listOf(enkeltplassLinje),
            ) {
                setTilsagnStatus(enkeltplassTilsagn, TilsagnStatus.GODKJENT)
                setUtbetalingLinjeStatus(enkeltplassLinje, UtbetalingLinjeStatus.TIL_GODKJENNING)
            }.initialize(database.api)

            val service = createUtbetalingService()

            service.godkjennUtbetalingLinje(enkeltplassLinje.id, enkeltplassBeslutter.navIdent).shouldBeRight()
        }

        test("enkeltplass-beslutter kan ikke godkjenne avtaleutbetaling") {
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, enkeltplassBeslutter),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(Tilsagn1),
                utbetalinger = listOf(utbetaling1.copy(status = UtbetalingStatusType.TIL_GODKJENNING)),
                utbetalingLinjer = listOf(utbetalingLinje1),
            ) {
                setUtbetalingLinjeStatus(utbetalingLinje1, UtbetalingLinjeStatus.TIL_GODKJENNING)
            }.initialize(database.api)

            val service = createUtbetalingService()
            service.godkjennUtbetalingLinje(utbetalingLinje1.id, enkeltplassBeslutter.navIdent)
                .shouldBeLeft().shouldBeTypeOf<UtbetalingError.ManglerTilgang>()
        }

        test("godkjenning nektes hvis enkeltplass-beslutter ikke har tilgang til kostnadsstedet") {
            val enkeltplassBeslutterVedAnnetKostnadssted = enkeltplassBeslutter.medRoller(
                setOf(
                    NavAnsattRolle.kontorspesifikk(Rolle.OKONOMI_BESLUTTER_ENKELTPLASS, setOf(Gjovik.enhetsnummer)),
                ),
            )
            MulighetsrommetTestDomain(
                ansatte = listOf(enkeltplassBeslutterVedAnnetKostnadssted),
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
                tilsagn = listOf(enkeltplassTilsagn),
                utbetalinger = listOf(enkeltplassUtbetaling.copy(status = UtbetalingStatusType.TIL_GODKJENNING)),
                utbetalingLinjer = listOf(enkeltplassLinje),
            ) {
                setUtbetalingLinjeStatus(enkeltplassLinje, UtbetalingLinjeStatus.TIL_GODKJENNING)
            }.initialize(database.api)

            val service = createUtbetalingService()
            service.godkjennUtbetalingLinje(enkeltplassLinje.id, enkeltplassBeslutterVedAnnetKostnadssted.navIdent)
                .shouldBeLeft().shouldBeTypeOf<UtbetalingError.ManglerTilgang>()
        }

        test("gruppetiltak-saksbehandler kan ikke returnere enkeltplassutbetaling") {
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler),
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
                tilsagn = listOf(enkeltplassTilsagn),
                utbetalinger = listOf(enkeltplassUtbetaling.copy(status = UtbetalingStatusType.TIL_GODKJENNING)),
                utbetalingLinjer = listOf(enkeltplassLinje),
            ) {
                setUtbetalingLinjeStatus(enkeltplassLinje, UtbetalingLinjeStatus.TIL_GODKJENNING)
            }.initialize(database.api)

            val service = createUtbetalingService()

            service.returnerUtbetalingLinje(
                id = enkeltplassLinje.id,
                aarsaker = listOf(UtbetalingLinjeReturnertAarsak.FEIL_BELOP),
                begrunnelse = null,
                navIdent = saksbehandler.navIdent,
            ).shouldBeLeft().shouldBeTypeOf<UtbetalingError.ManglerTilgang>()
        }

        test("returnering nektes hvis enkeltplass-beslutter ikke har tilgang til kostnadsstedet") {
            val enkeltplassBeslutterVedAnnetKostnadssted = enkeltplassBeslutter.medRoller(
                setOf(
                    NavAnsattRolle.kontorspesifikk(Rolle.OKONOMI_BESLUTTER_ENKELTPLASS, setOf(Gjovik.enhetsnummer)),
                ),
            )
            MulighetsrommetTestDomain(
                ansatte = listOf(enkeltplassBeslutterVedAnnetKostnadssted),
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
                tilsagn = listOf(enkeltplassTilsagn),
                utbetalinger = listOf(enkeltplassUtbetaling.copy(status = UtbetalingStatusType.TIL_GODKJENNING)),
                utbetalingLinjer = listOf(enkeltplassLinje),
            ) {
                setUtbetalingLinjeStatus(enkeltplassLinje, UtbetalingLinjeStatus.TIL_GODKJENNING)
            }.initialize(database.api)

            val service = createUtbetalingService()

            service.returnerUtbetalingLinje(
                id = enkeltplassLinje.id,
                aarsaker = listOf(UtbetalingLinjeReturnertAarsak.FEIL_BELOP),
                begrunnelse = null,
                navIdent = enkeltplassBeslutterVedAnnetKostnadssted.navIdent,
            ).shouldBeLeft().shouldBeTypeOf<UtbetalingError.ManglerTilgang>()
        }

        test("enkeltplass-beslutter kan returnere enkeltplassutbetaling") {
            MulighetsrommetTestDomain(
                ansatte = listOf(enkeltplassBeslutter),
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
                tilsagn = listOf(enkeltplassTilsagn),
                utbetalinger = listOf(enkeltplassUtbetaling.copy(status = UtbetalingStatusType.TIL_GODKJENNING)),
                utbetalingLinjer = listOf(enkeltplassLinje),
            ) {
                setUtbetalingLinjeStatus(enkeltplassLinje, UtbetalingLinjeStatus.TIL_GODKJENNING)
            }.initialize(database.api)

            val service = createUtbetalingService()

            service.returnerUtbetalingLinje(
                id = enkeltplassLinje.id,
                aarsaker = listOf(UtbetalingLinjeReturnertAarsak.FEIL_BELOP),
                begrunnelse = null,
                navIdent = enkeltplassBeslutter.navIdent,
            ).shouldBeRight()
        }

        test("gruppetiltak-attestant må ha tilgang til kostnadsstedet for å returnere") {
            val attestantVedAnnetKostnadssted = attestant.medRoller(
                setOf(NavAnsattRolle.kontorspesifikk(Rolle.OKONOMI_ATTESTANT_GRUPPETILTAK, setOf(Gjovik.enhetsnummer))),
            )
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, attestantVedAnnetKostnadssted),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(Tilsagn1),
                utbetalinger = listOf(utbetaling1.copy(status = UtbetalingStatusType.TIL_GODKJENNING)),
                utbetalingLinjer = listOf(utbetalingLinje1),
            ) {
                setUtbetalingLinjeStatus(utbetalingLinje1, UtbetalingLinjeStatus.TIL_GODKJENNING)
            }.initialize(database.api)

            val service = createUtbetalingService()

            service.returnerUtbetalingLinje(
                id = utbetalingLinje1.id,
                aarsaker = listOf(UtbetalingLinjeReturnertAarsak.FEIL_BELOP),
                begrunnelse = null,
                navIdent = attestantVedAnnetKostnadssted.navIdent,
            ).shouldBeLeft().shouldBeTypeOf<UtbetalingError.ManglerTilgang>()
        }

        test("skal ikke kunne beslutte utbetalingslinje når ansatt mangler attestant-rolle") {
            val ansattUtenRoller = attestant.medRoller(emptySet())
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, ansattUtenRoller),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(Tilsagn1),
                utbetalinger = listOf(utbetaling1.copy(status = UtbetalingStatusType.TIL_GODKJENNING)),
                utbetalingLinjer = listOf(utbetalingLinje1),
            ) {
                setTilsagnStatus(Tilsagn1, TilsagnStatus.GODKJENT)
                setUtbetalingLinjeStatus(utbetalingLinje1, UtbetalingLinjeStatus.TIL_GODKJENNING)
            }.initialize(database.api)

            val service = createUtbetalingService()

            service.godkjennUtbetalingLinje(
                id = utbetalingLinje1.id,
                navIdent = ansattUtenRoller.navIdent,
            ) shouldBeLeft UtbetalingError.ManglerTilgang(
                "Du mangler kontorspesifikk tilgang til utbetalingen",
                setOf(Rolle.OKONOMI_ATTESTANT_GRUPPETILTAK),
            )
        }

        test("kan ikke godkjenne egen utbetaling") {
            val attestantOgSaksbehandler = attestant.medRoller(attestant.roller + saksbehandler.roller)
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, attestantOgSaksbehandler),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(Tilsagn1),
                utbetalinger = listOf(utbetaling1.copy(status = UtbetalingStatusType.TIL_BEHANDLING)),
            ) {
                setTilsagnStatus(Tilsagn1, TilsagnStatus.GODKJENT)
            }.initialize(database.api)

            val service = createUtbetalingService()

            val linje = createUtbetalingLinje(Tilsagn1.id)
            val opprett = createOpprettUtbetalingLinjer(utbetaling1.id, listOf(linje))
            service.sendTilGodkjenning(opprett, attestantOgSaksbehandler.navIdent).shouldBeRight()

            service.godkjennUtbetalingLinje(
                linje.id,
                attestantOgSaksbehandler.navIdent,
            ) shouldHaveValidationErrors listOf(
                FieldError.of("Du kan ikke beslutte noe du selv har behandlet"),
            )
        }

        test("kan godkjenne utbetaling når man har besluttet tilsagnet") {
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, attestant),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(Tilsagn1),
                utbetalinger = listOf(utbetaling1.copy(status = UtbetalingStatusType.TIL_BEHANDLING)),
            ) {
                setTilsagnStatus(Tilsagn1, TilsagnStatus.GODKJENT, besluttetAv = attestant.navIdent)
            }.initialize(database.api)

            val service = createUtbetalingService()

            val linje = createUtbetalingLinje(Tilsagn1.id)
            val opprett = createOpprettUtbetalingLinjer(utbetaling1.id, listOf(linje))
            service.sendTilGodkjenning(opprett, saksbehandler.navIdent).shouldBeRight()

            service.godkjennUtbetalingLinje(
                id = linje.id,
                navIdent = attestant.navIdent,
            ).shouldBeRight().status shouldBe UtbetalingStatusType.FERDIG_BEHANDLET
        }

        test("returnering av utbetalingslinje setter den i RETURNERT status") {
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, attestant),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(Tilsagn1),
                utbetalinger = listOf(utbetaling1.copy(status = UtbetalingStatusType.TIL_BEHANDLING)),
            ) {
                setTilsagnStatus(Tilsagn1, TilsagnStatus.GODKJENT)
            }.initialize(database.api)

            val service = createUtbetalingService()

            val linje = createUtbetalingLinje(Tilsagn1.id)
            val opprett = createOpprettUtbetalingLinjer(utbetaling1.id, listOf(linje))
            service.sendTilGodkjenning(opprett, saksbehandler.navIdent).shouldBeRight()

            service.returnerUtbetalingLinje(
                id = linje.id,
                aarsaker = listOf(UtbetalingLinjeReturnertAarsak.ANNET),
                begrunnelse = "Maksbeløp er 5",
                navIdent = attestant.navIdent,
            ).shouldBeRight().status shouldBe UtbetalingStatusType.RETURNERT

            database.run {
                queries.utbetalingLinje.getOrError(linje.id).status shouldBe UtbetalingLinjeStatus.RETURNERT
            }
        }

        test("sletting av utbetalingslinje skjer ikke ved valideringsfeil") {
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, attestant),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(Tilsagn1),
                utbetalinger = listOf(utbetaling1.copy(status = UtbetalingStatusType.TIL_BEHANDLING)),
            ) {
                setTilsagnStatus(Tilsagn1, TilsagnStatus.GODKJENT)
            }.initialize(database.api)

            val service = createUtbetalingService()

            val linje1 = createUtbetalingLinje(Tilsagn1.id, 1000.NOK)
            val opprett1 = createOpprettUtbetalingLinjer(utbetaling1.id, listOf(linje1))
            service.sendTilGodkjenning(opprett1, saksbehandler.navIdent).shouldBeRight()

            service.returnerUtbetalingLinje(
                id = linje1.id,
                aarsaker = listOf(UtbetalingLinjeReturnertAarsak.ANNET),
                begrunnelse = "Maksbeløp er 5",
                navIdent = attestant.navIdent,
            ).shouldBeRight().status shouldBe UtbetalingStatusType.RETURNERT

            val linje2 = createUtbetalingLinje(Tilsagn1.id, 0.NOK)
            val opprett2 = createOpprettUtbetalingLinjer(utbetaling1.id, listOf(linje2))
            service.sendTilGodkjenning(opprett2, saksbehandler.navIdent) shouldHaveValidationErrors listOf(
                FieldError.of("Totalt beløp må være større enn 0"),
                FieldError(
                    "/kommentarAvvik",
                    "Skriv en kommentar som forklarer avviket",
                ),
            )

            database.run {
                queries.utbetalingLinje.getOrError(linje1.id).status shouldBe UtbetalingLinjeStatus.RETURNERT
            }
        }

        test("avvisning i tjenesten beholder avvikskommentar, historisk begrunnelse og eksisterende linjer") {
            val utbetaling = utbetaling1.copy(status = UtbetalingStatusType.TIL_BEHANDLING)
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(Tilsagn1),
                utbetalinger = listOf(utbetaling),
                utbetalingLinjer = listOf(utbetalingLinje1),
            ) {
                setTilsagnStatus(Tilsagn1, TilsagnStatus.GODKJENT)
                setUtbetalingLinjeStatus(utbetalingLinje1, UtbetalingLinjeStatus.TIL_GODKJENNING)
            }.initialize(database.api)
            database.api.transaction {
                queries.utbetaling.setKommentarAvvik(utbetaling.id, "Opprinnelig kommentar")
                queries.utbetaling.setBegrunnelseMindreBetalt(utbetaling.id, "Historisk begrunnelse")
            }

            val service = createUtbetalingService()
            val nyLinje = createUtbetalingLinje(Tilsagn1.id, 1000.NOK)

            service.sendTilGodkjenning(
                createOpprettUtbetalingLinjer(
                    utbetaling.id,
                    listOf(nyLinje),
                    kommentarAvvik = "Ny kommentar",
                ),
                saksbehandler.navIdent,
            ) shouldHaveValidationErrors listOf(
                FieldError.of("Utbetaling kan ikke sendes til godkjenning fordi den allerede har andre utbetalingslinjer"),
            )

            database.run {
                queries.utbetaling.getOrError(utbetaling.id).should {
                    it.kommentarAvvik shouldBe "Opprinnelig kommentar"
                    it.begrunnelseMindreBetalt shouldBe "Historisk begrunnelse"
                }
                queries.utbetalingLinje.getByUtbetalingId(utbetaling.id).map { it.id } shouldBe listOf(utbetalingLinje1.id)
                queries.utbetalingLinje.getOrError(utbetalingLinje1.id).should {
                    it.status shouldBe UtbetalingLinjeStatus.TIL_GODKJENNING
                    it.pris shouldBe 200.NOK
                }
            }
        }

        test("skal ikke kunne godkjenne utbetalingslinje hvis den er allerede godkjent") {
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, attestant),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(Tilsagn1),
                utbetalinger = listOf(utbetaling1.copy(status = UtbetalingStatusType.TIL_BEHANDLING)),
                utbetalingLinjer = listOf(utbetalingLinje1),
            ) {
                setTilsagnStatus(Tilsagn1, TilsagnStatus.GODKJENT)
                setUtbetalingLinjeStatus(utbetalingLinje1, UtbetalingLinjeStatus.GODKJENT)
            }.initialize(database.api)

            val service = createUtbetalingService()

            service.godkjennUtbetalingLinje(
                id = utbetalingLinje1.id,
                navIdent = attestant.navIdent,
            ) shouldHaveValidationErrors listOf(
                FieldError.of("Utbetalingen kan ikke godkjennes"),
            )
        }

        test("oppdatering av returnert utbetalingslinje setter status TIL_GODKJENNING") {
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, attestant),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(Tilsagn1),
                utbetalinger = listOf(utbetaling1.copy(status = UtbetalingStatusType.TIL_BEHANDLING)),
                utbetalingLinjer = listOf(utbetalingLinje1),
            ) {
                setTilsagnStatus(Tilsagn1, TilsagnStatus.GODKJENT)
                setUtbetalingLinjeStatus(utbetalingLinje1, UtbetalingLinjeStatus.RETURNERT)
            }.initialize(database.api)

            val service = createUtbetalingService()

            val linje = createUtbetalingLinje(id = utbetalingLinje1.id, tilsagnId = Tilsagn1.id)
            val opprett = createOpprettUtbetalingLinjer(utbetaling1.id, listOf(linje))
            service.sendTilGodkjenning(opprett, saksbehandler.navIdent).shouldBeRight()

            database.run {
                queries.utbetaling.getOrError(utbetaling1.id).status shouldBe UtbetalingStatusType.TIL_GODKJENNING
                queries.utbetalingLinje.getOrError(utbetalingLinje1.id).status shouldBe UtbetalingLinjeStatus.TIL_GODKJENNING
            }
        }

        test("skal bare kunne opprette utbetalingslinje når utbetalingsperiode og tilsagnsperiode overlapper") {
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(Tilsagn1),
                utbetalinger = listOf(
                    utbetaling1.copy(
                        periode = Periode.forMonthOf(LocalDate.of(2023, 4, 4)),
                        status = UtbetalingStatusType.TIL_BEHANDLING,
                    ),
                ),
            ) {
                setTilsagnStatus(Tilsagn1, TilsagnStatus.GODKJENT)
            }.initialize(database.api)

            val service = createUtbetalingService()

            shouldThrow<IllegalArgumentException> {
                val linje = createUtbetalingLinje(Tilsagn1.id)
                val opprett = createOpprettUtbetalingLinjer(utbetaling1.id, listOf(linje))
                service.sendTilGodkjenning(opprett, saksbehandler.navIdent)
            }.message shouldBe "Utbetalingsperiode og tilsagnsperiode overlapper ikke"
        }

        test("ved ny innsending til godkjenning skal utbetalingslinjer som ikke er inkludert i forespørselen slettes fra databasen") {
            val tilsagn1 = Tilsagn1.copy(
                periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
            )
            val tilsagn2 = Tilsagn2.copy(
                periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
            )
            val utbetaling = utbetaling1.copy(
                periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
                beregning = UtbetalingBeregningFri(
                    input = UtbetalingBeregningFri.Input(10.NOK),
                    output = UtbetalingBeregningFri.Output(10.NOK),
                ),
                status = UtbetalingStatusType.TIL_BEHANDLING,
            )

            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, attestant),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(tilsagn1, tilsagn2),
                utbetalinger = listOf(utbetaling),
            ) {
                setTilsagnStatus(tilsagn1, TilsagnStatus.GODKJENT)
                setTilsagnStatus(tilsagn2, TilsagnStatus.GODKJENT)
            }.initialize(database.api)
            val service = createUtbetalingService()

            val utbetalingLinje1 = createUtbetalingLinje(tilsagn1.id, 5.NOK)
            val utbetalingLinje2 = createUtbetalingLinje(tilsagn2.id, 5.NOK)
            val opprett1 = createOpprettUtbetalingLinjer(utbetaling.id, listOf(utbetalingLinje1, utbetalingLinje2))
            service.sendTilGodkjenning(opprett1, saksbehandler.navIdent).shouldBeRight()

            service.returnerUtbetalingLinje(
                id = utbetalingLinje1.id,
                aarsaker = listOf(UtbetalingLinjeReturnertAarsak.FEIL_BELOP),
                begrunnelse = null,
                navIdent = attestant.navIdent,
            ).shouldBeRight().status shouldBe UtbetalingStatusType.RETURNERT

            val opprett2 = createOpprettUtbetalingLinjer(
                utbetaling1.id,
                listOf(utbetalingLinje1),
                kommentarAvvik = "Kommentar til arrangøren",
            )
            service.sendTilGodkjenning(opprett2, saksbehandler.navIdent).shouldBeRight()

            val utbetalingLinjer = database.run { queries.utbetalingLinje.getByUtbetalingId(utbetaling.id) }
            utbetalingLinjer.size shouldBe 1
            utbetalingLinjer[0].id shouldBe utbetalingLinje1.id
            database.run {
                queries.totrinnskontroll.get(
                    utbetalingLinje2.id,
                    TotrinnskontrollType.UTBETALING_LINJE_OPPRETTELSE,
                ).shouldBeNull()
            }
        }

        test("alle utbetalingLinjer (selv godkjente) blir returnert når saksbehandler returnerer en utbetalingslinje") {
            val tilsagn1 = Tilsagn1.copy(
                periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
            )
            val tilsagn2 = Tilsagn2.copy(
                periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
            )
            val utbetaling = utbetaling1.copy(
                periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
                beregning = UtbetalingBeregningFri(
                    input = UtbetalingBeregningFri.Input(10.NOK),
                    output = UtbetalingBeregningFri.Output(10.NOK),
                ),
                status = UtbetalingStatusType.TIL_BEHANDLING,
            )

            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, attestant),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(tilsagn1, tilsagn2),
                utbetalinger = listOf(utbetaling),
            ) {
                setTilsagnStatus(tilsagn1, TilsagnStatus.GODKJENT)
                setTilsagnStatus(tilsagn2, TilsagnStatus.GODKJENT)
            }.initialize(database.api)
            val service = createUtbetalingService()

            val utbetalingLinje1 = createUtbetalingLinje(tilsagn1.id, 5.NOK)
            val utbetalingLinje2 = createUtbetalingLinje(tilsagn2.id, 5.NOK)
            val opprett = createOpprettUtbetalingLinjer(utbetaling.id, listOf(utbetalingLinje1, utbetalingLinje2))
            service.sendTilGodkjenning(opprett, saksbehandler.navIdent).shouldBeRight()

            service.godkjennUtbetalingLinje(
                utbetalingLinje1.id,
                attestant.navIdent,
            ).shouldBeRight().status shouldBe UtbetalingStatusType.TIL_GODKJENNING

            database.run {
                queries.utbetalingLinje.getOrError(utbetalingLinje1.id).status shouldBe UtbetalingLinjeStatus.GODKJENT
            }

            service.returnerUtbetalingLinje(
                id = utbetalingLinje2.id,
                aarsaker = listOf(UtbetalingLinjeReturnertAarsak.ANNET),
                begrunnelse = "Maksbeløp er 5",
                navIdent = saksbehandler.navIdent,
            ).shouldBeRight().status shouldBe UtbetalingStatusType.RETURNERT

            database.run {
                queries.utbetalingLinje.getOrError(utbetalingLinje1.id).status shouldBe UtbetalingLinjeStatus.RETURNERT
                queries.totrinnskontroll.getOrError(
                    utbetalingLinje1.id,
                    TotrinnskontrollType.UTBETALING_LINJE_OPPRETTELSE,
                ).should {
                    it.status shouldBe TotrinnskontrollStatus.RETURNERT
                    it.beslutning.shouldNotBeNull().utfortAv shouldBe Tiltaksadministrasjon
                }

                queries.utbetalingLinje.getOrError(utbetalingLinje1.id).status shouldBe UtbetalingLinjeStatus.RETURNERT
                queries.totrinnskontroll.getOrError(
                    utbetalingLinje2.id,
                    TotrinnskontrollType.UTBETALING_LINJE_OPPRETTELSE,
                ).should {
                    it.status shouldBe TotrinnskontrollStatus.RETURNERT
                    it.beslutning.shouldNotBeNull().utfortAv shouldBe saksbehandler.navIdent
                }
            }
        }

        test("løpenummer, fakturanummer og periode blir utledet fra tilsagnet og utbetalingen") {
            val tilsagn1 = Tilsagn2.copy(
                periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
                bestillingsnummer = "A-2025/1-1",
            )

            val tilsagn2 = Tilsagn1.copy(
                periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
                bestillingsnummer = "A-2025/1-2",
            )

            val utbetaling1 = utbetaling1.copy(
                periode = Periode(LocalDate.of(2023, 12, 15), LocalDate.of(2025, 1, 15)),
            )

            val utbetaling2 = utbetaling2.copy(
                periode = Periode(LocalDate.of(2025, 1, 15), LocalDate.of(2025, 2, 15)),
            )

            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(tilsagn1, tilsagn2),
                utbetalinger = listOf(
                    utbetaling1.copy(status = UtbetalingStatusType.TIL_BEHANDLING),
                    utbetaling2.copy(status = UtbetalingStatusType.TIL_BEHANDLING),
                ),
            ) {
                setTilsagnStatus(tilsagn1, TilsagnStatus.GODKJENT)
                setTilsagnStatus(tilsagn2, TilsagnStatus.GODKJENT)
            }.initialize(database.api)

            val service = createUtbetalingService()

            val linje1 = createUtbetalingLinje(tilsagn1.id, 100.NOK)
            val linje2 = createUtbetalingLinje(tilsagn2.id, 900.NOK)
            val opprett1 = createOpprettUtbetalingLinjer(utbetaling1.id, listOf(linje1, linje2))
            service.sendTilGodkjenning(opprett1, saksbehandler.navIdent).shouldBeRight()

            val linje3 = createUtbetalingLinje(tilsagn1.id, 500.NOK)
            val opprett2 = createOpprettUtbetalingLinjer(utbetaling2.id, listOf(linje3))
            service.sendTilGodkjenning(opprett2, saksbehandler.navIdent).shouldBeRight()

            database.run {
                queries.utbetalingLinje.getOrError(linje1.id).should {
                    it.pris shouldBe 100.NOK
                    it.periode shouldBe Periode(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 1, 15))
                    it.lopenummer shouldBe 1
                    it.faktura.fakturanummer shouldBe "A-2025/1-1-1"
                }

                queries.utbetalingLinje.getOrError(linje2.id).should {
                    it.pris shouldBe 900.NOK
                    it.periode shouldBe Periode(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 1, 15))
                    it.lopenummer shouldBe 1
                    it.faktura.fakturanummer shouldBe "A-2025/1-2-1"
                }

                queries.utbetalingLinje.getOrError(linje3.id).should {
                    it.pris shouldBe 500.NOK
                    it.lopenummer shouldBe 2
                    it.faktura.fakturanummer shouldBe "A-2025/1-1-2"
                    it.periode shouldBe Periode(LocalDate.of(2025, 1, 15), LocalDate.of(2025, 2, 1))
                }
            }
        }

        test("løpenummer og fakturanummer beholdes ved returnering og godkjenning av utbetalingslinje for samme tilsagn") {
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, attestant),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(Tilsagn1),
                utbetalinger = listOf(utbetaling1.copy(status = UtbetalingStatusType.TIL_BEHANDLING)),
            ) {
                setTilsagnStatus(Tilsagn1, TilsagnStatus.GODKJENT)
            }.initialize(database.api)

            val service = createUtbetalingService()

            val linje1 = createUtbetalingLinje(Tilsagn1.id)
            val opprett1 = createOpprettUtbetalingLinjer(utbetaling1.id, listOf(linje1))
            service.sendTilGodkjenning(opprett1, saksbehandler.navIdent).shouldBeRight()

            database.run {
                queries.utbetalingLinje.getOrError(linje1.id).should {
                    it.lopenummer shouldBe 1
                    it.faktura.fakturanummer shouldBe "A-2025/1-1-1"
                }
            }

            service.returnerUtbetalingLinje(
                id = linje1.id,
                aarsaker = listOf(UtbetalingLinjeReturnertAarsak.ANNET),
                begrunnelse = "Maksbeløp er 5",
                navIdent = attestant.navIdent,
            ).shouldBeRight().status shouldBe UtbetalingStatusType.RETURNERT

            service.sendTilGodkjenning(opprett1, saksbehandler.navIdent).shouldBeRight()

            database.run {
                queries.utbetalingLinje.getOrError(linje1.id).should {
                    it.lopenummer shouldBe 1
                    it.faktura.fakturanummer shouldBe "A-2025/1-1-1"
                }
            }

            service.returnerUtbetalingLinje(
                id = linje1.id,
                aarsaker = listOf(UtbetalingLinjeReturnertAarsak.ANNET),
                begrunnelse = "Maksbeløp er 5",
                navIdent = attestant.navIdent,
            ).shouldBeRight().status shouldBe UtbetalingStatusType.RETURNERT

            val linje2 = createUtbetalingLinje(Tilsagn1.id)
            val opprett2 = createOpprettUtbetalingLinjer(utbetaling1.id, listOf(linje2))
            service.sendTilGodkjenning(opprett2, saksbehandler.navIdent).shouldBeRight()

            database.run {
                queries.utbetalingLinje.getOrError(linje2.id).should {
                    it.lopenummer shouldBe 1
                    it.faktura.fakturanummer shouldBe "A-2025/1-1-1"
                }
            }
        }

        test("alle utbetalingLinjer blir returnert hvis tilsagn ikke har godkjent-status når utbetalingslinje blir forsøkt godkjent") {
            val tilsagn1 = Tilsagn1.copy(
                periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
                bestillingsnummer = "A-2025/1-1",
            )

            val tilsagn2 = Tilsagn2.copy(
                periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
                bestillingsnummer = "A-2025/1-2",
            )

            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, attestant),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(tilsagn1, tilsagn2),
                utbetalinger = listOf(utbetaling1.copy(status = UtbetalingStatusType.TIL_GODKJENNING)),
                utbetalingLinjer = listOf(utbetalingLinje1, utbetalingLinje2),
            ) {
                setTilsagnStatus(tilsagn1, TilsagnStatus.GODKJENT)
                setTilsagnStatus(tilsagn2, TilsagnStatus.OPPGJORT)
                setUtbetalingLinjeStatus(utbetalingLinje1, UtbetalingLinjeStatus.TIL_GODKJENNING)
                setUtbetalingLinjeStatus(utbetalingLinje2, UtbetalingLinjeStatus.TIL_GODKJENNING)
            }.initialize(database.api)

            val service = createUtbetalingService()

            service.godkjennUtbetalingLinje(
                id = utbetalingLinje1.id,
                navIdent = attestant.navIdent,
            ).shouldBeRight().status shouldBe UtbetalingStatusType.RETURNERT

            database.run {
                queries.utbetalingLinje.getByUtbetalingId(utbetaling1.id).should { [first, second] ->
                    first.id shouldBe utbetalingLinje2.id
                    first.status shouldBe UtbetalingLinjeStatus.RETURNERT

                    second.id shouldBe utbetalingLinje1.id
                    second.status shouldBe UtbetalingLinjeStatus.RETURNERT
                }

                queries.totrinnskontroll.getOrError(
                    utbetalingLinje1.id,
                    TotrinnskontrollType.UTBETALING_LINJE_OPPRETTELSE,
                ).should {
                    it.status shouldBe TotrinnskontrollStatus.RETURNERT
                    it.beslutning.shouldNotBeNull().utfortAv shouldBe Tiltaksadministrasjon
                }

                queries.totrinnskontroll.getOrError(
                    utbetalingLinje2.id,
                    TotrinnskontrollType.UTBETALING_LINJE_OPPRETTELSE,
                ).should {
                    it.status shouldBe TotrinnskontrollStatus.RETURNERT
                    it.beslutning.shouldNotBeNull().utfortAv shouldBe Tiltaksadministrasjon
                }

                queries.kafkaProducerRecord.getRecords(10, listOf(BESTILLING_TOPIC)).shouldBeEmpty()
            }
        }

        test("tilsagn blir oppgjort når utbetaling benytter resten av tilsagnsbeløpet") {
            val tilsagn = Tilsagn1.copy(
                periode = Periode(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 3, 1)),
                beregning = getTilsagnBeregning(pris = 10.NOK),
            )

            val utbetaling = utbetaling1.copy(
                periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
                beregning = UtbetalingBeregningFri(
                    input = UtbetalingBeregningFri.Input(10.NOK),
                    output = UtbetalingBeregningFri.Output(10.NOK),
                ),
                status = UtbetalingStatusType.TIL_BEHANDLING,
            )

            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, attestant),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(tilsagn),
                utbetalinger = listOf(utbetaling),
            ) {
                setTilsagnStatus(tilsagn, TilsagnStatus.GODKJENT)
            }.initialize(database.api)

            val service = createUtbetalingService()

            val linje = createUtbetalingLinje(tilsagn.id, 10.NOK, gjorOppTilsagn = false)
            val opprett = createOpprettUtbetalingLinjer(utbetaling1.id, listOf(linje))
            service.sendTilGodkjenning(opprett, saksbehandler.navIdent).shouldBeRight()

            service.godkjennUtbetalingLinje(
                id = opprett.linjer[0].id,
                navIdent = attestant.navIdent,
            ).shouldBeRight().status shouldBe UtbetalingStatusType.FERDIG_BEHANDLET

            database.run {
                queries.utbetalingLinje.getOrError(linje.id).should {
                    it.status shouldBe UtbetalingLinjeStatus.OVERFORT_TIL_UTBETALING
                    it.gjorOppTilsagn shouldBe true
                }
                queries.tilsagn.getOrError(Tilsagn1.id).status shouldBe TilsagnStatus.OPPGJORT

                val records = queries.kafkaProducerRecord.getRecords(10, listOf(BESTILLING_TOPIC))
                val faktura = records
                    .map { Json.decodeFromString<OkonomiBestillingMelding>(it.value.decodeToString()) }
                    .filterIsInstance<OkonomiBestillingMelding.Faktura>()
                    .single()
                faktura.payload.gjorOppBestilling shouldBe true
            }
        }

        test("utbetaling blir sendt som melding til økonomi når alle utbetalingLinjer er godkjent") {
            val tilsagn1 = Tilsagn1.copy(
                periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
                bestillingsnummer = "A-2025/1-1",
            )

            val tilsagn2 = Tilsagn2.copy(
                periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
                bestillingsnummer = "A-2025/1-2",
            )

            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, attestant),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(tilsagn1, tilsagn2),
                utbetalinger = listOf(utbetaling1.copy(status = UtbetalingStatusType.TIL_BEHANDLING)),
            ) {
                setTilsagnStatus(tilsagn1, TilsagnStatus.GODKJENT)
                setTilsagnStatus(tilsagn2, TilsagnStatus.GODKJENT)
            }.initialize(database.api)

            val service = createUtbetalingService()

            val utbetalingLinje1 = createUtbetalingLinje(tilsagn1.id, 1.NOK)
            val utbetalingLinje2 = createUtbetalingLinje(tilsagn2.id, 2.NOK)
            val opprett = createOpprettUtbetalingLinjer(
                utbetalingId = utbetaling1.id,
                linjer = listOf(utbetalingLinje1, utbetalingLinje2),
                kommentarAvvik = "Kommentar til arrangøren",
            )
            service.sendTilGodkjenning(opprett, saksbehandler.navIdent).shouldBeRight()

            service.godkjennUtbetalingLinje(
                id = utbetalingLinje1.id,
                navIdent = attestant.navIdent,
            ).shouldBeRight().status shouldBe UtbetalingStatusType.TIL_GODKJENNING

            database.run {
                queries.utbetalingLinje.getOrError(utbetalingLinje1.id).status shouldBe UtbetalingLinjeStatus.GODKJENT
            }

            service.godkjennUtbetalingLinje(
                id = utbetalingLinje2.id,
                navIdent = attestant.navIdent,
            ).shouldBeRight().status shouldBe UtbetalingStatusType.FERDIG_BEHANDLET

            database.run {
                queries.utbetalingLinje.getOrError(utbetalingLinje1.id).status shouldBe UtbetalingLinjeStatus.OVERFORT_TIL_UTBETALING
                queries.utbetalingLinje.getOrError(utbetalingLinje2.id).status shouldBe UtbetalingLinjeStatus.OVERFORT_TIL_UTBETALING

                val records = queries.kafkaProducerRecord.getRecords(10, listOf(BESTILLING_TOPIC))
                records.shouldHaveSize(2)

                Json.decodeFromString<OkonomiBestillingMelding>(records[0].value.decodeToString())
                    .shouldBeTypeOf<OkonomiBestillingMelding.Faktura>()
                    .payload.should {
                        it.fakturanummer shouldBe Fakturanummer("A-2025/1-1-1")
                        it.belop shouldBe 1
                        it.behandletAv shouldBe saksbehandler.navIdent.toOkonomiPart()
                        it.besluttetAv shouldBe attestant.navIdent.toOkonomiPart()
                        it.periode shouldBe Periode.forMonthOf(LocalDate.of(2025, 1, 1))
                    }

                Json.decodeFromString<OkonomiBestillingMelding>(records[1].value.decodeToString())
                    .shouldBeTypeOf<OkonomiBestillingMelding.Faktura>()
                    .payload.should {
                        it.fakturanummer shouldBe Fakturanummer("A-2025/1-2-1")
                        it.belop shouldBe 2
                        it.behandletAv shouldBe saksbehandler.navIdent.toOkonomiPart()
                        it.besluttetAv shouldBe attestant.navIdent.toOkonomiPart()
                        it.periode shouldBe Periode.forMonthOf(LocalDate.of(2025, 1, 1))
                    }
            }
        }

        test("utbetaling blir konfigurert til å bli behandlet på et senere tidspunkt når utbetaling blir godkjent") {
            val tilsagn1 = Tilsagn1.copy(
                periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
                bestillingsnummer = "A-2025/1-1",
            )
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, attestant),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(tilsagn1),
                utbetalinger = listOf(utbetaling1.copy(status = UtbetalingStatusType.TIL_GODKJENNING)),
                utbetalingLinjer = listOf(utbetalingLinje1),
            ) {
                setTilsagnStatus(tilsagn1, TilsagnStatus.GODKJENT)
                setUtbetalingLinjeStatus(utbetalingLinje1, UtbetalingLinjeStatus.TIL_GODKJENNING)
            }.initialize(database.api)

            val februarNorskTid = TidligstTidspunktForUtbetalingCalculator { _, _ ->
                LocalDate.of(2025, 2, 1).atStartOfDay(ZoneId.of("Europe/Oslo")).toInstant()
            }

            val service = createUtbetalingService(tidligstTidspunktForUtbetaling = februarNorskTid)

            service.godkjennUtbetalingLinje(
                id = utbetalingLinje1.id,
                navIdent = attestant.navIdent,
            ).shouldBeRight().status shouldBe UtbetalingStatusType.FERDIG_BEHANDLET

            database.run {
                val record =
                    queries.kafkaProducerRecord.getRecords(10, listOf(BESTILLING_TOPIC)).shouldHaveSize(1).first()

                val header = KafkaUtils.jsonToHeaders(record.headersJson).shouldHaveSize(1).first()

                header.key() shouldBe KAFKA_CONSUMER_RECORD_PROCESSOR_SCHEDULED_AT
                String(header.value()) shouldBe "2025-01-31T23:00:00Z"
            }
        }

        test("utbetaling blir konfigurert til å bli behandlet på et senere tidspunkt") {
            val februarNorskTid = LocalDate.of(2025, 2, 1).atStartOfDay(ZoneId.of("Europe/Oslo")).toInstant()
            val tilsagn1 = Tilsagn1.copy(
                periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
                bestillingsnummer = "A-2025/1-1",
            )
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, attestant),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(tilsagn1),
                utbetalinger = listOf(
                    utbetaling1.copy(
                        status = UtbetalingStatusType.TIL_GODKJENNING,
                        utbetalesTidligstTidspunkt = februarNorskTid,
                    ),
                ),
                utbetalingLinjer = listOf(utbetalingLinje1),
            ) {
                setTilsagnStatus(tilsagn1, TilsagnStatus.GODKJENT)
                setUtbetalingLinjeStatus(utbetalingLinje1, UtbetalingLinjeStatus.TIL_GODKJENNING)
            }.initialize(database.api)

            val service = createUtbetalingService()

            service.godkjennUtbetalingLinje(
                id = utbetalingLinje1.id,
                navIdent = attestant.navIdent,
            ).shouldBeRight().status shouldBe UtbetalingStatusType.FERDIG_BEHANDLET

            database.run {
                val records = queries.kafkaProducerRecord.getRecords(10, listOf(BESTILLING_TOPIC)).shouldHaveSize(1)

                val header = KafkaUtils.jsonToHeaders(records.first().headersJson).shouldHaveSize(1).first()
                header.key() shouldBe KAFKA_CONSUMER_RECORD_PROCESSOR_SCHEDULED_AT
                String(header.value()) shouldBe "2025-01-31T23:00:00Z"
            }
        }

        test("saksbehandler som sendte til godkjenning kan returnere utbetalingslinje") {
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, attestant),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(Tilsagn1),
                utbetalinger = listOf(utbetaling1.copy(status = UtbetalingStatusType.TIL_BEHANDLING)),
            ) {
                setTilsagnStatus(Tilsagn1, TilsagnStatus.GODKJENT)
            }.initialize(database.api)

            val service = createUtbetalingService()

            val linje = createUtbetalingLinje(Tilsagn1.id)
            val opprett = createOpprettUtbetalingLinjer(utbetaling1.id, listOf(linje))
            service.sendTilGodkjenning(opprett, saksbehandler.navIdent).shouldBeRight()

            service.returnerUtbetalingLinje(
                id = linje.id,
                aarsaker = listOf(UtbetalingLinjeReturnertAarsak.ANNET),
                begrunnelse = "Fordi",
                navIdent = saksbehandler.navIdent,
            ).shouldBeRight().status shouldBe UtbetalingStatusType.RETURNERT
        }

        test("annen saksbehandler enn den som sendte utbetaling til godkjenning kan returnere utbetalingslinje") {
            val annenSaksbehandler = NavAnsattFixture.FetterAnton.medRoller(saksbehandler.roller)
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, annenSaksbehandler),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(Tilsagn1),
                utbetalinger = listOf(utbetaling1.copy(status = UtbetalingStatusType.TIL_BEHANDLING)),
            ) {
                setTilsagnStatus(Tilsagn1, TilsagnStatus.GODKJENT)
            }.initialize(database.api)

            val service = createUtbetalingService()

            val linje = createUtbetalingLinje(Tilsagn1.id)
            val opprett = createOpprettUtbetalingLinjer(utbetaling1.id, listOf(linje))
            service.sendTilGodkjenning(opprett, annenSaksbehandler.navIdent).shouldBeRight()

            service.returnerUtbetalingLinje(
                id = linje.id,
                aarsaker = listOf(UtbetalingLinjeReturnertAarsak.FEIL_BELOP),
                begrunnelse = null,
                navIdent = saksbehandler.navIdent,
            ).shouldBeRight().status shouldBe UtbetalingStatusType.RETURNERT
        }

        test("kan ikke returnere utbetalingslinjer hvis man mangler roller") {
            val ansattUtenRoller = attestant.medRoller(emptySet())
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, ansattUtenRoller),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(Tilsagn1),
                utbetalinger = listOf(utbetaling1.copy(status = UtbetalingStatusType.TIL_BEHANDLING)),
            ) {
                setTilsagnStatus(Tilsagn1, TilsagnStatus.GODKJENT)
            }.initialize(database.api)

            val service = createUtbetalingService()

            val linje = createUtbetalingLinje(Tilsagn1.id)
            val opprett = createOpprettUtbetalingLinjer(utbetaling1.id, listOf(linje))
            service.sendTilGodkjenning(opprett, saksbehandler.navIdent).shouldBeRight()

            service.returnerUtbetalingLinje(
                id = linje.id,
                aarsaker = listOf(UtbetalingLinjeReturnertAarsak.FEIL_BELOP),
                begrunnelse = null,
                navIdent = ansattUtenRoller.navIdent,
            ) shouldBeLeft UtbetalingError.ManglerTilgang(
                "Du kan ikke returnere utbetalingen fordi du mangler tilgang",
                setOf(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK, Rolle.OKONOMI_ATTESTANT_GRUPPETILTAK),
            )
        }
    }

    context("sletting") {
        test("kan ikke slette ferdig behandlet") {
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, attestant),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                utbetalinger = listOf(utbetaling1.copy(status = UtbetalingStatusType.FERDIG_BEHANDLET)),
            ).initialize(database.api)

            val service = createUtbetalingService()

            service.slettUtbetaling(utbetaling1.id, saksbehandler.navIdent) shouldHaveValidationErrors listOf(
                FieldError.of("Kan ikke slette utbetaling fordi den har status: FERDIG_BEHANDLET"),
            )
        }

        test("kan ikke slette ikke korreksjon") {
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, attestant),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                utbetalinger = listOf(utbetaling1.copy(status = UtbetalingStatusType.TIL_BEHANDLING)),
            ).initialize(database.api)

            val service = createUtbetalingService()

            service.slettUtbetaling(utbetaling1.id, saksbehandler.navIdent) shouldHaveValidationErrors listOf(
                FieldError.of("Kan kun slette korreksjoner og utbetalinger for enkeltplass"),
            )
        }

        test("kan slette korreksjon med status TIL_BEHANDLING uten utbetalingslinjer") {
            val original = utbetaling1.copy(status = UtbetalingStatusType.FERDIG_BEHANDLET)
            val korreksjon = utbetaling2.copy(
                status = UtbetalingStatusType.TIL_BEHANDLING,
                korreksjonGjelderUtbetalingId = original.id,
                korreksjonBegrunnelse = "Feilutbetaling",
            )

            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, attestant),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                utbetalinger = listOf(original, korreksjon),
            ).initialize(database.api)

            val service = createUtbetalingService()

            service.slettUtbetaling(korreksjon.id, saksbehandler.navIdent).shouldBeRight()

            database.run {
                queries.utbetaling.get(korreksjon.id) shouldBe null
            }
        }

        test("kan slette korreksjon med status RETURNERT og returnerte utbetalingslinjer") {
            val original = utbetaling1.copy(status = UtbetalingStatusType.FERDIG_BEHANDLET)
            val korreksjon = utbetaling2.copy(
                status = UtbetalingStatusType.RETURNERT,
                korreksjonGjelderUtbetalingId = original.id,
                korreksjonBegrunnelse = "Feilutbetaling",
            )
            val linje = utbetalingLinje1.copy(
                utbetalingId = korreksjon.id,
            )

            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, attestant),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(Tilsagn1),
                utbetalinger = listOf(original, korreksjon),
                utbetalingLinjer = listOf(linje),
            ) {
                setUtbetalingLinjeStatus(linje, UtbetalingLinjeStatus.RETURNERT)
            }.initialize(database.api)

            val service = createUtbetalingService()

            service.slettUtbetaling(korreksjon.id, saksbehandler.navIdent).shouldBeRight()

            database.run {
                queries.utbetaling.get(korreksjon.id) shouldBe null
                queries.utbetalingLinje.getByUtbetalingId(korreksjon.id).shouldBeEmpty()
                queries.totrinnskontroll.get(linje.id, TotrinnskontrollType.UTBETALING_LINJE_OPPRETTELSE).shouldBeNull()
                queries.endringshistorikk.getEndringshistorikk(EndringshistorikkType.UTBETALING, korreksjon.id).entries.shouldBeEmpty()
            }
        }

        test("kan ikke slette korreksjon hvis utbetalingslinje ikke er i RETURNERT status") {
            val original = utbetaling1.copy(status = UtbetalingStatusType.FERDIG_BEHANDLET)
            val korreksjon = utbetaling2.copy(
                status = UtbetalingStatusType.TIL_BEHANDLING,
                korreksjonGjelderUtbetalingId = original.id,
                korreksjonBegrunnelse = "Feilutbetaling",
            )
            val linje = utbetalingLinje1.copy(
                utbetalingId = korreksjon.id,
            )

            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, attestant),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(Tilsagn1),
                utbetalinger = listOf(original, korreksjon),
                utbetalingLinjer = listOf(linje),
            ) {
                setUtbetalingLinjeStatus(linje, UtbetalingLinjeStatus.TIL_GODKJENNING)
            }.initialize(database.api)

            val service = createUtbetalingService()

            service.slettUtbetaling(korreksjon.id, saksbehandler.navIdent) shouldHaveValidationErrors listOf(
                FieldError.of("UtbetalingLinje var i feil status"),
            )
        }

        test("sletting av enkeltplassutbetaling til behandling krever enkeltplass-saksbehandler") {
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, enkeltplassSaksbehandler),
                gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
                utbetalinger = listOf(enkeltplassUtbetaling),
            ).initialize(database.api)

            val service = createUtbetalingService()

            service.slettUtbetaling(enkeltplassUtbetaling.id, saksbehandler.navIdent)
                .shouldBeLeft().shouldBeTypeOf<UtbetalingError.ManglerTilgang>()

            service.slettUtbetaling(enkeltplassUtbetaling.id, enkeltplassSaksbehandler.navIdent).shouldBeRight()

            database.run { queries.utbetaling.get(enkeltplassUtbetaling.id).shouldBeNull() }
        }
    }

    context("avbrytelse") {
        context("send til avbrytelse") {
            test("enkeltplass-saksbehandler kan ikke sende avtaleutbetaling til avbrytelse") {
                MulighetsrommetTestDomain(
                    ansatte = listOf(saksbehandler, enkeltplassSaksbehandler),
                    avtaler = listOf(AvtaleFixtures.AFT),
                    gjennomforinger = listOf(AFT1),
                    utbetalinger = listOf(utbetaling1.copy(status = UtbetalingStatusType.TIL_BEHANDLING)),
                ).initialize(database.api)

                val avbrytelse = AarsakerOgBegrunnelseRequest(listOf(UtbetalingStatusAarsak.TILSAGN_GJORT_OPP), null)
                val service = createUtbetalingService()

                service.sendTilAvbrytelse(utbetaling1.id, enkeltplassSaksbehandler.navIdent, avbrytelse)
                    .shouldBeLeft().shouldBeTypeOf<UtbetalingError.ManglerTilgang>()
            }

            test("kan ikke sende korreksjon til avbrytelse") {
                MulighetsrommetTestDomain(
                    ansatte = listOf(saksbehandler, attestant),
                    avtaler = listOf(AvtaleFixtures.AFT),
                    gjennomforinger = listOf(AFT1),
                    utbetalinger = listOf(utbetaling1.copy(status = UtbetalingStatusType.FERDIG_BEHANDLET)),
                ).initialize(database.api)

                val service = createUtbetalingService()

                val korreksjon = UtbetalingRequest(
                    id = UUID.randomUUID(),
                    gjennomforingId = AFT1.id,
                    periodeStart = Periode.forMonthOf(utbetaling1.periode.start).start,
                    periodeSlutt = Periode.forMonthOf(utbetaling1.periode.start).getLastInclusiveDate(),
                    korrigererUtbetaling = utbetaling1.id,
                    korreksjonBegrunnelse = "Feilutbetaling",
                    pris = ValutaBelopRequest(10, Valuta.NOK),
                )
                service.opprettUtbetaling(korreksjon, saksbehandler.navIdent).shouldBeRight()

                val aarsaker = AarsakerOgBegrunnelseRequest(
                    aarsaker = listOf(UtbetalingStatusAarsak.TILSAGN_GJORT_OPP),
                    begrunnelse = null,
                )
                service.sendTilAvbrytelse(
                    korreksjon.id,
                    saksbehandler.navIdent,
                    aarsaker,
                ) shouldHaveValidationErrors listOf(
                    FieldError.of("Utbetaling kan ikke settes til avbrytelse"),
                )
            }

            test("kan ikke sende utbetaling for enkeltplass til avbrytelse") {
                val enkeltplassUtbetaling = utbetaling1.copy(
                    id = UUID.randomUUID(),
                    gjennomforingId = GjennomforingDboFixtures.EnkelAmo.id,
                    status = UtbetalingStatusType.TIL_BEHANDLING,
                )

                MulighetsrommetTestDomain(
                    ansatte = listOf(
                        saksbehandler.medRoller(setOf(NavAnsattRolle.generell(Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS))),
                    ),
                    gjennomforinger = listOf(GjennomforingDboFixtures.EnkelAmo),
                    utbetalinger = listOf(enkeltplassUtbetaling),
                ).initialize(database.api)

                val service = createUtbetalingService()

                val aarsaker = AarsakerOgBegrunnelseRequest(
                    aarsaker = listOf(UtbetalingStatusAarsak.TILSAGN_GJORT_OPP),
                    begrunnelse = null,
                )
                service.sendTilAvbrytelse(
                    enkeltplassUtbetaling.id,
                    saksbehandler.navIdent,
                    aarsaker,
                ) shouldHaveValidationErrors listOf(
                    FieldError.of("Utbetaling for enkeltplass kan ikke avbrytes"),
                )
            }

            test("kan avbryte utbetalinger med status GENERTERT, TIL_BEHANDLING og RETURNERT") {
                val service = createUtbetalingService()

                val aarsaker = AarsakerOgBegrunnelseRequest(
                    aarsaker = listOf(UtbetalingStatusAarsak.TILSAGN_GJORT_OPP),
                    begrunnelse = null,
                )
                val feilmelding = Either.Left(
                    UtbetalingError.Valideringsfeil(listOf(FieldError.of("Utbetaling kan ikke settes til avbrytelse"))),
                )
                val tilAvbrytelse = Either.Right(UtbetalingStatusType.TIL_AVBRYTELSE)

                forAll(
                    row(UtbetalingStatusType.GENERERT, tilAvbrytelse),
                    row(UtbetalingStatusType.TIL_BEHANDLING, tilAvbrytelse),
                    row(UtbetalingStatusType.RETURNERT, tilAvbrytelse),
                    row(UtbetalingStatusType.TIL_GODKJENNING, feilmelding),
                    row(UtbetalingStatusType.FERDIG_BEHANDLET, feilmelding),
                    row(UtbetalingStatusType.DELVIS_UTBETALT, feilmelding),
                    row(UtbetalingStatusType.UTBETALT, feilmelding),
                    row(UtbetalingStatusType.TIL_AVBRYTELSE, feilmelding),
                    row(UtbetalingStatusType.AVBRUTT, feilmelding),
                ) { status, expected ->
                    MulighetsrommetTestDomain(
                        ansatte = listOf(saksbehandler, attestant),
                        avtaler = listOf(AvtaleFixtures.AFT),
                        gjennomforinger = listOf(AFT1),
                        utbetalinger = listOf(utbetaling1.copy(status = status)),
                    ).initialize(database.api)

                    service.sendTilAvbrytelse(utbetaling1.id, saksbehandler.navIdent, aarsaker)
                        .map { it.status }
                        .shouldBe(expected)
                }
            }

            test("får med totrinnskontroll når utbetaling er til avbrytelse") {
                MulighetsrommetTestDomain(
                    ansatte = listOf(saksbehandler, attestant),
                    avtaler = listOf(AvtaleFixtures.AFT),
                    gjennomforinger = listOf(AFT1),
                    utbetalinger = listOf(utbetaling1.copy(status = UtbetalingStatusType.GENERERT)),
                ).initialize(database.api)
                val service = createUtbetalingService()

                val aarsakerOgBegrunnelse = AarsakerOgBegrunnelseRequest(
                    aarsaker = listOf(UtbetalingStatusAarsak.TILSAGN_GJORT_OPP),
                    begrunnelse = null,
                )
                service.sendTilAvbrytelse(
                    utbetaling1.id,
                    saksbehandler.navIdent,
                    aarsakerOgBegrunnelse,
                ).shouldBeRight().also {
                    it.status shouldBe UtbetalingStatusType.TIL_AVBRYTELSE
                    it.avbrytelse.shouldNotBeNull().totrinnskontroll.status shouldBe TotrinnskontrollStatus.TIL_BEHANDLING
                }
            }
        }

        context("godkjenn avbrytelse") {
            test("godkjenning av avbrytelse krever attestantrolle") {
                val annenSaksbehandler = NavAnsattFixture.FetterAnton.medRoller(saksbehandler.roller)
                MulighetsrommetTestDomain(
                    ansatte = listOf(saksbehandler, annenSaksbehandler, attestant),
                    avtaler = listOf(AvtaleFixtures.AFT),
                    gjennomforinger = listOf(AFT1),
                    utbetalinger = listOf(utbetaling1.copy(status = UtbetalingStatusType.TIL_BEHANDLING)),
                ).initialize(database.api)

                val service = createUtbetalingService()

                val avbrytelse = AarsakerOgBegrunnelseRequest(listOf(UtbetalingStatusAarsak.TILSAGN_GJORT_OPP), null)
                service.sendTilAvbrytelse(utbetaling1.id, saksbehandler.navIdent, avbrytelse).shouldBeRight()

                service.godkjennAvbrytelse(utbetaling1.id, annenSaksbehandler.navIdent)
                    .shouldBeLeft().shouldBeTypeOf<UtbetalingError.ManglerTilgang>()

                service.avslaAvbrytelse(utbetaling1.id, attestant.navIdent, avbrytelse)
                    .shouldBeLeft().shouldBeTypeOf<UtbetalingError.ManglerTilgang>()
            }

            test("attestant ved en annen enhet enn gjennomføringens ansvarlige enhet kan ikke godkjenne avbrytelsen") {
                val attestantVedAnnenEnhet = attestant.medRoller(
                    setOf(NavAnsattRolle.kontorspesifikk(Rolle.OKONOMI_ATTESTANT_GRUPPETILTAK, setOf(Gjovik.enhetsnummer))),
                )
                MulighetsrommetTestDomain(
                    ansatte = listOf(saksbehandler, attestantVedAnnenEnhet),
                    avtaler = listOf(AvtaleFixtures.AFT),
                    gjennomforinger = listOf(AFT1),
                    utbetalinger = listOf(utbetaling1.copy(status = UtbetalingStatusType.TIL_BEHANDLING)),
                ).initialize(database.api)

                val service = createUtbetalingService()

                val avbrytelse = AarsakerOgBegrunnelseRequest(listOf(UtbetalingStatusAarsak.TILSAGN_GJORT_OPP), null)
                service.sendTilAvbrytelse(utbetaling1.id, saksbehandler.navIdent, avbrytelse).shouldBeRight()

                service.godkjennAvbrytelse(utbetaling1.id, attestantVedAnnenEnhet.navIdent)
                    .shouldBeLeft().shouldBeTypeOf<UtbetalingError.ManglerTilgang>()
            }

            test("kan ikke godkjenne en utbetaling som ikke er til avbrytelse") {
                MulighetsrommetTestDomain(
                    ansatte = listOf(attestant, saksbehandler),
                    avtaler = listOf(AvtaleFixtures.AFT),
                    gjennomforinger = listOf(AFT1),
                    utbetalinger = listOf(utbetaling1.copy(status = UtbetalingStatusType.GENERERT)),
                ).initialize(database.api)
                val service = createUtbetalingService()

                service.godkjennAvbrytelse(utbetaling1.id, attestant.navIdent) shouldHaveValidationErrors listOf(
                    FieldError.of("Utbetalingen kan ikke avbrytes"),
                )
            }

            test("samme navident kan ikke både behandle og beslutte en avbrytelse") {
                val attestantOgSaksbehandler = attestant.medRoller(attestant.roller + saksbehandler.roller)
                MulighetsrommetTestDomain(
                    ansatte = listOf(attestantOgSaksbehandler, saksbehandler),
                    avtaler = listOf(AvtaleFixtures.AFT),
                    gjennomforinger = listOf(AFT1),
                    utbetalinger = listOf(utbetaling1),
                ).initialize(database.api)
                val service = createUtbetalingService()

                val aarsakerOgBegrunnelse = AarsakerOgBegrunnelseRequest(
                    aarsaker = listOf(UtbetalingStatusAarsak.TILSAGN_GJORT_OPP),
                    begrunnelse = null,
                )
                service.sendTilAvbrytelse(utbetaling1.id, attestantOgSaksbehandler.navIdent, aarsakerOgBegrunnelse)
                    .shouldBeRight()

                service.godkjennAvbrytelse(utbetaling1.id, attestantOgSaksbehandler.navIdent) shouldHaveValidationErrors listOf(
                    FieldError.of("Du kan ikke beslutte noe du selv har behandlet"),
                )
            }

            test("attestant uten saksbehandlerrolle kan godkjenne en avbrytelse") {
                MulighetsrommetTestDomain(
                    ansatte = listOf(saksbehandler, attestant),
                    avtaler = listOf(AvtaleFixtures.AFT),
                    gjennomforinger = listOf(AFT1),
                    utbetalinger = listOf(utbetaling1),
                ).initialize(database.api)
                val service = createUtbetalingService()

                val aarsakerOgBegrunnelse = AarsakerOgBegrunnelseRequest(
                    aarsaker = listOf(UtbetalingStatusAarsak.TILSAGN_GJORT_OPP),
                    begrunnelse = null,
                )
                service.sendTilAvbrytelse(utbetaling1.id, saksbehandler.navIdent, aarsakerOgBegrunnelse)
                    .shouldBeRight()

                service.godkjennAvbrytelse(utbetaling1.id, attestant.navIdent)
                    .shouldBeRight().status shouldBe UtbetalingStatusType.AVBRUTT
            }
        }

        context("retuner avbrytelse") {
            test("avslag på avbrytelse krever saksbehandlerrolle for riktig type gjennomføring") {
                MulighetsrommetTestDomain(
                    ansatte = listOf(saksbehandler, enkeltplassSaksbehandler, attestant),
                    avtaler = listOf(AvtaleFixtures.AFT),
                    gjennomforinger = listOf(AFT1),
                    utbetalinger = listOf(utbetaling1.copy(status = UtbetalingStatusType.TIL_BEHANDLING)),
                ).initialize(database.api)

                val service = createUtbetalingService()

                val avbrytelse = AarsakerOgBegrunnelseRequest(listOf(UtbetalingStatusAarsak.TILSAGN_GJORT_OPP), null)
                service.sendTilAvbrytelse(utbetaling1.id, saksbehandler.navIdent, avbrytelse).shouldBeRight()

                service.avslaAvbrytelse(utbetaling1.id, enkeltplassSaksbehandler.navIdent, avbrytelse)
                    .shouldBeLeft().shouldBeTypeOf<UtbetalingError.ManglerTilgang>()

                service.avslaAvbrytelse(utbetaling1.id, attestant.navIdent, avbrytelse)
                    .shouldBeLeft().shouldBeTypeOf<UtbetalingError.ManglerTilgang>()
            }

            test("kan ikke avslå en utbetaling som ikke er til avbrytelse") {
                MulighetsrommetTestDomain(
                    ansatte = listOf(saksbehandler, attestant),
                    avtaler = listOf(AvtaleFixtures.AFT),
                    gjennomforinger = listOf(AFT1),
                    utbetalinger = listOf(utbetaling1.copy(status = UtbetalingStatusType.GENERERT)),
                ).initialize(database.api)
                val service = createUtbetalingService()

                val aarsakerOgBegrunnelse = AarsakerOgBegrunnelseRequest(
                    aarsaker = listOf(UtbetalingStatusAarsak.TILSAGN_GJORT_OPP),
                    begrunnelse = null,
                )
                service.avslaAvbrytelse(
                    utbetaling1.id,
                    saksbehandler.navIdent,
                    aarsakerOgBegrunnelse,
                ) shouldHaveValidationErrors listOf(
                    FieldError.of("Utbetalingen er ikke til avbrytelse"),
                )
            }
            test("skal retunere utbetalingen til original status etter et avslag") {
                val originalStatus = UtbetalingStatusType.GENERERT
                MulighetsrommetTestDomain(
                    ansatte = listOf(saksbehandler, attestant),
                    avtaler = listOf(AvtaleFixtures.AFT),
                    gjennomforinger = listOf(AFT1),
                    utbetalinger = listOf(utbetaling1.copy(status = originalStatus)),
                ).initialize(database.api)

                val service = createUtbetalingService()

                service.sendTilAvbrytelse(
                    utbetaling1.id,
                    saksbehandler.navIdent,
                    AarsakerOgBegrunnelseRequest(listOf(UtbetalingStatusAarsak.TILSAGN_GJORT_OPP), null),
                ).shouldBeRight().status shouldBe UtbetalingStatusType.TIL_AVBRYTELSE

                val aarsakerOgBegrunnelse = AarsakerOgBegrunnelseRequest(
                    aarsaker = listOf(UtbetalingStatusAarsak.ANNET),
                    begrunnelse = "Det er masse igjen på tilsagnet",
                )
                service.avslaAvbrytelse(utbetaling1.id, saksbehandler.navIdent, aarsakerOgBegrunnelse)
                    .shouldBeRight().status shouldBe originalStatus
            }
        }
    }

    context("oppdaterFakturaStatus") {
        beforeEach {
            database.truncateAll()
        }

        test("skal ikke prosessere fakturastatus eldre enn sist oppdatert") {
            val lagretFakturaStatusSistOppdatert = Instant.parse("2026-01-01T00:00:00Z")
            val linje = utbetalingLinje1.copy(
                status = UtbetalingLinjeStatus.OVERFORT_TIL_UTBETALING,
                fakturanummer = "2025-abc-1",
                fakturaStatusEndretTidspunkt = lagretFakturaStatusSistOppdatert,
                fakturaStatus = FakturaStatusType.SENDT,
            )
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, attestant),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(Tilsagn1),
                utbetalinger = listOf(utbetaling1.copy(status = UtbetalingStatusType.FERDIG_BEHANDLET)),
                utbetalingLinjer = listOf(linje),
            ) {
                queries.utbetalingLinje.setFakturaSendtTidspunk(linje.id, lagretFakturaStatusSistOppdatert)
            }.initialize(database.api)

            val service = createUtbetalingService()

            service.oppdaterFakturaStatus(
                linje.fakturanummer,
                FakturaStatusType.FEILET,
                lagretFakturaStatusSistOppdatert.minusSeconds(60),
            ).status shouldBe UtbetalingStatusType.FERDIG_BEHANDLET

            database.run {
                queries.utbetalingLinje.getOrError(linje.id).should {
                    it.status shouldBe UtbetalingLinjeStatus.OVERFORT_TIL_UTBETALING
                    it.faktura.statusEndretTidspunkt shouldBe lagretFakturaStatusSistOppdatert
                    it.faktura.status shouldBe FakturaStatusType.SENDT
                }

                queries.endringshistorikk.getEndringshistorikk(
                    EndringshistorikkType.UTBETALING,
                    utbetaling1.id,
                ).entries.shouldBeEmpty()
            }
        }

        test("skal oppdatere utbetaling endringslogg når faktura status er utbetalt") {
            val lagretFakturaStatusSistOppdatert = Instant.parse("2026-01-01T00:00:00Z")
            val linje = utbetalingLinje1.copy(
                status = UtbetalingLinjeStatus.OVERFORT_TIL_UTBETALING,
                fakturanummer = "2025-abc-1",
                fakturaStatusEndretTidspunkt = lagretFakturaStatusSistOppdatert,
                fakturaStatus = FakturaStatusType.SENDT,
            )
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, attestant),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(Tilsagn1),
                utbetalinger = listOf(utbetaling1.copy(status = UtbetalingStatusType.FERDIG_BEHANDLET)),
                utbetalingLinjer = listOf(linje),
            ) {
                queries.utbetalingLinje.setFakturaSendtTidspunk(linje.id, lagretFakturaStatusSistOppdatert)
            }.initialize(database.api)

            val service = createUtbetalingService()

            val fakturaStatusEndretTidspunkt = lagretFakturaStatusSistOppdatert.plusSeconds(60)
            service.oppdaterFakturaStatus(
                linje.fakturanummer,
                FakturaStatusType.FULLT_BETALT,
                fakturaStatusEndretTidspunkt,
            ).status shouldBe UtbetalingStatusType.UTBETALT

            database.run {
                queries.utbetalingLinje.getOrError(linje.id).should {
                    it.status shouldBe UtbetalingLinjeStatus.UTBETALT
                    it.faktura.statusEndretTidspunkt shouldBe fakturaStatusEndretTidspunkt
                    it.faktura.status shouldBe FakturaStatusType.FULLT_BETALT
                }

                queries.endringshistorikk.getEndringshistorikk(
                    EndringshistorikkType.UTBETALING,
                    utbetaling1.id,
                ).entries.size shouldBe 1
            }
        }

        test("skal ikke oppdatere utbetaling endringslogg når utbetalingslinje allerede er utbetalt") {
            val lagretFakturaStatusSistOppdatert = Instant.parse("2026-01-01T00:00:00Z")
            val linje = utbetalingLinje1.copy(
                status = UtbetalingLinjeStatus.UTBETALT,
                fakturanummer = "2025-abc-1",
                fakturaStatusEndretTidspunkt = lagretFakturaStatusSistOppdatert,
                fakturaStatus = FakturaStatusType.DELVIS_BETALT,
            )
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, attestant),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(Tilsagn1),
                utbetalinger = listOf(utbetaling1.copy(status = UtbetalingStatusType.FERDIG_BEHANDLET)),
                utbetalingLinjer = listOf(linje),
            ) {
                queries.utbetalingLinje.setFakturaSendtTidspunk(linje.id, lagretFakturaStatusSistOppdatert)
            }.initialize(database.api)

            val service = createUtbetalingService()

            val fakturaStatusEndretTidspunkt = lagretFakturaStatusSistOppdatert.plusSeconds(60)
            service.oppdaterFakturaStatus(
                linje.fakturanummer,
                FakturaStatusType.FULLT_BETALT,
                fakturaStatusEndretTidspunkt,
            ).status shouldBe UtbetalingStatusType.UTBETALT

            database.run {
                queries.utbetalingLinje.getOrError(linje.id).status shouldBe UtbetalingLinjeStatus.UTBETALT

                queries.endringshistorikk.getEndringshistorikk(
                    EndringshistorikkType.UTBETALING,
                    utbetaling1.id,
                ).entries.size shouldBe 0
            }
        }

        test("skal oppdatere utbetaling status til delvis hvis minst en utbetalingslinje er utbetalt") {
            val lagretFakturaStatusSistOppdatert = Instant.parse("2026-01-01T00:00:00Z")
            val linje1 = utbetalingLinje1.copy(
                status = UtbetalingLinjeStatus.OVERFORT_TIL_UTBETALING,
                fakturanummer = "2025-abc-1",
                fakturaStatusEndretTidspunkt = lagretFakturaStatusSistOppdatert,
                fakturaStatus = FakturaStatusType.SENDT,
            )
            val linje2 = utbetalingLinje2.copy(
                status = UtbetalingLinjeStatus.OVERFORT_TIL_UTBETALING,
                fakturanummer = "2025-abcd-1",
                fakturaStatusEndretTidspunkt = lagretFakturaStatusSistOppdatert,
                fakturaStatus = FakturaStatusType.SENDT,
            )
            MulighetsrommetTestDomain(
                ansatte = listOf(saksbehandler, attestant),
                avtaler = listOf(AvtaleFixtures.AFT),
                gjennomforinger = listOf(AFT1),
                tilsagn = listOf(Tilsagn1, Tilsagn2),
                utbetalinger = listOf(utbetaling1.copy(status = UtbetalingStatusType.FERDIG_BEHANDLET)),
                utbetalingLinjer = listOf(linje1, linje2),
            ) {
                queries.utbetalingLinje.setFakturaSendtTidspunk(linje1.id, lagretFakturaStatusSistOppdatert)
                queries.utbetalingLinje.setFakturaSendtTidspunk(linje2.id, lagretFakturaStatusSistOppdatert)
            }.initialize(database.api)

            val service = createUtbetalingService()

            val fakturaStatusEndretTidspunkt = lagretFakturaStatusSistOppdatert.plusSeconds(60)
            service.oppdaterFakturaStatus(
                linje1.fakturanummer,
                FakturaStatusType.FULLT_BETALT,
                fakturaStatusEndretTidspunkt,
            ).status shouldBe UtbetalingStatusType.DELVIS_UTBETALT

            service.oppdaterFakturaStatus(
                linje2.fakturanummer,
                FakturaStatusType.FULLT_BETALT,
                fakturaStatusEndretTidspunkt,
            ).status shouldBe UtbetalingStatusType.UTBETALT
        }
    }
})

private fun createOpprettUtbetalingLinjer(
    utbetalingId: UUID,
    linjer: List<OpprettUtbetalingLinje>,
    kommentarAvvik: String? = null,
): OpprettUtbetalingLinjer = OpprettUtbetalingLinjer(
    utbetalingId = utbetalingId,
    linjer = linjer,
    kommentarAvvik = kommentarAvvik,
)

private fun createUtbetalingLinje(
    tilsagnId: UUID,
    pris: ValutaBelop = 1000.NOK,
    gjorOppTilsagn: Boolean = false,
    id: UUID = UUID.randomUUID(),
) = OpprettUtbetalingLinje(
    id = id,
    tilsagnId = tilsagnId,
    pris = pris,
    gjorOppTilsagn = gjorOppTilsagn,
)

private infix fun Either<UtbetalingError, *>.shouldHaveValidationErrors(errors: List<FieldError>) {
    shouldBeLeft(UtbetalingError.Valideringsfeil(errors))
}

private fun getTilsagnBeregning(pris: ValutaBelop) = TilsagnBeregningAnnenAvtaltPris(
    input = TilsagnBeregningAnnenAvtaltPris.Input(
        linjer = listOf(
            TilsagnBeregningAnnenAvtaltPris.InputLinje(
                id = UUID.randomUUID(),
                beskrivelse = "Beskrivelse",
                pris = pris,
                antall = 1,
            ),
        ),
        prisbetingelser = null,
    ),
    output = TilsagnBeregningAnnenAvtaltPris.Output(pris),
)
