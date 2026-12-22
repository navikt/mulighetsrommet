package no.nav.mulighetsrommet.api.arrangorflate.service

import arrow.core.Either
import arrow.core.left
import arrow.core.nel
import arrow.core.raise.context.bind
import arrow.core.raise.context.either
import arrow.core.raise.context.raise
import arrow.core.right
import no.nav.mulighetsrommet.api.ApiDatabase
import no.nav.mulighetsrommet.api.QueryContext
import no.nav.mulighetsrommet.api.TransactionalQueryContext
import no.nav.mulighetsrommet.api.arrangorflate.model.ArrangorflateOpprettUtbetaling
import no.nav.mulighetsrommet.api.arrangorflate.model.ArrangorflateUtbetaling
import no.nav.mulighetsrommet.api.arrangorflate.model.AvtaltPrisPerTimeOppfolgingData
import no.nav.mulighetsrommet.api.domain.arrangor.Betalingsreferanse
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingAvtale
import no.nav.mulighetsrommet.api.domain.tiltak.Prismodell
import no.nav.mulighetsrommet.api.utbetaling.model.AutomatisertUtbetalingResult
import no.nav.mulighetsrommet.api.utbetaling.model.Tilskuddstype
import no.nav.mulighetsrommet.api.utbetaling.model.UpsertUtbetaling
import no.nav.mulighetsrommet.api.utbetaling.model.Utbetaling
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregning
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerHeleUke
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerManed
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerUke
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningAvtaltPrisPerTimeOppfolging
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningFastSatsPerAvtaltTiltaksplassPerManed
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningFastSatsPerBenyttetPlassPerManed
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningFri
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingException
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingInputHelper
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingStatusType
import no.nav.mulighetsrommet.api.utbetaling.model.hentDeltakerAdvarslerForUtbetaling
import no.nav.mulighetsrommet.api.utbetaling.service.GenererUtbetalingService
import no.nav.mulighetsrommet.api.utbetaling.service.UtbetalingService
import no.nav.mulighetsrommet.api.utbetaling.task.JournalforUtbetaling
import no.nav.mulighetsrommet.clamav.Vedlegg
import no.nav.mulighetsrommet.model.Arrangor
import no.nav.mulighetsrommet.model.Kid
import no.nav.mulighetsrommet.model.Periode
import no.nav.mulighetsrommet.validation.FieldError
import no.nav.mulighetsrommet.validation.Validated
import no.nav.mulighetsrommet.validation.validation
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.time.LocalDate
import java.util.UUID

class ArrangorflateUtbetalingService(
    private val db: ApiDatabase,
    private val utbetalingService: UtbetalingService,
    private val genererUtbetalingService: GenererUtbetalingService,
    private val journalforUtbetaling: JournalforUtbetaling,
) {
    private val log: Logger = LoggerFactory.getLogger(javaClass)

    fun get(id: UUID): ArrangorflateUtbetaling? = db.session {
        return queries.arrangorflate.utbetaling.get(id)
    }

    fun getOrError(id: UUID): ArrangorflateUtbetaling = db.session {
        return queries.arrangorflate.utbetaling.getOrError(id)
    }

    fun getAvtaltPrisPerTimeOppfolgingData(gjennomforingId: UUID, periode: Periode): AvtaltPrisPerTimeOppfolgingData = db.session {
        val gjennomforing = queries.gjennomforing.getGjennomforingAvtaleOrError(gjennomforingId)
        return getAvtaltPrisPerTimeOppfolgingData(gjennomforing, periode)
    }

    suspend fun opprettUtbetaling(
        opprett: ArrangorflateOpprettUtbetaling,
    ): Validated<Utbetaling> = db.transaction {
        either {
            acquireAdvisoryLock("opprett-utbetaling:${opprett.id}")
            if (queries.utbetaling.get(opprett.id) != null) {
                raise(FieldError.of("Utbetalingen er allerede opprettet").nel())
            }

            val [tilskuddstype, beregning] = beregnUtbetaling(opprett).bind()

            val utbetaling = UpsertUtbetaling.Innsending(
                id = opprett.id,
                gjennomforingId = opprett.gjennomforingId,
                periode = opprett.periode,
                beregning = beregning,
                referanse = opprett.kidNummer?.let { Betalingsreferanse.KidNummer(it) },
                tilskuddstype = tilskuddstype,
                valgteTilsagn = opprett.valgteTilsagn,
            )
            scheduleJournalforUtbetaling(utbetaling.id, opprett.vedlegg)

            utbetalingService.opprettUtbetaling(utbetaling, Arrangor).bind()
        }
    }

    fun godkjentAvArrangor(
        utbetalingId: UUID,
        kid: Kid?,
        today: LocalDate = LocalDate.now(),
    ): Validated<AutomatisertUtbetalingResult> {
        val result = db.transaction {
            val utbetaling = getOrError(utbetalingId)
            if (utbetaling.status != UtbetalingStatusType.GENERERT) {
                return FieldError.of("Utbetalingen er allerede godkjent").nel().left()
            }

            if (utbetaling.periode.slutt > today) {
                return FieldError.of("Utbetalingen kan ikke godkjennes før perioden er passert").nel().left()
            }

            if (utbetaling.betalingsinformasjon == null) {
                return FieldError.of("Utbetalingen kan ikke godkjennes fordi kontonummer mangler.").nel().left()
            }

            val advarsler = hentDeltakerAdvarslerForUtbetaling(
                status = utbetaling.status,
                gjennomforingId = utbetaling.gjennomforing.id,
                periode = utbetaling.periode,
                beregning = utbetaling.beregning,
            )
            if (utbetaling.blokkeringer.contains(Utbetaling.Blokkering.UBEHANDLET_FORSLAG) || advarsler.isNotEmpty()) {
                return FieldError.of("Det finnes advarsler på deltakere som påvirker utbetalingen. Disse må fikses før utbetalingen kan sendes inn.")
                    .nel()
                    .left()
            }
            if (utbetaling.blokkeringer.contains(Utbetaling.Blokkering.MANGLER_TILSAGN)) {
                return FieldError.of("Det mangler tilsagn for utbetalingsperioden.")
                    .nel()
                    .left()
            }
            if (utbetaling.blokkeringer.isNotEmpty()) {
                return FieldError.of("Utbetalingen kan ikke godkjennes fordi det finnes blokkeringer.").nel().left()
            }
            scheduleJournalforUtbetaling(utbetalingId, listOf())
            utbetalingService.godkjentAvArrangor(utbetaling.id, kid?.let { kid -> Betalingsreferanse.KidNummer(kid) })
        }

        return result.map { tryAutomatisertUtbetaling(utbetalingId) }
    }

    fun avbrytUtbetaling(
        utbetalingId: UUID,
        begrunnelse: String,
    ): Either<List<FieldError>, ArrangorflateUtbetaling> = db.transaction {
        val utbetaling = getOrError(utbetalingId)
        if (!utbetaling.erAvbrytbar()) {
            return FieldError.of("Utbetalingen kan ikke avbrytes").nel().left()
        }

        utbetalingService.avbrytUtbetaling(utbetaling.id, begrunnelse, Arrangor).map { getOrError(utbetalingId) }
    }

    suspend fun regenererUtbetaling(
        utbetaling: ArrangorflateUtbetaling,
    ): Either<List<FieldError>, Unit> = validation {
        validate(utbetaling.erRegenererbarType()) {
            FieldError.of("Utbetalingen kan ikke regenereres")
        }
    }.map {
        genererUtbetalingService.regenererUtbetaling(utbetaling.id)
    }

    private fun QueryContext.getOrError(id: UUID): ArrangorflateUtbetaling {
        return queries.arrangorflate.utbetaling.getOrError(id)
    }

    context(tx: TransactionalQueryContext)
    private fun beregnUtbetaling(
        opprett: ArrangorflateOpprettUtbetaling,
    ): Either<List<FieldError>, Pair<Tilskuddstype, UtbetalingBeregning>> = with(tx) {
        val gjennomforing = queries.gjennomforing.getGjennomforingAvtaleOrError(opprett.gjennomforingId)
        return when (gjennomforing.prismodell) {
            is Prismodell.FastSatsPerBenyttetPlassPerManed,
            -> Pair(Tilskuddstype.TILTAK_INVESTERINGER, UtbetalingBeregningFri.from(opprett.pris)).right()

            is Prismodell.AnnenAvtaltPris,
            is Prismodell.TilsagnPerDeltaker,
            -> Pair(Tilskuddstype.TILTAK_DRIFTSTILSKUDD, UtbetalingBeregningFri.from(opprett.pris)).right()

            is Prismodell.AvtaltPrisPerTimeOppfolgingPerDeltaker,
            -> Pair(
                Tilskuddstype.TILTAK_DRIFTSTILSKUDD,
                getBeregningPrisPerTimeOppfolging(opprett, gjennomforing),
            ).right()

            is Prismodell.AvtaltPrisPerBenyttetPlassPerManed,
            is Prismodell.AvtaltPrisPerBenyttetPlassPerUke,
            is Prismodell.AvtaltPrisPerBenyttetPlassPerHeleUke,
            is Prismodell.FastSatsPerAvtaltPlassPerManed,
            is Prismodell.TilskuddTilOpplaering,
            is Prismodell.IngenKostnader,
            is Prismodell.AnskaffetEnkeltplass,
            -> FieldError.of("Kan ikke opprette utbetaling for denne tiltaksgjennomføringen").nel().left()
        }
    }

    private fun QueryContext.getBeregningPrisPerTimeOppfolging(
        opprett: ArrangorflateOpprettUtbetaling,
        gjennomforing: GjennomforingAvtale,
    ): UtbetalingBeregningAvtaltPrisPerTimeOppfolging {
        (
            val satser,
            val stengt = stengtHosArrangor,
            val deltakelser = deltakelsePerioder,
        ) = getAvtaltPrisPerTimeOppfolgingData(gjennomforing, opprett.periode)
        return UtbetalingBeregningAvtaltPrisPerTimeOppfolging.from(satser, stengt, deltakelser, opprett.pris)
    }

    private fun QueryContext.getAvtaltPrisPerTimeOppfolgingData(
        gjennomforing: GjennomforingAvtale,
        periode: Periode,
    ): AvtaltPrisPerTimeOppfolgingData {
        val satser = UtbetalingInputHelper.resolveAvtalteSatser(gjennomforing, periode)
        val stengtHosArrangor = UtbetalingInputHelper.resolveStengtHosArrangor(periode, gjennomforing.stengt)
        val deltakere = repository.deltaker.getByGjennomforing(gjennomforing.id)
        val deltakelsePerioder = UtbetalingInputHelper.resolveDeltakelsePerioder(deltakere, periode)
        return AvtaltPrisPerTimeOppfolgingData(satser, stengtHosArrangor, deltakere, deltakelsePerioder)
    }

    private fun TransactionalQueryContext.scheduleJournalforUtbetaling(utbetalingId: UUID, vedlegg: List<Vedlegg>) {
        journalforUtbetaling.schedule(JournalforUtbetaling.TaskData(utbetalingId, vedlegg), session)
    }

    private fun tryAutomatisertUtbetaling(utbetalingId: UUID): AutomatisertUtbetalingResult {
        val utbetaling = db.session { queries.utbetaling.getOrError(utbetalingId) }
        return try {
            when (utbetaling.beregning) {
                is UtbetalingBeregningFri,
                is UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerManed,
                is UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerUke,
                is UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerHeleUke,
                is UtbetalingBeregningAvtaltPrisPerTimeOppfolging,
                -> AutomatisertUtbetalingResult.FEIL_PRISMODELL

                is UtbetalingBeregningFastSatsPerAvtaltTiltaksplassPerManed -> db.transaction {
                    utbetalingService.automatisertUtbetalingFastSatsPerAvtaltTiltaksplassPerManed(utbetaling)
                }

                is UtbetalingBeregningFastSatsPerBenyttetPlassPerManed -> db.transaction {
                    utbetalingService.automatisertUtbetalingVedEttRelevantTilsagn(utbetaling.id)
                }
            }.also { result ->
                log.info("Automatisert utbetaling for utbetaling=${utbetaling.id} resulterte i: $result")
            }
        } catch (error: UtbetalingException) {
            log.error("Uventet valideringsfeil oppsto under utbetaling: ${error.errors}")
            AutomatisertUtbetalingResult.VALIDERINGSFEIL
        }
    }
}
