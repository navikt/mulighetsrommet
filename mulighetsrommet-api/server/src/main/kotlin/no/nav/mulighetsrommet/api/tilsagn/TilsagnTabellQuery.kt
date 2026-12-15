package no.nav.mulighetsrommet.api.tilsagn

import no.nav.mulighetsrommet.admin.navansatt.NavAnsattContext
import no.nav.mulighetsrommet.api.ApiDatabase
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingType
import no.nav.mulighetsrommet.api.domain.navansatt.OkonomiAuthorization
import no.nav.mulighetsrommet.api.domain.personalia.Gradering
import no.nav.mulighetsrommet.api.domain.personalia.Personalia
import no.nav.mulighetsrommet.api.domain.tiltak.Prismodell
import no.nav.mulighetsrommet.api.responses.PaginationSummary
import no.nav.mulighetsrommet.api.shared.Pagination
import no.nav.mulighetsrommet.api.tilsagn.api.PaginatedDataDrivenTableResponse
import no.nav.mulighetsrommet.api.tilsagn.api.toTilsagnStatusTag
import no.nav.mulighetsrommet.api.tilsagn.model.Tilsagn
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningAnnenAvtaltPris
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningAvtaltPrisPerBenyttetPlassPerHeleUke
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningAvtaltPrisPerBenyttetPlassPerManed
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningAvtaltPrisPerBenyttetPlassPerUke
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningAvtaltPrisPerTimeOppfolgingPerDeltaker
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningFastSatsPerBenyttetPlassPerManed
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningFri
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnStatus
import no.nav.mulighetsrommet.api.utbetaling.service.PersonaliaService
import no.nav.mulighetsrommet.model.DataDrivenTableDto
import no.nav.mulighetsrommet.model.DataElement
import no.nav.mulighetsrommet.model.NavEnhetNummer
import java.util.UUID

class TilsagnTabellQuery(
    private val db: ApiDatabase,
    private val personaliaService: PersonaliaService,
) {
    suspend fun getTabell(
        gjennomforingId: UUID,
        statuser: List<TilsagnStatus>?,
        kostnadssteder: Set<NavEnhetNummer>?,
        sortering: String?,
        pagination: Pagination,
        navAnsattContext: NavAnsattContext,
    ): PaginatedDataDrivenTableResponse {
        val (tilsagn, alleKostnadssteder, config) = db.session {
            val side = queries.tilsagn.getAllPaginated(
                gjennomforingId = gjennomforingId,
                statuser = statuser,
                kostnadssteder = kostnadssteder,
                sortering = sortering,
                pagination = pagination,
            )
            val prismodell = queries.gjennomforing.getPrismodell(gjennomforingId)
            val tilsagnPerDeltaker = prismodell is Prismodell.TilsagnPerDeltaker
            val type = side.items.firstOrNull()?.gjennomforing?.type
            val visPersonalia = tilsagnPerDeltaker &&
                type != null &&
                type != GjennomforingType.ARENA &&
                OkonomiAuthorization.kanLeseTilsagn(queries.ansatt.getOrError(navAnsattContext.navIdent), type).isRight()
            Triple(
                side,
                queries.tilsagn.getKostnadssteder(gjennomforingId),
                TabellConfig(tilsagnPerDeltaker, visPersonalia),
            )
        }

        val deltakerIder = if (config.visPersonalia) {
            tilsagn.items.mapNotNull { it.deltakere.singleOrNull()?.deltakerId }.distinct()
        } else {
            emptyList()
        }
        val personalia = if (deltakerIder.isEmpty()) {
            emptyMap()
        } else {
            personaliaService.getPersonalia(deltakerIder, PersonaliaService.OnBehalfOf.NavAnsatt(navAnsattContext.accessType)).associateBy { it.deltakerId }
        }

        val tabell = buildTilsagnTabell(tilsagn.items, config, personalia)

        return PaginatedDataDrivenTableResponse(
            pagination = PaginationSummary.of(pagination, tilsagn.totalCount),
            table = tabell,
            kostnadssteder = alleKostnadssteder,
        )
    }

    private data class TabellConfig(val tilsagnPerDeltaker: Boolean, val visPersonalia: Boolean)

    private fun buildTilsagnTabell(
        tilsagn: List<Tilsagn>,
        config: TabellConfig,
        personalia: Map<UUID, Personalia>,
    ): DataDrivenTableDto {
        val deltakerKolonne = if (config.tilsagnPerDeltaker) "deltakere" else "antallPlasser"

        return DataDrivenTableDto(
            columns = listOf(
                DataDrivenTableDto.Column("bestillingsnummer", "Tilsagnsnummer"),
                DataDrivenTableDto.Column("periodeStart", "Periodestart"),
                DataDrivenTableDto.Column("periodeSlutt", "Periodeslutt"),
                DataDrivenTableDto.Column("type", "Tilsagntype"),
                DataDrivenTableDto.Column("kostnadssted", "Kostnadssted"),
                if (config.tilsagnPerDeltaker) {
                    DataDrivenTableDto.Column("deltakere", "Deltakere", sortable = false)
                } else {
                    DataDrivenTableDto.Column(
                        "antallPlasser",
                        "Antall plasser",
                        align = DataDrivenTableDto.Column.Align.RIGHT,
                    )
                },
                DataDrivenTableDto.Column("belop", "Totalbeløp", align = DataDrivenTableDto.Column.Align.RIGHT),
                DataDrivenTableDto.Column("status", "Status", align = DataDrivenTableDto.Column.Align.RIGHT),
                DataDrivenTableDto.Column("action", null, sortable = false),
            ),
            rows = tilsagn.map { tilsagn ->
                val antall = tilsagn.deltakere.size
                val deltakerVerdi = when {
                    !config.tilsagnPerDeltaker -> toAntallPlasser(tilsagn)

                    antall != 1 -> DataElement.text("$antall deltakere")

                    !config.visPersonalia -> DataElement.text("1 deltaker")

                    else -> {
                        val p = personalia[tilsagn.deltakere.single().deltakerId]
                        DataElement.Personalia(
                            navn = p?.navn() ?: "Ukjent",
                            norskIdent = p?.norskIdent()?.value,
                            gradering = p?.gradering?.toDataElementGradering(),
                        )
                    }
                }

                DataDrivenTableDto.Row(
                    cells = mapOf(
                        "bestillingsnummer" to DataElement.text(tilsagn.bestilling.bestillingsnummer),
                        "periodeStart" to DataElement.date(tilsagn.periode.start),
                        "periodeSlutt" to DataElement.date(tilsagn.periode.getLastInclusiveDate()),
                        "type" to DataElement.text(tilsagn.type.displayName()),
                        "kostnadssted" to DataElement.text(tilsagn.kostnadssted.navn),
                        deltakerKolonne to deltakerVerdi,
                        "belop" to DataElement.money(tilsagn.beregning.output.pris),
                        "status" to toTilsagnStatusTag(tilsagn.status),
                        "action" to toTilsagnAction(tilsagn),
                    ),
                )
            },
        )
    }

    private fun Gradering.toDataElementGradering(): DataElement.Personalia.Gradering? = when (this) {
        Gradering.UGRADERT -> null
        else -> DataElement.Personalia.Gradering.valueOf(name)
    }

    private fun toAntallPlasser(tilsagn: Tilsagn): DataElement? = when (tilsagn.beregning) {
        is TilsagnBeregningAnnenAvtaltPris -> null
        is TilsagnBeregningFri -> null
        is TilsagnBeregningFastSatsPerBenyttetPlassPerManed -> DataElement.number(tilsagn.beregning.input.antallPlasser)
        is TilsagnBeregningAvtaltPrisPerBenyttetPlassPerManed -> DataElement.number(tilsagn.beregning.input.antallPlasser)
        is TilsagnBeregningAvtaltPrisPerBenyttetPlassPerUke -> DataElement.number(tilsagn.beregning.input.antallPlasser)
        is TilsagnBeregningAvtaltPrisPerBenyttetPlassPerHeleUke -> DataElement.number(tilsagn.beregning.input.antallPlasser)
        is TilsagnBeregningAvtaltPrisPerTimeOppfolgingPerDeltaker -> DataElement.number(tilsagn.beregning.input.antallPlasser)
    }

    private fun toTilsagnAction(tilsagn: Tilsagn): DataElement.Link {
        val text = when (tilsagn.status) {
            TilsagnStatus.GODKJENT,
            TilsagnStatus.OPPGJORT,
            TilsagnStatus.ANNULLERT,
            -> "Detaljer"

            TilsagnStatus.TIL_GODKJENNING,
            TilsagnStatus.RETURNERT,
            TilsagnStatus.TIL_ANNULLERING,
            TilsagnStatus.TIL_OPPGJOR,
            -> "Behandle"
        }
        return DataElement.Link(
            text = text,
            href = "/gjennomforinger/${tilsagn.gjennomforing.id}/tilsagn/${tilsagn.id}",
        )
    }
}
