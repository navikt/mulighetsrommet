package no.nav.mulighetsrommet.api.tilskuddbehandling.task

import arrow.core.left
import arrow.core.right
import io.kotest.assertions.arrow.core.shouldBeLeft
import io.kotest.assertions.arrow.core.shouldBeRight
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import no.nav.mulighetsrommet.admin.arrangor.BetalingsinformasjonQuery
import no.nav.mulighetsrommet.api.ApiDatabase
import no.nav.mulighetsrommet.api.clients.teamdokumenthandtering.DokarkClient
import no.nav.mulighetsrommet.api.clients.teamdokumenthandtering.DokarkResponse
import no.nav.mulighetsrommet.api.clients.teamdokumenthandtering.DokdistClient
import no.nav.mulighetsrommet.api.clients.teamdokumenthandtering.DokdistRequest
import no.nav.mulighetsrommet.api.clients.teamdokumenthandtering.DokdistResponse
import no.nav.mulighetsrommet.api.domain.opplaring.Opplaeringtilskudd
import no.nav.mulighetsrommet.api.domain.personalia.Gradering
import no.nav.mulighetsrommet.api.domain.personalia.Personalia
import no.nav.mulighetsrommet.api.domain.testing.fixture.DeltakerFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavAnsattFixture
import no.nav.mulighetsrommet.api.fixtures.MulighetsrommetTestDomain
import no.nav.mulighetsrommet.api.pdfgen.PdfGenClient
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures
import no.nav.mulighetsrommet.api.tilsagn.model.GyldigTilsagnPeriode
import no.nav.mulighetsrommet.api.tilskuddbehandling.TilskuddBehandlingService
import no.nav.mulighetsrommet.api.tilskuddbehandling.db.BrukerUtbetalingType
import no.nav.mulighetsrommet.api.tilskuddbehandling.db.TilskuddMottakerType
import no.nav.mulighetsrommet.api.tilskuddbehandling.gyldigJournalpostValidator
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.TilskuddBehandlingRequest
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.TilskuddVedtakRequest
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.VedtakResultat
import no.nav.mulighetsrommet.api.utbetaling.api.ValutaBelopRequest
import no.nav.mulighetsrommet.api.utbetaling.service.PersonaliaService
import no.nav.mulighetsrommet.database.kotest.extensions.ApiDatabaseTestListener
import no.nav.mulighetsrommet.model.NavEnhetNummer
import no.nav.mulighetsrommet.model.NorskIdent
import no.nav.mulighetsrommet.model.Periode
import no.nav.mulighetsrommet.model.ProblemDetail
import no.nav.mulighetsrommet.model.Tiltakskode
import no.nav.mulighetsrommet.model.Valuta
import no.nav.mulighetsrommet.tokenprovider.AccessType
import java.time.LocalDate
import java.util.UUID

class VedtaksbrevTaskTest : FunSpec({
    val database = extension(ApiDatabaseTestListener())

    val behandlingId = UUID.randomUUID()
    val tilskuddId = UUID.randomUUID()
    val tilskuddVedtakId = UUID.randomUUID()
    val deltakerId = UUID.randomUUID()

    val personaliaService = mockk<PersonaliaService>()
    val betalingsinformasjon = mockk<BetalingsinformasjonQuery>(relaxed = true)

    beforeEach {
        MulighetsrommetTestDomain(
            ansatte = listOf(NavAnsattFixture.DonaldDuck, NavAnsattFixture.MikkeMus),
            gjennomforinger = listOf(
                GjennomforingDboFixtures.EnkelAmo.copy(
                    startDato = LocalDate.of(2026, 1, 1),
                    sluttDato = LocalDate.of(2026, 12, 31),
                ),
            ),
            deltakere = listOf(
                DeltakerFixtures.createDeltaker(id = deltakerId, gjennomforingId = GjennomforingDboFixtures.EnkelAmo.id),
            ),
        ).initialize(database.api)

        coEvery { personaliaService.getPersonalia(deltakerId, any()) } returns Personalia(
            deltakerId = deltakerId,
            norskIdent = NorskIdent("12345678901"),
            navn = "Test Testesen",
            oppfolgingEnhet = null,
            geografiskEnhet = null,
            region = null,
            gradering = Gradering.UGRADERT,
            avvistGrunn = null,
        )

        opprettOgGodkjennTilskudd(database.api, behandlingId, tilskuddVedtakId, tilskuddId)
    }

    afterEach {
        database.truncateAll()
    }

    test("journalforing setter journalpostid") {
        val pdfGenClient = mockk<PdfGenClient>()
        val dokarkClient = mockk<DokarkClient>()
        val distribuerVedtaksbrev = mockk<DistribuerVedtaksbrev>(relaxed = true)
        val pdfPayload = byteArrayOf(1)

        coEvery { pdfGenClient.getPdfDocument(any()) } returns pdfPayload.right()
        coEvery { dokarkClient.opprettJournalpost(any(), any()) } returns DokarkResponse(
            journalpostId = "121212",
            journalstatus = "ok",
            melding = null,
            journalpostferdigstilt = true,
            dokumenter = emptyList(),
        ).right()

        val task = JournalforVedtaksbrev(
            db = database.api,
            dokarkClient = dokarkClient,
            personaliaService = personaliaService,
            pdf = pdfGenClient,
            distribuerVedtaksbrev = distribuerVedtaksbrev,
        )

        task.journalfor(behandlingId).shouldBeRight()

        database.run {
            queries.tilskuddBehandling.getOrError(behandlingId).tilskuddVedtak[0].vedtakJournalpostId shouldBe "121212"
        }
    }

    test("journalforing feiler nar pdfgen feiler") {
        val pdfGenClient = mockk<PdfGenClient>()
        val dokarkClient = mockk<DokarkClient>()

        coEvery {
            pdfGenClient.getPdfDocument(any())
        } returns object : ProblemDetail() {
            override val type = "urn:pdfgenrs:error:generation-failed"
            override val title = "Internal Server Error"
            override val status = 500
            override val detail = "Generering feilet"
            override val instance = null
            override val extensions = null
        }.left()

        val task = JournalforVedtaksbrev(
            db = database.api,
            dokarkClient = dokarkClient,
            personaliaService = personaliaService,
            pdf = pdfGenClient,
            distribuerVedtaksbrev = mockk(relaxed = true),
        )

        task.journalfor(behandlingId).shouldBeLeft("Feil fra pdfgen: Generering feilet")
    }

    test("journalforing noop-er for revurdering") {
        val pdfGenClient = mockk<PdfGenClient>()
        val dokarkClient = mockk<DokarkClient>()
        val task = JournalforVedtaksbrev(
            db = database.api,
            dokarkClient = dokarkClient,
            personaliaService = personaliaService,
            pdf = pdfGenClient,
            distribuerVedtaksbrev = mockk(relaxed = true),
        )
        val service = TilskuddBehandlingService(
            gyldigTilsagnPeriode = GyldigTilsagnPeriode(
                Tiltakskode.entries.associateWith {
                    Periode(LocalDate.of(2025, 1, 1), LocalDate.of(2027, 1, 1))
                },
            ),
            db = database.api,
            journalforVedtaksbrev = mockk(relaxed = true),
            pdf = mockk(relaxed = true),
            journalpostValidator = gyldigJournalpostValidator(),
            personaliaService = mockk(relaxed = true),
            betalingsinformasjon = betalingsinformasjon,
        )

        val revurderingBehandlingId = service
            .revurderingOpphor(tilskuddVedtakId, behandlingId, NavAnsattFixture.DonaldDuck.navIdent)
            .shouldBeRight()

        val result = task.journalfor(revurderingBehandlingId).shouldBeRight()
        val noopResult = result.shouldBeInstanceOf<JournalForResultat.Noop>()
        noopResult.message shouldBe
            "Revurdering behandling er ikke implementert, journalføres ikke. BehandlingId: $revurderingBehandlingId"

        database.api.session {
            queries.tilskuddBehandling.getVedtakJournalpostId(revurderingBehandlingId) shouldBe null
        }

        coVerify(exactly = 0) { pdfGenClient.getPdfDocument(any()) }
        coVerify(exactly = 0) { dokarkClient.opprettJournalpost(any(), any()) }
    }

    test("distribuering sender journalpost til dokdist og lagrer bestillingsId") {
        val dokdistClient = mockk<DokdistClient>()

        database.api.transaction {
            queries.tilskuddBehandling.setJournalpostId(behandlingId, "121212")
        }

        coEvery {
            dokdistClient.distribuerJournalpost(
                journalpostId = "121212",
                accessType = AccessType.M2M,
                distribusjonstype = DokdistRequest.DistribusjonsType.VEDTAK,
                adresse = null,
                batchId = null,
            )
        } returns DokdistResponse(bestillingsId = "BEST-1").right()

        val task = DistribuerVedtaksbrev(
            db = database.api,
            dokdistClient = dokdistClient,
        )

        task.distribuerDok(behandlingId).shouldBeRight().bestillingsId shouldBe "BEST-1"

        database.api.session {
            queries.tilskuddBehandling.getVedtakJournalpostDistribueringId(behandlingId) shouldBe "BEST-1"
        }

        coVerify(exactly = 1) {
            dokdistClient.distribuerJournalpost(
                journalpostId = "121212",
                accessType = AccessType.M2M,
                distribusjonstype = DokdistRequest.DistribusjonsType.VEDTAK,
                adresse = null,
                batchId = null,
            )
        }
    }

    test("distribuering feiler nar vedtak mangler journalpost") {
        val task = DistribuerVedtaksbrev(
            db = database.api,
            dokdistClient = mockk(),
        )

        val error = kotlin.runCatching {
            task.distribuerDok(behandlingId)
        }.exceptionOrNull()

        error?.message shouldBe "Vedtak med behandling id=$behandlingId har ingen journalpostId, distribuering ikke mulig"
    }
})

private suspend fun opprettOgGodkjennTilskudd(
    db: ApiDatabase,
    behandlingId: UUID,
    tilskuddVedtakId: UUID,
    tilskuddId: UUID,
) {
    val request = TilskuddBehandlingRequest(
        id = behandlingId,
        gjennomforingId = GjennomforingDboFixtures.EnkelAmo.id,
        tilskuddVedtak = listOf(
            TilskuddVedtakRequest(
                id = tilskuddVedtakId,
                tilskuddId = tilskuddId,
                tilskuddOpplaeringType = Opplaeringtilskudd.Kode.SKOLEPENGER,
                soknadJournalpostId = "001",
                soknadDato = LocalDate.of(2024, 1, 15),
                periodeStart = "2026-01-01",
                periodeSlutt = "2026-07-01",
                kostnadssted = NavEnhetNummer("0502"),
                soknadBelop = ValutaBelopRequest(belop = 5000, valuta = Valuta.NOK),
                vedtakResultat = VedtakResultat.INNVILGELSE,
                kommentarVedtaksbrev = null,
                utbetalingMottaker = TilskuddMottakerType.BRUKER,
                brukerUtbetalingType = BrukerUtbetalingType.REFUSJON,
                arrangorReferanse = null,
                fakturanummer = null,
                kidNummer = null,
                belop = 5000,
                kommentarIntern = null,
            ),
        ),
    )

    val service = TilskuddBehandlingService(
        gyldigTilsagnPeriode = GyldigTilsagnPeriode(
            Tiltakskode.entries.associateWith {
                Periode(LocalDate.of(2025, 1, 1), LocalDate.of(2027, 1, 1))
            },
        ),
        db = db,
        journalforVedtaksbrev = mockk(relaxed = true),
        pdf = mockk(relaxed = true),
        journalpostValidator = gyldigJournalpostValidator(),
        personaliaService = mockk(relaxed = true),
        betalingsinformasjon = mockk(relaxed = true),
    )

    service.upsert(request, NavAnsattFixture.DonaldDuck.navIdent).shouldBeRight()
    service.godkjenn(request.id, NavAnsattFixture.MikkeMus.navIdent).shouldBeRight()
}
