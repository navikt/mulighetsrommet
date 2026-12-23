package no.nav.mulighetsrommet.api.gjennomforing.kafka

import arrow.core.left
import arrow.core.right
import io.kotest.assertions.arrow.core.shouldBeRight
import io.kotest.assertions.throwables.shouldThrowExactly
import io.kotest.core.spec.style.FunSpec
import io.kotest.data.forAll
import io.kotest.data.row
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.should
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeTypeOf
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToJsonElement
import no.nav.mulighetsrommet.admin.arrangor.SyncArrangorError
import no.nav.mulighetsrommet.admin.arrangor.SyncArrangorIfMissing
import no.nav.mulighetsrommet.admin.arrangor.SyncArrangorUseCase
import no.nav.mulighetsrommet.admin.endringshistorikk.EndringshistorikkDto
import no.nav.mulighetsrommet.admin.endringshistorikk.EndringshistorikkType
import no.nav.mulighetsrommet.admin.enhetsregister.EnhetsregisterError
import no.nav.mulighetsrommet.admin.gjennomforing.GjennomforingEnkeltplassService
import no.nav.mulighetsrommet.admin.opplaring.OpplaringKategoriseringResponse.Representerer
import no.nav.mulighetsrommet.admin.personalia.PersonaliaPort
import no.nav.mulighetsrommet.admin.tiltak.TiltakstypeService
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingEnkeltplass
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingEnkeltplassStatus
import no.nav.mulighetsrommet.api.domain.navansatt.NavAnsattRolle
import no.nav.mulighetsrommet.api.domain.navansatt.Rolle
import no.nav.mulighetsrommet.api.domain.opplaring.Bransje
import no.nav.mulighetsrommet.api.domain.opplaring.ForerkortKlasse
import no.nav.mulighetsrommet.api.domain.opplaring.Kurstype
import no.nav.mulighetsrommet.api.domain.opplaring.OpplaringKategorisering
import no.nav.mulighetsrommet.api.domain.opplaring.Sertifisering
import no.nav.mulighetsrommet.api.domain.personalia.Gradering
import no.nav.mulighetsrommet.api.domain.personalia.Personalia
import no.nav.mulighetsrommet.api.domain.testing.fixture.ArrangorFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.BransjeFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.DeltakerFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.ForerkortFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.KurstypeFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavAnsattFixture
import no.nav.mulighetsrommet.api.domain.testing.fixture.TiltakstypeFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.UtdanningFixtures
import no.nav.mulighetsrommet.api.domain.tiltak.Prismodell
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollBeslutning
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollStatus
import no.nav.mulighetsrommet.api.fixtures.MulighetsrommetTestDomain
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures
import no.nav.mulighetsrommet.database.kotest.extensions.ApiDatabaseTestListener
import no.nav.mulighetsrommet.model.DeltakerStatusType
import no.nav.mulighetsrommet.model.NOK
import no.nav.mulighetsrommet.model.NavEnhetNummer
import no.nav.mulighetsrommet.model.NavIdent
import no.nav.mulighetsrommet.model.NorskIdent
import no.nav.mulighetsrommet.model.Tiltakskode
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

class GjennomforingRequestKafkaConsumerTest : FunSpec({
    val database = extension(ApiDatabaseTestListener())

    val domain = MulighetsrommetTestDomain(
        arrangorer = listOf(ArrangorFixtures.hovedenhet, ArrangorFixtures.underenhet1),
        tiltakstyper = listOf(TiltakstypeFixtures.Amo, TiltakstypeFixtures.NorskGrunnFOV),
        ansatte = listOf(
            NavAnsattFixture.MikkeMus.medRoller(
                setOf(
                    NavAnsattRolle.kontorspesifikk(
                        Rolle.OKONOMI_BESLUTTER_ENKELTPLASS,
                        setOf(NavEnhetNummer("0400")),
                    ),
                ),
            ),
        ),
    )

    beforeEach {
        domain.initialize(database.api)
    }

    afterEach {
        database.truncateAll()
    }

    val mockSyncArrangor = mockk<SyncArrangorUseCase> {
        coEvery {
            execute(SyncArrangorIfMissing(ArrangorFixtures.underenhet1.organisasjonsnummer))
        } returns ArrangorFixtures.underenhet1.right()
    }

    fun createConsumer(
        enkeltplasser: GjennomforingEnkeltplassService,
        arrangorer: SyncArrangorUseCase = mockSyncArrangor,
    ): GjennomforingRequestKafkaConsumer {
        return GjennomforingRequestKafkaConsumer(
            db = database.admin,
            arrangorer = arrangorer,
            enkeltplasser = enkeltplasser,
        )
    }

    fun createService(): GjennomforingEnkeltplassService {
        return GjennomforingEnkeltplassService(
            database.admin,
            mockk(),
            TiltakstypeService(db = database.admin),
        )
    }

    context("EnkeltplassUtkast") {
        val service = createService()

        val gjennomforingId = UUID.randomUUID()
        val payload = GjennomforingRequest.UpsertEnkeltplass(
            tiltakskode = Tiltakskode.ARBEIDSMARKEDSOPPLAERING,
            organisasjonsnummer = ArrangorFixtures.underenhet1.organisasjonsnummer,
            ansvarligEnhet = NavEnhetNummer("0400"),
            opprettetAv = NavIdent("B123456"),
            prisinformasjon = GjennomforingRequest.EnkeltplassPrisinformasjon.Anskaffelse(pris = 10000),
            kategorisering = null,
        )
        val request = GjennomforingRequest.EnkeltplassUtkast(gjennomforingId, payload)

        test("oppretter gjennomforing uten å sende økonomi til godkjenning") {
            val consumer = createConsumer(service)
            consumer.consume(gjennomforingId, Json.encodeToJsonElement<GjennomforingRequest>(request))

            service.get(gjennomforingId).shouldNotBeNull().should { (gjennomforing, okonomi) ->
                gjennomforing.id shouldBe gjennomforingId
                gjennomforing.status shouldBe GjennomforingEnkeltplassStatus.UtkastTilPamelding
                gjennomforing.arrangor.id shouldBe ArrangorFixtures.underenhet1.id
                gjennomforing.ansvarligEnhet.enhetsnummer shouldBe NavEnhetNummer("0400")
                okonomi.shouldBeNull()
            }
        }

        test("lagrer utdanningsprogram og lærefag fra Komet på utkast") {
            val program = UtdanningFixtures.Utdanningsprogrammer.byggOgAnlegg
            val fag = UtdanningFixtures.Utdanninger.fjellOgBergverksfaget
            val tiltakstype = TiltakstypeFixtures.EnkelFagOgYrke
            database.run {
                queries.tiltakstype.save(tiltakstype)
                queries.utdanning.save(program)
            }
            val utkast = request.copy(
                payload = payload.copy(
                    tiltakskode = tiltakstype.tiltakskode,
                    kategorisering = GjennomforingRequest.OpplaringKategorisering(
                        verdier = mapOf(
                            Representerer.UTDANNINGSPROGRAM_ID to listOf(program.id),
                            Representerer.LAREFAG to listOf(fag.id),
                        ),
                        sertifiseringer = emptyList(),
                    ),
                ),
            )

            createConsumer(service).consume(gjennomforingId, Json.encodeToJsonElement<GjennomforingRequest>(utkast))

            database.run {
                val utdanningslop = queries.opplaering.get(gjennomforingId)?.utdanningslop.shouldNotBeNull()
                utdanningslop.utdanningsprogram.id shouldBe program.id
                utdanningslop.utdanninger.map { it.id } shouldBe listOf(fag.id)
            }
        }

        test("kaster feil dersom arrangør ikke kan hentes fra brreg") {
            val mockArrangorIkkeFunnet = mockk<SyncArrangorUseCase> {
                coEvery {
                    execute(SyncArrangorIfMissing(ArrangorFixtures.underenhet1.organisasjonsnummer))
                } returns SyncArrangorError.Enhetsregister(EnhetsregisterError.IkkeFunnet).left()
            }

            val consumer = createConsumer(service, mockArrangorIkkeFunnet)

            shouldThrowExactly<IllegalStateException> {
                consumer.consume(gjennomforingId, Json.encodeToJsonElement<GjennomforingRequest>(request))
            }

            service.get(gjennomforingId).shouldBeNull()
        }

        test("kaster feil dersom arrangør er slettet i brreg") {
            val slettetArrangor = ArrangorFixtures.underenhet1.oppdaterSlettetDato(LocalDate.now())
            val mockSlettetArrangor = mockk<SyncArrangorUseCase> {
                coEvery {
                    execute(SyncArrangorIfMissing(ArrangorFixtures.underenhet1.organisasjonsnummer))
                } returns slettetArrangor.right()
            }

            val consumer = createConsumer(service, mockSlettetArrangor)

            shouldThrowExactly<IllegalStateException> {
                consumer.consume(gjennomforingId, Json.encodeToJsonElement<GjennomforingRequest>(request))
            }

            service.get(gjennomforingId).shouldBeNull()
        }

        test("avviser utkast for tiltakskode som ikke støtter enkeltplasser") {
            val consumer = createConsumer(service)
            val request = request.copy(payload = payload.copy(tiltakskode = Tiltakskode.OPPFOLGING))

            shouldThrowExactly<IllegalArgumentException> {
                consumer.consume(gjennomforingId, Json.encodeToJsonElement<GjennomforingRequest>(request))
            }

            service.get(gjennomforingId).shouldBeNull()
        }
    }

    context("EnkeltplassSoktInn") {
        val service = createService()

        val gjennomforingId = UUID.randomUUID()
        val payload = GjennomforingRequest.UpsertEnkeltplass(
            tiltakskode = Tiltakskode.ARBEIDSMARKEDSOPPLAERING,
            organisasjonsnummer = ArrangorFixtures.underenhet1.organisasjonsnummer,
            ansvarligEnhet = NavEnhetNummer("0400"),
            opprettetAv = NavIdent("B123456"),
            prisinformasjon = GjennomforingRequest.EnkeltplassPrisinformasjon.Anskaffelse(pris = 10000),
            kategorisering = null,
        )
        val totrinnskontroll = GjennomforingRequest.Totrinnskontroll(UUID.randomUUID(), NavIdent("B123456"))
        val request = GjennomforingRequest.EnkeltplassSoktInn(gjennomforingId, totrinnskontroll, payload)

        test("oppretter gjennomforing og sender økonomi til godkjenning") {
            val consumer = createConsumer(service)
            consumer.consume(gjennomforingId, Json.encodeToJsonElement<GjennomforingRequest>(request))

            service.get(gjennomforingId).shouldNotBeNull().should { (gjennomforing, okonomi) ->
                gjennomforing.id shouldBe gjennomforingId
                gjennomforing.status shouldBe GjennomforingEnkeltplassStatus.UtkastTilPamelding
                gjennomforing.arrangor.id shouldBe ArrangorFixtures.underenhet1.id
                gjennomforing.ansvarligEnhet.enhetsnummer shouldBe NavEnhetNummer("0400")
                okonomi.shouldNotBeNull().behandling.utfortAv shouldBe NavIdent("B123456")
            }
        }

        test("oppretter enkeltplass uten kostnader") {
            val consumer = createConsumer(service)
            val ingenKostnader = request.copy(
                payload = payload.copy(
                    prisinformasjon = GjennomforingRequest.EnkeltplassPrisinformasjon.IngenKostnader(
                        tilleggsopplysninger = "Opplæringen er kostnadsfri",
                    ),
                ),
            )

            consumer.consume(gjennomforingId, Json.encodeToJsonElement<GjennomforingRequest>(ingenKostnader))

            database.run {
                queries.gjennomforing.getPrismodellOrError(gjennomforingId)
                    .shouldBeTypeOf<Prismodell.IngenKostnader>()
                    .prisbetingelser shouldBe "Opplæringen er kostnadsfri"
            }
        }

        test("kaster feil dersom arrangør ikke kan hentes fra brreg") {
            val mockArrangorIkkeFunnet = mockk<SyncArrangorUseCase> {
                coEvery {
                    execute(SyncArrangorIfMissing(ArrangorFixtures.underenhet1.organisasjonsnummer))
                } returns SyncArrangorError.Enhetsregister(EnhetsregisterError.IkkeFunnet).left()
            }

            val consumer = createConsumer(service, mockArrangorIkkeFunnet)

            shouldThrowExactly<IllegalStateException> {
                consumer.consume(gjennomforingId, Json.encodeToJsonElement<GjennomforingRequest>(request))
            }

            service.get(gjennomforingId).shouldBeNull()
        }

        test("avviser innsøk for tiltakskode som ikke støtter enkeltplasser") {
            val consumer = createConsumer(service)
            val request = request.copy(payload = payload.copy(tiltakskode = Tiltakskode.OPPFOLGING))

            shouldThrowExactly<IllegalArgumentException> {
                consumer.consume(gjennomforingId, Json.encodeToJsonElement<GjennomforingRequest>(request))
            }

            service.get(gjennomforingId).shouldBeNull()
        }
    }

    context("EnkeltplassEndreInnhold") {
        val service = createService()

        val consumer = createConsumer(service)

        val gjennomforingId = UUID.randomUUID()
        val behandletAv = NavIdent("B654321")
        val utkastPayload = GjennomforingRequest.UpsertEnkeltplass(
            tiltakskode = Tiltakskode.ARBEIDSMARKEDSOPPLAERING,
            organisasjonsnummer = ArrangorFixtures.underenhet1.organisasjonsnummer,
            ansvarligEnhet = NavEnhetNummer("0400"),
            opprettetAv = NavIdent("B123456"),
            prisinformasjon = GjennomforingRequest.EnkeltplassPrisinformasjon.Anskaffelse(pris = 10000),
            kategorisering = null,
        )

        test("oppdaterer kategorisering på eksisterende enkeltplass") {
            val utkast = GjennomforingRequest.EnkeltplassUtkast(gjennomforingId, utkastPayload)
            consumer.consume(gjennomforingId, Json.encodeToJsonElement<GjennomforingRequest>(utkast))
            service.get(gjennomforingId).shouldNotBeNull()

            val endreInnholdRequest = GjennomforingRequest.EnkeltplassEndreInnhold(
                gjennomforingId = gjennomforingId,
                behandletAv = behandletAv,
                payload = null,
            )
            consumer.consume(gjennomforingId, Json.encodeToJsonElement<GjennomforingRequest>(endreInnholdRequest))

            service.get(gjennomforingId).shouldNotBeNull().should { (gjennomforing) ->
                gjennomforing.id shouldBe gjennomforingId
            }
        }

        test("bruker behandletAv fra request i endringshistorikk") {
            val utkast = GjennomforingRequest.EnkeltplassUtkast(gjennomforingId, utkastPayload)
            consumer.consume(gjennomforingId, Json.encodeToJsonElement<GjennomforingRequest>(utkast))

            val endreInnholdRequest = GjennomforingRequest.EnkeltplassEndreInnhold(
                gjennomforingId = gjennomforingId,
                behandletAv = behandletAv,
                payload = null,
            )
            consumer.consume(gjennomforingId, Json.encodeToJsonElement<GjennomforingRequest>(endreInnholdRequest))

            database.run {
                queries.endringshistorikk.getEndringshistorikk(EndringshistorikkType.GJENNOMFORING, gjennomforingId)
                    .entries.first().should {
                        it.operation shouldBe "Innhold endret"
                        it.editedBy shouldBe EndringshistorikkDto.NavAnsatt(navIdent = "B654321", navn = null)
                    }
            }
        }

        test("lagrer kurstypen som er valgt hos Komet") {
            val utkast = GjennomforingRequest.EnkeltplassUtkast(
                gjennomforingId,
                utkastPayload.copy(tiltakskode = Tiltakskode.NORSKOPPLAERING_GRUNNLEGGENDE_FERDIGHETER_FOV),
            )
            consumer.consume(gjennomforingId, Json.encodeToJsonElement<GjennomforingRequest>(utkast))

            val endreInnholdRequest = GjennomforingRequest.EnkeltplassEndreInnhold(
                gjennomforingId = gjennomforingId,
                behandletAv = behandletAv,
                payload = GjennomforingRequest.OpplaringKategorisering(
                    verdier = mapOf(Representerer.KURSTYPE_ID to listOf(KurstypeFixtures.fov.id)),
                    sertifiseringer = emptyList(),
                ),
            )
            consumer.consume(gjennomforingId, Json.encodeToJsonElement<GjennomforingRequest>(endreInnholdRequest))

            database.run {
                queries.opplaering.get(gjennomforingId)?.kurstype?.kode shouldBe Kurstype.Kode.FORBEREDENDE_OPPLAERING_FOR_VOKSNE
            }
        }

        test("lagrer bransje og førerkort som er valgt hos Komet") {
            val utkast = GjennomforingRequest.EnkeltplassUtkast(gjennomforingId, utkastPayload)
            consumer.consume(gjennomforingId, Json.encodeToJsonElement<GjennomforingRequest>(utkast))

            val endreInnholdRequest = GjennomforingRequest.EnkeltplassEndreInnhold(
                gjennomforingId = gjennomforingId,
                behandletAv = behandletAv,
                payload = GjennomforingRequest.OpplaringKategorisering(
                    verdier = mapOf(
                        Representerer.BRANSJE_ID to listOf(BransjeFixtures.kontorarbeid.id),
                        Representerer.FORERKORT to listOf(ForerkortFixtures.B.id, ForerkortFixtures.BE.id),
                    ),
                    sertifiseringer = emptyList(),
                ),
            )
            consumer.consume(gjennomforingId, Json.encodeToJsonElement<GjennomforingRequest>(endreInnholdRequest))

            database.run {
                queries.opplaering.get(gjennomforingId).shouldNotBeNull().should {
                    it.bransje?.kode shouldBe Bransje.Kode.KONTORARBEID
                    it.forerkort.map { forerkort -> forerkort.kode } shouldContainExactlyInAnyOrder listOf(
                        ForerkortKlasse.Kode.B,
                        ForerkortKlasse.Kode.BE,
                    )
                }
            }
        }

        test("kaster feil dersom kodeverkverdien fra Komet er ukjent") {
            val utkast = GjennomforingRequest.EnkeltplassUtkast(gjennomforingId, utkastPayload)
            consumer.consume(gjennomforingId, Json.encodeToJsonElement<GjennomforingRequest>(utkast))

            forAll(
                row(Representerer.KURSTYPE_ID),
                row(Representerer.BRANSJE_ID),
                row(Representerer.FORERKORT),
            ) { representerer ->
                val endreInnholdRequest = GjennomforingRequest.EnkeltplassEndreInnhold(
                    gjennomforingId = gjennomforingId,
                    behandletAv = behandletAv,
                    payload = GjennomforingRequest.OpplaringKategorisering(
                        verdier = mapOf(representerer to listOf(UUID.randomUUID())),
                        sertifiseringer = emptyList(),
                    ),
                )

                shouldThrowExactly<IllegalArgumentException> {
                    consumer.consume(gjennomforingId, Json.encodeToJsonElement<GjennomforingRequest>(endreInnholdRequest))
                }
            }
        }

        test("kaster feil dersom gjennomforing ikke eksisterer") {
            val ikkeEksisterendeId = UUID.randomUUID()
            val request = GjennomforingRequest.EnkeltplassEndreInnhold(
                gjennomforingId = ikkeEksisterendeId,
                behandletAv = behandletAv,
                payload = null,
            )

            shouldThrowExactly<IllegalStateException> {
                consumer.consume(ikkeEksisterendeId, Json.encodeToJsonElement<GjennomforingRequest>(request))
            }
        }

        test("innhold endres ikke på Arena-enkeltplass") {
            val arena = GjennomforingDboFixtures.ArenaEnkelAmo
            database.run {
                repository.tiltakstype.save(TiltakstypeFixtures.EnkelAmo)
                queries.gjennomforing.upsert(arena)
                queries.opplaering.upsert(
                    arena.id,
                    OpplaringKategorisering(sertifiseringer = setOf(Sertifisering(123, "Sertifikat"))),
                )
            }
            val request = GjennomforingRequest.EnkeltplassEndreInnhold(arena.id, behandletAv, payload = null)

            consumer.consume(arena.id, Json.encodeToJsonElement<GjennomforingRequest>(request))

            database.run {
                queries.opplaering.get(arena.id)?.sertifiseringer shouldBe setOf(Sertifisering(123, "Sertifikat"))
            }
        }
    }

    context("EnkeltplassEndrePrisinformasjon") {
        val service = createService()

        val consumer = createConsumer(service)

        val gjennomforingId = UUID.randomUUID()
        val utkastPayload = GjennomforingRequest.UpsertEnkeltplass(
            tiltakskode = Tiltakskode.ARBEIDSMARKEDSOPPLAERING,
            organisasjonsnummer = ArrangorFixtures.underenhet1.organisasjonsnummer,
            ansvarligEnhet = NavEnhetNummer("0400"),
            opprettetAv = NavIdent("B123456"),
            prisinformasjon = GjennomforingRequest.EnkeltplassPrisinformasjon.Anskaffelse(pris = 10000),
            kategorisering = null,
        )
        val totrinnskontroll = GjennomforingRequest.Totrinnskontroll(UUID.randomUUID(), NavIdent("B123456"))

        beforeEach {
            val soktInn = GjennomforingRequest.EnkeltplassSoktInn(gjennomforingId, totrinnskontroll, utkastPayload)
            consumer.consume(gjennomforingId, Json.encodeToJsonElement<GjennomforingRequest>(soktInn))
        }

        test("oppdaterer prismodell automatisk når økonomi ikke er godkjent") {
            val request = GjennomforingRequest.EnkeltplassEndrePrisinformasjon(
                gjennomforingId = gjennomforingId,
                totrinnskontroll = GjennomforingRequest.Totrinnskontroll(UUID.randomUUID(), NavIdent("B123456")),
                payload = GjennomforingRequest.EnkeltplassPrisinformasjon.Anskaffelse(pris = 20000),
            )

            consumer.consume(gjennomforingId, Json.encodeToJsonElement<GjennomforingRequest>(request))

            service.get(gjennomforingId).shouldNotBeNull().should { (gjennomforing) ->
                gjennomforing.prismodell.shouldBeTypeOf<Prismodell.AnskaffetEnkeltplass>().totalbelop shouldBe 20000.NOK
            }
        }

        test("kaster feil dersom gjennomforing ikke eksisterer") {
            val ikkeEksisterendeId = UUID.randomUUID()
            val request = GjennomforingRequest.EnkeltplassEndrePrisinformasjon(
                gjennomforingId = ikkeEksisterendeId,
                totrinnskontroll = GjennomforingRequest.Totrinnskontroll(UUID.randomUUID(), NavIdent("B123456")),
                payload = GjennomforingRequest.EnkeltplassPrisinformasjon.Anskaffelse(pris = 5000),
            )

            shouldThrowExactly<IllegalStateException> {
                consumer.consume(ikkeEksisterendeId, Json.encodeToJsonElement<GjennomforingRequest>(request))
            }
        }

        test("endring av prisinformasjon migrerer ARENA til enkeltplass selv om deltakelsen ble fullført før 2026") {
            val arena = GjennomforingDboFixtures.ArenaEnkelAmo.copy(arenaAnsvarligEnhet = "0400")
            val deltaker = DeltakerFixtures.createDeltaker(
                gjennomforingId = arena.id,
                status = DeltakerStatusType.FULLFORT,
                startDato = LocalDate.of(2025, 1, 1),
                sluttDato = LocalDate.of(2025, 12, 31),
                endretTidspunkt = Instant.parse("2026-01-02T10:00:00Z"),
            )
            database.run {
                repository.tiltakstype.save(TiltakstypeFixtures.EnkelAmo)
                queries.gjennomforing.upsert(arena)
                repository.deltaker.save(deltaker)
            }
            val personaliaPort = mockk<PersonaliaPort> {
                coEvery { getPersonaliaAsSystem(deltaker.id) } returns Personalia(
                    deltakerId = deltaker.id,
                    norskIdent = NorskIdent("12345678910"),
                    navn = "Test Testesen",
                    oppfolgingEnhet = null,
                    geografiskEnhet = null,
                    region = null,
                    gradering = Gradering.UGRADERT,
                    avvistGrunn = null,
                )
            }
            val tiltakstyper = TiltakstypeService(TiltakstypeService.Config(), database.admin)
            val enkeltplasser = GjennomforingEnkeltplassService(database.admin, personaliaPort, tiltakstyper)

            val request = GjennomforingRequest.EnkeltplassEndrePrisinformasjon(
                gjennomforingId = arena.id,
                totrinnskontroll = GjennomforingRequest.Totrinnskontroll(UUID.randomUUID(), NavIdent("B123456")),
                payload = GjennomforingRequest.EnkeltplassPrisinformasjon.Anskaffelse(4200),
            )
            createConsumer(enkeltplasser).consume(arena.id, Json.encodeToJsonElement<GjennomforingRequest>(request))

            database.run {
                queries.gjennomforing.getGjennomforing(arena.id)
                    .shouldBeTypeOf<GjennomforingEnkeltplass>()
                    .prismodell.shouldBeTypeOf<Prismodell.AnskaffetEnkeltplass>()
            }
        }
    }

    context("EnkeltplassTilbakekallPrisinformasjon") {
        val service = createService()

        val consumer = createConsumer(service)

        val gjennomforingId = UUID.randomUUID()
        val utkastPayload = GjennomforingRequest.UpsertEnkeltplass(
            tiltakskode = Tiltakskode.ARBEIDSMARKEDSOPPLAERING,
            organisasjonsnummer = ArrangorFixtures.underenhet1.organisasjonsnummer,
            ansvarligEnhet = NavEnhetNummer("0400"),
            opprettetAv = NavIdent("B123456"),
            prisinformasjon = GjennomforingRequest.EnkeltplassPrisinformasjon.Anskaffelse(pris = 10000),
            kategorisering = null,
        )
        val totrinnskontroll = GjennomforingRequest.Totrinnskontroll(UUID.randomUUID(), NavIdent("B123456"))

        beforeEach {
            val soktInn = GjennomforingRequest.EnkeltplassSoktInn(gjennomforingId, totrinnskontroll, utkastPayload)
            consumer.consume(gjennomforingId, Json.encodeToJsonElement<GjennomforingRequest>(soktInn))
        }

        test("setter totrinnskontroll til RETURNERT") {
            val request = GjennomforingRequest.EnkeltplassTilbakekallPrisinformasjon(
                gjennomforingId = gjennomforingId,
                totrinnskontroll = totrinnskontroll,
            )

            consumer.consume(gjennomforingId, Json.encodeToJsonElement<GjennomforingRequest>(request))

            database.run {
                queries.totrinnskontroll.getById(totrinnskontroll.id).status shouldBe TotrinnskontrollStatus.RETURNERT
            }
        }

        test("ignorerer tilbakekalling uten å kaste feil når totrinnskontroll allerede er godkjent") {
            service
                .settOkonomiGodkjent(
                    gjennomforingId,
                    TotrinnskontrollBeslutning(totrinnskontroll.id, NavAnsattFixture.MikkeMus.navIdent),
                )
                .shouldBeRight()

            val request = GjennomforingRequest.EnkeltplassTilbakekallPrisinformasjon(
                gjennomforingId = gjennomforingId,
                totrinnskontroll = totrinnskontroll,
            )

            consumer.consume(gjennomforingId, Json.encodeToJsonElement<GjennomforingRequest>(request))

            database.run {
                queries.totrinnskontroll.getById(totrinnskontroll.id).status shouldBe TotrinnskontrollStatus.GODKJENT
            }
        }
    }
})
