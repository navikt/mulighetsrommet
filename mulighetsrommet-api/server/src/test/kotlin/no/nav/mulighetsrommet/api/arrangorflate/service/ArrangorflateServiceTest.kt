package no.nav.mulighetsrommet.api.arrangorflate.service

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.should
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import no.nav.mulighetsrommet.api.arrangorflate.ArrangorflateTestUtils
import no.nav.mulighetsrommet.api.arrangorflate.dto.ArrangorflateBeregning
import no.nav.mulighetsrommet.api.arrangorflate.dto.ArrangorflateFilterDirection
import no.nav.mulighetsrommet.api.arrangorflate.dto.ArrangorflateFilterType
import no.nav.mulighetsrommet.api.arrangorflate.dto.ArrangorflatePris
import no.nav.mulighetsrommet.api.arrangorflate.dto.ArrangorflateUtbetalingFilter
import no.nav.mulighetsrommet.api.arrangorflate.model.ArrangorflateUtbetaling
import no.nav.mulighetsrommet.api.arrangorflate.model.ArrangorflateUtbetalingStatus
import no.nav.mulighetsrommet.api.clients.kontoregisterOrganisasjon.KontoregisterOrganisasjonClient
import no.nav.mulighetsrommet.api.domain.personalia.Personalia
import no.nav.mulighetsrommet.api.domain.testing.fixture.ArrangorFixtures
import no.nav.mulighetsrommet.api.shared.Pagination
import no.nav.mulighetsrommet.api.tilsagn.db.TilsagnDbo
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningFastSatsPerBenyttetPlassPerManed
import no.nav.mulighetsrommet.api.utbetaling.service.PersonaliaService
import no.nav.mulighetsrommet.database.kotest.extensions.ApiDatabaseTestListener
import no.nav.mulighetsrommet.model.DataElement
import no.nav.mulighetsrommet.model.NOK
import no.nav.mulighetsrommet.model.Periode
import java.time.LocalDate
import java.util.UUID

class ArrangorflateServiceTest : FunSpec({
    val database = extension(ApiDatabaseTestListener())

    val deltaker = ArrangorflateTestUtils.createTestDeltaker()
    val tilsagn = ArrangorflateTestUtils.createTestTilsagn()
    val utbetaling = ArrangorflateTestUtils.createTestUtbetalingForhandsgodkjent(deltaker.id)
    val friUtbetaling = ArrangorflateTestUtils.createTestUtbetalingFri()
    val kontoregisterOrganisasjon = mockk<KontoregisterOrganisasjonClient>(relaxed = true)

    val domain = ArrangorflateTestUtils.createTestDomain(
        deltaker = deltaker,
        tilsagn = tilsagn,
        utbetalinger = listOf(utbetaling, friUtbetaling),
    )
    val personaliaService = mockk<PersonaliaService>()
    coEvery { personaliaService.getPersonalia(any<List<UUID>>(), any()) } returns emptyList()

    beforeEach {
        domain.initialize(database.api)
    }

    fun createService() = ArrangorflateService(
        database.api,
        personaliaService,
        kontoregisterOrganisasjon,
    )

    afterEach {
        database.truncateAll()
    }

    test("getUtbetaling should return utbetaling by ID") {
        val arrangorflateService = createService()

        val result = arrangorflateService.getUtbetaling(utbetaling.id)

        result.shouldNotBeNull()
        result.id shouldBe utbetaling.id

        result.beregning.shouldBeInstanceOf<UtbetalingBeregningFastSatsPerBenyttetPlassPerManed>().should {
            it.output.pris shouldBe 10000.NOK
        }
    }

    test("getArrangorflateTilsagnTilUtbetaling should return tilsagn for given gjennomforing and period") {
        val arrangorflateService = createService()

        val u = arrangorflateService.getUtbetaling(utbetaling.id)!!
        val result = arrangorflateService.getTilsagnTilUtbetaling(
            u.copy(periode = Periode(LocalDate.of(2024, 7, 1), LocalDate.of(2024, 8, 1))),
        )

        result shouldHaveSize 1
        result[0].id shouldBe tilsagn.id
    }

    test("toArrangorflateUtbetaling returnerer ingen valgte tilsagn når innsending mangler") {
        val service = createService()
        val krav = service.getUtbetaling(utbetaling.id).shouldNotBeNull().copy(innsending = null)

        val result = service.toArrangorflateUtbetaling(krav, today = LocalDate.of(2024, 8, 1))

        result.valgteTilsagn shouldBe emptyList()
        result.detaljer.valgteTilsagn.shouldBeNull()
    }

    test("toArrangorflateUtbetaling returnerer ingen valgte tilsagn når settet er tomt") {
        val service = createService()
        val krav = service.getUtbetaling(utbetaling.id).shouldNotBeNull().copy(
            innsending = ArrangorflateUtbetaling.Innsending(
                tidspunkt = LocalDate.of(2024, 7, 31).atStartOfDay(),
                valgteTilsagn = emptySet(),
            ),
        )

        val result = service.toArrangorflateUtbetaling(krav, today = LocalDate.of(2024, 8, 1))

        result.valgteTilsagn shouldBe emptyList()
        result.detaljer.valgteTilsagn.shouldBeNull()
    }

    test("toArrangorflateUtbetaling returnerer tilsagnet som er valgt ved innsending") {
        val service = createService()
        val krav = service.getUtbetaling(utbetaling.id).shouldNotBeNull().copy(
            innsending = ArrangorflateUtbetaling.Innsending(
                tidspunkt = LocalDate.of(2024, 7, 31).atStartOfDay(),
                valgteTilsagn = setOf(tilsagn.id),
            ),
        )

        val result = service.toArrangorflateUtbetaling(krav, today = LocalDate.of(2024, 8, 1))

        result.valgteTilsagn.map { it.id } shouldBe listOf(tilsagn.id)
        val tabell = result.detaljer.valgteTilsagn.shouldNotBeNull()
        tabell.columns.map { it.label } shouldBe listOf("Deltakere", "Type", "Enhet", "Periode", "Totalbeløp", "Gjenstående beløp")
        tabell.rows.single().cells["deltakere"].shouldBeNull()
        tabell.rows.single().cells["type"] shouldBe DataElement.Link("Tilsagn (A-2025/1-1)", "/976663934/tilsagn/${tilsagn.id}")
    }

    test("toArrangorflateUtbetaling skjuler deltakere på valgt tilsagn fra og med 12 uker etter innsending") {
        database.api.session {
            queries.tilsagn.upsert(
                tilsagn.copy(deltakere = listOf(TilsagnDbo.Deltaker(deltaker.id, innholdAnnet = null))),
            )
        }
        val personalia = mockk<Personalia> {
            every { deltakerId } returns deltaker.id
            every { navn() } returns "Testdeltaker"
            every { norskIdent() } returns null
        }
        val lokalPersonaliaService = mockk<PersonaliaService> {
            coEvery { getPersonalia(listOf(deltaker.id), PersonaliaService.OnBehalfOf.Arrangor) } returns listOf(personalia)
            coEvery { getPersonalia(emptyList<UUID>(), PersonaliaService.OnBehalfOf.Arrangor) } returns emptyList()
        }
        val service = ArrangorflateService(database.api, lokalPersonaliaService, kontoregisterOrganisasjon)
        val krav = service.getUtbetaling(utbetaling.id).shouldNotBeNull().copy(
            innsending = ArrangorflateUtbetaling.Innsending(
                tidspunkt = LocalDate.of(2024, 8, 1).atStartOfDay(),
                valgteTilsagn = setOf(tilsagn.id),
            ),
        )

        val dagenFor = service.toArrangorflateUtbetaling(krav, today = LocalDate.of(2024, 10, 23))
        dagenFor.valgteTilsagn.map { it.id } shouldBe listOf(tilsagn.id)
        dagenFor.valgteTilsagn.single().deltakere shouldHaveSize 1
        val tabellDagenFor = dagenFor.detaljer.valgteTilsagn.shouldNotBeNull()
        tabellDagenFor.columns.first().label shouldBe "Deltakere"
        tabellDagenFor.rows.single().cells["deltakere"] shouldBe DataElement.Personalia("Testdeltaker", norskIdent = null, gradering = null)

        val etterTolvUker = service.toArrangorflateUtbetaling(krav, today = LocalDate.of(2024, 10, 24))
        etterTolvUker.valgteTilsagn.map { it.id } shouldBe listOf(tilsagn.id)
        etterTolvUker.valgteTilsagn.single().deltakere shouldBe emptyList()
        val tabellEtterTolvUker = etterTolvUker.detaljer.valgteTilsagn.shouldNotBeNull()
        tabellEtterTolvUker.columns.map { it.label } shouldBe listOf("Type", "Enhet", "Periode", "Totalbeløp", "Gjenstående beløp")
        tabellEtterTolvUker.rows.single().cells.keys shouldNotContain "deltakere"
    }

    test("valgte tilsagn til PDF hentes uten deltakeroppslag og avgrenses til gjennomføringen") {
        database.api.session {
            queries.tilsagn.upsert(
                tilsagn.copy(deltakere = listOf(TilsagnDbo.Deltaker(deltaker.id, innholdAnnet = null))),
            )
        }
        val personaliaUtenOppslag = mockk<PersonaliaService>()
        val service = ArrangorflateService(database.api, personaliaUtenOppslag, kontoregisterOrganisasjon)
        val krav = service.getUtbetaling(utbetaling.id).shouldNotBeNull().copy(
            innsending = ArrangorflateUtbetaling.Innsending(
                tidspunkt = LocalDate.of(2024, 8, 1).atStartOfDay(),
                valgteTilsagn = setOf(tilsagn.id),
            ),
        )
        val annenGjennomforing = krav.copy(
            gjennomforing = krav.gjennomforing.copy(id = UUID.fromString("00000000-0000-0000-0000-000000000001")),
        )

        val valgteTilsagn = service.getValgteTilsagnTilUtbetaling(krav, DeltakerOppslag.Ingen)
        val tilsagnFraAnnenGjennomforing = service.getValgteTilsagnTilUtbetaling(annenGjennomforing, DeltakerOppslag.Ingen)

        valgteTilsagn.single().id shouldBe tilsagn.id
        valgteTilsagn.single().deltakere shouldBe emptyList()
        tilsagnFraAnnenGjennomforing shouldBe emptyList()
        coVerify(exactly = 0) { personaliaUtenOppslag.getPersonalia(any<List<UUID>>(), any()) }
    }

    test("getAdvarsler should return empty list when no advarsler exists") {
        val arrangorflateService = createService()

        val utbetalingDto = arrangorflateService.getUtbetaling(utbetaling.id)!!
        val result = arrangorflateService.getAdvarsler(utbetalingDto)
        result shouldHaveSize 0
    }

    test("mapUtbetalingToArrangorflateUtbetaling should have status KLAR_FOR_GODKJENNING") {
        val arrangorflateService = createService()
        val result = arrangorflateService.toArrangorflateUtbetaling(
            arrangorflateService.getUtbetaling(utbetaling.id)!!,
        )
        result.id shouldBe utbetaling.id
        result.status shouldBe ArrangorflateUtbetalingStatus.KLAR_FOR_GODKJENNING
    }

    test("mapUtbetalingToArrangorflateUtbetaling should convert a fri utbetaling") {
        val arrangorflateService = createService()
        var utbetaling = arrangorflateService.getUtbetaling(friUtbetaling.id)!!
        val result = arrangorflateService.toArrangorflateUtbetaling(
            utbetaling,
        )

        result.id shouldBe friUtbetaling.id
        result.status shouldBe ArrangorflateUtbetalingStatus.KLAR_FOR_GODKJENNING
        result.beregning.shouldBeInstanceOf<ArrangorflateBeregning> {
            it.pris shouldBe ArrangorflatePris.Beregnet(5000.NOK)
            it.displayName shouldBe "Annen avtalt pris"
        }
    }

    test("toArrangorflateUtbetaling skal inkludere beregning med deltakelser for nylig innsendt utbetaling") {
        val arrangorflateService = createService()

        val date = LocalDate.now()
        val godkjentAvArrangorUtbetaling = arrangorflateService.getUtbetaling(utbetaling.id)!!.copy(
            innsending = ArrangorflateUtbetaling.Innsending(tidspunkt = date.atStartOfDay().minusDays(1), valgteTilsagn = emptySet()),
        )
        val result = arrangorflateService.toArrangorflateUtbetaling(
            godkjentAvArrangorUtbetaling,
            today = date,
        )

        result.shouldNotBeNull()
        result.status shouldBe ArrangorflateUtbetalingStatus.KLAR_FOR_GODKJENNING
        result.beregning.shouldBeInstanceOf<ArrangorflateBeregning> {
            it.deltakelser!!.rows shouldHaveSize 1
        }
    }

    test("toArrangorflateUtbetaling skal ikke inkludere beregning med deltakelser 12 uker etter innsending") {
        val arrangorflateService = createService()

        val date = LocalDate.now()
        val godkjentAvArrangorUtbetaling = arrangorflateService.getUtbetaling(utbetaling.id)!!.copy(
            innsending = ArrangorflateUtbetaling.Innsending(tidspunkt = date.atStartOfDay().minusWeeks(12), valgteTilsagn = emptySet()),
        )
        val result = arrangorflateService.toArrangorflateUtbetaling(
            godkjentAvArrangorUtbetaling,
            today = date,
        )

        result.shouldNotBeNull()
        result.status shouldBe ArrangorflateUtbetalingStatus.KLAR_FOR_GODKJENNING
        result.beregning.shouldBeInstanceOf<ArrangorflateBeregning> {
            it.deltakelser.shouldBeNull()
        }
    }

    test("getAllUtbetalingKompakt returnerer aktive utbetalinger for gitt arrangør") {
        val arrangorflateService = createService()

        val filter = ArrangorflateUtbetalingFilter(
            arrangorer = setOf(ArrangorflateTestUtils.underenhet.organisasjonsnummer),
            type = ArrangorflateFilterType.AKTIVE,
        )
        val (totalCount, items) = arrangorflateService.getAllUtbetalingKompakt(filter)

        totalCount shouldBe 2
        items shouldHaveSize 2

        val forhandsgodkjent = items.first { it.id == utbetaling.id }
        forhandsgodkjent.pris shouldBe ArrangorflatePris.Beregnet(10000.NOK)

        val fri = items.first { it.id == friUtbetaling.id }
        fri.pris shouldBe ArrangorflatePris.Beregnet(5000.NOK)
    }

    test("getAllUtbetalingKompakt returnerer tom liste for historiske når alle utbetalinger er aktive") {
        val arrangorflateService = createService()

        val filter = ArrangorflateUtbetalingFilter(
            arrangorer = setOf(ArrangorflateTestUtils.underenhet.organisasjonsnummer),
            type = ArrangorflateFilterType.HISTORISKE,
            pagination = Pagination.of(1, 50),
        )
        arrangorflateService.getAllUtbetalingKompakt(filter).totalCount shouldBe 0
    }

    test("getAllUtbetalingKompakt returnerer tom liste for ukjent arrangør") {
        val arrangorflateService = createService()

        val filter = ArrangorflateUtbetalingFilter(
            arrangorer = setOf(ArrangorFixtures.underenhet2.organisasjonsnummer),
            type = ArrangorflateFilterType.AKTIVE,
        )
        arrangorflateService.getAllUtbetalingKompakt(filter).totalCount shouldBe 0
    }

    test("getAllUtbetalingKompakt filtrerer på søketekst") {
        val arrangorflateService = createService()

        val filterMedTreff = ArrangorflateUtbetalingFilter(
            arrangorer = setOf(ArrangorflateTestUtils.underenhet.organisasjonsnummer),
            sok = "Arbeidsfor",
        )
        arrangorflateService.getAllUtbetalingKompakt(filterMedTreff).totalCount shouldBe 2

        val filterUtenTreff = ArrangorflateUtbetalingFilter(
            arrangorer = setOf(ArrangorflateTestUtils.underenhet.organisasjonsnummer),
            sok = "finnes-ikke-abc123",
            type = ArrangorflateFilterType.AKTIVE,
        )
        arrangorflateService.getAllUtbetalingKompakt(filterUtenTreff).totalCount shouldBe 0
    }

    test("getAllUtbetalingKompakt sorterer på beløp stigende") {
        val arrangorflateService = createService()

        val filter = ArrangorflateUtbetalingFilter(
            arrangorer = setOf(ArrangorflateTestUtils.underenhet.organisasjonsnummer),
            type = ArrangorflateFilterType.AKTIVE,
            orderBy = ArrangorflateUtbetalingFilter.OrderBy.PRIS,
            direction = ArrangorflateFilterDirection.ASC,
        )
        val (totalCount, items) = arrangorflateService.getAllUtbetalingKompakt(filter)

        totalCount shouldBe 2
        items[0].id shouldBe friUtbetaling.id
        items[0].pris shouldBe ArrangorflatePris.Beregnet(5000.NOK)
        items[1].id shouldBe utbetaling.id
        items[1].pris shouldBe ArrangorflatePris.Beregnet(10000.NOK)
    }

    test("getAllUtbetalingKompakt paginerer resultater riktig") {
        val arrangorflateService = createService()

        val filter = ArrangorflateUtbetalingFilter(
            arrangorer = setOf(ArrangorflateTestUtils.underenhet.organisasjonsnummer),
            type = ArrangorflateFilterType.AKTIVE,
            pagination = Pagination.of(1, 1),
        )
        val (totalCount, items) = arrangorflateService.getAllUtbetalingKompakt(filter)

        totalCount shouldBe 2
        items shouldHaveSize 1
    }
})
