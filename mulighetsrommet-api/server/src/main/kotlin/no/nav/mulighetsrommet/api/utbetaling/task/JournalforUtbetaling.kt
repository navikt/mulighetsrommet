package no.nav.mulighetsrommet.api.utbetaling.task

import arrow.core.Either
import arrow.core.flatMap
import com.github.kagkarlsson.scheduler.task.helper.OneTimeTask
import com.github.kagkarlsson.scheduler.task.helper.Tasks
import kotlinx.serialization.Serializable
import kotliquery.TransactionalSession
import no.nav.mulighetsrommet.api.ApiDatabase
import no.nav.mulighetsrommet.api.arrangorflate.dto.UtbetalingsdetaljerDto
import no.nav.mulighetsrommet.api.arrangorflate.service.DeltakerOppslag
import no.nav.mulighetsrommet.api.arrangorflate.service.UtbetalingsdetaljerMapper
import no.nav.mulighetsrommet.api.arrangorflate.service.getValgteTilsagnTilUtbetaling
import no.nav.mulighetsrommet.api.clients.teamdokumenthandtering.DokarkClient
import no.nav.mulighetsrommet.api.clients.teamdokumenthandtering.DokarkResponse
import no.nav.mulighetsrommet.api.clients.teamdokumenthandtering.Journalpost
import no.nav.mulighetsrommet.api.pdfgen.PdfGenClient
import no.nav.mulighetsrommet.api.utbetaling.mapper.UbetalingToPdfDocumentContentMapper
import no.nav.mulighetsrommet.api.utbetaling.model.Utbetaling
import no.nav.mulighetsrommet.api.utbetaling.service.PersonaliaService
import no.nav.mulighetsrommet.clamav.Vedlegg
import no.nav.mulighetsrommet.model.JournalpostId
import no.nav.mulighetsrommet.serializers.UUIDSerializer
import no.nav.mulighetsrommet.tasks.executeSuspend
import no.nav.mulighetsrommet.tasks.transactionalSchedulerClient
import no.nav.mulighetsrommet.tokenprovider.AccessType
import org.slf4j.LoggerFactory
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

class JournalforUtbetaling(
    private val db: ApiDatabase,
    private val dokarkClient: DokarkClient,
    private val personaliaService: PersonaliaService,
    private val pdf: PdfGenClient,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    @Serializable
    data class TaskData(
        @Serializable(with = UUIDSerializer::class)
        val utbetalingId: UUID,
        val vedlegg: List<Vedlegg>,
    )

    val task: OneTimeTask<TaskData> = Tasks
        .oneTime(javaClass.simpleName, TaskData::class.java)
        .executeSuspend { inst, _ ->
            journalfor(inst.data.utbetalingId, inst.data.vedlegg).onLeft { message ->
                throw Exception("Feil ved journalføring av utbetaling med id=${inst.data.utbetalingId}: $message")
            }
        }

    fun schedule(data: TaskData, tx: TransactionalSession, startTime: Instant = Instant.now()): UUID {
        val id = data.utbetalingId
        val instance = task.instance(id.toString(), data)
        val client = transactionalSchedulerClient(task, tx.connection.underlying)
        client.scheduleIfNotExists(instance, startTime)
        return id
    }

    suspend fun journalfor(id: UUID, vedlegg: List<Vedlegg>): Either<String, DokarkResponse> = db.session {
        logger.info("Journalfører utbetaling med id: $id")

        val utbetaling = queries.utbetaling.getOrError(id)
        val gjennomforing = queries.gjennomforing.getGjennomforingAvtaleOrError(utbetaling.gjennomforing.id)
        val fagsakId = gjennomforing.lopenummer.value
        val arrangorflateUtbetaling = queries.arrangorflate.utbetaling.getOrError(id)
        val valgteTilsagn = getValgteTilsagnTilUtbetaling(arrangorflateUtbetaling, DeltakerOppslag.Ingen)
        val detaljer = UtbetalingsdetaljerMapper.utenPersonopplysninger(arrangorflateUtbetaling, emptyList(), valgteTilsagn)

        generatePdf(utbetaling, detaljer)
            .flatMap { pdf ->
                val journalpost = utbetalingJournalpost(pdf, utbetaling.id, utbetaling.arrangor, fagsakId, vedlegg)
                dokarkClient
                    .opprettJournalpost(journalpost, AccessType.M2M)
                    .mapLeft { error -> "Feil fra dokark: ${error.message}" }
            }
            .onRight { response ->
                queries.utbetaling.setJournalpostId(id, JournalpostId(response.journalpostId))
            }
    }

    private suspend fun generatePdf(
        utbetaling: Utbetaling,
        detaljer: UtbetalingsdetaljerDto,
    ): Either<String, ByteArray> {
        val deltakelseIds = utbetaling.beregning.deltakelsePerioder().map { it.deltakelseId }
        val personalia = personaliaService.getPersonalia(deltakelseIds, PersonaliaService.OnBehalfOf.System)

        val content = UbetalingToPdfDocumentContentMapper.toJournalpostPdfContent(
            detaljer = detaljer,
            utbetaling = utbetaling,
            personalia = personalia,
        )
        return pdf
            .getPdfDocument(content)
            .mapLeft { error -> "Feil fra pdfgen: ${error.detail}" }
    }
}

fun utbetalingJournalpost(
    pdf: ByteArray,
    utbetalingId: UUID,
    arrangor: Utbetaling.Arrangor,
    fagsakId: String,
    vedlegg: List<Vedlegg>,
): Journalpost = Journalpost(
    tittel = "Utbetaling",
    journalposttype = "INNGAAENDE",
    avsenderMottaker = Journalpost.AvsenderMottaker(
        id = arrangor.organisasjonsnummer.value,
        idType = "ORGNR",
        navn = arrangor.navn,
    ),
    bruker = Journalpost.Bruker(
        id = arrangor.organisasjonsnummer.value,
        idType = "ORGNR",
    ),
    tema = "TIL",
    datoMottatt = LocalDateTime.now().toString(),
    dokumenter = listOf(
        Journalpost.Dokument(
            tittel = "Utbetaling",
            dokumentvarianter = listOf(
                Journalpost.Dokument.Dokumentvariant(
                    "PDFA",
                    pdf,
                    "ARKIV",
                ),
            ),
        ),
    ) + vedlegg.mapNotNull {
        if (it.content.content.isEmpty()) {
            null
        } else {
            Journalpost.Dokument(
                tittel = it.filename,
                dokumentvarianter = listOf(
                    Journalpost.Dokument.Dokumentvariant(
                        "PDF",
                        it.content.content,
                        "ARKIV",
                    ),
                ),
            )
        }
    },
    eksternReferanseId = utbetalingId.toString(),
    journalfoerendeEnhet = "9999", // Automatisk journalføring
    kanal = "NAV_NO", // Påkrevd for INNGAENDE. Se https://confluence.adeo.no/display/BOA/Mottakskanal
    sak = Journalpost.Sak(
        sakstype = Journalpost.Sak.Sakstype.FAGSAK,
        fagsakId = fagsakId,
        fagsaksystem = Journalpost.Sak.Fagsaksystem.TILTAKSADMINISTRASJON,
    ),
)
