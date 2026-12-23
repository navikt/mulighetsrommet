package no.nav.mulighetsrommet.api.tilsagn.db

import kotlinx.serialization.json.Json
import kotliquery.Row
import kotliquery.Session
import kotliquery.TransactionalSession
import kotliquery.queryOf
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingType
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhet
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhetStatus
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhetType
import no.nav.mulighetsrommet.api.shared.PaginatedResult
import no.nav.mulighetsrommet.api.shared.Pagination
import no.nav.mulighetsrommet.api.tilsagn.model.Tilsagn
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregning
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningAnnenAvtaltPris
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningAnnenAvtaltPris.Input
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningAnnenAvtaltPris.Output
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningAvtaltPrisPerBenyttetPlassPerHeleUke
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningAvtaltPrisPerBenyttetPlassPerManed
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningAvtaltPrisPerBenyttetPlassPerUke
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningAvtaltPrisPerTimeOppfolgingPerDeltaker
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningFastSatsPerBenyttetPlassPerManed
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningFri
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnBeregningType
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnStatus
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnType
import no.nav.mulighetsrommet.database.createArrayOfValue
import no.nav.mulighetsrommet.database.createTextArray
import no.nav.mulighetsrommet.database.datatypes.periode
import no.nav.mulighetsrommet.database.datatypes.toDaterange
import no.nav.mulighetsrommet.database.requireSingle
import no.nav.mulighetsrommet.database.utils.mapPaginated
import no.nav.mulighetsrommet.database.utils.parameters
import no.nav.mulighetsrommet.database.withTransaction
import no.nav.mulighetsrommet.model.NavEnhetNummer
import no.nav.mulighetsrommet.model.Organisasjonsnummer
import no.nav.mulighetsrommet.model.Periode
import no.nav.mulighetsrommet.model.Tiltakskode
import no.nav.mulighetsrommet.model.Tiltaksnummer
import no.nav.mulighetsrommet.model.Valuta
import no.nav.mulighetsrommet.model.ValutaBelop
import no.nav.mulighetsrommet.model.withValuta
import no.nav.tiltak.okonomi.BestillingStatusType
import org.intellij.lang.annotations.Language
import java.util.UUID

class TilsagnQueries(private val session: Session) {
    fun upsert(dbo: TilsagnDbo): Unit = withTransaction(session) {
        @Language("PostgreSQL")
        val query = """
            insert into tilsagn (
                id,
                gjennomforing_id,
                periode,
                lopenummer,
                bestillingsnummer,
                bestilling_status,
                kostnadssted,
                status,
                tilsagn_type,
                valuta,
                belop_brukt,
                belop_beregnet,
                beregning_type,
                beregning_sats,
                beregning_antall_plasser,
                beregning_antall_timer_oppfolging_per_deltaker,
                beregning_prisbetingelser,
                beregning_stengte_perioder,
                kommentar,
                beskrivelse,
                datastream_periode_start,
                datastream_periode_slutt
            ) values (
                :id::uuid,
                :gjennomforing_id::uuid,
                :periode::daterange,
                :lopenummer,
                :bestillingsnummer,
                :bestilling_status,
                :kostnadssted,
                :status,
                :tilsagn_type,
                :valuta::currency,
                :belop_brukt,
                :belop_beregnet,
                :beregning_type,
                :beregning_sats,
                :beregning_antall_plasser,
                :beregning_antall_timer_oppfolging_per_deltaker,
                :beregning_prisbetingelser,
                :beregning_stengte_perioder::jsonb,
                :kommentar,
                :beskrivelse,
                :datastream_periode_start,
                :datastream_periode_slutt
            )
            on conflict (id) do update set
                gjennomforing_id                        = excluded.gjennomforing_id,
                periode                                 = excluded.periode,
                lopenummer                              = excluded.lopenummer,
                bestillingsnummer                       = excluded.bestillingsnummer,
                bestilling_status                       = excluded.bestilling_status,
                kostnadssted                            = excluded.kostnadssted,
                status                                  = excluded.status,
                tilsagn_type                            = excluded.tilsagn_type,
                valuta                                  = excluded.valuta,
                belop_brukt                             = excluded.belop_brukt,
                belop_beregnet                          = excluded.belop_beregnet,
                beregning_type                          = excluded.beregning_type,
                beregning_sats                                 = excluded.beregning_sats,
                beregning_antall_plasser                       = excluded.beregning_antall_plasser,
                beregning_antall_timer_oppfolging_per_deltaker = excluded.beregning_antall_timer_oppfolging_per_deltaker,
                beregning_prisbetingelser                      = excluded.beregning_prisbetingelser,
                beregning_stengte_perioder                     = excluded.beregning_stengte_perioder,
                kommentar                               = excluded.kommentar,
                beskrivelse                             = excluded.beskrivelse,
                datastream_periode_start                = excluded.datastream_periode_start,
                datastream_periode_slutt                = excluded.datastream_periode_slutt
        """.trimIndent()

        val stengt = when (dbo.beregning) {
            is TilsagnBeregningAvtaltPrisPerBenyttetPlassPerManed -> dbo.beregning.input.stengt
            is TilsagnBeregningAvtaltPrisPerBenyttetPlassPerUke -> dbo.beregning.input.stengt
            is TilsagnBeregningAvtaltPrisPerBenyttetPlassPerHeleUke -> dbo.beregning.input.stengt
            is TilsagnBeregningFastSatsPerBenyttetPlassPerManed -> dbo.beregning.input.stengt
            is TilsagnBeregningAnnenAvtaltPris, is TilsagnBeregningFri, is TilsagnBeregningAvtaltPrisPerTimeOppfolgingPerDeltaker -> setOf()
        }
        val params = mapOf(
            "id" to dbo.id,
            "gjennomforing_id" to dbo.gjennomforingId,
            "periode" to dbo.periode.toDaterange(),
            "lopenummer" to dbo.lopenummer,
            "status" to TilsagnStatus.TIL_GODKJENNING.name,
            "bestillingsnummer" to dbo.bestillingsnummer,
            "bestilling_status" to dbo.bestillingStatus?.name,
            "kostnadssted" to dbo.kostnadssted.value,
            "tilsagn_type" to dbo.type.name,
            "belop_brukt" to dbo.belopBrukt.belop,
            "belop_beregnet" to dbo.beregning.output.pris.belop,
            "valuta" to dbo.belopBrukt.valuta.name,
            "beregning_type" to TilsagnBeregningType.from(dbo.beregning).name,
            "beregning_stengte_perioder" to Json.encodeToString(stengt),
            "datastream_periode_start" to dbo.periode.start,
            "datastream_periode_slutt" to dbo.periode.getLastInclusiveDate(),
            "kommentar" to dbo.kommentar,
            "beskrivelse" to dbo.beskrivelse,
        )
        val beregningParams = when (dbo.beregning) {
            is TilsagnBeregningFri -> mapOf()

            is TilsagnBeregningAnnenAvtaltPris -> mapOf(
                "beregning_prisbetingelser" to dbo.beregning.input.prisbetingelser,
            )

            is TilsagnBeregningFastSatsPerBenyttetPlassPerManed -> mapOf(
                "beregning_sats" to dbo.beregning.input.sats.belop,
                "beregning_antall_plasser" to dbo.beregning.input.antallPlasser,
            )

            is TilsagnBeregningAvtaltPrisPerBenyttetPlassPerManed -> mapOf(
                "beregning_sats" to dbo.beregning.input.sats.belop,
                "beregning_antall_plasser" to dbo.beregning.input.antallPlasser,
                "beregning_prisbetingelser" to dbo.beregning.input.prisbetingelser,
            )

            is TilsagnBeregningAvtaltPrisPerBenyttetPlassPerUke -> mapOf(
                "beregning_sats" to dbo.beregning.input.sats.belop,
                "beregning_antall_plasser" to dbo.beregning.input.antallPlasser,
                "beregning_prisbetingelser" to dbo.beregning.input.prisbetingelser,
            )

            is TilsagnBeregningAvtaltPrisPerBenyttetPlassPerHeleUke -> mapOf(
                "beregning_sats" to dbo.beregning.input.sats.belop,
                "beregning_antall_plasser" to dbo.beregning.input.antallPlasser,
                "beregning_prisbetingelser" to dbo.beregning.input.prisbetingelser,
            )

            is TilsagnBeregningAvtaltPrisPerTimeOppfolgingPerDeltaker -> mapOf(
                "beregning_sats" to dbo.beregning.input.sats.belop,
                "beregning_antall_plasser" to dbo.beregning.input.antallPlasser,
                "beregning_antall_timer_oppfolging_per_deltaker" to dbo.beregning.input.antallTimerOppfolgingPerDeltaker,
                "beregning_prisbetingelser" to dbo.beregning.input.prisbetingelser,
            )
        }

        execute(queryOf(query, params + beregningParams))
        upsertTilsagnDeltakere(dbo.id, dbo.deltakere)

        if (dbo.beregning is TilsagnBeregningAnnenAvtaltPris) {
            upsertTilsagnBeregningAnnenAvtaltPrisLinjer(dbo.id, dbo.beregning.input.linjer)
        }
    }

    private fun TransactionalSession.upsertTilsagnDeltakere(
        tilsagnId: UUID,
        deltakere: List<TilsagnDbo.Deltaker>?,
    ) {
        @Language("PostgreSQL")
        val deleteQuery = """
        delete from tilsagn_deltaker
        where tilsagn_id = :tilsagn_id::uuid
        """.trimIndent()

        execute(queryOf(deleteQuery, mapOf("tilsagn_id" to tilsagnId)))

        if (deltakere.isNullOrEmpty()) return

        @Language("PostgreSQL")
        val insertQuery = """
        insert into tilsagn_deltaker (tilsagn_id, deltaker_id, innhold_annet)
        values (:tilsagn_id::uuid, :deltaker_id::uuid, :innhold_annet)
        on conflict (tilsagn_id, deltaker_id) do update set innhold_annet = excluded.innhold_annet
        """.trimIndent()

        deltakere.forEach { deltaker ->
            execute(
                queryOf(
                    insertQuery,
                    mapOf(
                        "tilsagn_id" to tilsagnId,
                        "deltaker_id" to deltaker.deltakerId,
                        "innhold_annet" to deltaker.innholdAnnet,
                    ),
                ),
            )
        }
    }

    private fun TransactionalSession.upsertTilsagnBeregningAnnenAvtaltPrisLinjer(
        tilsagnId: UUID,
        linjer: List<TilsagnBeregningAnnenAvtaltPris.InputLinje>,
    ) {
        @Language("PostgreSQL")
        val deleteExistingQuery = """
            delete from tilsagn_annen_avtalt_pris_linje
            where tilsagn_id = ?
        """.trimIndent()
        execute(queryOf(deleteExistingQuery, tilsagnId))

        @Language("PostgreSQL")
        val query = """
            insert into tilsagn_annen_avtalt_pris_linje (
                    id,
                    tilsagn_id,
                    beskrivelse,
                    valuta,
                    belop,
                    antall
                ) values (
                    :id::uuid,
                    :tilsagn_id::uuid,
                    :beskrivelse,
                    :valuta::currency,
                    :belop,
                    :antall
                )
        """.trimIndent()
        val paramCollection = linjer.map {
            mapOf(
                "id" to it.id,
                "tilsagn_id" to tilsagnId,
                "beskrivelse" to it.beskrivelse,
                "valuta" to it.pris.valuta.name,
                "belop" to it.pris.belop,
                "antall" to it.antall,
            )
        }

        batchPreparedNamedStatement(query, paramCollection)
    }

    fun setBruktBelop(id: UUID, belop: ValutaBelop) {
        @Language("PostgreSQL")
        val query = """
            update tilsagn set
                belop_brukt = :belop
            where id = :id::uuid
        """.trimIndent()

        val params = mapOf(
            "id" to id,
            "belop" to belop.belop,
        )

        session.execute(queryOf(query, params))
    }

    fun getNextLopenummeByGjennomforing(gjennomforingId: UUID): Int {
        @Language("PostgreSQL")
        val query = """
            select coalesce(max(lopenummer), 0) + 1 as lopenummer
            from tilsagn
            where gjennomforing_id = ?
        """.trimIndent()

        return session.requireSingle(queryOf(query, gjennomforingId)) { it.int("lopenummer") }
    }

    fun getAndAcquireLock(id: UUID): Tilsagn {
        return checkNotNull(getAndAcquireLockOrNull(id)) { "Tilsagn med id $id finnes ikke" }
    }

    fun getAndAcquireLockOrNull(id: UUID): Tilsagn? {
        @Language("PostgreSQL")
        val query = """
            select id from tilsagn where id = ?::uuid for update
        """.trimIndent()

        val lockedId = session.single(queryOf(query, id)) { it.uuid("id") } ?: return null
        return getOrError(lockedId)
    }

    fun getOrError(id: UUID): Tilsagn {
        return checkNotNull(get(id)) { "Tilsagn med id $id finnes ikke" }
    }

    fun get(id: UUID): Tilsagn? {
        @Language("PostgreSQL")
        val query = """
            select *
            from view_tilsagn
            where id = ?::uuid
        """.trimIndent()

        return session.single(queryOf(query, id)) { it.toTilsagn() }
    }

    fun getOrError(bestillingsnummer: String): Tilsagn {
        return checkNotNull(get(bestillingsnummer)) { "Tilsagn med bestillingsnummer $bestillingsnummer finnes ikke" }
    }

    fun get(bestillingsnummer: String): Tilsagn? {
        @Language("PostgreSQL")
        val query = """
            select *
            from view_tilsagn
            where bestillingsnummer = ?
        """.trimIndent()

        return session.single(queryOf(query, bestillingsnummer)) { it.toTilsagn() }
    }

    fun getAll(
        typer: List<TilsagnType>? = null,
        gjennomforingId: UUID? = null,
        arrangorer: Set<Organisasjonsnummer>? = null,
        statuser: List<TilsagnStatus>? = null,
        periodeIntersectsWith: Periode? = null,
        valuta: Valuta? = null,
        kostnadssteder: Set<NavEnhetNummer>? = null,
        valgteTilsagn: Set<UUID>? = null,
    ): List<Tilsagn> {
        @Language("PostgreSQL")
        val query = """
            select *
            from view_tilsagn
            $GET_ALL_WHERE
            order by created_at desc, id desc
        """.trimIndent()

        val params = getAllParams(typer, gjennomforingId, arrangorer, statuser, periodeIntersectsWith, valuta, kostnadssteder, valgteTilsagn)
        return session.list(queryOf(query, params)) { it.toTilsagn() }
    }

    fun getKostnadssteder(gjennomforingId: UUID?): List<NavEnhetNummer> {
        @Language("PostgreSQL")
        val query = """
            select distinct kostnadssted
            from tilsagn
            where (:gjennomforing_id::uuid is null or gjennomforing_id = :gjennomforing_id::uuid)
            order by kostnadssted
        """.trimIndent()

        return session.list(queryOf(query, mapOf("gjennomforing_id" to gjennomforingId))) {
            NavEnhetNummer(it.string("kostnadssted"))
        }
    }

    fun getAllPaginated(
        typer: List<TilsagnType>? = null,
        gjennomforingId: UUID? = null,
        arrangorer: Set<Organisasjonsnummer>? = null,
        statuser: List<TilsagnStatus>? = null,
        periodeIntersectsWith: Periode? = null,
        valuta: Valuta? = null,
        kostnadssteder: Set<NavEnhetNummer>? = null,
        sortering: String? = null,
        pagination: Pagination,
    ): PaginatedResult<Tilsagn> {
        val order = when (sortering) {
            "bestillingsnummer-ascending" -> "lopenummer asc"
            "bestillingsnummer-descending" -> "lopenummer desc"
            "periodeStart-ascending" -> "lower(periode) asc"
            "periodeStart-descending" -> "lower(periode) desc"
            "periodeSlutt-ascending" -> "upper(periode) asc"
            "periodeSlutt-descending" -> "upper(periode) desc"
            "type-ascending" -> "tilsagn_type asc"
            "type-descending" -> "tilsagn_type desc"
            "kostnadssted-ascending" -> "kostnadssted_navn asc"
            "kostnadssted-descending" -> "kostnadssted_navn desc"
            "antallPlasser-ascending" -> "beregning_antall_plasser asc nulls last"
            "antallPlasser-descending" -> "beregning_antall_plasser desc nulls last"
            "belop-ascending" -> "belop_beregnet asc"
            "belop-descending" -> "belop_beregnet desc"
            "status-ascending" -> "status asc"
            "status-descending" -> "status desc"
            else -> null
        }
        val orderBy = listOfNotNull(order, "created_at desc", "id desc").joinToString()

        @Language("PostgreSQL")
        val query = """
            select *,
            count(*) over () as total_count
            from view_tilsagn
            $GET_ALL_WHERE
            order by $orderBy
            limit :limit
            offset :offset
        """.trimIndent()

        return queryOf(
            query,
            getAllParams(typer, gjennomforingId, arrangorer, statuser, periodeIntersectsWith, valuta, kostnadssteder, valgteTilsagn = null) + pagination.parameters,
        )
            .mapPaginated { it.toTilsagn() }
            .runWithSession(session)
    }

    private fun getAllParams(
        typer: List<TilsagnType>?,
        gjennomforingId: UUID?,
        arrangorer: Set<Organisasjonsnummer>?,
        statuser: List<TilsagnStatus>?,
        periodeIntersectsWith: Periode?,
        valuta: Valuta?,
        kostnadssteder: Set<NavEnhetNummer>?,
        valgteTilsagn: Set<UUID>?,
    ) = mapOf(
        "typer" to typer?.let { session.createTextArray(it) },
        "gjennomforing_id" to gjennomforingId,
        "arrangorer" to arrangorer?.let { list -> session.createArrayOfValue(list) { it.value } },
        "statuser" to statuser?.let { session.createTextArray(it) },
        "periode" to periodeIntersectsWith?.toDaterange(),
        "valuta" to valuta?.name,
        "kostnadssteder" to kostnadssteder?.let { session.createArrayOfValue(it) { kostnadssted -> kostnadssted.value } },
        "valgteTilsagn" to valgteTilsagn?.let { session.createArrayOfValue(it) { id -> id } },
    )

    private companion object {
        const val GET_ALL_WHERE = """
            where
              (:typer::text[] is null or tilsagn_type = any(:typer))
              and (:gjennomforing_id::uuid is null or gjennomforing_id = :gjennomforing_id::uuid)
              and (:arrangorer::text[] is null or arrangor_organisasjonsnummer = any(:arrangorer))
              and (:statuser::text[] is null or status = any(:statuser))
              and (:periode::daterange is null or periode && :periode::daterange)
              and (:valuta::currency is null or valuta = :valuta::currency)
              and (:kostnadssteder::text[] is null or kostnadssted = any(:kostnadssteder))
              and (:valgteTilsagn::uuid[] is null or id = any(:valgteTilsagn::uuid[]))
        """
    }

    fun getByAvtaleId(avtaleId: UUID, statuser: List<TilsagnStatus>? = null): List<Tilsagn> {
        @Language("PostgreSQL")
        val query = """
            select vt.*
            from view_tilsagn vt
            inner join gjennomforing g on gjennomforing_id = g.id
            where g.avtale_id = :avtale_id::uuid
            and (:statuser::text[] is null or vt.status = any(:statuser))
        """.trimIndent()

        val params = mapOf(
            "avtale_id" to avtaleId,
            "statuser" to statuser?.let { session.createTextArray(it) },
        )

        return session.list(queryOf(query, params)) { it.toTilsagn() }
    }

    fun delete(id: UUID) {
        @Language("PostgreSQL")
        val query = """
            delete from tilsagn where id = ?
        """.trimIndent()

        session.execute(queryOf(query, id))
    }

    fun setStatus(id: UUID, status: TilsagnStatus) {
        @Language("PostgreSQL")
        val query = """
            update tilsagn
            set status = :status
            where id = :id::uuid
        """.trimIndent()

        session.execute(queryOf(query, mapOf("id" to id, "status" to status.name)))
    }

    fun setBestillingStatus(bestillingsnummer: String, status: BestillingStatusType) {
        @Language("PostgreSQL")
        val query = """
            update tilsagn
            set bestilling_status = ?
            where bestillingsnummer = ?
        """.trimIndent()

        session.execute(queryOf(query, status.name, bestillingsnummer))
    }

    fun setBekreftelsesbrevJournalpostId(id: UUID, journalpostId: String) {
        @Language("PostgreSQL")
        val query = """
            update tilsagn
              set bekreftelsesbrev_journalpost_id = :journalpost_id
            where
              id = :id::uuid
        """.trimIndent()

        val params = mapOf(
            "id" to id,
            "journalpost_id" to journalpostId,
        )
        session.execute(queryOf(query, params))
    }

    fun setBekreftelsesbrevAltinnCorrespondenceId(id: UUID, altinnCorrespondenceId: String) {
        @Language("PostgreSQL")
        val query = """
            update tilsagn
              set bekreftelsesbrev_altinn_correspondence_id = :altinn_correspondence_id
            where
              id = :id::uuid
        """.trimIndent()

        val params = mapOf(
            "id" to id,
            "altinn_correspondence_id" to altinnCorrespondenceId,
        )
        session.execute(queryOf(query, params))
    }

    fun setFreeTextSearch(id: UUID, content: List<String>) {
        @Language("PostgreSQL")
        val query = """
            update tilsagn
            set fts = to_tsvector('norwegian', :content)
            where id = :id
        """.trimIndent()
        val params = mapOf(
            "id" to id,
            "content" to content.joinToString(" "),
        )
        session.execute(queryOf(query, params))
    }

    private fun Row.toTilsagn(): Tilsagn {
        val id = uuid("id")
        val valuta = string("valuta").let { Valuta.valueOf(it) }

        val beregning = getBeregning(id, valuta, TilsagnBeregningType.valueOf(string("beregning_type")))
        val deltakere = stringOrNull("deltakere")
            ?.let { Json.decodeFromString<List<Tilsagn.Deltaker>>(it) }
            ?: emptyList()

        val journalpostId = stringOrNull("bekreftelsesbrev_journalpost_id")
        val altinnCorrespondenceId = stringOrNull("bekreftelsesbrev_altinn_correspondence_id")
        val bekreftelsesbrev = if (journalpostId != null || altinnCorrespondenceId != null) {
            Tilsagn.Bekreftelsesbrev(journalpostId = journalpostId, altinnCorrespondenceId = altinnCorrespondenceId)
        } else {
            null
        }

        return Tilsagn(
            id = uuid("id"),
            type = TilsagnType.valueOf(string("tilsagn_type")),
            tiltakstype = Tilsagn.Tiltakstype(
                tiltakskode = Tiltakskode.valueOf(string("tiltakskode")),
                navn = string("tiltakstype_navn"),
            ),
            gjennomforing = Tilsagn.Gjennomforing(
                id = uuid("gjennomforing_id"),
                lopenummer = Tiltaksnummer(string("gjennomforing_lopenummer")),
                navn = string("gjennomforing_navn"),
                type = GjennomforingType.valueOf(string("gjennomforing_type")),
            ),
            belopBrukt = int("belop_brukt").withValuta(valuta),
            periode = periode("periode"),
            lopenummer = int("lopenummer"),
            bestilling = Tilsagn.Bestilling(
                bestillingsnummer = string("bestillingsnummer"),
                status = stringOrNull("bestilling_status")?.let { BestillingStatusType.valueOf(it) },
            ),
            kostnadssted = NavEnhet(
                enhetsnummer = NavEnhetNummer(string("kostnadssted")),
                navn = string("kostnadssted_navn"),
                type = NavEnhetType.valueOf(string("kostnadssted_type")),
                overordnetEnhet = stringOrNull("kostnadssted_overordnet_enhet")?.let { NavEnhetNummer(it) },
                status = NavEnhetStatus.valueOf(string("kostnadssted_status")),
            ),
            arrangor = Tilsagn.Arrangor(
                id = uuid("arrangor_id"),
                organisasjonsnummer = Organisasjonsnummer(string("arrangor_organisasjonsnummer")),
                navn = string("arrangor_navn"),
                slettet = boolean("arrangor_slettet"),
            ),
            beregning = beregning,
            status = TilsagnStatus.valueOf(string("status")),
            kommentar = stringOrNull("kommentar"),
            beskrivelse = stringOrNull("beskrivelse"),
            bekreftelsesbrev = bekreftelsesbrev,
            deltakere = deltakere,
        )
    }

    private fun Row.getBeregning(id: UUID, valuta: Valuta, beregning: TilsagnBeregningType): TilsagnBeregning {
        return when (beregning) {
            TilsagnBeregningType.ANNEN_AVTALT_PRIS -> {
                TilsagnBeregningAnnenAvtaltPris(
                    input = Input(
                        linjer = getTilsagnBeregningAnnenAvtaltPrisLinjer(id),
                        prisbetingelser = stringOrNull("beregning_prisbetingelser"),
                    ),
                    output = Output(
                        pris = int("belop_beregnet").withValuta(valuta),
                    ),
                )
            }

            TilsagnBeregningType.FRI -> {
                TilsagnBeregningFri(
                    input = TilsagnBeregningFri.Input(
                        pris = int("belop_beregnet").withValuta(valuta),
                    ),
                    output = TilsagnBeregningFri.Output(
                        pris = int("belop_beregnet").withValuta(valuta),
                    ),
                )
            }

            TilsagnBeregningType.FAST_SATS_PER_TILTAKSPLASS_PER_MANED -> TilsagnBeregningFastSatsPerBenyttetPlassPerManed(
                input = TilsagnBeregningFastSatsPerBenyttetPlassPerManed.Input(
                    periode = periode("periode"),
                    sats = int("beregning_sats").withValuta(valuta),
                    antallPlasser = int("beregning_antall_plasser"),
                    stengt = Json.decodeFromString(string("beregning_stengte_perioder")),
                ),
                output = TilsagnBeregningFastSatsPerBenyttetPlassPerManed.Output(
                    pris = int("belop_beregnet").withValuta(valuta),
                ),
            )

            TilsagnBeregningType.PRIS_PER_MANEDSVERK -> TilsagnBeregningAvtaltPrisPerBenyttetPlassPerManed(
                input = TilsagnBeregningAvtaltPrisPerBenyttetPlassPerManed.Input(
                    periode = periode("periode"),
                    sats = int("beregning_sats").withValuta(valuta),
                    antallPlasser = int("beregning_antall_plasser"),
                    prisbetingelser = stringOrNull("beregning_prisbetingelser"),
                    stengt = Json.decodeFromString(string("beregning_stengte_perioder")),
                ),
                output = TilsagnBeregningAvtaltPrisPerBenyttetPlassPerManed.Output(
                    pris = int("belop_beregnet").withValuta(valuta),
                ),
            )

            TilsagnBeregningType.PRIS_PER_UKESVERK -> TilsagnBeregningAvtaltPrisPerBenyttetPlassPerUke(
                input = TilsagnBeregningAvtaltPrisPerBenyttetPlassPerUke.Input(
                    periode = periode("periode"),
                    sats = ValutaBelop(int("beregning_sats"), valuta),
                    antallPlasser = int("beregning_antall_plasser"),
                    prisbetingelser = stringOrNull("beregning_prisbetingelser"),
                    stengt = Json.decodeFromString(string("beregning_stengte_perioder")),
                ),
                output = TilsagnBeregningAvtaltPrisPerBenyttetPlassPerUke.Output(
                    pris = int("belop_beregnet").withValuta(valuta),
                ),
            )

            TilsagnBeregningType.PRIS_PER_HELE_UKESVERK -> TilsagnBeregningAvtaltPrisPerBenyttetPlassPerHeleUke(
                input = TilsagnBeregningAvtaltPrisPerBenyttetPlassPerHeleUke.Input(
                    periode = periode("periode"),
                    sats = int("beregning_sats").withValuta(valuta),
                    antallPlasser = int("beregning_antall_plasser"),
                    prisbetingelser = stringOrNull("beregning_prisbetingelser"),
                    stengt = Json.decodeFromString(string("beregning_stengte_perioder")),
                ),
                output = TilsagnBeregningAvtaltPrisPerBenyttetPlassPerHeleUke.Output(
                    pris = int("belop_beregnet").withValuta(valuta),
                ),
            )

            TilsagnBeregningType.PRIS_PER_TIME_OPPFOLGING -> TilsagnBeregningAvtaltPrisPerTimeOppfolgingPerDeltaker(
                input = TilsagnBeregningAvtaltPrisPerTimeOppfolgingPerDeltaker.Input(
                    periode = periode("periode"),
                    sats = int("beregning_sats").withValuta(valuta),
                    antallPlasser = int("beregning_antall_plasser"),
                    antallTimerOppfolgingPerDeltaker = int("beregning_antall_timer_oppfolging_per_deltaker"),
                    prisbetingelser = stringOrNull("beregning_prisbetingelser"),
                ),
                output = TilsagnBeregningAvtaltPrisPerTimeOppfolgingPerDeltaker.Output(
                    pris = int("belop_beregnet").withValuta(valuta),
                ),
            )
        }
    }

    private fun getTilsagnBeregningAnnenAvtaltPrisLinjer(tilsagnId: UUID): List<TilsagnBeregningAnnenAvtaltPris.InputLinje> {
        @Language("PostgreSQL")
        val query = """
            select *
            from tilsagn_annen_avtalt_pris_linje
            where tilsagn_id = ?::uuid
        """.trimIndent()
        return session.list(queryOf(query, tilsagnId)) {
            val valuta = it.string("valuta").let { currencyStr -> Valuta.valueOf(currencyStr) }
            TilsagnBeregningAnnenAvtaltPris.InputLinje(
                id = it.uuid("id"),
                beskrivelse = it.string("beskrivelse"),
                pris = it.int("belop").withValuta(valuta),
                antall = it.int("antall"),
            )
        }
    }
}
