package no.nav.mulighetsrommet.api.utbetaling.task

import arrow.core.left
import arrow.core.right
import io.kotest.assertions.arrow.core.shouldBeLeft
import io.kotest.assertions.arrow.core.shouldBeRight
import io.kotest.assertions.throwables.shouldThrowExactly
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.should
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import io.mockk.slot
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotliquery.queryOf
import no.nav.mulighetsrommet.api.clients.teamdokumenthandtering.DokarkClient
import no.nav.mulighetsrommet.api.clients.teamdokumenthandtering.DokarkError
import no.nav.mulighetsrommet.api.clients.teamdokumenthandtering.DokarkResponse
import no.nav.mulighetsrommet.api.domain.arrangor.Betalingsinformasjon
import no.nav.mulighetsrommet.api.domain.testing.fixture.ArrangorFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.AvtaleFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavAnsattFixture
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.TiltakstypeFixtures
import no.nav.mulighetsrommet.api.fixtures.MulighetsrommetTestDomain
import no.nav.mulighetsrommet.api.fixtures.UtbetalingFixtures
import no.nav.mulighetsrommet.api.pdfgen.PdfDocumentContent
import no.nav.mulighetsrommet.api.pdfgen.PdfGenClient
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingStatusType
import no.nav.mulighetsrommet.api.utbetaling.service.PersonaliaService
import no.nav.mulighetsrommet.database.kotest.extensions.ApiDatabaseTestListener
import no.nav.mulighetsrommet.model.JournalpostId
import no.nav.mulighetsrommet.model.Kontonummer
import no.nav.mulighetsrommet.model.ProblemDetail
import java.util.UUID

class JournalforUtbetalingTest : FunSpec({
    val database = extension(ApiDatabaseTestListener())

    val hovedenhet = ArrangorFixtures.hovedenhet
    val underenhet = ArrangorFixtures.underenhet1

    val utbetaling = UtbetalingFixtures.utbetaling1.copy(
        status = UtbetalingStatusType.TIL_BEHANDLING,
        betalingsinformasjon = Betalingsinformasjon.BBan(Kontonummer("12312312312"), null),
    )

    val domain = MulighetsrommetTestDomain(
        navEnheter = listOf(NavEnhetFixtures.Innlandet, NavEnhetFixtures.Gjovik),
        ansatte = listOf(NavAnsattFixture.DonaldDuck, NavAnsattFixture.MikkeMus),
        tiltakstyper = listOf(TiltakstypeFixtures.AFT),
        avtaler = listOf(
            AvtaleFixtures.AFT,
        ),
        gjennomforinger = listOf(GjennomforingDboFixtures.AFT1.copy(arrangorId = underenhet.id)),
        deltakere = emptyList(),
        arrangorer = listOf(hovedenhet, underenhet),
        utbetalinger = listOf(utbetaling),
    )

    beforeSpec {
        domain.initialize(database.api)
    }

    val pdfGenClient = mockk<PdfGenClient>()
    val dokarkClient = mockk<DokarkClient>()
    val personaliaService = mockk<PersonaliaService>()

    coEvery { personaliaService.getPersonalia(any<List<UUID>>(), any()) } returns emptyList()

    fun createTask() = JournalforUtbetaling(
        db = database.api,
        dokarkClient = dokarkClient,
        personaliaService = personaliaService,
        pdf = pdfGenClient,
    )

    test("blir ikke journalført når pdfgen feiler") {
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

        val task = createTask()

        task.journalfor(utbetaling.id, emptyList())
            .shouldBeLeft("Feil fra pdfgen: Generering feilet")
    }

    test("blir ikke journalført når dokark feiler") {
        coEvery { pdfGenClient.getPdfDocument(any()) } returns ":)".toByteArray().right()
        coEvery { dokarkClient.opprettJournalpost(any(), any()) } returns DokarkError(
            "Feilet å laste opp til joark",
        ).left()

        val task = createTask()

        task.journalfor(utbetaling.id, emptyList()).shouldBeLeft("Feil fra dokark: Feilet å laste opp til joark")
    }

    test("vellykket journalføring setter journalpost_id") {
        coEvery { pdfGenClient.getPdfDocument(any()) } returns ":)".toByteArray().right()
        coEvery { dokarkClient.opprettJournalpost(any(), any()) } returns DokarkResponse(
            journalpostId = "123",
            journalstatus = "ok",
            melding = null,
            journalpostferdigstilt = true,
            dokumenter = emptyList(),
        ).right()

        val task = createTask()

        task.journalfor(utbetaling.id, emptyList()).shouldBeRight().should {
            it.journalpostId shouldBe "123"
        }

        database.run {
            queries.utbetaling.getOrError(utbetaling.id).journalpostId shouldBe JournalpostId("123")
        }
    }

    test("forsinket journalføring utelater avvikskommentar fra pdf") {
        val kommentarAvvik = "Kommentar som bare skal vises til arrangøren"
        val utbetalingId = UUID.randomUUID()
        val forsinketUtbetaling = utbetaling.copy(
            id = utbetalingId,
            status = UtbetalingStatusType.FERDIG_BEHANDLET,
        )
        domain.copy(utbetalinger = listOf(forsinketUtbetaling)).initialize(database.api)
        database.run {
            queries.utbetaling.setKommentarAvvik(utbetalingId, kommentarAvvik)
        }

        val pdfContent = slot<PdfDocumentContent>()
        coEvery { pdfGenClient.getPdfDocument(capture(pdfContent)) } coAnswers { "PDF".toByteArray().right() }
        coEvery { dokarkClient.opprettJournalpost(any(), any()) } returns DokarkResponse(
            journalpostId = "456",
            journalstatus = "ok",
            melding = null,
            journalpostferdigstilt = true,
            dokumenter = emptyList(),
        ).right()

        val result = createTask().journalfor(utbetalingId, emptyList()).shouldBeRight()

        result.journalpostId shouldBe "456"
        val encodedPdfContent = Json.encodeToString<PdfDocumentContent>(pdfContent.captured)
        encodedPdfContent.contains(kommentarAvvik) shouldBe false
        encodedPdfContent.contains("Kommentar fra Nav") shouldBe false
    }

    test("task scheduleres ikke hvis transaction rulles tilbake") {
        val task = createTask()

        val exception = shouldThrowExactly<Exception> {
            database.run {
                task.schedule(JournalforUtbetaling.TaskData(utbetaling.id, emptyList()), session)
                throw Exception("Test")
            }
        }
        exception.message shouldBe "Test"

        database.run {
            session.list(queryOf("select task_name from scheduled_tasks")) { it.string("task_name") } shouldBe emptyList()
        }
    }

    test("task scheduleres hvis transaction går bra") {
        val task = createTask()

        database.run {
            task.schedule(JournalforUtbetaling.TaskData(utbetaling.id, emptyList()), session)
        }

        database.run {
            session.single(queryOf("select task_name from scheduled_tasks")) { it.string("task_name") } shouldBe "JournalforUtbetaling"
        }
    }
})
