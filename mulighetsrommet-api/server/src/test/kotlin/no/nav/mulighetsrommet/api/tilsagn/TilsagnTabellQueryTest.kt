package no.nav.mulighetsrommet.api.tilsagn

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.mockk.clearMocks
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import no.nav.mulighetsrommet.admin.navansatt.NavAnsattContext
import no.nav.mulighetsrommet.api.domain.navansatt.NavAnsattRolle
import no.nav.mulighetsrommet.api.domain.navansatt.Rolle
import no.nav.mulighetsrommet.api.domain.personalia.AvvistGrunn
import no.nav.mulighetsrommet.api.domain.personalia.Gradering
import no.nav.mulighetsrommet.api.domain.personalia.Personalia
import no.nav.mulighetsrommet.api.domain.testing.fixture.AvtaleFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.DeltakerFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavAnsattFixture
import no.nav.mulighetsrommet.api.domain.testing.fixture.PrismodellFixtures
import no.nav.mulighetsrommet.api.fixtures.MulighetsrommetTestDomain
import no.nav.mulighetsrommet.api.fixtures.TilsagnFixtures
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures
import no.nav.mulighetsrommet.api.shared.Pagination
import no.nav.mulighetsrommet.api.tilsagn.api.PaginatedDataDrivenTableResponse
import no.nav.mulighetsrommet.api.tilsagn.db.TilsagnDbo
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnStatus
import no.nav.mulighetsrommet.api.utbetaling.service.PersonaliaService
import no.nav.mulighetsrommet.database.kotest.extensions.ApiDatabaseTestListener
import no.nav.mulighetsrommet.model.DataElement
import no.nav.mulighetsrommet.model.NorskIdent
import no.nav.mulighetsrommet.tokenprovider.AccessType
import java.util.UUID

class TilsagnTabellQueryTest : FunSpec({
    val database = extension(ApiDatabaseTestListener())

    val ansatt = NavAnsattFixture.MikkeMus.medRoller(setOf(NavAnsattRolle.generell(Rolle.OKONOMI_BESLUTTER_GRUPPETILTAK)))
    val personaliaService = mockk<PersonaliaService>()
    val accessType = mockk<AccessType.OBO.AzureAd>()
    val onBehalfOf = PersonaliaService.OnBehalfOf.NavAnsatt(accessType)

    val norskIdent = NorskIdent("12345678910")
    val prismodell = PrismodellFixtures.TilsagnPerDeltaker.copy(id = UUID.randomUUID())
    val deltaker = DeltakerFixtures.createDeltaker(gjennomforingId = GjennomforingDboFixtures.AFT1.id)
    val tilsagnMedDeltaker = TilsagnFixtures.Tilsagn2.copy(
        deltakere = listOf(TilsagnDbo.Deltaker(deltakerId = deltaker.id, innholdAnnet = null)),
    )

    fun personalia(gradering: Gradering = Gradering.UGRADERT, avvistGrunn: AvvistGrunn? = null) = Personalia(
        deltakerId = deltaker.id,
        norskIdent = norskIdent,
        navn = "Ola Testperson",
        oppfolgingEnhet = null,
        geografiskEnhet = null,
        region = null,
        gradering = gradering,
        avvistGrunn = avvistGrunn,
    )

    beforeEach {
        clearMocks(personaliaService)
        coEvery { personaliaService.getPersonalia(any<List<UUID>>(), onBehalfOf) } returns emptyList()
        coEvery { personaliaService.getPersonalia(listOf(deltaker.id), onBehalfOf) } returns listOf(personalia())
        MulighetsrommetTestDomain(
            ansatte = listOf(ansatt, NavAnsattFixture.DonaldDuck, NavAnsattFixture.FetterAnton),
            avtaler = listOf(AvtaleFixtures.AFT),
            prismodeller = listOf(PrismodellFixtures.ForhandsgodkjentAft, prismodell),
            gjennomforinger = listOf(GjennomforingDboFixtures.AFT1.copy(prismodellId = prismodell.id)),
            deltakere = listOf(deltaker),
            tilsagn = listOf(tilsagnMedDeltaker),
        ).initialize(database.api)
    }

    afterEach {
        database.truncateAll()
    }

    val query by lazy { TilsagnTabellQuery(database.api, personaliaService) }

    suspend fun hentTabell(statuser: List<TilsagnStatus>? = null) = query.getTabell(
        gjennomforingId = GjennomforingDboFixtures.AFT1.id,
        statuser = statuser,
        kostnadssteder = null,
        sortering = null,
        pagination = Pagination.all(),
        navAnsattContext = NavAnsattContext(
            navIdent = ansatt.navIdent,
            accessType = accessType,
        ),
    )

    suspend fun lagreRoller(vararg roller: Rolle) {
        database.run {
            queries.ansatt.save(ansatt.medRoller(roller.map { NavAnsattRolle.generell(it) }.toSet()))
        }
    }

    fun PaginatedDataDrivenTableResponse.deltakerCelle(tilsagn: TilsagnDbo) = table.rows
        .single { it.cells["bestillingsnummer"] == DataElement.text(tilsagn.bestillingsnummer) }
        .cells["deltakere"]

    test("OKONOMI_LES ser navn og fødselsnummer") {
        lagreRoller(Rolle.OKONOMI_LES)

        val response = hentTabell()

        response.table.columns.single { it.key == "deltakere" }.label shouldBe "Deltakere"
        response.deltakerCelle(tilsagnMedDeltaker) shouldBe DataElement.Personalia(
            navn = "Ola Testperson",
            norskIdent = norskIdent.value,
            gradering = null,
        )
    }

    test("saksbehandler for gruppetiltak ser navn og fødselsnummer") {
        lagreRoller(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK)

        val response = hentTabell()

        response.deltakerCelle(tilsagnMedDeltaker) shouldBe DataElement.Personalia("Ola Testperson", norskIdent.value, null)
    }

    test("viser antall i deltakerkolonnen uten å hente personalia når den ansatte mangler økonomirolle") {
        lagreRoller()

        val response = hentTabell()

        response.table.columns.single { it.key == "deltakere" }.label shouldBe "Deltakere"
        response.deltakerCelle(tilsagnMedDeltaker) shouldBe DataElement.text("1 deltaker")
        coVerify(exactly = 0) { personaliaService.getPersonalia(any<List<UUID>>(), any()) }
    }

    test("beholder deltakerkolonnen når filteret gir en tom side") {
        val response = hentTabell(statuser = listOf(TilsagnStatus.OPPGJORT))

        response.table.rows.size shouldBe 0
        response.table.columns.map { it.key } shouldContain "deltakere"
        coVerify(exactly = 0) { personaliaService.getPersonalia(any<List<UUID>>(), any()) }
    }

    test("viser antall plasser uten personoppslag når prismodellen ikke krever tilsagn per deltaker") {
        database.run {
            queries.prismodell.upsert(PrismodellFixtures.AnnenAvtaltPris.copy(id = prismodell.id))
        }

        val response = hentTabell()

        response.table.rows.single().cells.keys shouldContain "antallPlasser"
        response.table.columns.map { it.key } shouldContain "antallPlasser"
        coVerify(exactly = 0) { personaliaService.getPersonalia(any<List<UUID>>(), any()) }
    }

    test("skjuler fødselsnummer når tilgang er avvist") {
        lagreRoller(Rolle.OKONOMI_LES)
        coEvery { personaliaService.getPersonalia(listOf(deltaker.id), onBehalfOf) } returns listOf(
            personalia(gradering = Gradering.SKJERMING, avvistGrunn = AvvistGrunn.AVVIST_SKJERMING),
        )

        val response = hentTabell()

        response.deltakerCelle(tilsagnMedDeltaker) shouldBe DataElement.Personalia(
            navn = "Skjermet",
            norskIdent = null,
            gradering = DataElement.Personalia.Gradering.SKJERMING,
        )
    }

    test("viser Ukjent når personalia mangler") {
        lagreRoller(Rolle.OKONOMI_LES)
        coEvery { personaliaService.getPersonalia(listOf(deltaker.id), onBehalfOf) } returns emptyList()

        val response = hentTabell()

        response.deltakerCelle(tilsagnMedDeltaker) shouldBe DataElement.Personalia(
            navn = "Ukjent",
            norskIdent = null,
            gradering = null,
        )
    }
})
