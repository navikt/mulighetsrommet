package no.nav.mulighetsrommet.api.arrangorflate.service

import arrow.core.Either
import no.nav.mulighetsrommet.api.ApiDatabase
import no.nav.mulighetsrommet.api.QueryContext
import no.nav.mulighetsrommet.api.arrangorflate.dto.ArrangforflateUtbetalingLinje
import no.nav.mulighetsrommet.api.arrangorflate.dto.ArrangorflateNavEnhetDto
import no.nav.mulighetsrommet.api.arrangorflate.dto.ArrangorflateTilsagnDto
import no.nav.mulighetsrommet.api.arrangorflate.dto.ArrangorflateTilsagnSummary
import no.nav.mulighetsrommet.api.arrangorflate.dto.ArrangorflateUtbetalingDto
import no.nav.mulighetsrommet.api.arrangorflate.dto.ArrangorflateUtbetalingFilter
import no.nav.mulighetsrommet.api.arrangorflate.dto.AvbrytStatus
import no.nav.mulighetsrommet.api.arrangorflate.dto.Avbrytelse
import no.nav.mulighetsrommet.api.arrangorflate.dto.RegenererStatus
import no.nav.mulighetsrommet.api.arrangorflate.model.ArrangorflateUtbetaling
import no.nav.mulighetsrommet.api.arrangorflate.model.ArrangorflateUtbetalingKompakt
import no.nav.mulighetsrommet.api.arrangorflate.model.ArrangorflateUtbetalingStatus
import no.nav.mulighetsrommet.api.clients.kontoregisterOrganisasjon.KontonummerRegisterOrganisasjonError
import no.nav.mulighetsrommet.api.clients.kontoregisterOrganisasjon.KontoregisterOrganisasjonClient
import no.nav.mulighetsrommet.api.shared.PaginatedResult
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnStatus
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnType
import no.nav.mulighetsrommet.api.utbetaling.model.DeltakerAdvarsel
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingStatusType
import no.nav.mulighetsrommet.api.utbetaling.model.hentDeltakerAdvarslerForUtbetaling
import no.nav.mulighetsrommet.api.utbetaling.service.PersonaliaService
import no.nav.mulighetsrommet.api.utils.DatoUtils.tilNorskLocalDateTime
import no.nav.mulighetsrommet.model.Kontonummer
import no.nav.mulighetsrommet.model.Organisasjonsnummer
import java.time.LocalDate
import java.util.UUID

val TILSAGN_STATUS_RELEVANT_FOR_ARRANGOR = listOf(
    TilsagnStatus.GODKJENT,
    TilsagnStatus.TIL_ANNULLERING,
    TilsagnStatus.ANNULLERT,
    TilsagnStatus.OPPGJORT,
    TilsagnStatus.TIL_OPPGJOR,
)

class ArrangorflateService(
    private val db: ApiDatabase,
    private val personaliaService: PersonaliaService,
    private val kontoregisterOrganisasjonClient: KontoregisterOrganisasjonClient,
) {

    fun getAllUtbetalingKompakt(filter: ArrangorflateUtbetalingFilter): PaginatedResult<ArrangorflateUtbetalingKompakt> = db.session {
        queries.arrangorflate.utbetaling
            .getFilteredKompakt(filter)
    }

    suspend fun getTilsagn(id: UUID): ArrangorflateTilsagnDto? = db.session {
        queries.tilsagn.get(id)
            ?.takeIf { it.status in TILSAGN_STATUS_RELEVANT_FOR_ARRANGOR }
            ?.let { ArrangorflateTilsagnDto.from(it, getPersonalia(it.deltakere.map { it.deltakerId })) }
    }

    fun getUtbetaling(id: UUID): ArrangorflateUtbetaling? = db.session {
        return queries.arrangorflate.utbetaling.get(id)
    }

    suspend fun getTilsagnTilUtbetaling(utbetaling: ArrangorflateUtbetaling): List<ArrangorflateTilsagnDto> = db.session {
        queries.tilsagn
            .getAll(
                gjennomforingId = utbetaling.gjennomforing.id,
                periodeIntersectsWith = utbetaling.periode,
                typer = TilsagnType.fromTilskuddstype(utbetaling.tilskuddstype),
                statuser = listOf(TilsagnStatus.GODKJENT),
            )
            .map { ArrangorflateTilsagnDto.from(it, getPersonalia(it.deltakere.map { it.deltakerId })) }
    }

    suspend fun getValgteTilsagnTilUtbetaling(utbetaling: ArrangorflateUtbetaling, erTolvUkerEtterInnsending: Boolean): List<ArrangorflateTilsagnDto> = db.session {
        val valgteTilsagn = utbetaling.innsending?.valgteTilsagn
        if (valgteTilsagn.isNullOrEmpty()) {
            return@session emptyList()
        }

        queries.tilsagn
            .getAll(
                gjennomforingId = utbetaling.gjennomforing.id,
                valgteTilsagn = valgteTilsagn,
            )
            .map { tilsagn ->
                ArrangorflateTilsagnDto.from(
                    tilsagn,
                    deltakere = if (erTolvUkerEtterInnsending) {
                        emptyList()
                    } else {
                        getPersonalia(tilsagn.deltakere.map { it.deltakerId })
                    },
                )
            }
    }

    fun getAdvarsler(utbetaling: ArrangorflateUtbetaling): List<DeltakerAdvarsel> = db.session {
        return hentDeltakerAdvarslerForUtbetaling(
            status = utbetaling.status,
            gjennomforingId = utbetaling.gjennomforing.id,
            periode = utbetaling.periode,
            beregning = utbetaling.beregning,
        )
    }

    suspend fun toArrangorflateUtbetaling(
        utbetaling: ArrangorflateUtbetaling,
        today: LocalDate = LocalDate.now(),
    ): ArrangorflateUtbetalingDto = db.session {
        val erTolvUkerEtterInnsending = utbetaling.innsending
            ?.let { it.tidspunkt.toLocalDate().plusWeeks(12) <= today }
            ?: false

        val deltakere = if (erTolvUkerEtterInnsending) {
            emptyList()
        } else {
            val deltakelser = utbetaling.beregning.input.deltakelser().map { it.deltakelseId }
            repository.deltaker
                .getByGjennomforing(utbetaling.gjennomforing.id)
                .filter { it.id in deltakelser }
        }

        val valgteTilsagn = getValgteTilsagnTilUtbetaling(utbetaling, erTolvUkerEtterInnsending)

        val personalia = personaliaService.getPersonalia(deltakere.map { it.id }, PersonaliaService.OnBehalfOf.Arrangor)
            .associateBy { it.deltakerId }
        val advarsler = getAdvarsler(utbetaling)
        val regenerering = hentRegenererStatus(utbetaling)

        return mapUtbetalingToArrangorflateUtbetalingDto(
            utbetaling = utbetaling,
            deltakereById = deltakere.associateBy { it.id },
            personaliaById = personalia,
            advarsler = advarsler,
            linjer = getLinjer(utbetaling.id),
            skalViseBeregningMedDeltakelser = !erTolvUkerEtterInnsending,
            regenerering = regenerering,
            valgteTilsagn = valgteTilsagn,
        )
    }

    fun getLinjer(utbetalingId: UUID): List<ArrangforflateUtbetalingLinje> = db.session {
        queries.utbetalingLinje.getByUtbetalingId(utbetalingId)
            .map { linje ->
                val tilsagn = queries.tilsagn.getOrError(linje.tilsagnId).let {
                    ArrangorflateTilsagnSummary(
                        id = it.id,
                        bestillingsnummer = it.bestilling.bestillingsnummer,
                        kostnadssted = ArrangorflateNavEnhetDto(
                            navn = it.kostnadssted.navn,
                            enhetsnummer = it.kostnadssted.enhetsnummer,
                        ),
                    )
                }

                ArrangforflateUtbetalingLinje(
                    id = linje.id,
                    pris = linje.pris,
                    status = linje.status,
                    statusSistOppdatert = linje.faktura.statusEndretTidspunkt?.tilNorskLocalDateTime(),
                    tilsagn = tilsagn,
                )
            }
    }

    fun QueryContext.hentRegenererStatus(utbetaling: ArrangorflateUtbetaling): RegenererStatus {
        if (!utbetaling.erRegenererbarType()) {
            return RegenererStatus.IkkeTilgjengelig
        }

        val utbetalingerSammePeriode = queries.utbetaling.getByGjennomforing(utbetaling.gjennomforing.id)
            .filter { it.periode == utbetaling.periode }

        val regenerertKrav = utbetalingerSammePeriode
            .sortedByDescending { it.createdAt }
            .firstOrNull { it.status != UtbetalingStatusType.AVBRUTT }

        return if (regenerertKrav != null) {
            RegenererStatus.AlleredeRegenerert(regenerertKrav.id)
        } else {
            RegenererStatus.KanRegenereres
        }
    }

    suspend fun getKontonummer(
        orgnr: Organisasjonsnummer,
    ): Either<KontonummerRegisterOrganisasjonError, Kontonummer> {
        return kontoregisterOrganisasjonClient
            .getKontonummerForOrganisasjon(orgnr)
            .map { Kontonummer(it.kontonr) }
    }

    suspend fun synkroniserKontonummer(
        utbetaling: ArrangorflateUtbetaling,
    ): Either<KontonummerRegisterOrganisasjonError, Kontonummer> = db.session {
        getKontonummer(utbetaling.arrangor.organisasjonsnummer).onRight { kontonummer ->
            queries.utbetaling.setKontonummer(
                id = utbetaling.id,
                kontonummer = kontonummer,
            )
        }
    }

    suspend fun getPersonalia(deltakerIds: List<UUID>): List<ArrangorflatePersonalia> {
        return personaliaService.getPersonalia(deltakerIds, PersonaliaService.OnBehalfOf.Arrangor)
            .map { p ->
                ArrangorflatePersonalia(
                    p.norskIdent(),
                    p.navn(),
                )
            }
    }
}

fun avbrytStatus(utbetaling: ArrangorflateUtbetaling, status: ArrangorflateUtbetalingStatus): AvbrytStatus {
    if (utbetaling.innsending == null) {
        return AvbrytStatus.IkkeTilgjengelig
    }

    return when (utbetaling.status) {
        UtbetalingStatusType.GENERERT,
        UtbetalingStatusType.DELVIS_UTBETALT,
        UtbetalingStatusType.TIL_GODKJENNING,
        UtbetalingStatusType.TIL_AVBRYTELSE,
        -> AvbrytStatus.KanIkkeAvbrytes

        UtbetalingStatusType.FERDIG_BEHANDLET,
        UtbetalingStatusType.UTBETALT,
        -> AvbrytStatus.IkkeTilgjengelig

        UtbetalingStatusType.AVBRUTT -> {
            val avbrytelse = Avbrytelse.fromStatus(status, utbetaling.arrangorAvbrutt, utbetaling.avbrytelse)
                ?: error("Forventet avbrytelsesdetaljer for utbetaling med status AVBRUTT")
            AvbrytStatus.Avbrutt(avbrytelse)
        }

        UtbetalingStatusType.TIL_BEHANDLING,
        UtbetalingStatusType.RETURNERT,
        -> AvbrytStatus.KanAvbrytes
    }
}
