package no.nav.mulighetsrommet.api.tilsagn.api

import io.github.smiley4.ktoropenapi.get
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.util.getValue
import kotlinx.serialization.Serializable
import no.nav.mulighetsrommet.admin.navansatt.NavAnsattContext
import no.nav.mulighetsrommet.api.parameters.getPaginationParams
import no.nav.mulighetsrommet.api.plugins.getAccessType
import no.nav.mulighetsrommet.api.plugins.getNavIdent
import no.nav.mulighetsrommet.api.plugins.queryParameterUuid
import no.nav.mulighetsrommet.api.responses.PaginationSummary
import no.nav.mulighetsrommet.api.tilsagn.TilsagnTabellQuery
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnStatus
import no.nav.mulighetsrommet.model.DataDrivenTableDto
import no.nav.mulighetsrommet.model.DataElement
import no.nav.mulighetsrommet.model.NavEnhetNummer
import no.nav.mulighetsrommet.model.ProblemDetail
import no.nav.mulighetsrommet.tokenprovider.requireAzureAd
import org.koin.ktor.ext.inject
import java.util.UUID

@Serializable
data class PaginatedDataDrivenTableResponse(
    val pagination: PaginationSummary,
    val table: DataDrivenTableDto,
    val kostnadssteder: List<NavEnhetNummer>,
)

fun Route.tilsagnRoutesGetAll() {
    val tilsagnTabellQuery: TilsagnTabellQuery by inject()

    get({
        description = "Hent alle tilsagn for gitt gjennomføring"
        tags = setOf("Tilsagn")
        operationId = "getTilsagnTableData"
        request {
            queryParameter<Int>("page")
            queryParameter<Int>("size")
            queryParameterUuid("gjennomforingId") {
                required = true
            }
            queryParameter<List<TilsagnStatus>>("statuser") {
                explode = true
            }
            queryParameter<List<NavEnhetNummer>>("kostnadssteder") {
                explode = true
            }
            queryParameter<String>("sort")
        }
        response {
            code(HttpStatusCode.OK) {
                description = "Tilsagn i tabellformat"
                body<PaginatedDataDrivenTableResponse>()
            }
            default {
                description = "Problem details"
                body<ProblemDetail>()
            }
        }
    }) {
        val gjennomforingId: UUID by call.queryParameters
        val status = call.queryParameters.getAll("statuser")
            ?.map { TilsagnStatus.valueOf(it) }
        val kostnadssteder = call.queryParameters.getAll("kostnadssteder")
            ?.map { NavEnhetNummer(it) }
            ?.toSet()
        val sortering = call.queryParameters["sort"]
        val pagination = getPaginationParams()

        val context = NavAnsattContext(getNavIdent(), call.getAccessType().requireAzureAd())
        val response = tilsagnTabellQuery.getTabell(
            gjennomforingId = gjennomforingId,
            statuser = status,
            kostnadssteder = kostnadssteder,
            sortering = sortering,
            pagination = pagination,
            navAnsattContext = context,
        )

        call.respond(response)
    }
}

fun toTilsagnStatusTag(status: TilsagnStatus): DataElement.Status {
    val variant = when (status) {
        TilsagnStatus.TIL_GODKJENNING -> DataElement.Status.Variant.INFO

        TilsagnStatus.GODKJENT -> DataElement.Status.Variant.SUCCESS

        TilsagnStatus.RETURNERT -> DataElement.Status.Variant.ERROR

        TilsagnStatus.ANNULLERT -> DataElement.Status.Variant.ERROR_BORDER_STRIKETHROUGH

        TilsagnStatus.OPPGJORT -> DataElement.Status.Variant.NEUTRAL

        TilsagnStatus.TIL_ANNULLERING,
        TilsagnStatus.TIL_OPPGJOR,
        -> DataElement.Status.Variant.ERROR
    }
    return DataElement.Status(status.beskrivelse, variant)
}
