package no.nav.mulighetsrommet.api.tilsagn.api

import io.github.smiley4.ktoropenapi.get
import io.github.smiley4.ktoropenapi.post
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.util.getValue
import kotlinx.serialization.Serializable
import no.nav.mulighetsrommet.admin.gjennomforing.GjennomforingDetaljerService
import no.nav.mulighetsrommet.admin.kostnadssted.Kostnadssted
import no.nav.mulighetsrommet.api.ApiDatabase
import no.nav.mulighetsrommet.api.domain.deltaker.Deltaker
import no.nav.mulighetsrommet.api.domain.gjennomforing.Gjennomforing
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingTiltaksadministrasjon
import no.nav.mulighetsrommet.api.domain.navansatt.Rolle
import no.nav.mulighetsrommet.api.domain.tiltak.Prismodell
import no.nav.mulighetsrommet.api.navansatt.ktor.authorize
import no.nav.mulighetsrommet.api.plugins.getAccessType
import no.nav.mulighetsrommet.api.plugins.pathParameterUuid
import no.nav.mulighetsrommet.api.tilsagn.TilsagnService
import no.nav.mulighetsrommet.api.tilsagn.model.BeregnTilsagnRequest
import no.nav.mulighetsrommet.api.tilsagn.model.BeregnTilsagnResponse
import no.nav.mulighetsrommet.api.tilsagn.model.GyldigTilsagnPeriode
import no.nav.mulighetsrommet.api.tilsagn.model.Tilsagn
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregning
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningAnnenAvtaltPris
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningAvtaltPrisPerBenyttetPlassPerHeleUke
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningAvtaltPrisPerBenyttetPlassPerManed
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningAvtaltPrisPerBenyttetPlassPerUke
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningAvtaltPrisPerTimeOppfolgingPerDeltaker
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningFastSatsPerBenyttetPlassPerManed
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningFri
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningRequest
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningType
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnDefaultsRequest
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnDeltakerRequest
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnInputLinjeRequest
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnRequest
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnType
import no.nav.mulighetsrommet.api.utbetaling.service.PersonaliaService
import no.nav.mulighetsrommet.ktor.exception.StatusException
import no.nav.mulighetsrommet.model.DeltakerStatusType
import no.nav.mulighetsrommet.model.Periode
import no.nav.mulighetsrommet.model.ProblemDetail
import no.nav.mulighetsrommet.model.withValuta
import no.nav.mulighetsrommet.serializers.UUIDSerializer
import no.nav.mulighetsrommet.tokenprovider.requireAzureAd
import org.koin.ktor.ext.inject
import java.time.LocalDate.now
import java.time.temporal.TemporalAdjusters.lastDayOfMonth
import java.time.temporal.TemporalAdjusters.lastDayOfYear
import java.util.UUID

fun Route.tilsagnRoutesBeregning() {
    val db: ApiDatabase by inject()
    val service: TilsagnService by inject()
    val gyldigTilsagnPeriode: GyldigTilsagnPeriode by inject()
    val gjennomforinger: GjennomforingDetaljerService by inject()
    val personaliaService: PersonaliaService by inject()

    authorize(
        anyOf = setOf(Rolle.OKONOMI_SAKSBEHANDLER_GRUPPETILTAK, Rolle.OKONOMI_SAKSBEHANDLER_ENKELTPLASS),
    ) {
        get("/{id}/defaults", {
            description = "Hent standardverdier for tilsagn utledet fra gitt tilsagn"
            tags = setOf("Tilsagn")
            operationId = "getTilsagnRequest"
            request {
                pathParameterUuid("id")
            }
            response {
                code(HttpStatusCode.OK) {
                    description = "Standardverdier for tilsagn"
                    body<TilsagnRequest>()
                }
                default {
                    description = "Problem details"
                    body<ProblemDetail>()
                }
            }
        }) {
            val id: UUID by call.parameters

            val tilsagn = db.session { queries.tilsagn.get(id) }
                ?: return@get call.respond(HttpStatusCode.NotFound)

            val prismodell = db.session { queries.gjennomforing.getPrismodell(tilsagn.gjennomforing.id) }
                ?: throw StatusException(
                    HttpStatusCode.BadRequest,
                    "Tilsagn kan ikke opprettes fordi gjennomføring mangler prismodell",
                )

            val defaults = resolveTilsagnRequest(tilsagn, prismodell)

            call.respond(defaults)
        }

        post("/defaults", {
            description = "Hent standardverdier for tilsagn utledet av systemet"
            tags = setOf("Tilsagn")
            operationId = "getTilsagnDefaults"
            request {
                body<TilsagnDefaultsRequest>()
            }
            response {
                code(HttpStatusCode.OK) {
                    description = "Standardverdier for tilsagn"
                    body<TilsagnRequest>()
                }
                default {
                    description = "Problem details"
                    body<ProblemDetail>()
                }
            }
        }) {
            val request = call.receive<TilsagnDefaultsRequest>()

            val gjennomforing = gjennomforinger.getGjennomforingTiltaksadministrasjon(request.gjennomforingId)
                ?: return@post call.respond(
                    HttpStatusCode.BadRequest,
                    "Ugyldig gjennomforingId=${request.gjennomforingId}",
                )

            val defaults = when (request.type) {
                TilsagnType.TILSAGN -> db.session {
                    val sisteTilsagn = queries.tilsagn
                        .getAll(typer = listOf(TilsagnType.TILSAGN), gjennomforingId = request.gjennomforingId)
                        .firstOrNull()

                    val deltaker = request.deltaker?.let { deltakerId ->
                        repository.deltaker.get(deltakerId)
                            ?.takeIf { it.gjennomforingId == gjennomforing.id }
                            ?: throw StatusException(HttpStatusCode.BadRequest, "Ugyldig deltaker=$deltakerId")
                    }

                    val defaults = resolveTilsagnDefaults(gyldigTilsagnPeriode, gjennomforing, sisteTilsagn, deltaker)
                    val brukerForespurtPeriode = when (gjennomforing.prismodell) {
                        is Prismodell.AnnenAvtaltPris,
                        is Prismodell.TilsagnPerDeltaker,
                        -> true

                        else -> false
                    }
                    if (brukerForespurtPeriode) {
                        defaults.copy(
                            periodeStart = request.periodeStart,
                            periodeSlutt = request.periodeSlutt,
                            kostnadssted = request.kostnadssted ?: defaults.kostnadssted,
                        )
                    } else {
                        defaults
                    }
                }

                TilsagnType.INVESTERING, TilsagnType.EKSTRATILSAGN -> db.session {
                    resolveEkstraTilsagnInvesteringDefaults(request, gjennomforing)
                }

                TilsagnType.TILSKUDD_TIL_OPPLAERING ->
                    throw StatusException(
                        HttpStatusCode.BadRequest,
                        "Tilskudd til opplæring kan ikke opprettes manuelt",
                    )
            }

            val kostnadssteder = db.session { Kostnadssted.fromNavEnheter(queries.navEnhet.getAll()) }
                .map { it.enhetsnummer }
                .toSet()
            val defaultsWithValidKostnadssted = defaults.copy(
                kostnadssted = defaults.kostnadssted?.takeIf { it in kostnadssteder },
            )

            call.respond(HttpStatusCode.OK, defaultsWithValidKostnadssted)
        }

        post("/valgbare-deltakere", {
            description = "Hent valgbare deltakere for tilsagn"
            tags = setOf("Tilsagn")
            operationId = "getTilsagnValgbareDeltakere"
            request {
                body<TilsagnDeltakereRequest>()
            }
            response {
                code(HttpStatusCode.OK) {
                    description = "Valgbare deltakere for tilsagn"
                    body<TilsagnDeltakereResponse>()
                }
                default {
                    description = "Problem details"
                    body<ProblemDetail>()
                }
            }
        }) {
            val request = call.receive<TilsagnDeltakereRequest>()

            val gjennomforing = gjennomforinger.getGjennomforingTiltaksadministrasjon(request.gjennomforingId)
                ?: return@post call.respond(
                    HttpStatusCode.BadRequest,
                    "Ugyldig gjennomforingId=${request.gjennomforingId}",
                )

            val tilsagnPerDeltaker = gjennomforing.prismodell is Prismodell.TilsagnPerDeltaker

            val deltakere = if (tilsagnPerDeltaker) {
                val deltakelser = db.session { repository.deltaker.getByGjennomforing(gjennomforing.id) }
                    .filter {
                        when (it.status.type) {
                            DeltakerStatusType.AVBRUTT_UTKAST,
                            DeltakerStatusType.FEILREGISTRERT,
                            DeltakerStatusType.UTKAST_TIL_PAMELDING,
                            DeltakerStatusType.KLADD,
                            -> false

                            else -> true
                        }
                    }
                val personalia = personaliaService.getPersonalia(
                    deltakelser.map { it.id },
                    PersonaliaService.OnBehalfOf.NavAnsatt(call.getAccessType().requireAzureAd()),
                )
                deltakelser.map {
                    TilsagnDeltakerDto.from(it, personalia.find { p -> p.deltakerId == it.id })
                }
            } else {
                emptyList()
            }

            call.respond(TilsagnDeltakereResponse(tilsagnPerDeltaker, deltakere))
        }

        post("/beregn", {
            description = "Beregn tilsagn"
            tags = setOf("Tilsagn")
            operationId = "beregnTilsagn"
            request {
                body<BeregnTilsagnRequest>()
            }
            response {
                code(HttpStatusCode.OK) {
                    description = "Beregnet tilsagn"
                    body<BeregnTilsagnResponse>()
                }
                default {
                    description = "Problem details"
                    body<ProblemDetail>()
                }
            }
        }) {
            val request = try {
                call.receive<BeregnTilsagnRequest>()
            } catch (_: Throwable) {
                call.respond(BeregnTilsagnResponse(beregning = null))
                return@post
            }
            val beregning = service.beregnTilsagnUnvalidated(request)?.let {
                TilsagnBeregningDto.from(it)
            }
            call.respond(
                BeregnTilsagnResponse(
                    beregning = beregning,
                ),
            )
        }
    }
}

fun resolveTilsagnRequest(tilsagn: Tilsagn, prismodell: Prismodell): TilsagnRequest {
    val (beregningType, prisbetingelser) = resolveBeregningTypeAndPrisbetingelser(prismodell)

    val beregning = TilsagnBeregningRequest(
        type = beregningType,
        antallPlasser = when (tilsagn.beregning) {
            is TilsagnBeregningFastSatsPerBenyttetPlassPerManed -> tilsagn.beregning.input.antallPlasser
            is TilsagnBeregningAvtaltPrisPerBenyttetPlassPerManed -> tilsagn.beregning.input.antallPlasser
            is TilsagnBeregningAvtaltPrisPerTimeOppfolgingPerDeltaker -> tilsagn.beregning.input.antallPlasser
            is TilsagnBeregningAvtaltPrisPerBenyttetPlassPerUke -> tilsagn.beregning.input.antallPlasser
            is TilsagnBeregningAvtaltPrisPerBenyttetPlassPerHeleUke -> tilsagn.beregning.input.antallPlasser
            is TilsagnBeregningAnnenAvtaltPris -> null
            is TilsagnBeregningFri -> null
        },
        prisbetingelser = prisbetingelser,
        linjer = when (tilsagn.beregning) {
            is TilsagnBeregningAnnenAvtaltPris ->
                tilsagn.beregning.input.linjer.map {
                    TilsagnInputLinjeRequest(
                        id = it.id,
                        beskrivelse = it.beskrivelse,
                        pris = it.pris,
                        antall = it.antall,
                    )
                }

            else -> emptyList()
        },
        antallTimerOppfolgingPerDeltaker = getAntallTimerOppfolgingPerdeltaker(tilsagn.beregning),
        pris = null,
    )

    return TilsagnRequest(
        id = tilsagn.id,
        type = tilsagn.type,
        gjennomforingId = tilsagn.gjennomforing.id,
        kostnadssted = tilsagn.kostnadssted.enhetsnummer,
        beregning = beregning,
        kommentar = tilsagn.kommentar,
        beskrivelse = tilsagn.beskrivelse,
        periodeStart = tilsagn.periode.start.toString(),
        periodeSlutt = tilsagn.periode.getLastInclusiveDate().toString(),
        deltakere = tilsagn.deltakere.map {
            TilsagnDeltakerRequest(
                deltakerId = it.deltakerId,
                innholdAnnet = it.innholdAnnet,
            )
        },
    )
}

fun resolveTilsagnDefaults(
    gyldigTilsagnPeriode: GyldigTilsagnPeriode,
    gjennomforing: GjennomforingTiltaksadministrasjon,
    tilsagn: Tilsagn?,
    deltaker: Deltaker?,
): TilsagnRequest {
    val prismodell = gjennomforing.prismodell

    val periode = when (prismodell) {
        is Prismodell.AnnenAvtaltPris,
        is Prismodell.TilsagnPerDeltaker,
        -> null

        is Prismodell.AnskaffetEnkeltplass,
        -> getAnskaffetEnkeltplassPeriode(gyldigTilsagnPeriode, gjennomforing)

        is Prismodell.FastSatsPerBenyttetPlassPerManed,
        is Prismodell.FastSatsPerAvtaltPlassPerManed,
        -> getForhandsgodkjentTiltakPeriode(gyldigTilsagnPeriode, gjennomforing, tilsagn)

        is Prismodell.AvtaltPrisPerTimeOppfolgingPerDeltaker,
        is Prismodell.AvtaltPrisPerBenyttetPlassPerUke,
        is Prismodell.AvtaltPrisPerBenyttetPlassPerHeleUke,
        is Prismodell.AvtaltPrisPerBenyttetPlassPerManed,
        -> getAnskaffetTiltakPeriode(gyldigTilsagnPeriode, gjennomforing, tilsagn)

        is Prismodell.TilskuddTilOpplaering,
        is Prismodell.IngenKostnader,
        -> stotterIkkeTilsagnError(prismodell)
    }

    val (beregningType, prisbetingelser) = resolveBeregningTypeAndPrisbetingelser(prismodell)
    val valuta = prismodell.valuta

    val beregning = TilsagnBeregningRequest(
        type = beregningType,
        antallPlasser = gjennomforing.antallPlasser,
        prisbetingelser = prisbetingelser,
        valuta = valuta,
        linjer = listOf(
            TilsagnInputLinjeRequest(
                id = UUID.randomUUID(),
                beskrivelse = "",
                pris = 0.withValuta(valuta),
                antall = 1,
            ),
        ),
        antallTimerOppfolgingPerDeltaker = tilsagn?.let { getAntallTimerOppfolgingPerdeltaker(it.beregning) },
        pris = null,
    )

    return TilsagnRequest(
        id = UUID.randomUUID(),
        gjennomforingId = gjennomforing.id,
        type = TilsagnType.TILSAGN,
        periodeStart = periode?.start?.toString(),
        periodeSlutt = periode?.getLastInclusiveDate()?.toString(),
        kostnadssted = gjennomforing.ansvarligEnhet.enhetsnummer,
        beregning = beregning,
        deltakere = listOfNotNull(
            deltaker?.let { TilsagnDeltakerRequest(deltakerId = it.id, innholdAnnet = it.innholdAnnet) },
        ),
    )
}

private fun getForhandsgodkjentTiltakPeriode(
    gyldigTilsagnPeriode: GyldigTilsagnPeriode,
    gjennomforing: Gjennomforing,
    tilsagn: Tilsagn?,
): Periode {
    val periodeStart = listOfNotNull(
        gyldigTilsagnPeriode.forTiltakskode(gjennomforing.tiltakstype.tiltakskode)?.start,
        gjennomforing.startDato,
        tilsagn?.periode?.slutt,
    ).max()

    val defaultForhandsgodkjentTilsagnPeriodeSlutt = periodeStart.plusMonths(6).minusDays(1)
    val lastDayOfYear = periodeStart.withMonth(12).withDayOfMonth(31)
    val periodeSlutt = listOfNotNull(
        gjennomforing.sluttDato,
        defaultForhandsgodkjentTilsagnPeriodeSlutt,
        lastDayOfYear,
    ).filter { it > periodeStart }.min()

    return Periode.fromInclusiveDates(periodeStart, periodeSlutt)
}

private fun getAnskaffetTiltakPeriode(
    gyldigTilsagnPeriode: GyldigTilsagnPeriode,
    gjennomforing: Gjennomforing,
    tilsagn: Tilsagn?,
): Periode {
    val firstDayOfCurrentMonth = now().withDayOfMonth(1)
    val periodeStart = listOfNotNull(
        gyldigTilsagnPeriode.forTiltakskode(gjennomforing.tiltakstype.tiltakskode)?.start,
        gjennomforing.startDato,
        tilsagn?.periode?.slutt,
        firstDayOfCurrentMonth,
    ).max()

    val lastDayOfMonth = periodeStart.with(lastDayOfMonth())
    val periodeSlutt = listOfNotNull(gjennomforing.sluttDato, lastDayOfMonth)
        .filter { it > periodeStart }
        .min()

    return Periode.fromInclusiveDates(periodeStart, periodeSlutt)
}

private fun getAnskaffetEnkeltplassPeriode(
    gyldigTilsagnPeriode: GyldigTilsagnPeriode,
    gjennomforing: Gjennomforing,
): Periode {
    val periodeStart = listOfNotNull(
        gyldigTilsagnPeriode.forTiltakskode(gjennomforing.tiltakstype.tiltakskode)?.start,
        gjennomforing.startDato,
    ).max()

    val lastDayOfYear = periodeStart.with(lastDayOfYear())
    val periodeSlutt = listOfNotNull(gjennomforing.sluttDato, lastDayOfYear)
        .filter { it > periodeStart }
        .min()

    return Periode.fromInclusiveDates(periodeStart, periodeSlutt)
}

private fun resolveEkstraTilsagnInvesteringDefaults(
    request: TilsagnDefaultsRequest,
    gjennomforing: GjennomforingTiltaksadministrasjon,
): TilsagnRequest {
    val (beregningType, prisbetingelser) = resolveBeregningTypeAndPrisbetingelser(gjennomforing.prismodell)
    val valuta = gjennomforing.prismodell.valuta
    return TilsagnRequest(
        id = UUID.randomUUID(),
        gjennomforingId = gjennomforing.id,
        type = request.type,
        periodeStart = request.periodeStart,
        periodeSlutt = request.periodeSlutt,
        kostnadssted = gjennomforing.ansvarligEnhet.enhetsnummer,
        beregning = TilsagnBeregningRequest(
            type = beregningType,
            prisbetingelser = prisbetingelser,
            linjer = listOf(
                TilsagnInputLinjeRequest(
                    id = UUID.randomUUID(),
                    beskrivelse = "",
                    pris = 0.withValuta(valuta),
                    antall = 1,
                ),
            ),
            antallPlasser = 0,
            valuta = valuta,
        ),
    )
}

private fun resolveBeregningTypeAndPrisbetingelser(
    prismodell: Prismodell,
): Pair<TilsagnBeregningType, String?> {
    val type = when (prismodell) {
        is Prismodell.AnnenAvtaltPris,
        is Prismodell.TilsagnPerDeltaker,
        -> TilsagnBeregningType.ANNEN_AVTALT_PRIS

        is Prismodell.AnskaffetEnkeltplass -> TilsagnBeregningType.FRI

        is Prismodell.AvtaltPrisPerBenyttetPlassPerManed -> TilsagnBeregningType.PRIS_PER_MANEDSVERK

        is Prismodell.AvtaltPrisPerTimeOppfolgingPerDeltaker -> TilsagnBeregningType.PRIS_PER_TIME_OPPFOLGING

        is Prismodell.AvtaltPrisPerBenyttetPlassPerUke -> TilsagnBeregningType.PRIS_PER_UKESVERK

        is Prismodell.AvtaltPrisPerBenyttetPlassPerHeleUke -> TilsagnBeregningType.PRIS_PER_HELE_UKESVERK

        is Prismodell.FastSatsPerBenyttetPlassPerManed -> TilsagnBeregningType.FAST_SATS_PER_TILTAKSPLASS_PER_MANED

        is Prismodell.FastSatsPerAvtaltPlassPerManed -> TilsagnBeregningType.FAST_SATS_PER_TILTAKSPLASS_PER_MANED

        is Prismodell.TilskuddTilOpplaering, is Prismodell.IngenKostnader -> stotterIkkeTilsagnError(prismodell)
    }
    return type to prismodell.prisbetingelser()
}

private fun getAntallTimerOppfolgingPerdeltaker(beregning: TilsagnBeregning): Int? = when (beregning) {
    is TilsagnBeregningAvtaltPrisPerTimeOppfolgingPerDeltaker -> beregning.input.antallTimerOppfolgingPerDeltaker
    else -> null
}

private fun stotterIkkeTilsagnError(prismodell: Prismodell): Nothing {
    error("${prismodell.type.beskrivelse} støtter ikke tilsagn")
}

@Serializable
data class TilsagnDeltakereRequest(
    @Serializable(with = UUIDSerializer::class)
    val gjennomforingId: UUID,
)

@Serializable
data class TilsagnDeltakereResponse(
    val tilsagnPerDeltaker: Boolean,
    val deltakere: List<TilsagnDeltakerDto>,
)
