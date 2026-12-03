package no.nav.mulighetsrommet.admin.gjennomforing

import io.kotest.assertions.arrow.core.shouldBeLeft
import io.kotest.assertions.arrow.core.shouldBeRight
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.data.forAll
import io.kotest.data.row
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.should
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeTypeOf
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.serialization.json.Json
import no.nav.mulighetsrommet.admin.endringshistorikk.EndringshistorikkType
import no.nav.mulighetsrommet.admin.navansatt.NavAnsattContext
import no.nav.mulighetsrommet.admin.opplaring.OpplaringKategoriseringRequest
import no.nav.mulighetsrommet.admin.personalia.PersonaliaPort
import no.nav.mulighetsrommet.admin.tiltak.TiltakstypeService
import no.nav.mulighetsrommet.api.contracts.HendelseAgent
import no.nav.mulighetsrommet.api.contracts.gjennomforing.EnkeltplassHendelseV1
import no.nav.mulighetsrommet.api.contracts.gjennomforing.EnkeltplassHendelseV1.PrisinformasjonBesluttetPayload
import no.nav.mulighetsrommet.api.contracts.gjennomforing.EnkeltplassHendelseV1.PrisinformasjonGodkjent
import no.nav.mulighetsrommet.api.contracts.gjennomforing.EnkeltplassHendelseV1.PrisinformasjonReturnert
import no.nav.mulighetsrommet.api.contracts.gjennomforing.EnkeltplassHendelseV1.PrisinformasjonSattPaVent
import no.nav.mulighetsrommet.api.contracts.gjennomforing.EnkeltplassHendelseV1.PrisinformasjonTilBehandling
import no.nav.mulighetsrommet.api.contracts.gjennomforing.EnkeltplassHendelseV1.PrisinformasjonTilBehandlingPayload
import no.nav.mulighetsrommet.api.contracts.gjennomforing.TiltaksgjennomforingV2Dto
import no.nav.mulighetsrommet.api.contracts.gjennomforing.TiltaksgjennomforingV2Dto.EnkeltplassPrisinformasjon
import no.nav.mulighetsrommet.api.contracts.totrinnskontroll.TotrinnskontrollAgent
import no.nav.mulighetsrommet.api.contracts.totrinnskontroll.TotrinnskontrollHendelse
import no.nav.mulighetsrommet.api.domain.deltaker.Deltakelsesmengde
import no.nav.mulighetsrommet.api.domain.gjennomforing.Artskontokode
import no.nav.mulighetsrommet.api.domain.gjennomforing.Gjennomforing
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingArena
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingEnkeltplassStatus
import no.nav.mulighetsrommet.api.domain.navansatt.NavAnsatt
import no.nav.mulighetsrommet.api.domain.navansatt.NavAnsattRolle
import no.nav.mulighetsrommet.api.domain.navansatt.Rolle
import no.nav.mulighetsrommet.api.domain.opplaring.Opplaeringtilskudd
import no.nav.mulighetsrommet.api.domain.opplaring.OpplaringKategoriseringDetaljer
import no.nav.mulighetsrommet.api.domain.opplaring.Sertifisering
import no.nav.mulighetsrommet.api.domain.personalia.AvvistGrunn
import no.nav.mulighetsrommet.api.domain.personalia.Gradering
import no.nav.mulighetsrommet.api.domain.personalia.Personalia
import no.nav.mulighetsrommet.api.domain.testing.fixture.AvtaleFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.BransjeFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.DeltakerFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.ForerkortFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.KurstypeFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavAnsattFixture
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.PrismodellFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.TiltakstypeFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.UtdanningFixtures
import no.nav.mulighetsrommet.api.domain.tiltak.Prismodell
import no.nav.mulighetsrommet.api.domain.tiltak.TiltakstypeFeature
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollError
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollStatus
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollType
import no.nav.mulighetsrommet.api.persistence.AdminTestDomain
import no.nav.mulighetsrommet.api.persistence.SqlAdminDatabaseTestListener
import no.nav.mulighetsrommet.api.persistence.outboxConfig
import no.nav.mulighetsrommet.model.DeltakerStatusType
import no.nav.mulighetsrommet.model.NOK
import no.nav.mulighetsrommet.model.NavEnhetNummer
import no.nav.mulighetsrommet.model.NavIdent
import no.nav.mulighetsrommet.model.NorskIdent
import no.nav.mulighetsrommet.model.NorskIdentHasher
import no.nav.mulighetsrommet.model.Tiltaksadministrasjon
import no.nav.mulighetsrommet.model.Tiltakskode
import no.nav.mulighetsrommet.model.Tiltaksnummer
import no.nav.mulighetsrommet.tokenprovider.AccessType
import no.nav.mulighetsrommet.validation.FieldError
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures as GjennomforingFixtures

class GjennomforingEnkeltplassServiceTest : FunSpec({
    val database = extension(SqlAdminDatabaseTestListener())

    val beslutterRolle = NavAnsattRolle.kontorspesifikk(
        Rolle.OKONOMI_BESLUTTER_ENKELTPLASS,
        setOf(GjennomforingFixtures.EnkelAmo.ansvarligEnhet!!),
    )
    val utenRolle = NavAnsattFixture.FetterAnton
    val feilEnhet = NavAnsatt.opprett(
        entraObjectId = UUID.randomUUID(),
        navIdent = NavIdent("DD4"),
        fornavn = "Feil",
        etternavn = "Enhet",
        hovedenhet = NavEnhetNummer("0400"),
        mobilnummer = null,
        epost = "feil.enhet@nav.no",
        roller = setOf(
            NavAnsattRolle.kontorspesifikk(
                Rolle.OKONOMI_BESLUTTER_ENKELTPLASS,
                setOf(NavEnhetFixtures.Gjovik.enhetsnummer),
            ),
        ),
    )
    val domain = AdminTestDomain(
        ansatte = listOf(
            NavAnsattFixture.DonaldDuck.medRoller(setOf(beslutterRolle)),
            NavAnsattFixture.MikkeMus.medRoller(setOf(beslutterRolle)),
            utenRolle,
            feilEnhet,
        ),
        prismodeller = listOf(PrismodellFixtures.AnskaffetEnkeltplass.copy(totalbelop = 1000.NOK)),
        gjennomforinger = listOf(GjennomforingFixtures.EnkelAmo),
        utdanningsprogram = listOf(UtdanningFixtures.Utdanningsprogrammer.byggOgAnlegg),
    )

    beforeEach {
        database.run { domain.initialize() }
    }

    afterEach {
        database.truncateAll()
    }

    val norskIdent = NorskIdent("12345678910")
    val ansattContext = NavAnsattContext(NavAnsattFixture.DonaldDuck.navIdent, AccessType.OBO.AzureAd("test-token"))

    fun personalia(deltakerId: UUID) = Personalia(
        deltakerId = deltakerId,
        norskIdent = norskIdent,
        navn = "Test Testesen",
        oppfolgingEnhet = null,
        geografiskEnhet = null,
        region = null,
        gradering = Gradering.UGRADERT,
        avvistGrunn = null,
    )

    fun createService(
        features: Map<Tiltakskode, Set<TiltakstypeFeature>> = mapOf(),
        personaliaPort: PersonaliaPort = mockk {
            coEvery { getPersonaliaAsSystem(any()) } answers { personalia(firstArg()) }
            coEvery { getPersonalia(any(), ansattContext.accessType) } answers { personalia(firstArg()) }
        },
    ): GjennomforingEnkeltplassService {
        return GjennomforingEnkeltplassService(
            db = database.admin,
            personaliaPort = personaliaPort,
            tiltakstyper = TiltakstypeService(TiltakstypeService.Config(features), database.admin),
        )
    }

    val migrert = mapOf(Tiltakskode.ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING to setOf(TiltakstypeFeature.MIGRERT))

    val opprettetAv = NavAnsattFixture.DonaldDuck.navIdent
    val besluttetAv = NavAnsattFixture.MikkeMus.navIdent

    fun createRequest(
        kategorisering: OpplaringKategoriseringRequest? = null,
    ) = UpsertEnkeltplass(
        id = UUID.randomUUID(),
        tiltakskode = Tiltakskode.ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING,
        arrangorId = GjennomforingFixtures.EnkelAmo.arrangorId,
        ansvarligEnhet = requireNotNull(GjennomforingFixtures.EnkelAmo.ansvarligEnhet),
        prismodell = UpsertEnkeltplass.Prismodell.Anskaffelse(1000),
        kategorisering = kategorisering,
    )

    fun behandling(opprettetAv: NavIdent, begrunnelse: String? = null): TotrinnskontrollBehandling {
        return TotrinnskontrollBehandling(UUID.randomUUID(), opprettetAv, begrunnelse)
    }

    fun assertSisteEndringsloggOperation(
        gjennomforingId: UUID,
        expected: String,
    ) {
        database.run {
            queries.endringshistorikk.getEndringshistorikk(EndringshistorikkType.GJENNOMFORING, gjennomforingId)
                .entries.shouldHaveSize(1).first().operation shouldBe expected
        }
    }

    fun hendelser(): List<EnkeltplassHendelseV1> = database.run {
        kafkaProducerRecord.getRecords(100, listOf(outboxConfig.enkeltplassHendelserV1)).map { record ->
            val hendelse = Json.decodeFromString<EnkeltplassHendelseV1>(record.value.decodeToString())
            record.key.decodeToString() shouldBe hendelse.gjennomforingId.toString()
            hendelse
        }
    }

    context("opprettUtkast") {
        val service = createService()

        test("setter artskontokode ved opprettelse av enkeltplass") {
            val utkast = createRequest().copy(
                tiltakskode = Tiltakskode.NORSKOPPLAERING_GRUNNLEGGENDE_FERDIGHETER_FOV,
            )

            service.opprettUtkast(utkast, opprettetAv).shouldBeRight()
                .gjennomforing.artskontokode shouldBe Artskontokode.ENKELTPLASS_NORSKOPPLAERING_GRUNNLEGGENDE_FERDIGHETER_FOV
        }

        test("oppretter enkeltplass uten å sende økonomi til godkjenning") {
            val utkast = createRequest()

            service.opprettUtkast(utkast, opprettetAv).shouldBeRight()

            service.get(utkast.id).shouldNotBeNull().should { (gjennomforing, okonomi) ->
                gjennomforing.id shouldBe utkast.id
                gjennomforing.status shouldBe GjennomforingEnkeltplassStatus.UtkastTilPamelding
                okonomi.shouldBeNull()
            }
        }

        test("oppdaterer ikke eksisterende enkeltplass") {
            val utkast = createRequest()

            service.opprettUtkast(utkast, opprettetAv).shouldBeRight()

            val oppdatertPris = UpsertEnkeltplass.Prismodell.Anskaffelse(999)
            val (gjennomforing) = service.opprettUtkast(utkast.copy(prismodell = oppdatertPris), opprettetAv)
                .shouldBeRight()

            gjennomforing.prismodell.shouldBeTypeOf<Prismodell.AnskaffetEnkeltplass>().should {
                it.totalbelop shouldBe 1000.NOK
            }
        }

        test("lagrer kategorisering amo") {
            val kategorisering = OpplaringKategoriseringRequest(
                bransjeId = BransjeFixtures.byggOgAnlegg.id,
                forerkort = setOf(ForerkortFixtures.B, ForerkortFixtures.BE).map { it.id },
                sertifiseringer = setOf(Sertifisering(konseptId = 1234, label = "Truckførerkurs")),
            )
            val utkast = createRequest(kategorisering)

            service.opprettUtkast(utkast, opprettetAv).shouldBeRight()

            database.run {
                opplaering.get(utkast.id).shouldBe(
                    OpplaringKategoriseringDetaljer(
                        kurstype = KurstypeFixtures.bransjeOgYrkesrettet,
                        bransje = BransjeFixtures.byggOgAnlegg,
                        forerkort = setOf(ForerkortFixtures.B, ForerkortFixtures.BE),
                        sertifiseringer = setOf(Sertifisering(konseptId = 1234, label = "Truckførerkurs")),
                        norskprove = false,
                    ),
                )
            }
        }

        test("lagrer kategorisering norskopplaering, grunnleggende ferdigheter og FOV") {
            val request = OpplaringKategoriseringRequest(
                kurstypeId = KurstypeFixtures.fov.id,
            )
            val utkast = createRequest(request).copy(
                tiltakskode = Tiltakskode.NORSKOPPLAERING_GRUNNLEGGENDE_FERDIGHETER_FOV,
            )

            service.opprettUtkast(utkast, opprettetAv).shouldBeRight()

            database.run {
                opplaering.get(utkast.id).shouldBe(
                    OpplaringKategoriseringDetaljer(
                        kurstype = KurstypeFixtures.fov,
                        norskprove = false,
                    ),
                )
            }
        }

        test("lagrer kategorisering fag og yrke") {
            val request = OpplaringKategoriseringRequest(
                utdanningsprogramId = UtdanningFixtures.Utdanningsprogrammer.byggOgAnlegg.id,
                larefag = listOf(UtdanningFixtures.Utdanninger.fjellOgBergverksfaget.id),
            )
            val utkast = createRequest(request)

            service.opprettUtkast(utkast, opprettetAv).shouldBeRight()

            database.run {
                val utdanningslop = opplaering.get(utkast.id)?.utdanningslop.shouldNotBeNull()
                utdanningslop.utdanningsprogram.id.shouldBe(request.utdanningsprogramId)
                utdanningslop.utdanninger.map { it.id }.shouldContainExactly(request.larefag?.first())
            }
        }

        test("publiseres til kafka når gjennomføring opprettes") {
            val utkast = createRequest()

            service.opprettUtkast(utkast, opprettetAv).shouldBeRight()

            database.run {
                kafkaProducerRecord.getRecords(10).shouldHaveSize(1).should { (first) ->
                    first.topic shouldBe outboxConfig.sisteTiltaksgjennomforingerV2
                    first.key shouldBe utkast.id.toString().toByteArray()
                    first.value.decodeToString()
                        .let { Json.decodeFromString<TiltaksgjennomforingV2Dto>(it) }
                        .shouldBeTypeOf<TiltaksgjennomforingV2Dto.Enkeltplass>()
                }
            }
        }

        test("publiserer ikke til kafka når gjennomføring allerede eksisterer") {
            val utkast = createRequest()

            service.opprettUtkast(utkast, opprettetAv).shouldBeRight()

            service.opprettUtkast(utkast, opprettetAv).shouldBeRight()

            database.run {
                kafkaProducerRecord.getRecords(10).shouldHaveSize(1)
            }
        }

        test("skriver til endringshistorikk når gjennomføring opprettes") {
            val utkast = createRequest()

            service.opprettUtkast(utkast, opprettetAv).shouldBeRight()

            database.run {
                endringshistorikk.getEndringshistorikk(EndringshistorikkType.GJENNOMFORING, utkast.id)
                    .entries.shouldHaveSize(1).first().should {
                        it.operation shouldBe "Opprettet utkast"
                    }
            }
        }
    }

    context("soktInn") {
        val service = createService()

        test("oppretter enkeltplass og sender økonomi til godkjenning") {
            val soktInn = createRequest()
            val behandling = behandling(opprettetAv, "Opprinnelig pris")

            val (_, okonomi) = service.soktInn(soktInn, behandling).shouldBeRight()

            okonomi.shouldNotBeNull().should {
                it.status shouldBe TotrinnskontrollStatus.TIL_BEHANDLING
                it.behandling.utfortAv shouldBe opprettetAv
                it.beslutning.shouldBeNull()
            }
            hendelser().single().shouldBeTypeOf<PrisinformasjonTilBehandling>().should {
                it.gjennomforingId shouldBe soktInn.id
                it.tidspunkt shouldBe okonomi.shouldNotBeNull().behandling.tidspunkt
                it.payload shouldBe PrisinformasjonTilBehandlingPayload(
                    behandling.id,
                    EnkeltplassPrisinformasjon.Anskaffelse(1000),
                    HendelseAgent.NavAnsatt(opprettetAv),
                    "Opprinnelig pris",
                )
            }
        }

        test("beholder referanse til samme prismodell ved oppdatering av økonomi") {
            val soktInn = createRequest()

            val enkeltplass1 = service.soktInn(soktInn, behandling(opprettetAv)).shouldBeRight()

            enkeltplass1.gjennomforing.prismodell.shouldBeTypeOf<Prismodell.AnskaffetEnkeltplass>()

            val prismodell = UpsertEnkeltplass.Prismodell.TilskuddTilOpplaering(
                tilskudd = mapOf(Opplaeringtilskudd.Kode.SKOLEPENGER to 100),
                prisbetingelser = null,
            )
            val enkeltplass2 = service
                .soktInn(soktInn.copy(prismodell = prismodell), behandling(opprettetAv))
                .shouldBeRight()

            enkeltplass2.gjennomforing.prismodell.shouldBeTypeOf<Prismodell.TilskuddTilOpplaering>().should {
                it.id shouldBe enkeltplass1.gjennomforing.prismodell.id
            }
        }

        test("sender økonomi til godkjenning på nytt etter at økonomi er satt på vent") {
            val soktInn = createRequest()
            val behandling = behandling(opprettetAv)
            service.soktInn(soktInn, behandling).shouldBeRight()
            service.settOkonomiPaVent(
                soktInn.id,
                behandling.id,
                besluttetAv,
                begrunnelse = "Feil prisbetingelser",
            ).shouldBeRight()

            val prismodell = UpsertEnkeltplass.Prismodell.TilskuddTilOpplaering(
                tilskudd = mapOf(Opplaeringtilskudd.Kode.SKOLEPENGER to 100),
                prisbetingelser = null,
            )
            val (gjennomforing, okonomi) = service
                .soktInn(soktInn.copy(prismodell = prismodell), behandling(opprettetAv))
                .shouldBeRight()

            gjennomforing.prismodell.shouldBeTypeOf<Prismodell.TilskuddTilOpplaering>().should {
                it.tilskudd shouldBe mapOf(Opplaeringtilskudd.Kode.SKOLEPENGER to 100.NOK)
            }

            okonomi.shouldNotBeNull().should {
                it.status shouldBe TotrinnskontrollStatus.TIL_BEHANDLING
                it.beslutning.shouldBeNull()
            }
        }

        test("gjør ingenting dersom økonomi allerede er GODKJENT") {
            val soktInn = createRequest()
            val behandling = behandling(opprettetAv)
            service.soktInn(soktInn, behandling).shouldBeRight()
            service.settOkonomiGodkjent(soktInn.id, behandling.id, besluttetAv).shouldBeRight()

            val prismodell = UpsertEnkeltplass.Prismodell.TilskuddTilOpplaering(
                tilskudd = mapOf(Opplaeringtilskudd.Kode.SKOLEPENGER to 100),
                prisbetingelser = null,
            )
            val (gjennomforing, okonomi) = service
                .soktInn(soktInn.copy(prismodell = prismodell), behandling(opprettetAv))
                .shouldBeRight()

            gjennomforing.prismodell.shouldBeTypeOf<Prismodell.AnskaffetEnkeltplass>().should {
                it.totalbelop shouldBe 1000.NOK
            }

            okonomi.shouldNotBeNull().should {
                it.status shouldBe TotrinnskontrollStatus.GODKJENT
                it.beslutning.shouldNotBeNull().utfortAv shouldBe besluttetAv
            }
        }

        test("publiseres til kafka når gjennomføring opprettes") {
            val soktInn = createRequest()

            service.soktInn(soktInn, behandling(opprettetAv)).shouldBeRight()

            database.run {
                kafkaProducerRecord.getRecords(10, listOf(outboxConfig.sisteTiltaksgjennomforingerV2)).shouldHaveSize(1)
                    .should { (first) ->
                        first.key shouldBe soktInn.id.toString().toByteArray()
                        first.value.decodeToString()
                            .let { Json.decodeFromString<TiltaksgjennomforingV2Dto>(it) }
                            .shouldBeTypeOf<TiltaksgjennomforingV2Dto.Enkeltplass>()
                    }
            }
        }

        test("bevarer datoer og status satt av updateFromDeltaker") {
            val service = createService(migrert)
            val soktInn = createRequest()

            service.soktInn(soktInn, behandling(opprettetAv)).shouldBeRight()
                .should { (gjennomforing) ->
                    gjennomforing.startDato shouldBe null
                    gjennomforing.sluttDato shouldBe null
                    gjennomforing.deltidsprosent shouldBe 100.0
                }

            val startDato = LocalDate.of(2025, 3, 1)
            val sluttDato = LocalDate.of(2025, 9, 1)
            val deltaker = DeltakerFixtures.createDeltakerMedDeltakelsesmengder(
                id = UUID.randomUUID(),
                gjennomforingId = soktInn.id,
                status = DeltakerStatusType.DELTAR,
                startDato = startDato,
                sluttDato = sluttDato,
                deltakelsesprosent = 60.0,
            )
            service.updateFromDeltaker(deltaker, NorskIdent("12345678910"))

            service.soktInn(soktInn, behandling(opprettetAv)).shouldBeRight()
                .should { (gjennomforing) ->
                    gjennomforing.startDato shouldBe startDato
                    gjennomforing.sluttDato shouldBe sluttDato
                    gjennomforing.deltidsprosent shouldBe 60.0
                }
        }
    }

    context("behandling av økonomi for enkeltplasser") {
        val service = createService()

        test("nekter godkjenning og venting uten beslutterrolle") {
            val soktInn = createRequest()
            val behandling = behandling(opprettetAv)
            service.soktInn(soktInn, behandling).shouldBeRight()
            val publiserte = hendelser()

            service.settOkonomiGodkjent(soktInn.id, behandling.id, utenRolle.navIdent)
                .shouldBeLeft()
                .shouldBeTypeOf<EnkeltplassBeslutningError.ManglerTilgang>()
            hendelser() shouldBe publiserte
            service.settOkonomiPaVent(soktInn.id, behandling.id, utenRolle.navIdent, "Feil")
                .shouldBeLeft()
                .shouldBeTypeOf<EnkeltplassBeslutningError.ManglerTilgang>()
            hendelser() shouldBe publiserte
            service.get(soktInn.id)
                .shouldNotBeNull().okonomi.shouldNotBeNull().status shouldBe TotrinnskontrollStatus.TIL_BEHANDLING
        }

        test("nekter godkjenning og venting når beslutteren ikke har ansvarlig enhet") {
            val soktInn = createRequest()
            val behandling = behandling(opprettetAv)
            service.soktInn(soktInn, behandling).shouldBeRight()

            service.settOkonomiGodkjent(soktInn.id, behandling.id, feilEnhet.navIdent)
                .shouldBeLeft()
                .shouldBeTypeOf<EnkeltplassBeslutningError.ManglerTilgang>()
            service.settOkonomiPaVent(soktInn.id, behandling.id, feilEnhet.navIdent, "Feil")
                .shouldBeLeft()
                .shouldBeTypeOf<EnkeltplassBeslutningError.ManglerTilgang>()
            service.get(soktInn.id)
                .shouldNotBeNull().okonomi.shouldNotBeNull().status shouldBe TotrinnskontrollStatus.TIL_BEHANDLING
        }

        test("godkjenner økonomi og setter besluttelse til GODKJENT") {
            val soktInn = createRequest()

            val behandling = behandling(opprettetAv)
            service.soktInn(soktInn, behandling).shouldBeRight()

            val (_, okonomi) = service.settOkonomiGodkjent(soktInn.id, behandling.id, besluttetAv).shouldBeRight()

            okonomi.shouldNotBeNull().should {
                it.status shouldBe TotrinnskontrollStatus.GODKJENT
                it.beslutning.shouldNotBeNull().utfortAv shouldBe besluttetAv
            }
            hendelser().shouldHaveSize(2).last().shouldBeTypeOf<PrisinformasjonGodkjent>().should {
                it.gjennomforingId shouldBe soktInn.id
                it.tidspunkt shouldBe okonomi.shouldNotBeNull().beslutning.shouldNotBeNull().tidspunkt
                it.payload shouldBe PrisinformasjonBesluttetPayload(
                    totrinnskontrollId = behandling.id,
                    prisinformasjon = EnkeltplassPrisinformasjon.Anskaffelse(1000),
                    behandletAv = HendelseAgent.NavAnsatt(opprettetAv),
                    behandletBegrunnelse = null,
                    besluttetAv = HendelseAgent.NavAnsatt(besluttetAv),
                    besluttetBegrunnelse = null,
                )
            }
        }

        test("publiserer godkjente tilskuddsbeløp og prisbetingelser") {
            val soktInn = createRequest().copy(
                prismodell = UpsertEnkeltplass.Prismodell.TilskuddTilOpplaering(
                    tilskudd = mapOf(
                        Opplaeringtilskudd.Kode.SKOLEPENGER to 12000,
                        Opplaeringtilskudd.Kode.EKSAMENSGEBYR to 500,
                    ),
                    prisbetingelser = "Dekker skoleåret",
                ),
            )
            val behandling = behandling(opprettetAv)
            service.soktInn(soktInn, behandling).shouldBeRight()

            hendelser().single().shouldBeTypeOf<PrisinformasjonTilBehandling>().payload.prisinformasjon.shouldBe(
                EnkeltplassPrisinformasjon.Tilskudd(
                    tilskudd = mapOf(
                        Opplaeringtilskudd.Kode.SKOLEPENGER to 12000,
                        Opplaeringtilskudd.Kode.EKSAMENSGEBYR to 500,
                    ),
                    tilleggsopplysninger = "Dekker skoleåret",
                ),
            )

            service.settOkonomiGodkjent(soktInn.id, behandling.id, besluttetAv).shouldBeRight()

            hendelser().last().shouldBeTypeOf<PrisinformasjonGodkjent>().payload.prisinformasjon.shouldBe(
                EnkeltplassPrisinformasjon.Tilskudd(
                    tilskudd = mapOf(
                        Opplaeringtilskudd.Kode.SKOLEPENGER to 12000,
                        Opplaeringtilskudd.Kode.EKSAMENSGEBYR to 500,
                    ),
                    tilleggsopplysninger = "Dekker skoleåret",
                ),
            )
        }

        test("returnerer feil når behandletAv og besluttetAv er samme person") {
            val soktInn = createRequest()
            val behandling = behandling(opprettetAv)
            service.soktInn(soktInn, behandling).shouldBeRight()

            service.settOkonomiGodkjent(soktInn.id, behandling.id, opprettetAv)
                .shouldBeLeft()
                .shouldBeTypeOf<EnkeltplassBeslutningError.Valideringsfeil>()
                .errors.first().detail shouldBe "Du kan ikke beslutte noe du selv har behandlet"
        }

        test("kan sette økonomi på vent") {
            val soktInn = createRequest()
            val behandling = behandling(opprettetAv)
            service.soktInn(soktInn, behandling).shouldBeRight()

            val (_, okonomi) = service.settOkonomiPaVent(
                soktInn.id,
                behandling.id,
                besluttetAv,
                begrunnelse = "Feil",
            ).shouldBeRight()

            okonomi.shouldNotBeNull().should {
                it.status shouldBe TotrinnskontrollStatus.SATT_PA_VENT
                it.beslutning.shouldNotBeNull().utfortAv shouldBe besluttetAv
                it.beslutning.shouldNotBeNull().begrunnelse shouldBe "Feil"
            }
        }

        test("kan godkjenne enkeltplass når den er satt på vent") {
            val soktInn = createRequest()
            val behandling = behandling(opprettetAv, "Opprinnelig pris")
            service.soktInn(soktInn, behandling).shouldBeRight()
            hendelser().single().shouldBeTypeOf<PrisinformasjonTilBehandling>()

            val paVent = service.settOkonomiPaVent(
                soktInn.id,
                behandling.id,
                besluttetAv,
                begrunnelse = "Feil prisbetingelser",
            ).shouldBeRight()

            val ventendeOkonomi = paVent.okonomi.shouldNotBeNull()
            ventendeOkonomi.status shouldBe TotrinnskontrollStatus.SATT_PA_VENT
            val ventHendelse = hendelser().shouldHaveSize(2).last().shouldBeTypeOf<PrisinformasjonSattPaVent>()
            ventHendelse.tidspunkt shouldBe ventendeOkonomi.beslutning.shouldNotBeNull().tidspunkt
            ventHendelse.payload.totrinnskontrollId shouldBe behandling.id
            ventHendelse.payload.prisinformasjon shouldBe EnkeltplassPrisinformasjon.Anskaffelse(1000)
            ventHendelse.payload.behandletBegrunnelse shouldBe "Opprinnelig pris"
            ventHendelse.payload.besluttetBegrunnelse shouldBe "Feil prisbetingelser"

            val godkjent = service.settOkonomiGodkjent(soktInn.id, behandling.id, besluttetAv).shouldBeRight()

            val okonomi = godkjent.okonomi.shouldNotBeNull()
            okonomi.status shouldBe TotrinnskontrollStatus.GODKJENT
            okonomi.beslutning.shouldNotBeNull().begrunnelse.shouldBeNull()
            val publiserte = hendelser().shouldHaveSize(3)
            val godkjentHendelse = publiserte.last().shouldBeTypeOf<PrisinformasjonGodkjent>()
            godkjentHendelse.tidspunkt shouldBe okonomi.beslutning.shouldNotBeNull().tidspunkt
            godkjentHendelse.payload.totrinnskontrollId shouldBe behandling.id
            godkjentHendelse.payload.prisinformasjon shouldBe EnkeltplassPrisinformasjon.Anskaffelse(1000)
            godkjentHendelse.payload.behandletBegrunnelse shouldBe "Opprinnelig pris"
            godkjentHendelse.payload.besluttetBegrunnelse.shouldBeNull()
            publiserte.map { it.hendelseId }.distinct().shouldHaveSize(3)
        }

        test("returnerer feil når enkeltplass allerede er behandlet") {
            val soktInn = createRequest()
            val behandling = behandling(opprettetAv)
            service.soktInn(soktInn, behandling).shouldBeRight()

            service.settOkonomiGodkjent(soktInn.id, behandling.id, besluttetAv).shouldBeRight()
            val publiserte = hendelser().shouldHaveSize(2)

            service.settOkonomiGodkjent(soktInn.id, behandling.id, besluttetAv)
                .shouldBeLeft()
                .shouldBeTypeOf<EnkeltplassBeslutningError.Valideringsfeil>()
                .errors.first().detail shouldBe "Totrinnskontrollen er allerede godkjent"
            hendelser() shouldBe publiserte

            service.settOkonomiPaVent(soktInn.id, behandling.id, besluttetAv, begrunnelse = "Angret")
                .shouldBeLeft()
                .shouldBeTypeOf<EnkeltplassBeslutningError.Valideringsfeil>()
                .errors.first().detail shouldBe "Totrinnskontrollen er allerede godkjent"
            hendelser() shouldBe publiserte
        }

        test("returnerer feil når totrinnskontrollId ikke stemmer med gjeldende økonomi") {
            val soktInn = createRequest()
            service.soktInn(soktInn, behandling(opprettetAv)).shouldBeRight()
            val publiserte = hendelser().shouldHaveSize(1)

            service.settOkonomiGodkjent(soktInn.id, UUID.randomUUID(), besluttetAv)
                .shouldBeLeft()
                .shouldBeTypeOf<EnkeltplassBeslutningError.Valideringsfeil>()
                .errors.first().detail shouldBe "Grunnlaget har endret seg siden det ble hentet. Forsøk igjen."
            hendelser() shouldBe publiserte

            service.settOkonomiPaVent(soktInn.id, UUID.randomUUID(), besluttetAv, begrunnelse = "Angret")
                .shouldBeLeft()
                .shouldBeTypeOf<EnkeltplassBeslutningError.Valideringsfeil>()
                .errors.first().detail shouldBe "Grunnlaget har endret seg siden det ble hentet. Forsøk igjen."
            hendelser() shouldBe publiserte
        }
    }

    context("updateArenaData") {
        val service = createService()

        test("skriver til endringshistorikk når arena-data oppdateres") {
            val gjennomforingId = GjennomforingFixtures.EnkelAmo.id
            val arenadata = Gjennomforing.ArenaData(
                tiltaksnummer = Tiltaksnummer("2025/1"),
                ansvarligNavEnhet = "0400",
            )

            service.updateArenaData(gjennomforingId, arenadata)

            database.run {
                endringshistorikk.getEndringshistorikk(EndringshistorikkType.GJENNOMFORING, gjennomforingId)
                    .entries.shouldHaveSize(1).first().should {
                        it.operation shouldBe "Oppdatert med tiltaksnummer fra Arena"
                    }
            }
        }

        test("skriver ikke til endringshistorikk når arena-data ikke er endret") {
            val gjennomforingId = GjennomforingFixtures.EnkelAmo.id
            val arenadata = Gjennomforing.ArenaData(
                tiltaksnummer = Tiltaksnummer("2025/1"),
                ansvarligNavEnhet = "0400",
            )

            service.updateArenaData(gjennomforingId, arenadata)
            service.updateArenaData(gjennomforingId, arenadata)

            database.run {
                endringshistorikk.getEndringshistorikk(EndringshistorikkType.GJENNOMFORING, gjennomforingId)
                    .entries.shouldHaveSize(1)
            }
        }
    }

    context("updateFromDeltaker") {
        val service = createService()

        test("lagrer hash av norsk ident i fritekstsøk for aktiv deltaker") {
            val deltaker = DeltakerFixtures.createDeltaker(
                gjennomforingId = GjennomforingFixtures.EnkelAmo.id,
                status = DeltakerStatusType.DELTAR,
            )

            service.updateFromDeltaker(deltaker, norskIdent)

            database.run {
                gjennomforing.getAll(search = "12345678910").items.shouldBeEmpty()
                gjennomforing.getAll(
                    search = NorskIdentHasher.hashIfNorskIdent("12345678910"),
                ).items.shouldHaveSize(1).first().id shouldBe GjennomforingFixtures.EnkelAmo.id
            }
        }

        test("lagrer ikke norsk ident i fritekstsøk når deltaker er FEILREGISTRERT") {
            val deltaker = DeltakerFixtures.createDeltaker(
                gjennomforingId = GjennomforingFixtures.EnkelAmo.id,
                status = DeltakerStatusType.FEILREGISTRERT,
            )

            service.updateFromDeltaker(deltaker, norskIdent)

            database.run {
                gjennomforing.getAll(
                    search = NorskIdentHasher.hashIfNorskIdent("12345678910"),
                ).items.shouldBeEmpty()
            }
        }

        context("validering av én deltaker per enkeltplass") {
            test("godtar deltakeren som allerede er tilknyttet gjennomføringen") {
                val eksisterendeDeltaker = DeltakerFixtures.createDeltaker(
                    gjennomforingId = GjennomforingFixtures.EnkelAmo.id,
                )
                AdminTestDomain(
                    deltakere = listOf(eksisterendeDeltaker),
                ).let { domain -> database.run { domain.initialize() } }

                val deltaker = DeltakerFixtures.createDeltaker(
                    id = eksisterendeDeltaker.id,
                    gjennomforingId = GjennomforingFixtures.EnkelAmo.id,
                    status = DeltakerStatusType.DELTAR,
                )

                service.updateFromDeltaker(deltaker, norskIdent)
            }

            test("kaster exception når gjennomføringen allerede har en annen deltaker") {
                val annenDeltaker = DeltakerFixtures.createDeltaker(
                    gjennomforingId = GjennomforingFixtures.EnkelAmo.id,
                )
                AdminTestDomain(
                    deltakere = listOf(annenDeltaker),
                ).let { domain -> database.run { domain.initialize() } }

                val nyDeltaker = DeltakerFixtures.createDeltaker(
                    gjennomforingId = GjennomforingFixtures.EnkelAmo.id,
                    status = DeltakerStatusType.DELTAR,
                )

                shouldThrow<IllegalStateException> {
                    service.updateFromDeltaker(nyDeltaker, norskIdent)
                }.message shouldBe "Enkeltplass med id=${GjennomforingFixtures.EnkelAmo.id} har allerede en annen deltaker"
            }

            test("ignorerer annen deltaker som er FEILREGISTRERT uten å kaste exception") {
                val eksisterendeDeltaker = DeltakerFixtures.createDeltaker(
                    gjennomforingId = GjennomforingFixtures.EnkelAmo.id,
                )
                AdminTestDomain(
                    deltakere = listOf(eksisterendeDeltaker),
                ).let { domain -> database.run { domain.initialize() } }

                val feilregistrertDeltaker = DeltakerFixtures.createDeltaker(
                    gjennomforingId = GjennomforingFixtures.EnkelAmo.id,
                    status = DeltakerStatusType.FEILREGISTRERT,
                )

                val (gjennomforing) = service.updateFromDeltaker(feilregistrertDeltaker, norskIdent)

                gjennomforing.startDato shouldBe GjennomforingFixtures.EnkelAmo.startDato
                gjennomforing.sluttDato shouldBe GjennomforingFixtures.EnkelAmo.sluttDato
            }
        }

        context("når tiltakstype ikke er migrert") {
            test("oppdaterer ikke gjennomføring") {
                val deltaker = DeltakerFixtures.createDeltaker(
                    gjennomforingId = GjennomforingFixtures.EnkelAmo.id,
                    status = DeltakerStatusType.DELTAR,
                    startDato = LocalDate.of(2026, 1, 1),
                    sluttDato = LocalDate.of(2026, 6, 1),
                )

                val (gjennomforing) = service.updateFromDeltaker(deltaker, norskIdent)

                gjennomforing.startDato shouldBe GjennomforingFixtures.EnkelAmo.startDato
                gjennomforing.sluttDato shouldBe GjennomforingFixtures.EnkelAmo.sluttDato
                gjennomforing.status.type shouldBe GjennomforingFixtures.EnkelAmo.status
            }

            test("publiserer ikke til kafka") {
                val deltaker = DeltakerFixtures.createDeltaker(
                    gjennomforingId = GjennomforingFixtures.EnkelAmo.id,
                    status = DeltakerStatusType.DELTAR,
                )

                service.updateFromDeltaker(deltaker, norskIdent)

                database.run {
                    kafkaProducerRecord.getRecords(10, listOf(outboxConfig.sisteTiltaksgjennomforingerV2))
                        .shouldBeEmpty()
                }
            }
        }

        context("når tiltakstype er migrert") {
            test("setter status FEILREGISTRERT når deltaker er FEILREGISTRERT") {
                val deltaker = DeltakerFixtures.createDeltaker(
                    gjennomforingId = GjennomforingFixtures.EnkelAmo.id,
                    status = DeltakerStatusType.FEILREGISTRERT,
                )

                val (gjennomforing) = createService(migrert).updateFromDeltaker(deltaker, norskIdent)

                gjennomforing.status shouldBe GjennomforingEnkeltplassStatus.Feilregistrert
            }

            test("setter status FULLFORT når deltaker er FULLFORT") {
                val deltaker = DeltakerFixtures.createDeltaker(
                    gjennomforingId = GjennomforingFixtures.EnkelAmo.id,
                    status = DeltakerStatusType.FULLFORT,
                )

                val (gjennomforing) = createService(migrert).updateFromDeltaker(deltaker, norskIdent)

                gjennomforing.status shouldBe GjennomforingEnkeltplassStatus.Fullfort
            }

            test("bruker deltakelsesprosent fra siste deltakelsesmengde") {
                val deltaker = DeltakerFixtures.createDeltakerMedDeltakelsesmengder(
                    gjennomforingId = GjennomforingFixtures.EnkelAmo.id,
                    status = DeltakerStatusType.DELTAR,
                    deltakelsesmengder = listOf(
                        Deltakelsesmengde(LocalDate.of(2025, 1, 1), 50f, null, Instant.now()),
                        Deltakelsesmengde(LocalDate.of(2025, 3, 1), 75f, null, Instant.now()),
                    ),
                )

                val (gjennomforing) = createService(migrert).updateFromDeltaker(deltaker, norskIdent)

                gjennomforing.deltidsprosent shouldBe 75.0
            }

            test("bruker 100 prosent som standardverdi når deltaker ikke har deltakelsesmengder") {
                val deltaker = DeltakerFixtures.createDeltaker(
                    gjennomforingId = GjennomforingFixtures.EnkelAmo.id,
                    status = DeltakerStatusType.DELTAR,
                )

                val (gjennomforing) = createService(migrert).updateFromDeltaker(deltaker, norskIdent)

                gjennomforing.deltidsprosent shouldBe 100.0
            }

            context("endringslogg fra deltakelse") {
                test("skriver endringslogg for kun periode") {
                    val deltaker = DeltakerFixtures.createDeltaker(
                        gjennomforingId = GjennomforingFixtures.EnkelAmo.id,
                        status = DeltakerStatusType.DELTAR,
                        startDato = LocalDate.of(2025, 2, 1),
                        sluttDato = LocalDate.of(2025, 11, 30),
                    )

                    createService(migrert).updateFromDeltaker(deltaker, norskIdent)

                    assertSisteEndringsloggOperation(
                        GjennomforingFixtures.EnkelAmo.id,
                        "Periode er oppdatert på deltakelsen",
                    )
                }

                test("skriver endringslogg for kun status") {
                    val deltaker = DeltakerFixtures.createDeltaker(
                        gjennomforingId = GjennomforingFixtures.EnkelAmo.id,
                        status = DeltakerStatusType.FULLFORT,
                        startDato = GjennomforingFixtures.EnkelAmo.startDato,
                        sluttDato = GjennomforingFixtures.EnkelAmo.sluttDato,
                    )

                    createService(migrert).updateFromDeltaker(deltaker, norskIdent)

                    assertSisteEndringsloggOperation(
                        GjennomforingFixtures.EnkelAmo.id,
                        "Status er oppdatert på deltakelsen",
                    )
                }

                test("skriver endringslogg for kun deltidsprosent") {
                    val deltaker = DeltakerFixtures.createDeltakerMedDeltakelsesmengder(
                        gjennomforingId = GjennomforingFixtures.EnkelAmo.id,
                        status = DeltakerStatusType.DELTAR,
                        startDato = GjennomforingFixtures.EnkelAmo.startDato!!,
                        sluttDato = GjennomforingFixtures.EnkelAmo.sluttDato,
                        deltakelsesprosent = 75.0,
                    )

                    createService(migrert).updateFromDeltaker(deltaker, norskIdent)

                    assertSisteEndringsloggOperation(
                        GjennomforingFixtures.EnkelAmo.id,
                        "Deltidsprosent er oppdatert på deltakelsen",
                    )
                }

                test("skriver endringslogg for periode og status") {
                    val deltaker = DeltakerFixtures.createDeltaker(
                        gjennomforingId = GjennomforingFixtures.EnkelAmo.id,
                        status = DeltakerStatusType.FULLFORT,
                        startDato = LocalDate.of(2025, 2, 1),
                        sluttDato = LocalDate.of(2025, 11, 30),
                    )

                    createService(migrert).updateFromDeltaker(deltaker, norskIdent)

                    assertSisteEndringsloggOperation(
                        GjennomforingFixtures.EnkelAmo.id,
                        "Periode og status er oppdatert på deltakelsen",
                    )
                }

                test("skriver endringslogg for periode og deltidsprosent") {
                    val deltaker = DeltakerFixtures.createDeltakerMedDeltakelsesmengder(
                        gjennomforingId = GjennomforingFixtures.EnkelAmo.id,
                        status = DeltakerStatusType.DELTAR,
                        startDato = LocalDate.of(2025, 2, 1),
                        sluttDato = LocalDate.of(2025, 11, 30),
                        deltakelsesprosent = 75.0,
                    )

                    createService(migrert).updateFromDeltaker(deltaker, norskIdent)

                    assertSisteEndringsloggOperation(
                        GjennomforingFixtures.EnkelAmo.id,
                        "Periode og deltidsprosent er oppdatert på deltakelsen",
                    )
                }

                test("skriver endringslogg for status og deltidsprosent") {
                    val deltaker = DeltakerFixtures.createDeltakerMedDeltakelsesmengder(
                        gjennomforingId = GjennomforingFixtures.EnkelAmo.id,
                        status = DeltakerStatusType.FULLFORT,
                        startDato = GjennomforingFixtures.EnkelAmo.startDato!!,
                        sluttDato = GjennomforingFixtures.EnkelAmo.sluttDato,
                        deltakelsesprosent = 75.0,
                    )

                    createService(migrert).updateFromDeltaker(deltaker, norskIdent)

                    assertSisteEndringsloggOperation(
                        GjennomforingFixtures.EnkelAmo.id,
                        "Status og deltidsprosent er oppdatert på deltakelsen",
                    )
                }

                test("skriver endringslogg for periode, status og deltidsprosent") {
                    val deltaker = DeltakerFixtures.createDeltakerMedDeltakelsesmengder(
                        gjennomforingId = GjennomforingFixtures.EnkelAmo.id,
                        status = DeltakerStatusType.FULLFORT,
                        startDato = LocalDate.of(2025, 2, 1),
                        sluttDato = LocalDate.of(2025, 11, 30),
                        deltakelsesprosent = 75.0,
                    )

                    createService(migrert).updateFromDeltaker(deltaker, norskIdent)

                    assertSisteEndringsloggOperation(
                        GjennomforingFixtures.EnkelAmo.id,
                        "Periode, status og deltidsprosent er oppdatert på deltakelsen",
                    )
                }
            }

            test("persisterer oppdatert gjennomføring i databasen og publiserer til kafka") {
                val startDato = LocalDate.of(2025, 3, 1)
                val sluttDato = LocalDate.of(2025, 6, 1)

                val deltaker = DeltakerFixtures.createDeltaker(
                    gjennomforingId = GjennomforingFixtures.EnkelAmo.id,
                    status = DeltakerStatusType.DELTAR,
                    startDato = startDato,
                    sluttDato = sluttDato,
                )

                val (gjennomforing) = createService(migrert).updateFromDeltaker(deltaker, norskIdent)

                gjennomforing.startDato shouldBe startDato
                gjennomforing.sluttDato shouldBe sluttDato
                gjennomforing.status shouldBe GjennomforingEnkeltplassStatus.Deltar

                database.run {
                    kafkaProducerRecord.getRecords(10, listOf(outboxConfig.sisteTiltaksgjennomforingerV2))
                        .shouldHaveSize(1).first().key.decodeToString()
                        .shouldBe(GjennomforingFixtures.EnkelAmo.id.toString())
                }
            }

            test("publiserer ikke gjennomføring til kafka hvis deltaker er uendret") {
                val deltaker = DeltakerFixtures.createDeltaker(
                    gjennomforingId = GjennomforingFixtures.EnkelAmo.id,
                    status = DeltakerStatusType.DELTAR,
                )

                val service = createService(migrert)

                service.updateFromDeltaker(deltaker, norskIdent)

                database.run {
                    kafkaProducerRecord.getRecords(10, listOf(outboxConfig.sisteTiltaksgjennomforingerV2))
                        .shouldHaveSize(1).first().key.decodeToString()
                        .shouldBe(GjennomforingFixtures.EnkelAmo.id.toString())
                }

                service.updateFromDeltaker(deltaker, norskIdent)

                database.run {
                    kafkaProducerRecord.getRecords(10, listOf(outboxConfig.sisteTiltaksgjennomforingerV2))
                        .shouldHaveSize(1)
                }
            }
        }

        context("endrePrisinformasjon") {
            val service = createService()

            test("ugyldig prisinformasjon endrer ikke pris eller økonomi på en vanlig enkeltplass") {
                val soktInn = createRequest()
                val enkeltplass = service.soktInn(soktInn, behandling(opprettetAv)).shouldBeRight()
                val prisBehandling = behandling(opprettetAv)

                service.endrePrisinformasjon(
                    soktInn.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(0),
                    prisBehandling,
                ).shouldBeLeft() shouldBe listOf(FieldError("/totalbelop", "Totalbeløp må være større enn 0"))

                service.get(soktInn.id) shouldBe enkeltplass
            }

            test("returnerer gammel okonomi og oppretter ny TIL_BEHANDLING når gammel økonomi er TIL_BEHANDLING") {
                val soktInn = createRequest()
                val forsteBehandling = behandling(opprettetAv, "Opprinnelig pris")
                service.soktInn(soktInn, forsteBehandling).shouldBeRight()

                val innsendt = hendelser().single().shouldBeTypeOf<PrisinformasjonTilBehandling>()
                innsendt.payload.totrinnskontrollId shouldBe forsteBehandling.id
                innsendt.payload.prisinformasjon shouldBe EnkeltplassPrisinformasjon.Anskaffelse(1000)

                val andreBehandling = behandling(besluttetAv, "Korrigert pris")
                val endret = service.endrePrisinformasjon(
                    soktInn.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(5000),
                    andreBehandling,
                ).shouldBeRight()

                val okonomi = endret.okonomi.shouldNotBeNull()
                okonomi.id shouldBe andreBehandling.id
                okonomi.status shouldBe TotrinnskontrollStatus.TIL_BEHANDLING
                endret.gjennomforing.prismodell.shouldBeTypeOf<Prismodell.AnskaffetEnkeltplass>().totalbelop shouldBe 5000.NOK

                val publiserte = hendelser().shouldHaveSize(3)
                val returnert = publiserte[1].shouldBeTypeOf<PrisinformasjonReturnert>()
                returnert.gjennomforingId shouldBe soktInn.id
                returnert.payload.totrinnskontrollId shouldBe forsteBehandling.id
                returnert.payload.prisinformasjon shouldBe EnkeltplassPrisinformasjon.Anskaffelse(1000)

                val tilBehandling = publiserte[2].shouldBeTypeOf<PrisinformasjonTilBehandling>()
                tilBehandling.gjennomforingId shouldBe soktInn.id
                tilBehandling.payload.totrinnskontrollId shouldBe andreBehandling.id
                tilBehandling.payload.prisinformasjon shouldBe EnkeltplassPrisinformasjon.Anskaffelse(5000)
            }

            test("bare siste økonomiforslag kan godkjennes etter prisendring") {
                val soktInn = createRequest()
                val forsteBehandling = behandling(opprettetAv)
                service.soktInn(soktInn, forsteBehandling).shouldBeRight()

                val andreBehandling = behandling(besluttetAv)
                service.endrePrisinformasjon(
                    soktInn.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(5000),
                    andreBehandling,
                ).shouldBeRight()
                val publiserte = hendelser().shouldHaveSize(3)

                service.settOkonomiGodkjent(soktInn.id, forsteBehandling.id, besluttetAv)
                    .shouldBeLeft().shouldBeTypeOf<EnkeltplassBeslutningError.Valideringsfeil>()

                hendelser() shouldBe publiserte
                service.get(soktInn.id).shouldNotBeNull().okonomi.shouldNotBeNull().should {
                    it.id shouldBe andreBehandling.id
                    it.status shouldBe TotrinnskontrollStatus.TIL_BEHANDLING
                }

                service.settOkonomiGodkjent(soktInn.id, andreBehandling.id, opprettetAv).shouldBeRight()
                hendelser().shouldHaveSize(4).last().shouldBeTypeOf<PrisinformasjonGodkjent>().payload.should {
                    it.totrinnskontrollId shouldBe andreBehandling.id
                    it.prisinformasjon shouldBe EnkeltplassPrisinformasjon.Anskaffelse(5000)
                }
            }

            test("returnerer gammel okonomi og oppretter ny TIL_BEHANDLING når gammel økonomi er SATT_PA_VENT") {
                val soktInn = createRequest()

                val forsteBehandling = behandling(opprettetAv)
                service.soktInn(soktInn, forsteBehandling).shouldBeRight()

                service.settOkonomiPaVent(
                    soktInn.id,
                    forsteBehandling.id,
                    besluttetAv,
                    "Trenger mer info",
                ).shouldBeRight().should { enkeltplass ->
                    enkeltplass.okonomi.shouldNotBeNull().should {
                        it.id shouldBe forsteBehandling.id
                        it.status shouldBe TotrinnskontrollStatus.SATT_PA_VENT
                    }
                }

                val andreBehandling = behandling(opprettetAv)
                service.endrePrisinformasjon(
                    soktInn.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(5000),
                    andreBehandling,
                ).shouldBeRight().should { enkeltplass ->
                    enkeltplass.gjennomforing.prismodell.shouldBeTypeOf<Prismodell.AnskaffetEnkeltplass>().totalbelop shouldBe 5000.NOK
                    enkeltplass.okonomi.shouldNotBeNull().should {
                        it.id shouldBe andreBehandling.id
                        it.status shouldBe TotrinnskontrollStatus.TIL_BEHANDLING
                        it.behandling.utfortAv shouldBe opprettetAv
                    }
                }

                database.run {
                    totrinnskontroll.getById(forsteBehandling.id).status shouldBe TotrinnskontrollStatus.RETURNERT
                    enkeltplassPrisendring.getByGjennomforingId(soktInn.id).shouldBeNull()
                }
            }

            test("returnerer ny okonomi TIL_BEHANDLING ved påfølgende endrePrisinformasjon") {
                val soktInn = createRequest()
                service.soktInn(soktInn, behandling(opprettetAv)).shouldBeRight()

                val andreBehandling = behandling(opprettetAv)
                service.endrePrisinformasjon(
                    soktInn.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(5000),
                    andreBehandling,
                ).shouldBeRight()

                val tredjeBehandling = behandling(opprettetAv)
                service.endrePrisinformasjon(
                    soktInn.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(6000),
                    tredjeBehandling,
                ).shouldBeRight().should { enkeltplass ->
                    enkeltplass.gjennomforing.prismodell.shouldBeTypeOf<Prismodell.AnskaffetEnkeltplass>().totalbelop shouldBe 6000.NOK
                    enkeltplass.okonomi.shouldNotBeNull().should {
                        it.id shouldBe tredjeBehandling.id
                        it.status shouldBe TotrinnskontrollStatus.TIL_BEHANDLING
                    }
                }

                database.run {
                    totrinnskontroll.getById(andreBehandling.id).status shouldBe TotrinnskontrollStatus.RETURNERT
                }
            }

            test("er idempotent og ignorerer kall med samme behandling.id") {
                val soktInn = createRequest()
                service.soktInn(soktInn, behandling(opprettetAv)).shouldBeRight()

                val behandling = behandling(opprettetAv)
                service.endrePrisinformasjon(
                    soktInn.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(5000),
                    behandling,
                ).shouldBeRight().should { enkeltplass ->
                    enkeltplass.gjennomforing.prismodell.shouldBeTypeOf<Prismodell.AnskaffetEnkeltplass>().totalbelop shouldBe 5000.NOK
                }
                val publiserte = hendelser().shouldHaveSize(3)
                publiserte.last().shouldBeTypeOf<PrisinformasjonTilBehandling>()

                service.endrePrisinformasjon(
                    soktInn.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(9999),
                    behandling,
                ).shouldBeRight().should { enkeltplass ->
                    enkeltplass.gjennomforing.prismodell.shouldBeTypeOf<Prismodell.AnskaffetEnkeltplass>().totalbelop shouldBe 5000.NOK
                }
                hendelser() shouldBe publiserte
            }

            test("oppretter prisendring når økonomi er GODKJENT") {
                val soktInn = createRequest()
                val opprettelse = behandling(opprettetAv)
                service.soktInn(soktInn, opprettelse).shouldBeRight()

                service.settOkonomiGodkjent(soktInn.id, opprettelse.id, besluttetAv).shouldBeRight()
                hendelser().shouldHaveSize(2).last().shouldBeTypeOf<PrisinformasjonGodkjent>().payload.should {
                    it.totrinnskontrollId shouldBe opprettelse.id
                    it.prisinformasjon shouldBe EnkeltplassPrisinformasjon.Anskaffelse(1000)
                }

                val prisendring = behandling(opprettetAv)
                service.endrePrisinformasjon(
                    soktInn.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(3000),
                    prisendring,
                ).shouldBeRight()
                hendelser().shouldHaveSize(3).last().shouldBeTypeOf<PrisinformasjonTilBehandling>()
                    .payload.should {
                        it.totrinnskontrollId shouldBe prisendring.id
                        it.prisinformasjon shouldBe EnkeltplassPrisinformasjon.Anskaffelse(3000)
                    }
                hendelser().filterIsInstance<PrisinformasjonGodkjent>().single()
                    .payload.prisinformasjon shouldBe EnkeltplassPrisinformasjon.Anskaffelse(1000)

                service.get(soktInn.id).shouldNotBeNull().should {
                    it.gjennomforing.prismodell.shouldBeTypeOf<Prismodell.AnskaffetEnkeltplass>().totalbelop shouldBe 1000.NOK
                    it.okonomi.shouldNotBeNull().status shouldBe TotrinnskontrollStatus.GODKJENT
                    it.prisendring.shouldNotBeNull().should { pending ->
                        pending.totrinnskontroll.id shouldBe prisendring.id
                        pending.totrinnskontroll.status shouldBe TotrinnskontrollStatus.TIL_BEHANDLING
                        pending.prismodell.shouldBeTypeOf<Prismodell.AnskaffetEnkeltplass>().totalbelop shouldBe 3000.NOK
                    }
                }

                database.run {
                    enkeltplassPrisendring.getByGjennomforingId(soktInn.id).shouldNotBeNull()
                }
            }

            test("returnerer prisendring med endret prismodelltype når økonomi er GODKJENT") {
                val soktInn = createRequest()
                val opprettelse = behandling(opprettetAv)
                service.soktInn(soktInn, opprettelse).shouldBeRight()
                service.settOkonomiGodkjent(soktInn.id, opprettelse.id, besluttetAv).shouldBeRight()

                val prisendring = behandling(opprettetAv, "Endret finansiering")
                service.endrePrisinformasjon(
                    soktInn.id,
                    UpsertEnkeltplass.Prismodell.IngenKostnader("Ingen kostnader"),
                    prisendring,
                ).shouldBeRight().should { enkeltplass ->
                    enkeltplass.prisendring.shouldBeNull()

                    enkeltplass.gjennomforing.prismodell
                        .shouldBeTypeOf<Prismodell.AnskaffetEnkeltplass>().totalbelop shouldBe 1000.NOK
                }
                val publiserte = hendelser().shouldHaveSize(3)
                publiserte.last().shouldBeTypeOf<PrisinformasjonReturnert>()
                    .payload shouldBe PrisinformasjonBesluttetPayload(
                    prisendring.id,
                    EnkeltplassPrisinformasjon.IngenKostnader("Ingen kostnader"),
                    HendelseAgent.NavAnsatt(opprettetAv),
                    "Endret finansiering",
                    HendelseAgent.System("Tiltaksadministrasjon"),
                    "Kan ikke endre prismodelltype etter at økonomien er godkjent",
                )

                service.endrePrisinformasjon(
                    soktInn.id,
                    UpsertEnkeltplass.Prismodell.IngenKostnader("Ingen kostnader"),
                    prisendring,
                ).shouldBeRight()
                hendelser() shouldBe publiserte

                database.run {
                    totrinnskontroll.getById(prisendring.id).should {
                        it.status shouldBe TotrinnskontrollStatus.RETURNERT
                        it.beslutning?.utfortAv shouldBe Tiltaksadministrasjon
                        it.beslutning?.begrunnelse shouldBe "Kan ikke endre prismodelltype etter at økonomien er godkjent"
                    }
                }
            }

            test("avviser eksisterende prisendring ved ny prisendring mens økonomi er GODKJENT") {
                val soktInn = createRequest()
                val opprettelse = behandling(opprettetAv)
                service.soktInn(soktInn, opprettelse).shouldBeRight()
                val godkjent = service.settOkonomiGodkjent(soktInn.id, opprettelse.id, besluttetAv).shouldBeRight()

                val forsteBehandling = behandling(opprettetAv, "Første pris")
                service.endrePrisinformasjon(
                    soktInn.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(3000),
                    forsteBehandling,
                ).shouldBeRight()

                val innsendt = hendelser().shouldHaveSize(3).last().shouldBeTypeOf<PrisinformasjonTilBehandling>()
                innsendt.payload.totrinnskontrollId shouldBe forsteBehandling.id
                innsendt.payload.prisinformasjon shouldBe EnkeltplassPrisinformasjon.Anskaffelse(3000)

                val andreBehandling = behandling(besluttetAv, "Korrigert pris")
                val oppdatert = service.endrePrisinformasjon(
                    soktInn.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(4000),
                    andreBehandling,
                ).shouldBeRight()

                oppdatert.okonomi shouldBe godkjent.okonomi
                oppdatert.gjennomforing.prismodell.shouldBeTypeOf<Prismodell.AnskaffetEnkeltplass>().totalbelop shouldBe 1000.NOK
                val ventende = oppdatert.prisendring.shouldNotBeNull()
                ventende.totrinnskontroll.id shouldBe andreBehandling.id
                ventende.totrinnskontroll.status shouldBe TotrinnskontrollStatus.TIL_BEHANDLING
                ventende.prismodell.shouldBeTypeOf<Prismodell.AnskaffetEnkeltplass>().totalbelop shouldBe 4000.NOK

                val publiserte = hendelser().shouldHaveSize(5)
                val returnert = publiserte[3].shouldBeTypeOf<PrisinformasjonReturnert>()
                returnert.payload.totrinnskontrollId shouldBe forsteBehandling.id
                returnert.payload.prisinformasjon shouldBe EnkeltplassPrisinformasjon.Anskaffelse(3000)
                returnert.payload.besluttetAv shouldBe HendelseAgent.System("Tiltaksadministrasjon")

                val tilBehandling = publiserte[4].shouldBeTypeOf<PrisinformasjonTilBehandling>()
                tilBehandling.payload.totrinnskontrollId shouldBe andreBehandling.id
                tilBehandling.payload.prisinformasjon shouldBe EnkeltplassPrisinformasjon.Anskaffelse(4000)
            }

            test("oppretter ny økonomi til godkjenning etter tilbakekalling av første prisinformasjon") {
                val soktInn = createRequest()
                val forsteBehandling = behandling(opprettetAv)
                service.soktInn(soktInn, forsteBehandling).shouldBeRight()

                val tilbakekalt = service.tilbakekallPrisinformasjon(soktInn.id, forsteBehandling).shouldBeRight()
                tilbakekalt.gjennomforing.prismodell
                    .shouldBeTypeOf<Prismodell.AnskaffetEnkeltplass>().totalbelop shouldBe 1000.NOK
                tilbakekalt.okonomi.shouldNotBeNull().status shouldBe TotrinnskontrollStatus.RETURNERT

                val nyBehandling = behandling(opprettetAv, "Oppdatert prisinformasjon")
                val oppdatert = service.endrePrisinformasjon(
                    soktInn.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(5000),
                    nyBehandling,
                ).shouldBeRight()

                oppdatert.gjennomforing.prismodell
                    .shouldBeTypeOf<Prismodell.AnskaffetEnkeltplass>().totalbelop shouldBe 5000.NOK
                oppdatert.okonomi.shouldNotBeNull().should {
                    it.id shouldBe nyBehandling.id
                    it.type shouldBe TotrinnskontrollType.ENKELTPLASS_OKONOMI
                    it.status shouldBe TotrinnskontrollStatus.TIL_BEHANDLING
                    it.behandling.utfortAv shouldBe opprettetAv
                    it.behandling.begrunnelse shouldBe "Oppdatert prisinformasjon"
                    it.beslutning.shouldBeNull()
                }
                oppdatert.prisendring.shouldBeNull()
            }

            test("feiler dersom enkeltplass ikke er søkt inn") {
                val utkast = createRequest()
                service.opprettUtkast(utkast, opprettetAv).shouldBeRight()

                service.endrePrisinformasjon(
                    utkast.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(5000),
                    behandling(opprettetAv),
                ) shouldBeLeft listOf(FieldError.of("Kan ikke endre prismodell før deltaker er søkt inn"))
            }

            test("oppretter prisendring med status TIL_BEHANDLING når økonomi er GODKJENT") {
                val soktInn = createRequest()
                val opprettelse = behandling(opprettetAv)
                service.soktInn(soktInn, opprettelse).shouldBeRight()

                service.settOkonomiGodkjent(soktInn.id, opprettelse.id, besluttetAv).shouldBeRight()

                val behandling = behandling(opprettetAv)
                service.endrePrisinformasjon(
                    soktInn.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(3000),
                    behandling,
                ).shouldBeRight()

                database.run {
                    totrinnskontroll.getById(behandling.id).should {
                        it.entityId shouldBe soktInn.id
                        it.type shouldBe TotrinnskontrollType.ENKELTPLASS_PRISENDRING
                        it.status shouldBe TotrinnskontrollStatus.TIL_BEHANDLING
                        it.behandling.utfortAv shouldBe opprettetAv
                    }
                }
            }

            test("setter begrunnelse på prisendringens behandling når økonomi er GODKJENT") {
                val soktInn = createRequest()
                val opprettelse = behandling(opprettetAv)
                service.soktInn(soktInn, opprettelse).shouldBeRight()

                service.settOkonomiGodkjent(soktInn.id, opprettelse.id, besluttetAv).shouldBeRight()

                val behandling = behandling(opprettetAv, begrunnelse = "Ny pris avtalt med arrangør")
                val enkeltplass = service.endrePrisinformasjon(
                    soktInn.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(3000),
                    behandling,
                ).shouldBeRight()

                enkeltplass.prisendring.shouldNotBeNull().totrinnskontroll.behandling.begrunnelse shouldBe "Ny pris avtalt med arrangør"
            }

            test("setter eksisterende prisendring til RETURNERT ved ny prisendring når økonomi er GODKJENT") {
                val soktInn = createRequest()
                val opprettelse = behandling(opprettetAv)
                service.soktInn(soktInn, opprettelse).shouldBeRight()

                service.settOkonomiGodkjent(soktInn.id, opprettelse.id, besluttetAv).shouldBeRight()

                val forsteBehandling = behandling(opprettetAv)
                service.endrePrisinformasjon(
                    soktInn.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(3000),
                    forsteBehandling,
                ).shouldBeRight()

                val andreBehandling = behandling(opprettetAv)
                service.endrePrisinformasjon(
                    soktInn.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(4000),
                    andreBehandling,
                ).shouldBeRight()

                database.run {
                    totrinnskontroll.getById(forsteBehandling.id).should {
                        it.status shouldBe TotrinnskontrollStatus.RETURNERT
                    }
                    totrinnskontroll.getById(andreBehandling.id).should {
                        it.status shouldBe TotrinnskontrollStatus.TIL_BEHANDLING
                    }
                }
            }

            test("setter eksisterende prisendring som er SATT_PA_VENT til RETURNERT ved ny prisendring når økonomi er GODKJENT") {
                val soktInn = createRequest()
                val opprettelse = behandling(opprettetAv)
                service.soktInn(soktInn, opprettelse).shouldBeRight()

                service.settOkonomiGodkjent(soktInn.id, opprettelse.id, besluttetAv).shouldBeRight()

                val forsteBehandling = behandling(opprettetAv)
                service.endrePrisinformasjon(
                    soktInn.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(3000),
                    forsteBehandling,
                ).shouldBeRight()

                service.settOkonomiPaVent(soktInn.id, forsteBehandling.id, besluttetAv, "Trenger mer info")
                    .shouldBeRight()

                val andreBehandling = behandling(opprettetAv)
                service.endrePrisinformasjon(
                    soktInn.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(4000),
                    andreBehandling,
                ).shouldBeRight()

                database.run {
                    totrinnskontroll.getById(forsteBehandling.id).should {
                        it.status shouldBe TotrinnskontrollStatus.RETURNERT
                    }
                    totrinnskontroll.getById(andreBehandling.id).should {
                        it.status shouldBe TotrinnskontrollStatus.TIL_BEHANDLING
                    }
                }
            }
        }

        context("tilbakekallPrisinformasjon") {
            val service = createService()

            test("setter status RETURNERT når økonomi er TIL_BEHANDLING") {
                val soktInn = createRequest()
                val forsteBehandling = behandling(opprettetAv, "Opprinnelig pris")
                service.soktInn(soktInn, forsteBehandling).shouldBeRight()
                hendelser().single().shouldBeTypeOf<PrisinformasjonTilBehandling>()

                service.tilbakekallPrisinformasjon(soktInn.id, forsteBehandling).shouldBeRight().should {
                    it.okonomi?.status shouldBe TotrinnskontrollStatus.RETURNERT
                    it.gjennomforing.prismodell.shouldBeTypeOf<Prismodell.AnskaffetEnkeltplass>().totalbelop shouldBe 1000.NOK
                }
                hendelser().shouldHaveSize(2).last().shouldBeTypeOf<PrisinformasjonReturnert>()
                    .payload shouldBe PrisinformasjonBesluttetPayload(
                    forsteBehandling.id,
                    EnkeltplassPrisinformasjon.Anskaffelse(1000),
                    HendelseAgent.NavAnsatt(opprettetAv),
                    "Opprinnelig pris",
                    HendelseAgent.NavAnsatt(opprettetAv),
                    null,
                )
            }

            test("setter status RETURNERT når økonomi er SATT_PA_VENT") {
                val soktInn = createRequest()
                val forsteBehandling = behandling(opprettetAv)
                service.soktInn(soktInn, forsteBehandling).shouldBeRight()
                service.settOkonomiPaVent(soktInn.id, forsteBehandling.id, besluttetAv, "Trenger mer info")
                    .shouldBeRight()

                service.tilbakekallPrisinformasjon(soktInn.id, forsteBehandling).shouldBeRight().should {
                    it.okonomi?.status shouldBe TotrinnskontrollStatus.RETURNERT
                }
            }

            test("setter status RETURNERT og rydder opp ventende prisendring når økonomi allerede er GODKJENT") {
                val soktInn = createRequest()
                val opprettelse = behandling(opprettetAv)
                service.soktInn(soktInn, opprettelse).shouldBeRight()

                service.settOkonomiGodkjent(soktInn.id, opprettelse.id, besluttetAv).shouldBeRight()

                val prisendringBehandling = behandling(opprettetAv, "Ny pris")
                service.endrePrisinformasjon(
                    soktInn.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(3000),
                    prisendringBehandling,
                ).shouldBeRight()
                hendelser().shouldHaveSize(3).last().shouldBeTypeOf<PrisinformasjonTilBehandling>()
                    .payload.totrinnskontrollId shouldBe prisendringBehandling.id

                service.tilbakekallPrisinformasjon(soktInn.id, prisendringBehandling).shouldBeRight().should {
                    it.gjennomforing.prismodell.shouldBeTypeOf<Prismodell.AnskaffetEnkeltplass>().totalbelop shouldBe 1000.NOK
                }
                hendelser().shouldHaveSize(4).last().shouldBeTypeOf<PrisinformasjonReturnert>()
                    .payload shouldBe PrisinformasjonBesluttetPayload(
                    prisendringBehandling.id,
                    EnkeltplassPrisinformasjon.Anskaffelse(3000),
                    HendelseAgent.NavAnsatt(opprettetAv),
                    "Ny pris",
                    HendelseAgent.NavAnsatt(opprettetAv),
                    null,
                )

                database.run {
                    enkeltplassPrisendring.getByGjennomforingId(soktInn.id).shouldBeNull()
                    totrinnskontroll.getById(prisendringBehandling.id).status shouldBe TotrinnskontrollStatus.RETURNERT
                }
            }

            test("returnerer feil når totrinnskontroll allerede er GODKJENT") {
                val soktInn = createRequest()
                val forsteBehandling = behandling(opprettetAv)
                service.soktInn(soktInn, forsteBehandling).shouldBeRight()
                service.settOkonomiGodkjent(soktInn.id, forsteBehandling.id, besluttetAv).shouldBeRight()

                service.tilbakekallPrisinformasjon(soktInn.id, forsteBehandling).shouldBeLeft(
                    TotrinnskontrollError.AlleredeBesluttet(TotrinnskontrollStatus.GODKJENT),
                )
            }

            test("returnerer feil når totrinnskontroll allerede er RETURNERT") {
                val soktInn = createRequest()
                val forsteBehandling = behandling(opprettetAv)
                service.soktInn(soktInn, forsteBehandling).shouldBeRight()

                service.tilbakekallPrisinformasjon(soktInn.id, forsteBehandling).shouldBeRight()
                val publiserte = hendelser().shouldHaveSize(2)
                publiserte.last().shouldBeTypeOf<PrisinformasjonReturnert>()
                service.tilbakekallPrisinformasjon(soktInn.id, forsteBehandling).shouldBeLeft(
                    TotrinnskontrollError.AlleredeBesluttet(TotrinnskontrollStatus.RETURNERT),
                )
                hendelser() shouldBe publiserte
            }

            test("gjør ingenting når totrinnskontroll-id er ukjent") {
                val soktInn = createRequest()
                service.soktInn(soktInn, behandling(opprettetAv)).shouldBeRight()

                service.tilbakekallPrisinformasjon(soktInn.id, behandling(opprettetAv)).shouldBeRight().should {
                    it.okonomi?.status shouldBe TotrinnskontrollStatus.TIL_BEHANDLING
                }
            }
        }

        context("behandling av prisendring for enkeltplasser") {
            val service = createService()

            test("nekter godkjenning og venting av prisendring uten tilgang til ansvarlig enhet") {
                val soktInn = createRequest()
                val opprettelse = behandling(opprettetAv)
                service.soktInn(soktInn, opprettelse).shouldBeRight()
                service.settOkonomiGodkjent(soktInn.id, opprettelse.id, besluttetAv).shouldBeRight()

                val prisendring = behandling(opprettetAv)
                service.endrePrisinformasjon(
                    soktInn.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(5000),
                    prisendring,
                ).shouldBeRight()
                val publiserte = hendelser()

                service.settOkonomiGodkjent(soktInn.id, prisendring.id, feilEnhet.navIdent)
                    .shouldBeLeft()
                    .shouldBeTypeOf<EnkeltplassBeslutningError.ManglerTilgang>()
                hendelser() shouldBe publiserte
                service.settOkonomiPaVent(soktInn.id, prisendring.id, feilEnhet.navIdent, "Feil")
                    .shouldBeLeft()
                    .shouldBeTypeOf<EnkeltplassBeslutningError.ManglerTilgang>()
                hendelser() shouldBe publiserte
                service.get(soktInn.id).shouldNotBeNull().prisendring.shouldNotBeNull()
                    .totrinnskontroll.status shouldBe TotrinnskontrollStatus.TIL_BEHANDLING
            }

            test("settOkonomiGodkjent godkjenner prisendring og oppdaterer prismodell") {
                val soktInn = createRequest()
                val opprettelse = behandling(opprettetAv)
                service.soktInn(soktInn, opprettelse).shouldBeRight()
                val opprinnelig = service.settOkonomiGodkjent(soktInn.id, opprettelse.id, besluttetAv).shouldBeRight()

                val prisendring = behandling(opprettetAv, "Ny pris")
                val foreslatt = service.endrePrisinformasjon(
                    soktInn.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(5000),
                    prisendring,
                ).shouldBeRight()

                foreslatt.gjennomforing.prismodell.shouldBeTypeOf<Prismodell.AnskaffetEnkeltplass>().totalbelop shouldBe 1000.NOK
                val tilBehandling = hendelser().shouldHaveSize(3).last().shouldBeTypeOf<PrisinformasjonTilBehandling>()
                tilBehandling.payload.totrinnskontrollId shouldBe prisendring.id
                tilBehandling.payload.prisinformasjon shouldBe EnkeltplassPrisinformasjon.Anskaffelse(5000)
                database.run {
                    kafkaProducerRecord.getRecords(100, listOf(outboxConfig.sisteTiltaksgjennomforingerV2))
                        .shouldHaveSize(1)
                }

                service.settOkonomiGodkjent(soktInn.id, prisendring.id, besluttetAv).shouldBeRight()

                val lagret = service.get(soktInn.id).shouldNotBeNull()
                lagret.gjennomforing.prismodell.shouldBeTypeOf<Prismodell.AnskaffetEnkeltplass>().totalbelop shouldBe 5000.NOK
                lagret.okonomi shouldBe opprinnelig.okonomi
                lagret.prisendring.shouldBeNull()
                val godkjentHendelse = hendelser().shouldHaveSize(4).last().shouldBeTypeOf<PrisinformasjonGodkjent>()
                godkjentHendelse.payload.totrinnskontrollId shouldBe prisendring.id
                godkjentHendelse.payload.prisinformasjon shouldBe EnkeltplassPrisinformasjon.Anskaffelse(5000)
                database.run {
                    kafkaProducerRecord.getRecords(100, listOf(outboxConfig.sisteTiltaksgjennomforingerV2))
                        .shouldHaveSize(2)
                }
            }

            test("duplikatgodkjenning endrer ikke godkjent pris eller publiserer nye hendelser") {
                val soktInn = createRequest()
                val opprettelse = behandling(opprettetAv)
                service.soktInn(soktInn, opprettelse).shouldBeRight()
                service.settOkonomiGodkjent(soktInn.id, opprettelse.id, besluttetAv).shouldBeRight()

                val prisendring = behandling(opprettetAv)
                service.endrePrisinformasjon(
                    soktInn.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(5000),
                    prisendring,
                ).shouldBeRight()
                val godkjent = service.settOkonomiGodkjent(soktInn.id, prisendring.id, besluttetAv).shouldBeRight()
                val publiserte = hendelser().shouldHaveSize(4)

                service.settOkonomiGodkjent(soktInn.id, prisendring.id, besluttetAv)
                    .shouldBeLeft().shouldBeTypeOf<EnkeltplassBeslutningError.Valideringsfeil>()

                service.get(soktInn.id) shouldBe godkjent
                hendelser() shouldBe publiserte
            }

            test("ignorerer ny innsending av allerede godkjent prisendring") {
                val soktInn = createRequest()
                val opprettelse = behandling(opprettetAv)
                service.soktInn(soktInn, opprettelse).shouldBeRight()
                service.settOkonomiGodkjent(soktInn.id, opprettelse.id, besluttetAv).shouldBeRight()

                val prisendring = behandling(opprettetAv)
                service.endrePrisinformasjon(
                    soktInn.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(5000),
                    prisendring,
                ).shouldBeRight()
                val godkjent = service.settOkonomiGodkjent(soktInn.id, prisendring.id, besluttetAv).shouldBeRight()
                val publiserte = hendelser().shouldHaveSize(4)

                service.endrePrisinformasjon(
                    soktInn.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(5000),
                    prisendring,
                ).shouldBeRight() shouldBe godkjent

                service.get(soktInn.id) shouldBe godkjent
                hendelser() shouldBe publiserte
            }

            test("returnerer egen feil når Nav-veileder trekker tilbake prisendring før godkjenning") {
                val soktInn = createRequest()
                val opprettelse = behandling(opprettetAv)
                service.soktInn(soktInn, opprettelse).shouldBeRight()
                service.settOkonomiGodkjent(soktInn.id, opprettelse.id, besluttetAv).shouldBeRight()

                val prisendring = behandling(opprettetAv)
                service.endrePrisinformasjon(
                    soktInn.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(5000),
                    prisendring,
                ).shouldBeRight()
                service.tilbakekallPrisinformasjon(soktInn.id, prisendring).shouldBeRight()

                service.settOkonomiGodkjent(soktInn.id, prisendring.id, besluttetAv)
                    .shouldBeLeft()
                    .shouldBeTypeOf<EnkeltplassBeslutningError.ForslagTrukketTilbake>()
                    .detail shouldBe "Nav-veileder har trukket tilbake forslaget. Det kan ikke lenger godkjennes."

                database.run {
                    totrinnskontroll.getById(prisendring.id).status shouldBe TotrinnskontrollStatus.RETURNERT
                }
                service.get(soktInn.id).shouldNotBeNull().gjennomforing.prismodell
                    .shouldBeTypeOf<Prismodell.AnskaffetEnkeltplass>().totalbelop shouldBe 1000.NOK
            }

            test("settOkonomiGodkjent setter prisendring-totrinnskontroll til GODKJENT") {
                val soktInn = createRequest()
                val opprettelse = behandling(opprettetAv)
                service.soktInn(soktInn, opprettelse).shouldBeRight()

                service.settOkonomiGodkjent(soktInn.id, opprettelse.id, besluttetAv).shouldBeRight()

                val behandling = behandling(opprettetAv)
                service.endrePrisinformasjon(
                    soktInn.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(5000),
                    behandling,
                ).shouldBeRight()

                service.settOkonomiGodkjent(soktInn.id, behandling.id, besluttetAv).shouldBeRight()

                database.run {
                    totrinnskontroll.getById(behandling.id).should {
                        it.status shouldBe TotrinnskontrollStatus.GODKJENT
                        it.beslutning.shouldNotBeNull().utfortAv shouldBe besluttetAv
                    }
                }
            }

            test("settOkonomiGodkjent godkjenner prisendring som er satt på vent") {
                val soktInn = createRequest()
                val opprettelse = behandling(opprettetAv)
                service.soktInn(soktInn, opprettelse).shouldBeRight()
                service.settOkonomiGodkjent(soktInn.id, opprettelse.id, besluttetAv).shouldBeRight()

                val prisendring = behandling(opprettetAv, "Ny pris")
                val foreslatt = service.endrePrisinformasjon(
                    soktInn.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(5000),
                    prisendring,
                ).shouldBeRight()

                val innsendt = hendelser().shouldHaveSize(3).last().shouldBeTypeOf<PrisinformasjonTilBehandling>()
                innsendt.tidspunkt shouldBe foreslatt.prisendring.shouldNotBeNull().totrinnskontroll.behandling.tidspunkt
                innsendt.payload.totrinnskontrollId shouldBe prisendring.id
                innsendt.payload.prisinformasjon shouldBe EnkeltplassPrisinformasjon.Anskaffelse(5000)

                val paVent = service.settOkonomiPaVent(
                    soktInn.id,
                    prisendring.id,
                    besluttetAv,
                    "Trenger mer info",
                ).shouldBeRight()

                val ventende = paVent.prisendring.shouldNotBeNull().totrinnskontroll
                ventende.status shouldBe TotrinnskontrollStatus.SATT_PA_VENT
                paVent.gjennomforing.prismodell.shouldBeTypeOf<Prismodell.AnskaffetEnkeltplass>().totalbelop shouldBe 1000.NOK
                val ventHendelse = hendelser().shouldHaveSize(4).last().shouldBeTypeOf<PrisinformasjonSattPaVent>()
                ventHendelse.tidspunkt shouldBe ventende.beslutning.shouldNotBeNull().tidspunkt
                ventHendelse.payload.totrinnskontrollId shouldBe prisendring.id
                ventHendelse.payload.prisinformasjon shouldBe EnkeltplassPrisinformasjon.Anskaffelse(5000)
                ventHendelse.payload.behandletBegrunnelse shouldBe "Ny pris"
                ventHendelse.payload.besluttetBegrunnelse shouldBe "Trenger mer info"

                service.settOkonomiGodkjent(soktInn.id, prisendring.id, besluttetAv).shouldBeRight()

                val lagret = service.get(soktInn.id).shouldNotBeNull()
                lagret.gjennomforing.prismodell.shouldBeTypeOf<Prismodell.AnskaffetEnkeltplass>().totalbelop shouldBe 5000.NOK
                lagret.prisendring.shouldBeNull()
                val godkjentHendelse = hendelser().shouldHaveSize(5).last().shouldBeTypeOf<PrisinformasjonGodkjent>()
                godkjentHendelse.payload.totrinnskontrollId shouldBe prisendring.id
                godkjentHendelse.payload.prisinformasjon shouldBe EnkeltplassPrisinformasjon.Anskaffelse(5000)
                godkjentHendelse.payload.besluttetBegrunnelse.shouldBeNull()
                godkjentHendelse.payload.behandletBegrunnelse shouldBe "Ny pris"
            }

            test("settOkonomiPaVent setter prisendring på vent") {
                val soktInn = createRequest()
                val opprettelse = behandling(opprettetAv)
                service.soktInn(soktInn, opprettelse).shouldBeRight()

                service.settOkonomiGodkjent(soktInn.id, opprettelse.id, besluttetAv).shouldBeRight()

                val behandling = behandling(opprettetAv)
                service.endrePrisinformasjon(
                    soktInn.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(5000),
                    behandling,
                ).shouldBeRight()

                service.settOkonomiPaVent(soktInn.id, behandling.id, besluttetAv, "Trenger mer info")
                    .shouldBeRight()

                database.run {
                    totrinnskontroll.getById(behandling.id).should {
                        it.status shouldBe TotrinnskontrollStatus.SATT_PA_VENT
                    }
                }
            }

            test("settOkonomiGodkjent returnerer feil dersom ingen okonomi finnes") {
                val utkast = createRequest()
                service.opprettUtkast(utkast, opprettetAv).shouldBeRight()

                service.settOkonomiGodkjent(utkast.id, UUID.randomUUID(), besluttetAv)
                    .shouldBeLeft()
                    .shouldBeTypeOf<EnkeltplassBeslutningError.Valideringsfeil>()
                    .errors.first().detail shouldBe "Økonomi har ikke blitt sendt til godkjenning"
            }

            test("settOkonomiPaVent returnerer feil dersom ingen okonomi finnes") {
                val utkast = createRequest()
                service.opprettUtkast(utkast, opprettetAv).shouldBeRight()

                service.settOkonomiPaVent(utkast.id, UUID.randomUUID(), besluttetAv, begrunnelse = null)
                    .shouldBeLeft()
                    .shouldBeTypeOf<EnkeltplassBeslutningError.Valideringsfeil>()
                    .errors.first().detail shouldBe "Økonomi har ikke blitt sendt til godkjenning"
            }
        }

        context("relast av deltaker") {
            val tidligereEndretTidspunkt = Instant.parse("2025-01-01T12:00:00Z")
            val nyereEndretTidspunkt = Instant.parse("2025-06-01T12:00:00Z")

            test("prosesserer når deltaker-eventet er samme eller nyere enn lagret") {
                val lagretDeltaker = DeltakerFixtures.createDeltaker(
                    gjennomforingId = GjennomforingFixtures.EnkelAmo.id,
                    endretTidspunkt = tidligereEndretTidspunkt,
                )
                AdminTestDomain(
                    deltakere = listOf(lagretDeltaker),
                ).let { domain -> database.run { domain.initialize() } }

                val service = createService(migrert)

                val deltakerAvbrutt = DeltakerFixtures.createDeltaker(
                    id = lagretDeltaker.id,
                    gjennomforingId = GjennomforingFixtures.EnkelAmo.id,
                    status = DeltakerStatusType.AVBRUTT,
                    endretTidspunkt = nyereEndretTidspunkt,
                )
                val (gjennomforing) = service.updateFromDeltaker(deltakerAvbrutt, norskIdent)
                gjennomforing.status shouldBe GjennomforingEnkeltplassStatus.Avbrutt

                val deltakerDeltar = DeltakerFixtures.createDeltaker(
                    id = lagretDeltaker.id,
                    gjennomforingId = GjennomforingFixtures.EnkelAmo.id,
                    status = DeltakerStatusType.DELTAR,
                    endretTidspunkt = nyereEndretTidspunkt,
                )
                val (gjennomforing2) = service.updateFromDeltaker(deltakerDeltar, norskIdent)
                gjennomforing2.status shouldBe GjennomforingEnkeltplassStatus.Deltar
            }

            test("hopper over når deltaker-eventet er eldre enn lagret") {
                val lagretDeltaker = DeltakerFixtures.createDeltaker(
                    gjennomforingId = GjennomforingFixtures.EnkelAmo.id,
                    endretTidspunkt = nyereEndretTidspunkt,
                )
                AdminTestDomain(
                    deltakere = listOf(lagretDeltaker),
                ).let { domain -> database.run { domain.initialize() } }

                val deltaker = DeltakerFixtures.createDeltaker(
                    id = lagretDeltaker.id,
                    gjennomforingId = GjennomforingFixtures.EnkelAmo.id,
                    status = DeltakerStatusType.AVBRUTT,
                    endretTidspunkt = tidligereEndretTidspunkt,
                )

                val (gjennomforing) = createService(migrert).updateFromDeltaker(deltaker, norskIdent)

                gjennomforing.status shouldBe GjennomforingEnkeltplassStatus.Deltar
            }

            test("returnerer økonomi til behandling når deltaker får avbrytende status") {
                forAll(
                    row(DeltakerStatusType.IKKE_AKTUELL),
                    row(DeltakerStatusType.AVBRUTT_UTKAST),
                    row(DeltakerStatusType.FEILREGISTRERT),
                ) { deltakerStatus ->
                    val service = createService(migrert)
                    val soktInn = createRequest()
                    val behandling = behandling(opprettetAv)

                    service.soktInn(soktInn, behandling).shouldBeRight().okonomi.shouldNotBeNull()

                    val deltaker = DeltakerFixtures.createDeltaker(
                        gjennomforingId = soktInn.id,
                        status = deltakerStatus,
                        endretTidspunkt = nyereEndretTidspunkt,
                    )
                    service.updateFromDeltaker(deltaker, norskIdent)

                    service.get(soktInn.id).shouldNotBeNull().should {
                        it.okonomi.shouldNotBeNull().status shouldBe TotrinnskontrollStatus.RETURNERT
                    }
                    database.run {
                        totrinnskontroll.findById(behandling.id)?.status shouldBe TotrinnskontrollStatus.RETURNERT
                    }
                    val publiserte = hendelser().filter { it.gjennomforingId == soktInn.id }.shouldHaveSize(2)
                    publiserte.last().shouldBeTypeOf<PrisinformasjonReturnert>()
                        .payload shouldBe PrisinformasjonBesluttetPayload(
                        behandling.id,
                        EnkeltplassPrisinformasjon.Anskaffelse(1000),
                        HendelseAgent.NavAnsatt(opprettetAv),
                        null,
                        HendelseAgent.System("Tiltaksadministrasjon"),
                        null,
                    )
                }
            }

            test("returnerer økonomi satt på vent når deltaker får avbrytende status") {
                forAll(
                    row(DeltakerStatusType.IKKE_AKTUELL),
                    row(DeltakerStatusType.AVBRUTT_UTKAST),
                    row(DeltakerStatusType.FEILREGISTRERT),
                ) { deltakerStatus ->
                    val service = createService(migrert)
                    val soktInn = createRequest()
                    val behandling = behandling(opprettetAv)

                    service.soktInn(soktInn, behandling).shouldBeRight().okonomi.shouldNotBeNull()
                    service.settOkonomiPaVent(
                        soktInn.id,
                        behandling.id,
                        besluttetAv,
                        "Trenger mer informasjon",
                    ).shouldBeRight()

                    val deltaker = DeltakerFixtures.createDeltaker(
                        gjennomforingId = soktInn.id,
                        status = deltakerStatus,
                        endretTidspunkt = nyereEndretTidspunkt,
                    )
                    service.updateFromDeltaker(deltaker, norskIdent)

                    service.get(soktInn.id).shouldNotBeNull().should {
                        it.okonomi.shouldNotBeNull().status shouldBe TotrinnskontrollStatus.RETURNERT
                    }
                    database.run {
                        totrinnskontroll.findById(behandling.id)?.status shouldBe TotrinnskontrollStatus.RETURNERT
                    }
                }
            }

            test("returnerer og sletter prisendring til behandling men beholder godkjent økonomi ved avbrytende status") {
                forAll(
                    row(DeltakerStatusType.IKKE_AKTUELL),
                    row(DeltakerStatusType.AVBRUTT_UTKAST),
                    row(DeltakerStatusType.FEILREGISTRERT),
                ) { deltakerStatus ->
                    val service = createService(migrert)
                    val soktInn = createRequest()
                    val okonomiBehandling = behandling(opprettetAv)

                    service.soktInn(soktInn, okonomiBehandling).shouldBeRight()
                    val godkjent = service.settOkonomiGodkjent(
                        soktInn.id,
                        okonomiBehandling.id,
                        besluttetAv,
                    ).shouldBeRight()

                    val prisendringBehandling = behandling(opprettetAv)
                    service.endrePrisinformasjon(
                        soktInn.id,
                        UpsertEnkeltplass.Prismodell.Anskaffelse(5000),
                        prisendringBehandling,
                    ).shouldBeRight()

                    val deltaker = DeltakerFixtures.createDeltaker(
                        gjennomforingId = soktInn.id,
                        status = deltakerStatus,
                        endretTidspunkt = nyereEndretTidspunkt,
                    )
                    val oppdatert = service.updateFromDeltaker(deltaker, norskIdent)

                    oppdatert.prisendring.shouldBeNull()
                    oppdatert.okonomi shouldBe godkjent.okonomi
                    oppdatert.gjennomforing.prismodell shouldBe godkjent.gjennomforing.prismodell
                    oppdatert.gjennomforing.prismodell.shouldBeTypeOf<Prismodell.AnskaffetEnkeltplass>().totalbelop shouldBe 1000.NOK

                    val returnert = hendelser().filter { it.gjennomforingId == soktInn.id }
                        .shouldHaveSize(4).last().shouldBeTypeOf<PrisinformasjonReturnert>()
                    returnert.payload.totrinnskontrollId shouldBe prisendringBehandling.id
                    returnert.payload.prisinformasjon shouldBe EnkeltplassPrisinformasjon.Anskaffelse(5000)
                    returnert.payload.besluttetAv shouldBe HendelseAgent.System("Tiltaksadministrasjon")
                    returnert.payload.besluttetBegrunnelse.shouldBeNull()
                }
            }

            test("returnerer og sletter prisendring satt på vent men beholder godkjent økonomi ved avbrytende status") {
                forAll(
                    row(DeltakerStatusType.IKKE_AKTUELL),
                    row(DeltakerStatusType.AVBRUTT_UTKAST),
                    row(DeltakerStatusType.FEILREGISTRERT),
                ) { deltakerStatus ->
                    val service = createService(migrert)
                    val soktInn = createRequest()
                    val okonomiBehandling = behandling(opprettetAv)

                    service.soktInn(soktInn, okonomiBehandling).shouldBeRight()
                    val godkjent = service.settOkonomiGodkjent(
                        soktInn.id,
                        okonomiBehandling.id,
                        besluttetAv,
                    ).shouldBeRight()

                    val prisendringBehandling = behandling(opprettetAv)
                    service.endrePrisinformasjon(
                        soktInn.id,
                        UpsertEnkeltplass.Prismodell.Anskaffelse(5000),
                        prisendringBehandling,
                    ).shouldBeRight()

                    val paVent = service.settOkonomiPaVent(
                        soktInn.id,
                        prisendringBehandling.id,
                        besluttetAv,
                        "Trenger mer informasjon",
                    ).shouldBeRight()

                    paVent.prisendring.shouldNotBeNull().totrinnskontroll.status shouldBe TotrinnskontrollStatus.SATT_PA_VENT

                    val deltaker = DeltakerFixtures.createDeltaker(
                        gjennomforingId = soktInn.id,
                        status = deltakerStatus,
                        endretTidspunkt = nyereEndretTidspunkt,
                    )
                    val oppdatert = service.updateFromDeltaker(deltaker, norskIdent)

                    oppdatert.prisendring.shouldBeNull()
                    oppdatert.okonomi shouldBe godkjent.okonomi
                    oppdatert.gjennomforing.prismodell shouldBe godkjent.gjennomforing.prismodell
                    oppdatert.gjennomforing.prismodell.shouldBeTypeOf<Prismodell.AnskaffetEnkeltplass>().totalbelop shouldBe 1000.NOK

                    val returnert = hendelser().filter { it.gjennomforingId == soktInn.id }
                        .shouldHaveSize(5).last().shouldBeTypeOf<PrisinformasjonReturnert>()
                    returnert.payload.totrinnskontrollId shouldBe prisendringBehandling.id
                    returnert.payload.prisinformasjon shouldBe EnkeltplassPrisinformasjon.Anskaffelse(5000)
                    returnert.payload.besluttetAv shouldBe HendelseAgent.System("Tiltaksadministrasjon")
                    returnert.payload.besluttetBegrunnelse.shouldBeNull()
                }
            }
        }
    }

    context("migrering av enkeltplass") {
        val arena = GjennomforingFixtures.ArenaEnkelAmo.copy(
            startDato = LocalDate.of(2020, 1, 1),
            sluttDato = LocalDate.of(2020, 12, 31),
            arenaTiltaksnummer = Tiltaksnummer("2020#42"),
            arenaAnsvarligEnhet = "0400",
            prismodellId = null,
            ansvarligEnhet = null,
            artskontokode = Artskontokode.ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING,
        )

        beforeEach {
            database.run { gjennomforing.upsert(arena) }
        }

        context("migrerEnkeltplassTilGodkjenning") {
            val deltaker = DeltakerFixtures.createDeltaker(
                gjennomforingId = arena.id,
                status = DeltakerStatusType.DELTAR,
                startDato = LocalDate.of(2026, 1, 1),
                sluttDato = null,
                endretTidspunkt = Instant.parse("2026-01-02T10:00:00Z"),
            )
            val service = createService(migrert)

            beforeEach {
                database.run { this.deltaker.save(deltaker) }
            }

            test("migrerer med økonomi til vanlig godkjenning") {
                val behandling = behandling(opprettetAv, "Oppdatert pris fra veileder")
                service.migrerEnkeltplassTilGodkjenning(
                    gjennomforingId = arena.id,
                    prismodell = UpsertEnkeltplass.Prismodell.Anskaffelse(4200),
                    behandling = behandling,
                ).shouldBeRight()

                val enkeltplass = service.get(arena.id).shouldNotBeNull()
                enkeltplass.gjennomforing.should {
                    it.startDato shouldBe LocalDate.of(2026, 1, 1)
                    it.sluttDato.shouldBeNull()
                    it.status shouldBe GjennomforingEnkeltplassStatus.Deltar
                    it.prismodell.shouldBeTypeOf<Prismodell.AnskaffetEnkeltplass>().totalbelop shouldBe 4200.NOK
                }
                enkeltplass.prisendring.shouldBeNull()
                enkeltplass.okonomi.shouldNotBeNull().should {
                    it.id shouldBe behandling.id
                    it.type shouldBe TotrinnskontrollType.ENKELTPLASS_OKONOMI
                    it.status shouldBe TotrinnskontrollStatus.TIL_BEHANDLING
                    it.behandling.utfortAv shouldBe opprettetAv
                    it.behandling.begrunnelse shouldBe "Oppdatert pris fra veileder"
                    it.beslutning.shouldBeNull()
                }
                database.run {
                    val record = kafkaProducerRecord.getRecords(10, listOf(outboxConfig.totrinnskontrollHendelseV2))
                        .shouldHaveSize(1).single()
                    Json.decodeFromString<TotrinnskontrollHendelse>(record.value.decodeToString()).should {
                        it.id shouldBe behandling.id
                        it.status shouldBe TotrinnskontrollHendelse.Status.TIL_BEHANDLING
                        it.besluttetAv.shouldBeNull()
                    }
                }
            }

            test("ugyldig prisinformasjon lar gjennomføringen forbli ARENA uten økonomi eller hendelser") {
                val behandling = behandling(opprettetAv)

                service.migrerEnkeltplassTilGodkjenning(
                    gjennomforingId = arena.id,
                    prismodell = UpsertEnkeltplass.Prismodell.Anskaffelse(0),
                    behandling = behandling,
                ) shouldBeLeft MigrerEnkeltplassError.Valideringsfeil(
                    listOf(FieldError("/totalbelop", "Totalbeløp må være større enn 0")),
                )

                database.run {
                    gjennomforing.getGjennomforing(arena.id).shouldBeTypeOf<GjennomforingArena>()
                    totrinnskontroll.findById(behandling.id).shouldBeNull()
                    kafkaProducerRecord.getRecords(10, listOf(outboxConfig.totrinnskontrollHendelseV2)).shouldBeEmpty()
                }
            }

            test("beholder ARENA når gjennomføringen ikke har noen deltakere") {
                database.run { this.deltaker.delete(deltaker.id) }
                val service = createService(migrert, mockk())

                service.migrerEnkeltplassTilGodkjenning(
                    gjennomforingId = arena.id,
                    prismodell = UpsertEnkeltplass.Prismodell.Anskaffelse(4200),
                    behandling = behandling(opprettetAv),
                ) shouldBeLeft MigrerEnkeltplassError.Valideringsfeil(
                    listOf(FieldError.of("Gjennomføringen må ha nøyaktig én deltaker")),
                )

                database.run {
                    gjennomforing.getGjennomforing(arena.id).shouldBeTypeOf<GjennomforingArena>()
                }
            }
        }

        context("migrerEnkeltplass") {
            val deltaker = DeltakerFixtures.createDeltaker(
                gjennomforingId = arena.id,
                status = DeltakerStatusType.DELTAR,
                startDato = LocalDate.of(2026, 1, 1),
                sluttDato = LocalDate.of(2026, 12, 31),
                endretTidspunkt = Instant.parse("2026-01-02T10:00:00Z"),
            )
            val service = createService(migrert)

            beforeEach {
                database.run { this.deltaker.save(deltaker) }
            }

            test("høyere utdanning kan ikke migreres som anskaffet enkeltplass") {
                val hoyereUtdanning = arena.copy(id = UUID.randomUUID(), tiltakskode = Tiltakskode.HOYERE_UTDANNING)
                database.run {
                    tiltakstype.save(TiltakstypeFixtures.HoyereUtdanning)
                    gjennomforing.upsert(hoyereUtdanning)
                    this.deltaker.save(
                        DeltakerFixtures.createDeltaker(
                            gjennomforingId = hoyereUtdanning.id,
                            status = DeltakerStatusType.DELTAR,
                            startDato = LocalDate.of(2026, 1, 1),
                            sluttDato = null,
                            endretTidspunkt = Instant.parse("2026-01-02T10:00:00Z"),
                        ),
                    )
                }
                val hoyereUtdanningService = createService(
                    mapOf(Tiltakskode.HOYERE_UTDANNING to setOf(TiltakstypeFeature.MIGRERT)),
                )

                hoyereUtdanningService.migrerEnkeltplass(
                    MigrerEnkeltplass(
                        hoyereUtdanning.id,
                        UpsertEnkeltplass.Prismodell.Anskaffelse(4200),
                        begrunnelse = "Utgifter til opplæring er vurdert",
                    ),
                    ansattContext,
                ) shouldBeLeft MigrerEnkeltplassError.Valideringsfeil(
                    listOf(FieldError("/type", "Høyere utdanning kan ikke ha prismodellen anskaffet enkeltplass")),
                )

                database.run { gjennomforing.getGjennomforing(hoyereUtdanning.id).shouldBeTypeOf<GjennomforingArena>() }
            }

            test("migrerer og lagrer tilskudd til opplæring uten beløp") {
                val command = MigrerEnkeltplass(
                    arena.id,
                    UpsertEnkeltplass.Prismodell.TilskuddTilOpplaering(emptyMap(), "Etter søknad"),
                    begrunnelse = "Utgifter til opplæring er vurdert",
                )
                service.migrerEnkeltplass(command, ansattContext).shouldBeRight()

                val prismodell = service.get(arena.id).shouldNotBeNull()
                    .gjennomforing.prismodell.shouldBeTypeOf<Prismodell.TilskuddTilOpplaering>()

                prismodell.tilskudd shouldBe emptyMap()
                prismodell.prisbetingelser shouldBe "Etter søknad"
                hendelser().single().shouldBeTypeOf<PrisinformasjonGodkjent>()
                    .payload.prisinformasjon shouldBe EnkeltplassPrisinformasjon.Tilskudd(emptyMap(), "Etter søknad")
            }

            test("migrerer og lagrer ingen kostnader med innsendt begrunnelse") {
                val command = MigrerEnkeltplass(
                    arena.id,
                    UpsertEnkeltplass.Prismodell.IngenKostnader("Ingen utgifter"),
                    begrunnelse = "Utgifter til opplæring er vurdert",
                )
                service.migrerEnkeltplass(command, ansattContext).shouldBeRight()

                service.get(arena.id).shouldNotBeNull().gjennomforing.prismodell
                    .shouldBeTypeOf<Prismodell.IngenKostnader>().prisbetingelser shouldBe "Ingen utgifter"
                hendelser().single().shouldBeTypeOf<PrisinformasjonGodkjent>()
                    .payload.prisinformasjon shouldBe EnkeltplassPrisinformasjon.IngenKostnader("Ingen utgifter")
            }

            test("lagrer og publiserer økonomi med trimmet begrunnelse for migrert enkeltplass") {
                val command = MigrerEnkeltplass(
                    arena.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(4200),
                    begrunnelse = "  Utgifter til opplæring er vurdert  ",
                )
                val enkeltplass = service.migrerEnkeltplass(command, ansattContext).shouldBeRight()

                enkeltplass.gjennomforing.prismodell
                    .shouldBeTypeOf<Prismodell.AnskaffetEnkeltplass>().totalbelop shouldBe 4200.NOK

                val okonomi = enkeltplass.okonomi.shouldNotBeNull()
                okonomi.status shouldBe TotrinnskontrollStatus.GODKJENT
                okonomi.behandling.utfortAv shouldBe NavAnsattFixture.DonaldDuck.navIdent
                okonomi.behandling.begrunnelse shouldBe "Utgifter til opplæring er vurdert"
                okonomi.beslutning.shouldNotBeNull().utfortAv shouldBe Tiltaksadministrasjon

                hendelser().single().shouldBeTypeOf<PrisinformasjonGodkjent>()
                    .should {
                        it.gjennomforingId shouldBe arena.id
                        it.tidspunkt shouldBe okonomi.beslutning.shouldNotBeNull().tidspunkt
                        it.payload shouldBe PrisinformasjonBesluttetPayload(
                            totrinnskontrollId = okonomi.id,
                            prisinformasjon = EnkeltplassPrisinformasjon.Anskaffelse(4200),
                            behandletAv = HendelseAgent.NavAnsatt(NavAnsattFixture.DonaldDuck.navIdent),
                            behandletBegrunnelse = "Utgifter til opplæring er vurdert",
                            besluttetAv = HendelseAgent.System("Tiltaksadministrasjon"),
                            besluttetBegrunnelse = null,
                        )
                    }

                database.run {
                    val record = kafkaProducerRecord.getRecords(10, listOf(outboxConfig.totrinnskontrollHendelseV2))
                        .shouldHaveSize(1).single()
                    Json.decodeFromString<TotrinnskontrollHendelse>(record.value.decodeToString()).should {
                        it.status shouldBe TotrinnskontrollHendelse.Status.GODKJENT
                        it.behandletAv shouldBe TotrinnskontrollAgent.NavAnsatt(NavAnsattFixture.DonaldDuck.navIdent)
                        it.behandletBegrunnelse shouldBe "Utgifter til opplæring er vurdert"
                        it.besluttetAv shouldBe TotrinnskontrollAgent.System("Tiltaksadministrasjon")
                    }
                }
            }

            test("migrering krever Navs begrunnelse og endrer ikke gjennomføringen ved blank begrunnelse") {
                service.migrerEnkeltplass(
                    MigrerEnkeltplass(
                        arena.id,
                        UpsertEnkeltplass.Prismodell.Anskaffelse(4200),
                        begrunnelse = " \n ",
                    ),
                    ansattContext,
                ) shouldBeLeft MigrerEnkeltplassError.Valideringsfeil(
                    listOf(FieldError("/begrunnelse", "Oppgi begrunnelse")),
                )

                hendelser().shouldBeEmpty()
            }

            test("publiserer migrert gjennomføring som enkeltplass") {
                val command = MigrerEnkeltplass(
                    arena.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(4200),
                    begrunnelse = "Utgifter til opplæring er vurdert",
                )
                service.migrerEnkeltplass(command, ansattContext).shouldBeRight()

                database.run {
                    val record = kafkaProducerRecord.getRecords(10, listOf(outboxConfig.sisteTiltaksgjennomforingerV2))
                        .shouldHaveSize(1).single()
                    Json.decodeFromString<TiltaksgjennomforingV2Dto>(record.value.decodeToString())
                        .shouldBeTypeOf<TiltaksgjennomforingV2Dto.Enkeltplass>().id shouldBe arena.id
                }
            }

            test("fullført gjennomføring finnes på norsk ident rett etter migrering uten nye deltakerhendelser") {
                database.run {
                    this.deltaker.save(
                        deltaker.registrerStatus(
                            DeltakerStatusType.FULLFORT,
                            endretTidspunkt = Instant.parse("2026-12-31T12:00:00Z"),
                        ),
                    )
                }

                val command = MigrerEnkeltplass(
                    arena.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(4200),
                    begrunnelse = "Utgifter til opplæring er vurdert",
                )
                service.migrerEnkeltplass(command, ansattContext).shouldBeRight()

                database.run {
                    gjennomforing.getAll(search = "12345678910").items.shouldBeEmpty()
                    gjennomforing.getAll(search = NorskIdentHasher.hashIfNorskIdent("12345678910"))
                        .items.map { it.id } shouldContainExactly listOf(arena.id)
                }
            }

            test("migrering avvises uten persontilgang og lar gjennomføringen forbli ARENA") {
                val personaliaPort = mockk<PersonaliaPort>()
                coEvery {
                    personaliaPort.getPersonalia(deltaker.id, ansattContext.accessType)
                } returns personalia(deltaker.id).copy(avvistGrunn = AvvistGrunn.AVVIST_HABILITET)

                createService(migrert, personaliaPort).migrerEnkeltplass(
                    MigrerEnkeltplass(
                        arena.id,
                        UpsertEnkeltplass.Prismodell.Anskaffelse(4200),
                        begrunnelse = "Utgifter til opplæring er vurdert",
                    ),
                    ansattContext,
                ) shouldBeLeft MigrerEnkeltplassError.ManglerTilgang(AvvistGrunn.AVVIST_HABILITET)

                database.run { gjennomforing.getGjennomforing(arena.id).shouldBeTypeOf<GjennomforingArena>() }
            }

            test("feil ved personaliaoppslag avbryter migreringen og lar gjennomføringen forbli ARENA") {
                val personaliaPort = mockk<PersonaliaPort>()
                coEvery {
                    personaliaPort.getPersonalia(deltaker.id, ansattContext.accessType)
                } throws IllegalArgumentException("Fant ikke personalia")

                shouldThrow<IllegalArgumentException> {
                    createService(migrert, personaliaPort).migrerEnkeltplass(
                        MigrerEnkeltplass(
                            arena.id,
                            UpsertEnkeltplass.Prismodell.Anskaffelse(4200),
                            begrunnelse = "Utgifter til opplæring er vurdert",
                        ),
                        ansattContext,
                    )
                }

                database.run { gjennomforing.getGjennomforing(arena.id).shouldBeTypeOf<GjennomforingArena>() }
            }

            test("ugyldig prisinformasjon fører ikke til migrering") {
                service.migrerEnkeltplass(
                    MigrerEnkeltplass(
                        arena.id,
                        UpsertEnkeltplass.Prismodell.Anskaffelse(0),
                        begrunnelse = "Utgifter til opplæring er vurdert",
                    ),
                    ansattContext,
                ) shouldBeLeft MigrerEnkeltplassError.Valideringsfeil(
                    listOf(FieldError("/totalbelop", "Totalbeløp må være større enn 0")),
                )

                service.migrerEnkeltplass(
                    MigrerEnkeltplass(
                        arena.id,
                        UpsertEnkeltplass.Prismodell.TilskuddTilOpplaering(
                            mapOf(Opplaeringtilskudd.Kode.SEMESTERAVGIFT to 0),
                            null,
                        ),
                        begrunnelse = "Utgifter til opplæring er vurdert",
                    ),
                    ansattContext,
                ) shouldBeLeft MigrerEnkeltplassError.Valideringsfeil(
                    listOf(FieldError("/tilskudd/SEMESTERAVGIFT", "Tilskuddsbeløp må være større enn 0")),
                )

                service.migrerEnkeltplass(
                    MigrerEnkeltplass(
                        arena.id,
                        UpsertEnkeltplass.Prismodell.IngenKostnader(" "),
                        begrunnelse = "Utgifter til opplæring er vurdert",
                    ),
                    ansattContext,
                ) shouldBeLeft MigrerEnkeltplassError.Valideringsfeil(
                    listOf(FieldError("/prisbetingelser", "Begrunnelse må fylles ut")),
                )

                database.run { gjennomforing.getGjennomforing(arena.id).shouldBeTypeOf<GjennomforingArena>() }
            }

            test("gjentatt innsending overskriver ikke prisinformasjonen eller oppretter ny økonomigodkjenning") {
                val command = MigrerEnkeltplass(
                    arena.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(4200),
                    begrunnelse = "Utgifter til opplæring er vurdert",
                )
                val enkeltplass = service.migrerEnkeltplass(command, ansattContext)
                    .shouldBeRight()

                service.migrerEnkeltplass(
                    command.copy(prismodell = UpsertEnkeltplass.Prismodell.Anskaffelse(9999)),
                    ansattContext,
                ) shouldBeLeft MigrerEnkeltplassError.Valideringsfeil(
                    listOf(FieldError.of("Gjennomføringen er ikke av typen Arena")),
                )

                service.get(arena.id) shouldBe enkeltplass
            }
        }

        test("migrering bruker gjeldende deltakerperiode og status") {
            val deltaker = DeltakerFixtures.createDeltaker(
                gjennomforingId = arena.id,
                status = DeltakerStatusType.FULLFORT,
                startDato = LocalDate.of(2025, 6, 1),
                sluttDato = LocalDate.of(2026, 1, 1),
                endretTidspunkt = Instant.parse("2026-01-02T10:00:00Z"),
            )
            database.run { this.deltaker.save(deltaker) }

            val resultat = createService(migrert).migrerEnkeltplass(
                MigrerEnkeltplass(
                    arena.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(4200),
                    begrunnelse = "Utgifter til opplæring er vurdert",
                ),
                ansattContext,
            ).shouldBeRight()

            resultat.gjennomforing.should {
                it.status shouldBe GjennomforingEnkeltplassStatus.Fullfort
                it.startDato shouldBe LocalDate.of(2025, 6, 1)
                it.sluttDato shouldBe LocalDate.of(2026, 1, 1)
            }
        }

        test("migrerer ikke deltakelse avsluttet før 2026") {
            val deltaker = DeltakerFixtures.createDeltaker(
                gjennomforingId = arena.id,
                status = DeltakerStatusType.FULLFORT,
                startDato = LocalDate.of(2025, 1, 1),
                sluttDato = LocalDate.of(2025, 12, 31),
                endretTidspunkt = Instant.parse("2026-01-02T10:00:00Z"),
            )
            database.run { this.deltaker.save(deltaker) }

            createService(migrert).migrerEnkeltplass(
                MigrerEnkeltplass(
                    arena.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(4200),
                    begrunnelse = "Utgifter til opplæring er vurdert",
                ),
                ansattContext,
            ) shouldBeLeft MigrerEnkeltplassError.Valideringsfeil(
                listOf(FieldError.of("Deltakeren har ikke en relevant status og periode for migrering fra Arena")),
            )
            database.run {
                gjennomforing.getGjennomforing(arena.id).shouldBeTypeOf<GjennomforingArena>()
            }
        }

        test("beholder ARENA når gjennomføringen ikke har noen deltakere") {
            val service = createService(migrert, mockk())

            service.migrerEnkeltplass(
                MigrerEnkeltplass(
                    arena.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(4200),
                    begrunnelse = "Utgifter til opplæring er vurdert",
                ),
                ansattContext,
            ) shouldBeLeft MigrerEnkeltplassError.Valideringsfeil(
                listOf(FieldError.of("Gjennomføringen må ha nøyaktig én deltaker")),
            )

            database.run {
                gjennomforing.getGjennomforing(arena.id).shouldBeTypeOf<GjennomforingArena>()
            }
        }

        test("beholder ARENA når gjennomføringen har flere deltakere") {
            database.run {
                deltaker.save(
                    DeltakerFixtures.createDeltaker(
                        gjennomforingId = arena.id,
                        startDato = LocalDate.of(2026, 1, 1),
                        sluttDato = null,
                        endretTidspunkt = Instant.parse("2026-01-02T10:00:00Z"),
                    ),
                )
                deltaker.save(
                    DeltakerFixtures.createDeltaker(
                        gjennomforingId = arena.id,
                        startDato = LocalDate.of(2026, 1, 1),
                        sluttDato = null,
                        endretTidspunkt = Instant.parse("2026-01-02T10:00:00Z"),
                    ),
                )
            }

            createService(migrert, mockk<PersonaliaPort>()).migrerEnkeltplass(
                MigrerEnkeltplass(
                    arena.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(4200),
                    begrunnelse = "Utgifter til opplæring er vurdert",
                ),
                ansattContext,
            ) shouldBeLeft MigrerEnkeltplassError.Valideringsfeil(
                listOf(FieldError.of("Gjennomføringen må ha nøyaktig én deltaker")),
            )

            database.run {
                gjennomforing.getGjennomforing(arena.id).shouldBeTypeOf<GjennomforingArena>()
            }
        }

        test("migrerer ikke før tiltakstypen er migrert") {
            database.run {
                deltaker.save(
                    DeltakerFixtures.createDeltaker(
                        gjennomforingId = arena.id,
                        startDato = LocalDate.of(2026, 1, 1),
                        sluttDato = null,
                        endretTidspunkt = Instant.parse("2026-01-02T10:00:00Z"),
                    ),
                )
            }

            createService().migrerEnkeltplass(
                MigrerEnkeltplass(
                    arena.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(4200),
                    begrunnelse = "Utgifter til opplæring er vurdert",
                ),
                ansattContext,
            ) shouldBeLeft MigrerEnkeltplassError.Valideringsfeil(
                listOf(FieldError.of("Tiltakstypen er ikke migrert")),
            )
        }

        test("returnerer valideringsfeil for avtalebasert gjennomføring") {
            database.run {
                prismodell.upsert(PrismodellFixtures.AvtaltPrisPerTimeOppfolging)
                avtale.save(AvtaleFixtures.oppfolging)
                gjennomforing.upsert(GjennomforingFixtures.Oppfolging1)
                deltaker.save(
                    DeltakerFixtures.createDeltaker(
                        gjennomforingId = GjennomforingFixtures.Oppfolging1.id,
                        startDato = LocalDate.of(2026, 1, 1),
                        sluttDato = null,
                        endretTidspunkt = Instant.parse("2026-01-02T10:00:00Z"),
                    ),
                )
            }

            createService(migrert).migrerEnkeltplass(
                MigrerEnkeltplass(
                    GjennomforingFixtures.Oppfolging1.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(4200),
                    begrunnelse = "Utgifter til opplæring er vurdert",
                ),
                ansattContext,
            ) shouldBeLeft MigrerEnkeltplassError.Valideringsfeil(
                listOf(FieldError.of("Gjennomføringen er ikke av typen Arena")),
            )
        }

        test("returnerer valideringsfeil for tiltakstype som ikke støtter migrering") {
            val annen = arena.copy(id = UUID.randomUUID(), tiltakskode = Tiltakskode.ARBEIDSTRENING)
            database.run {
                gjennomforing.upsert(annen)
                deltaker.save(
                    DeltakerFixtures.createDeltaker(
                        gjennomforingId = annen.id,
                        startDato = LocalDate.of(2026, 1, 1),
                        sluttDato = null,
                        endretTidspunkt = Instant.parse("2026-01-02T10:00:00Z"),
                    ),
                )
            }

            createService(migrert).migrerEnkeltplass(
                MigrerEnkeltplass(
                    annen.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(4200),
                    begrunnelse = "Utgifter til opplæring er vurdert",
                ),
                ansattContext,
            ) shouldBeLeft MigrerEnkeltplassError.Valideringsfeil(
                listOf(FieldError.of("Tiltakstypen støtter ikke migrering fra Arena")),
            )
        }

        test("returnerer valideringsfeil når ansvarlig Nav-enhet mangler i Arena") {
            database.run {
                gjennomforing.upsert(arena.copy(arenaAnsvarligEnhet = null))
                deltaker.save(
                    DeltakerFixtures.createDeltaker(
                        gjennomforingId = arena.id,
                        status = DeltakerStatusType.DELTAR,
                        startDato = LocalDate.of(2026, 1, 1),
                        sluttDato = null,
                        endretTidspunkt = Instant.parse("2026-01-02T10:00:00Z"),
                    ),
                )
            }

            createService(migrert).migrerEnkeltplass(
                MigrerEnkeltplass(
                    arena.id,
                    UpsertEnkeltplass.Prismodell.Anskaffelse(4200),
                    begrunnelse = "Utgifter til opplæring er vurdert",
                ),
                ansattContext,
            ) shouldBeLeft MigrerEnkeltplassError.Valideringsfeil(
                listOf(FieldError.of("Gjennomføringen mangler ansvarlig Nav-enhet fra Arena")),
            )
        }
    }
})
