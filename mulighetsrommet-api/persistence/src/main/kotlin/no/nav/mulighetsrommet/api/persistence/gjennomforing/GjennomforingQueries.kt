package no.nav.mulighetsrommet.api.persistence.gjennomforing

import kotlinx.serialization.json.Json
import kotliquery.Row
import kotliquery.Session
import kotliquery.queryOf
import no.nav.mulighetsrommet.admin.gjennomforing.GjennomforingQueryHandler
import no.nav.mulighetsrommet.api.domain.gjennomforing.AnsvarligEnhet
import no.nav.mulighetsrommet.api.domain.gjennomforing.Artskontokode
import no.nav.mulighetsrommet.api.domain.gjennomforing.AvbrytGjennomforingAarsak
import no.nav.mulighetsrommet.api.domain.gjennomforing.Gjennomforing
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingArena
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingArenaKompakt
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingAvtale
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingAvtaleDetaljer
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingAvtaleKompakt
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingAvtaleStatus
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingEnkeltplass
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingEnkeltplassKompakt
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingEnkeltplassStatus
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingKompakt
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingRepository
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingTiltaksadministrasjon
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingType
import no.nav.mulighetsrommet.api.domain.navenhet.Kontorstruktur
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhetDto
import no.nav.mulighetsrommet.api.domain.navenhet.medOverordnedeEnheter
import no.nav.mulighetsrommet.api.domain.navenhet.toDto
import no.nav.mulighetsrommet.api.domain.opplaring.OpplaringKategoriseringDetaljer
import no.nav.mulighetsrommet.api.domain.tiltak.Prismodell
import no.nav.mulighetsrommet.api.persistence.avtale.JsonIgnoreUnknownKeys
import no.nav.mulighetsrommet.api.persistence.navenhet.NavEnhetQueries
import no.nav.mulighetsrommet.api.persistence.tiltak.toPrismodell
import no.nav.mulighetsrommet.api.shared.PaginatedResult
import no.nav.mulighetsrommet.api.shared.Pagination
import no.nav.mulighetsrommet.database.createArrayOfValue
import no.nav.mulighetsrommet.database.createTextArray
import no.nav.mulighetsrommet.database.createUuidArray
import no.nav.mulighetsrommet.database.datatypes.toDaterange
import no.nav.mulighetsrommet.database.utils.mapPaginated
import no.nav.mulighetsrommet.database.utils.parameters
import no.nav.mulighetsrommet.database.utils.toFTSPrefixQuery
import no.nav.mulighetsrommet.model.Faneinnhold
import no.nav.mulighetsrommet.model.GjennomforingOppstartstype
import no.nav.mulighetsrommet.model.GjennomforingPameldingType
import no.nav.mulighetsrommet.model.GjennomforingStatusType
import no.nav.mulighetsrommet.model.NavEnhetNummer
import no.nav.mulighetsrommet.model.NavIdent
import no.nav.mulighetsrommet.model.Organisasjonsnummer
import no.nav.mulighetsrommet.model.Periode
import no.nav.mulighetsrommet.model.Tiltakskode
import no.nav.mulighetsrommet.model.Tiltaksnummer
import org.intellij.lang.annotations.Language
import java.time.LocalDate
import java.util.UUID

class GjennomforingQueries(private val session: Session) : GjennomforingRepository, GjennomforingQueryHandler {
    private val heleKodeverket by lazy { NavEnhetQueries(session).getAllInkludertUtilgjengelige().map { it.toDto() } }
    private fun Row.toGjennomforing(): Gjennomforing = toGjennomforing(heleKodeverket)
    private fun Row.toGjennomforingKompakt(): GjennomforingKompakt = toGjennomforingKompakt(heleKodeverket)
    private fun Row.toGjennomforingAvtale(): GjennomforingAvtale = toGjennomforingAvtale(heleKodeverket)
    private fun Row.toGjennomforingAvtaleDetaljer(): GjennomforingAvtaleDetaljer = toGjennomforingAvtaleDetaljer(heleKodeverket)
    fun upsert(gjennomforing: GjennomforingDbo) {
        @Language("PostgreSQL")
        val query = """
            insert into gjennomforing (id,
                                       tiltakstype_id,
                                       artskontokode,
                                       arrangor_id,
                                       gjennomforing_type,
                                       oppstart,
                                       pamelding_type,
                                       navn,
                                       start_dato,
                                       slutt_dato,
                                       status,
                                       deltidsprosent,
                                       antall_plasser,
                                       avtale_id,
                                       prismodell_id,
                                       ansvarlig_enhet,
                                       arena_tiltaksnummer,
                                       arena_ansvarlig_enhet)
            values (:id::uuid,
                    (select id from tiltakstype where tiltakskode = :tiltakskode),
                    :artskontokode,
                    :arrangor_id::uuid,
                    :gjennomforing_type::gjennomforing_type,
                    :oppstart::gjennomforing_oppstartstype,
                    :pamelding_type::pamelding_type,
                    :navn,
                    :start_dato,
                    :slutt_dato,
                    :status,
                    :deltidsprosent,
                    :antall_plasser,
                    :avtale_id::uuid,
                    :prismodell_id::uuid,
                    :ansvarlig_enhet,
                    :arena_tiltaksnummer,
                    :arena_ansvarlig_enhet)
            on conflict (id) do update set tiltakstype_id = excluded.tiltakstype_id,
                                           arrangor_id    = excluded.arrangor_id,
                                           gjennomforing_type = excluded.gjennomforing_type,
                                           oppstart = excluded.oppstart,
                                           pamelding_type = excluded.pamelding_type,
                                           navn           = excluded.navn,
                                           start_dato     = excluded.start_dato,
                                           slutt_dato     = excluded.slutt_dato,
                                           status         = excluded.status,
                                           deltidsprosent = excluded.deltidsprosent,
                                           antall_plasser = excluded.antall_plasser,
                                           avtale_id  = excluded.avtale_id,
                                           prismodell_id  = excluded.prismodell_id,
                                           ansvarlig_enhet = excluded.ansvarlig_enhet,
                                           arena_tiltaksnummer = excluded.arena_tiltaksnummer,
                                           arena_ansvarlig_enhet = excluded.arena_ansvarlig_enhet
        """.trimIndent()

        val params = mapOf(
            "id" to gjennomforing.id,
            "tiltakskode" to gjennomforing.tiltakskode.name,
            "artskontokode" to gjennomforing.artskontokode?.name,
            "arrangor_id" to gjennomforing.arrangorId,
            "gjennomforing_type" to gjennomforing.type.name,
            "oppstart" to gjennomforing.oppstart.name,
            "pamelding_type" to gjennomforing.pameldingType.name,
            "navn" to gjennomforing.navn,
            "start_dato" to gjennomforing.startDato,
            "slutt_dato" to gjennomforing.sluttDato,
            "status" to gjennomforing.status.name,
            "deltidsprosent" to gjennomforing.deltidsprosent,
            "antall_plasser" to gjennomforing.antallPlasser,
            "avtale_id" to gjennomforing.avtaleId,
            "prismodell_id" to gjennomforing.prismodellId,
            "ansvarlig_enhet" to gjennomforing.ansvarligEnhet?.value,
            "arena_tiltaksnummer" to gjennomforing.arenaTiltaksnummer?.value,
            "arena_ansvarlig_enhet" to gjennomforing.arenaAnsvarligEnhet,
        )

        session.execute(queryOf(query, params))
    }

    fun updateDetaljer(detaljer: GjennomforingDetaljerDbo) {
        @Language("PostgreSQL")
        val query = """
            update gjennomforing
            set arrangor_id                     = :arrangor_id::uuid,
                oppstart                        = :oppstart::gjennomforing_oppstartstype,
                pamelding_type                  = :pamelding_type::pamelding_type,
                navn                            = :navn,
                start_dato                      = :start_dato,
                slutt_dato                      = :slutt_dato,
                status                          = :status,
                deltidsprosent                  = :deltidsprosent,
                antall_plasser                  = :antall_plasser,
                prismodell_id                   = :prismodell_id::uuid,
                oppmote_sted                    = :oppmote_sted,
                tilgjengelig_for_arrangor_dato  = :tilgjengelig_for_arrangor_dato,
                ansvarlig_enhet                 = :ansvarlig_enhet
            where id = :id::uuid
        """.trimIndent()

        val params = mapOf(
            "id" to detaljer.id,
            "arrangor_id" to detaljer.arrangorId,
            "oppstart" to detaljer.oppstart.name,
            "pamelding_type" to detaljer.pameldingType.name,
            "navn" to detaljer.navn,
            "start_dato" to detaljer.startDato,
            "slutt_dato" to detaljer.sluttDato,
            "status" to detaljer.status.name,
            "deltidsprosent" to detaljer.deltidsprosent,
            "antall_plasser" to detaljer.antallPlasser,
            "prismodell_id" to detaljer.prismodellId,
            "oppmote_sted" to detaljer.oppmoteSted,
            "tilgjengelig_for_arrangor_dato" to detaljer.tilgjengeligForArrangorDato,
            "ansvarlig_enhet" to detaljer.ansvarligEnhet.value,
        )

        session.execute(queryOf(query, params))
    }

    fun setEstimertVentetid(id: UUID, verdi: Int?, enhet: String?) {
        @Language("PostgreSQL")
        val query = """
            update gjennomforing
            set estimert_ventetid_verdi = :verdi,
                estimert_ventetid_enhet = :enhet
            where id = :id::uuid
        """.trimIndent()

        session.execute(queryOf(query, mapOf("id" to id, "verdi" to verdi, "enhet" to enhet)))
    }

    fun setRedaksjoneltInnhold(id: UUID, beskrivelse: String?, faneinnhold: Faneinnhold?) {
        @Language("PostgreSQL")
        val query = """
            update gjennomforing
            set beskrivelse = :beskrivelse,
                faneinnhold = :faneinnhold::jsonb
            where id = :id::uuid
        """.trimIndent()

        session.execute(
            queryOf(
                query,
                mapOf(
                    "id" to id,
                    "beskrivelse" to beskrivelse,
                    "faneinnhold" to faneinnhold?.let { Json.encodeToString<Faneinnhold>(it) },
                ),
            ),
        )
    }

    fun setNavEnheter(id: UUID, navEnheter: Set<NavEnhetNummer>) = with(session) {
        @Language("PostgreSQL")
        val upsertEnhet = """
             insert into gjennomforing_nav_enhet (gjennomforing_id, enhetsnummer)
             values (:id::uuid, :enhet_id)
             on conflict (gjennomforing_id, enhetsnummer) do nothing
        """.trimIndent()
        batchPreparedNamedStatement(upsertEnhet, navEnheter.map { mapOf("id" to id, "enhet_id" to it.value) })

        @Language("PostgreSQL")
        val deleteEnheter = """
             delete from gjennomforing_nav_enhet
             where gjennomforing_id = ?::uuid and not (enhetsnummer = any (?))
        """.trimIndent()
        execute(queryOf(deleteEnheter, id, createArrayOfValue(navEnheter) { it.value }))
    }

    fun setAdministratorer(id: UUID, administratorer: Set<NavIdent>) = with(session) {
        @Language("PostgreSQL")
        val upsertAdministrator = """
             insert into gjennomforing_administrator (gjennomforing_id, nav_ident)
             values (:id::uuid, :nav_ident)
             on conflict (gjennomforing_id, nav_ident) do nothing
        """.trimIndent()
        batchPreparedNamedStatement(
            upsertAdministrator,
            administratorer.map { mapOf("id" to id, "nav_ident" to it.value) },
        )

        @Language("PostgreSQL")
        val deleteAdministratorer = """
             delete from gjennomforing_administrator
             where gjennomforing_id = ?::uuid and not (nav_ident = any (?))
        """.trimIndent()
        execute(queryOf(deleteAdministratorer, id, createArrayOfValue(administratorer) { it.value }))
    }

    override fun findIdsByArenaTiltaksnummer(tiltaksnummer: Tiltaksnummer): List<UUID> {
        @Language("PostgreSQL")
        val query = """
            select id from gjennomforing
            where arena_tiltaksnummer in (:med_hash, :med_skraastrek)
        """.trimIndent()
        return session.list(
            queryOf(
                query,
                mapOf(
                    "med_hash" to tiltaksnummer.value.replace('/', '#'),
                    "med_skraastrek" to tiltaksnummer.value.replace('#', '/'),
                ),
            ),
        ) { it.uuid("id") }
    }

    override fun getAdministratorer(id: UUID): List<GjennomforingAvtaleDetaljer.Administrator>? {
        @Language("PostgreSQL")
        val query = """
            select administratorer_json
            from view_gjennomforing_avtale_detaljer
            where id = ?::uuid
        """.trimIndent()
        return session.single(queryOf(query, id)) { it.toAdministratorer() }
    }

    fun setKontaktpersoner(id: UUID, kontaktpersoner: Set<GjennomforingKontaktpersonDbo>) = with(session) {
        @Language("PostgreSQL")
        val upsertKontaktperson = """
            insert into gjennomforing_kontaktperson (
                gjennomforing_id,
                kontaktperson_nav_ident,
                beskrivelse
            )
            values (:id::uuid, :nav_ident, :beskrivelse)
            on conflict (gjennomforing_id, kontaktperson_nav_ident) do update set
                beskrivelse = :beskrivelse
        """.trimIndent()
        val params = kontaktpersoner.map { kontakt ->
            mapOf(
                "id" to id,
                "nav_ident" to kontakt.navIdent.value,
                "beskrivelse" to kontakt.beskrivelse,
            )
        }
        batchPreparedNamedStatement(upsertKontaktperson, params)

        @Language("PostgreSQL")
        val deleteKontaktpersoner = """
            delete from gjennomforing_kontaktperson
            where gjennomforing_id = ?::uuid and not (kontaktperson_nav_ident = any (?))
        """.trimIndent()
        execute(queryOf(deleteKontaktpersoner, id, createArrayOfValue(kontaktpersoner) { it.navIdent.value }))
    }

    fun setArrangorKontaktpersoner(id: UUID, arrangorKontaktpersoner: Set<UUID>) = with(session) {
        @Language("PostgreSQL")
        val upsertArrangorKontaktperson = """
            insert into gjennomforing_arrangor_kontaktperson (
                arrangor_kontaktperson_id,
                gjennomforing_id
            )
            values (:arrangor_kontaktperson_id::uuid, :gjennomforing_id::uuid)
            on conflict do nothing
        """.trimIndent()
        val params = arrangorKontaktpersoner.map { person ->
            mapOf(
                "gjennomforing_id" to id,
                "arrangor_kontaktperson_id" to person,
            )
        }
        batchPreparedNamedStatement(upsertArrangorKontaktperson, params)

        @Language("PostgreSQL")
        val deleteArrangorKontaktpersoner = """
            delete from gjennomforing_arrangor_kontaktperson
            where gjennomforing_id = ?::uuid and not (arrangor_kontaktperson_id = any (?))
        """.trimIndent()
        execute(queryOf(deleteArrangorKontaktpersoner, id, createUuidArray(arrangorKontaktpersoner)))
    }

    fun setArenaData(dbo: GjennomforingArenaDataDbo) {
        @Language("PostgreSQL")
        val query = """
            update gjennomforing
            set arena_tiltaksnummer = :arena_tiltaksnummer,
                arena_ansvarlig_enhet = :arena_ansvarlig_enhet
            where id = :id::uuid
        """.trimIndent()
        val params = mapOf(
            "id" to dbo.id,
            "arena_tiltaksnummer" to dbo.tiltaksnummer?.value,
            "arena_ansvarlig_enhet" to dbo.arenaAnsvarligEnhet,
        )
        session.execute(queryOf(query, params))
    }

    override fun getAll(
        pagination: Pagination,
        search: String?,
        navEnheter: List<NavEnhetNummer>,
        tiltakstyper: List<UUID>,
        statuser: List<GjennomforingStatusType>,
        sortering: String?,
        sluttDatoGreaterThanOrEqualTo: LocalDate?,
        avtaleId: UUID?,
        arrangorIds: List<UUID>,
        arrangorOrgnr: List<Organisasjonsnummer>,
        administratorNavIdent: NavIdent?,
        publisert: Boolean?,
        koordinatorNavIdent: NavIdent?,
        typer: List<GjennomforingType>,
    ): PaginatedResult<GjennomforingKompakt> = with(session) {
        val parameters = mapOf(
            "search" to search?.toFTSPrefixQuery(),
            "search_arrangor" to search?.trim()?.let { "%$it%" },
            "slutt_dato_cutoff" to sluttDatoGreaterThanOrEqualTo,
            "avtale_id" to avtaleId,
            "nav_enheter" to navEnheter.ifEmpty { null }?.let { createArrayOfValue(it) { it.value } },
            "tiltakstype_ids" to tiltakstyper.ifEmpty { null }?.let { createUuidArray(it) },
            "arrangor_ids" to arrangorIds.ifEmpty { null }?.let { createUuidArray(it) },
            "arrangor_orgnrs" to arrangorOrgnr.ifEmpty { null }?.let { createArrayOfValue(it) { it.value } },
            "statuser" to statuser.ifEmpty { null }?.let { createTextArray(it) },
            "administrator_nav_ident" to administratorNavIdent?.value,
            "koordinator_nav_ident" to koordinatorNavIdent?.value,
            "publisert" to publisert,
            "gjennomforing_typer" to typer.ifEmpty { null }?.let { createArrayOf("gjennomforing_type", it) },
        )

        val order = when (sortering) {
            "navn-ascending" -> "navn asc"
            "navn-descending" -> "navn desc"
            "lopenummer-ascending" -> "lopenummer asc"
            "lopenummer-descending" -> "lopenummer desc"
            "arrangor-ascending" -> "arrangor_navn asc"
            "arrangor-descending" -> "arrangor_navn desc"
            "tiltakstype-ascending" -> "tiltakstype_navn asc"
            "tiltakstype-descending" -> "tiltakstype_navn desc"
            "startdato-ascending" -> "start_dato asc"
            "startdato-descending" -> "start_dato desc"
            "sluttdato-ascending" -> "slutt_dato asc"
            "sluttdato-descending" -> "slutt_dato desc"
            "publisert-ascending" -> "publisert asc"
            "publisert-descending" -> "publisert desc"
            else -> "navn, id"
        }

        @Language("PostgreSQL")
        val query = """
            select id,
                   gjennomforing_type,
                   avtale_id,
                   lopenummer,
                   navn,
                   start_dato,
                   slutt_dato,
                   status,
                   avbrutt_aarsaker,
                   avbrutt_forklaring,
                   publisert,
                   tiltakstype_id,
                   tiltakstype_tiltakskode,
                   tiltakstype_navn,
                   arrangor_id,
                   arrangor_organisasjonsnummer,
                   arrangor_navn,
                   nav_enheter_json,
                   ansvarlig_enhet_enhetsnummer,
                   ansvarlig_enhet_navn,
                   ansvarlig_enhet_type,
                   ansvarlig_enhet_geografisk,
                   ansvarlig_enhet_overordnet_enhetsnummer,
                   ansvarlig_enhet_overordnet_navn,
                   ansvarlig_enhet_overordnet_gruppe_id,
                   ansvarlig_enhet_overordnet_gruppe_navn,
                   count(*) over () as total_count
            from view_gjennomforing_kompakt
            where (:tiltakstype_ids::uuid[] is null or tiltakstype_id = any(:tiltakstype_ids))
              and (:avtale_id::uuid is null or avtale_id = :avtale_id)
              and (:arrangor_ids::uuid[] is null or arrangor_id = any(:arrangor_ids))
              and (:arrangor_orgnrs::text[] is null or arrangor_organisasjonsnummer = any(:arrangor_orgnrs))
              and (:search::text is null or fts @@ to_tsquery('norwegian', :search))
              and (:nav_enheter::text[] is null or
                   ansvarlig_enhet_enhetsnummer = any (:nav_enheter) or
                   ansvarlig_enhet_overordnet_enhetsnummer = any (:nav_enheter) or
                   exists(select true
                          from jsonb_array_elements(nav_enheter_json) as nav_enhet
                          where nav_enhet ->> 'enhetsnummer' = any (:nav_enheter)))
              and ((:administrator_nav_ident::text is null and :koordinator_nav_ident::text is null)
                    or :administrator_nav_ident in (select nav_ident from gjennomforing_administrator where gjennomforing_id = id)
                    or :koordinator_nav_ident in (select nav_ident from gjennomforing_koordinator where gjennomforing_id = view_gjennomforing_kompakt.id))
              and (:slutt_dato_cutoff::date is null or slutt_dato >= :slutt_dato_cutoff or slutt_dato is null)
              and (:statuser::text[] is null or status = any(:statuser::text[]))
              and (:publisert::boolean is null or publisert = :publisert::boolean)
              and (:gjennomforing_typer::gjennomforing_type[] is null or gjennomforing_type = any(:gjennomforing_typer))
            order by $order
            limit :limit
            offset :offset
        """.trimIndent()

        return queryOf(query, parameters + pagination.parameters)
            .mapPaginated { it.toGjennomforingKompakt() }
            .runWithSession(this)
    }

    override fun getByAvtale(avtaleId: UUID): List<GjennomforingAvtale> {
        @Language("PostgreSQL")
        val query = """
            select *
            from view_gjennomforing
            where avtale_id = ?
        """.trimIndent()

        return session.list(queryOf(query, avtaleId)) { it.toGjennomforingAvtale() }
    }

    override fun getGjennomforingTiltaksadministrasjon(id: UUID): GjennomforingTiltaksadministrasjon {
        return getGjennomforing(id) as? GjennomforingTiltaksadministrasjon ?: error(
            "Gjennomføring med id $id er ikke av type GjennomforingTiltaksadministrasjon",
        )
    }

    override fun getGjennomforingOrError(id: UUID): Gjennomforing {
        return checkNotNull(getGjennomforing(id)) { "Gjennomføring med id $id finnes ikke" }
    }

    override fun getGjennomforing(id: UUID): Gjennomforing? {
        @Language("PostgreSQL")
        val query = """
            select *
            from view_gjennomforing
            where id = ?::uuid
        """.trimIndent()

        return session.single(queryOf(query, id)) { it.toGjennomforing() }
    }

    override fun harTilsagn(id: UUID): Boolean {
        @Language("PostgreSQL")
        val query = """
            select exists (
                select 1
                from tilsagn
                where gjennomforing_id = :gjennomforing_id::uuid
            ) as har_tilsagn
        """.trimIndent()

        return session.single(queryOf(query, mapOf("gjennomforing_id" to id))) {
            it.boolean("har_tilsagn")
        } ?: false
    }

    override fun getGjennomforingAvtaleOrError(id: UUID): GjennomforingAvtale {
        return getGjennomforing(id) as? GjennomforingAvtale ?: error(
            "Gjennomføring med id $id er ikke av type GjennomforingAvtale",
        )
    }

    override fun getGjennomforingEnkeltplassOrError(id: UUID): GjennomforingEnkeltplass {
        return getGjennomforing(id) as? GjennomforingEnkeltplass ?: error(
            "Gjennomføring med id $id er ikke av type GjennomforingEnkeltplass",
        )
    }

    override fun getGjennomforingArenaOrError(id: UUID): GjennomforingArena {
        return getGjennomforing(id) as? GjennomforingArena ?: error(
            "Gjennomføring med id $id er ikke av type GjennomforingArena",
        )
    }

    override fun getGjennomforingAvtaleDetaljerOrError(id: UUID): GjennomforingAvtaleDetaljer {
        return checkNotNull(getGjennomforingAvtaleDetaljer(id)) { "Detaljer om gjennomføring med id $id finnes ikke" }
    }

    fun getGjennomforingAvtaleDetaljer(id: UUID): GjennomforingAvtaleDetaljer? {
        @Language("PostgreSQL")
        val query = """
            select status,
                   avbrutt_aarsaker,
                   avbrutt_forklaring,
                   publisert,
                   oppmote_sted,
                   beskrivelse,
                   faneinnhold,
                   estimert_ventetid_verdi,
                   estimert_ventetid_enhet,
                   tilgjengelig_for_arrangor_dato,
                   administratorer_json,
                   nav_enheter_json,
                   nav_kontaktpersoner_json,
                   arrangor_kontaktpersoner_json,
                   opplaring_kategorisering_json
            from view_gjennomforing_avtale_detaljer
            where id = ?::uuid
        """.trimIndent()

        return session.single(queryOf(query, id)) { it.toGjennomforingAvtaleDetaljer() }
    }

    fun getPrismodellOrError(id: UUID): Prismodell {
        return requireNotNull(getPrismodell(id)) { "Gjennomføring med id $id mangler prismodell" }
    }

    override fun getPrismodell(id: UUID): Prismodell? {
        @Language("PostgreSQL")
        val query = """
            select prismodell.id as prismodell_id,
                   prismodell.prismodell_type,
                   prismodell.valuta as prismodell_valuta,
                   prismodell.prisbetingelser as prismodell_prisbetingelser,
                   prismodell.satser as prismodell_satser,
                   prismodell.totalbelop as prismodell_totalbelop,
                   prismodell.tilskudd as prismodell_tilskudd
            from gjennomforing
                join prismodell on prismodell.id = gjennomforing.prismodell_id
            where gjennomforing.id = ?::uuid
        """.trimIndent()

        return session.single(queryOf(query, id)) { it.toPrismodell() }
    }

    fun setPrismodellId(gjennomforingId: UUID, prismodellId: UUID) {
        @Language("PostgreSQL")
        val query = """
            update gjennomforing
            set prismodell_id = ?::uuid
            where id = ?::uuid
        """.trimIndent()

        session.execute(queryOf(query, prismodellId, gjennomforingId))
    }

    fun setFreeTextSearch(id: UUID, content: List<String>) {
        @Language("PostgreSQL")
        val query = """
            update gjennomforing
            set fts = to_tsvector('norwegian', :content)
            where id = :id
        """.trimIndent()
        val params = mapOf(
            "id" to id,
            "content" to content.joinToString(" "),
        )
        session.execute(queryOf(query, params))
    }

    fun setPublisert(id: UUID, publisert: Boolean): Int {
        @Language("PostgreSQL")
        val query = """
           update gjennomforing
           set publisert = ?
           where id = ?::uuid
        """.trimIndent()

        return session.update(queryOf(query, publisert, id))
    }

    fun setApentForPamelding(id: UUID, apentForPamelding: Boolean): Int {
        @Language("PostgreSQL")
        val query = """
           update gjennomforing
           set apent_for_pamelding = ?
           where id = ?::uuid
        """.trimIndent()

        return session.update(queryOf(query, apentForPamelding, id))
    }

    fun setTilgjengeligForArrangorDato(id: UUID, date: LocalDate): Int {
        @Language("PostgreSQL")
        val query = """
            update gjennomforing
            set tilgjengelig_for_arrangor_dato = ?
            where id = ?::uuid
        """.trimIndent()

        return session.update(queryOf(query, date, id))
    }

    fun setStatus(
        id: UUID,
        status: GjennomforingStatusType,
        sluttDato: LocalDate?,
        aarsaker: List<AvbrytGjennomforingAarsak>?,
        forklaring: String?,
    ): Int = with(session) {
        @Language("PostgreSQL")
        val query = """
            update gjennomforing
            set status = :status,
                slutt_dato = coalesce(:slutt_dato, slutt_dato),
                avbrutt_aarsaker = :aarsaker,
                avbrutt_forklaring = :forklaring
            where id = :id::uuid
        """.trimIndent()

        val params = mapOf(
            "id" to id,
            "status" to status.name,
            "slutt_dato" to sluttDato,
            "aarsaker" to aarsaker?.let { session.createTextArray(it) },
            "forklaring" to forklaring,
        )
        return update(queryOf(query, params))
    }

    fun frikobleKontaktpersonFraGjennomforing(kontaktpersonId: UUID, gjennomforingId: UUID) {
        @Language("PostgreSQL")
        val query = """
            delete
            from gjennomforing_arrangor_kontaktperson
            where arrangor_kontaktperson_id = ?::uuid and gjennomforing_id = ?::uuid
        """.trimIndent()

        session.update(queryOf(query, kontaktpersonId, gjennomforingId))
    }

    fun setStengtHosArrangor(
        id: UUID,
        periode: Periode,
        beskrivelse: String,
    ) {
        @Language("PostgreSQL")
        val query = """
            insert into gjennomforing_stengt_hos_arrangor (gjennomforing_id, periode, beskrivelse)
            values (:gjennomforing_id::uuid, :periode::daterange, :beskrivelse)
        """.trimIndent()

        val params = mapOf(
            "gjennomforing_id" to id,
            "periode" to periode.toDaterange(),
            "beskrivelse" to beskrivelse,
        )

        session.execute(queryOf(query, params))
    }

    fun deleteStengtHosArrangor(
        id: Int,
    ) {
        @Language("PostgreSQL")
        val query = """
            delete from gjennomforing_stengt_hos_arrangor
            where id = ?
        """.trimIndent()

        session.execute(queryOf(query, id))
    }

    fun insertKoordinatorForGjennomforing(
        id: UUID,
        navIdent: NavIdent,
        gjennomforingId: UUID,
    ) {
        @Language("PostgreSQL")
        val query = """
            insert into gjennomforing_koordinator(id, nav_ident, gjennomforing_id)
            values(:id::uuid, :nav_ident, :gjennomforing_id::uuid)
            on conflict (nav_ident, gjennomforing_id) do nothing
        """.trimIndent()

        val params = mapOf(
            "id" to id,
            "nav_ident" to navIdent.value,
            "gjennomforing_id" to gjennomforingId,
        )
        session.execute(queryOf(query, params))
    }

    fun aquireLock(id: UUID) {
        @Language("PostgreSQL")
        val query = """
            select id from gjennomforing where id = ?::uuid for update
        """.trimIndent()
        session.execute(queryOf(query, id))
    }

    fun deleteKoordinatorForGjennomforing(
        id: UUID,
    ) {
        @Language("PostgreSQL")
        val query = """
            delete from gjennomforing_koordinator
            where id = ?::uuid
        """.trimIndent()

        session.execute(queryOf(query, id))
    }

    fun delete(id: UUID): Int {
        @Language("PostgreSQL")
        val query = """
            delete from gjennomforing
            where id = ?::uuid
        """.trimIndent()

        return session.update(queryOf(query, id))
    }
}

private fun Row.toGjennomforing(heleKodeverket: List<NavEnhetDto>): Gjennomforing {
    return when (GjennomforingType.valueOf(string("gjennomforing_type"))) {
        GjennomforingType.AVTALE -> toGjennomforingAvtale(heleKodeverket)
        GjennomforingType.ENKELTPLASS -> toGjennomforingEnkeltplass()
        GjennomforingType.ARENA -> toGjennomforingArena()
    }
}

private fun Row.toGjennomforingKompakt(heleKodeverket: List<NavEnhetDto>): GjennomforingKompakt {
    val arrangor = GjennomforingKompakt.ArrangorUnderenhet(
        id = uuid("arrangor_id"),
        organisasjonsnummer = Organisasjonsnummer(string("arrangor_organisasjonsnummer")),
        navn = string("arrangor_navn"),
    )
    val tiltakstype = GjennomforingKompakt.Tiltakstype(
        id = uuid("tiltakstype_id"),
        navn = string("tiltakstype_navn"),
        tiltakskode = Tiltakskode.valueOf(string("tiltakstype_tiltakskode")),
    )
    return when (GjennomforingType.valueOf(string("gjennomforing_type"))) {
        GjennomforingType.AVTALE -> {
            GjennomforingAvtaleKompakt(
                id = uuid("id"),
                avtaleId = uuid("avtale_id"),
                navn = string("navn"),
                lopenummer = Tiltaksnummer(string("lopenummer")),
                startDato = localDate("start_dato"),
                sluttDato = localDateOrNull("slutt_dato"),
                status = toGjennomforingAvtaleStatus(),
                publisert = boolean("publisert"),
                kontorstruktur = Kontorstruktur.fromNavEnheter(toNavEnheter().medOverordnedeEnheter(heleKodeverket)),
                arrangor = arrangor,
                tiltakstype = tiltakstype,
            )
        }

        GjennomforingType.ENKELTPLASS -> {
            GjennomforingEnkeltplassKompakt(
                id = uuid("id"),
                lopenummer = Tiltaksnummer(string("lopenummer")),
                startDato = localDateOrNull("start_dato"),
                sluttDato = localDateOrNull("slutt_dato"),
                status = GjennomforingEnkeltplassStatus.from(GjennomforingStatusType.valueOf(string("status"))),
                arrangor = arrangor,
                tiltakstype = tiltakstype,
                kontorstruktur = toAnsvarligEnhetKontorstruktur(heleKodeverket),
            )
        }

        GjennomforingType.ARENA -> {
            GjennomforingArenaKompakt(
                id = uuid("id"),
                navn = string("navn"),
                lopenummer = Tiltaksnummer(string("lopenummer")),
                startDato = localDate("start_dato"),
                sluttDato = localDateOrNull("slutt_dato"),
                status = toGjennomforingAvtaleStatus(),
                arrangor = arrangor,
                tiltakstype = tiltakstype,
            )
        }
    }
}

private fun Row.toGjennomforingAvtale(heleKodeverket: List<NavEnhetDto>): GjennomforingAvtale {
    return GjennomforingAvtale(
        id = uuid("id"),
        artskontokode = stringOrNull("artskontokode")?.let { Artskontokode.valueOf(it) },
        tiltakstype = Gjennomforing.Tiltakstype(
            id = uuid("tiltakstype_id"),
            navn = string("tiltakstype_navn"),
            tiltakskode = Tiltakskode.valueOf(string("tiltakstype_tiltakskode")),
        ),
        navn = string("navn"),
        lopenummer = Tiltaksnummer(string("lopenummer")),
        arrangor = Gjennomforing.ArrangorUnderenhet(
            id = uuid("arrangor_id"),
            organisasjonsnummer = Organisasjonsnummer(string("arrangor_organisasjonsnummer")),
            navn = string("arrangor_navn"),
            slettet = boolean("arrangor_slettet"),
        ),
        startDato = localDate("start_dato"),
        sluttDato = localDateOrNull("slutt_dato"),
        status = toGjennomforingAvtaleStatus(),
        antallPlasser = int("antall_plasser"),
        apentForPamelding = boolean("apent_for_pamelding"),
        avtaleId = uuid("avtale_id"),
        ansvarligEnhet = toAnsvarligEnhet(),
        prismodell = toPrismodell(),
        oppstart = GjennomforingOppstartstype.valueOf(string("oppstart")),
        pameldingType = string("pamelding_type").let { GjennomforingPameldingType.valueOf(it) },
        opprettetTidspunkt = instant("opprettet_tidspunkt"),
        oppdatertTidspunkt = instant("oppdatert_tidspunkt"),
        deltidsprosent = doubleOrNull("deltidsprosent"),
        arena = stringOrNull("arena_tiltaksnummer")?.let {
            Gjennomforing.ArenaData(
                tiltaksnummer = Tiltaksnummer(it),
                ansvarligNavEnhet = stringOrNull("arena_nav_enhet_enhetsnummer"),
            )
        },
        kontorstruktur = Kontorstruktur.fromNavEnheter(toNavEnheter().medOverordnedeEnheter(heleKodeverket)),
        stengt = toStengtePerioder(),
    )
}

private fun Row.toGjennomforingAvtaleDetaljer(heleKodeverket: List<NavEnhetDto>): GjennomforingAvtaleDetaljer {
    val kontaktpersoner = stringOrNull("nav_kontaktpersoner_json")
        ?.let { Json.decodeFromString<List<GjennomforingAvtaleDetaljer.GjennomforingKontaktperson>>(it) }
        ?: emptyList()
    val arrangorKontaktpersoner = stringOrNull("arrangor_kontaktpersoner_json")
        ?.let { Json.decodeFromString<List<GjennomforingAvtaleDetaljer.ArrangorKontaktperson>>(it) }
        ?: emptyList()
    val opplaringKategorisering = stringOrNull("opplaring_kategorisering_json")
        ?.let { JsonIgnoreUnknownKeys.decodeFromString<OpplaringKategoriseringDetaljer>(it) }
    return GjennomforingAvtaleDetaljer(
        administratorer = toAdministratorer(),
        kontorstruktur = Kontorstruktur.fromNavEnheter(toNavEnheter().medOverordnedeEnheter(heleKodeverket)),
        kontaktpersoner = kontaktpersoner,
        oppmoteSted = stringOrNull("oppmote_sted"),
        faneinnhold = stringOrNull("faneinnhold")?.let { Json.decodeFromString(it) },
        beskrivelse = stringOrNull("beskrivelse"),
        publisert = boolean("publisert"),
        estimertVentetid = intOrNull("estimert_ventetid_verdi")?.let {
            GjennomforingAvtaleDetaljer.EstimertVentetid(
                verdi = int("estimert_ventetid_verdi"),
                enhet = string("estimert_ventetid_enhet"),
            )
        },
        tilgjengeligForArrangorDato = localDateOrNull("tilgjengelig_for_arrangor_dato"),
        opplaringKategorisering = opplaringKategorisering,
        arrangorKontaktpersoner = arrangorKontaktpersoner,
    )
}

private fun Row.toGjennomforingAvtaleStatus(): GjennomforingAvtaleStatus {
    val aarsaker = arrayOrNull<String>("avbrutt_aarsaker")?.map { AvbrytGjennomforingAarsak.valueOf(it) } ?: emptyList()
    return GjennomforingAvtaleStatus.from(
        type = GjennomforingStatusType.valueOf(string("status")),
        aarsaker = aarsaker,
        forklaring = stringOrNull("avbrutt_forklaring"),
    )
}

private fun Row.toStengtePerioder(): List<GjennomforingAvtale.StengtPeriode> {
    return stringOrNull("stengt_perioder_json")
        ?.let { Json.decodeFromString<List<GjennomforingAvtale.StengtPeriode>>(it) }
        ?: emptyList()
}

private fun Row.toAnsvarligEnhetKontorstruktur(heleKodeverket: List<NavEnhetDto>): List<Kontorstruktur> {
    val enhetsnummer = stringOrNull("ansvarlig_enhet_enhetsnummer") ?: return emptyList()
    val kontor = Kontorstruktur.Kontor(
        navn = string("ansvarlig_enhet_navn"),
        enhetsnummer = NavEnhetNummer(enhetsnummer),
        type = if (boolean("ansvarlig_enhet_geografisk")) Kontorstruktur.Kontortype.LOKAL else Kontorstruktur.Kontortype.SPESIALENHET,
        egenskaper = emptySet(),
    )
    return Kontorstruktur.fromNavEnheter(
        listOf(NavEnhetDto(kontor.navn, kontor.enhetsnummer, null, egenskaper = emptySet()))
            .medOverordnedeEnheter(heleKodeverket),
    )
}

private fun Row.toNavEnheter(): List<NavEnhetDto> {
    return stringOrNull("nav_enheter_json")?.let { Json.decodeFromString<List<NavEnhetDto>>(it) } ?: emptyList()
}

private fun Row.toAdministratorer(): List<GjennomforingAvtaleDetaljer.Administrator> {
    return stringOrNull("administratorer_json")
        ?.let { Json.decodeFromString<List<GjennomforingAvtaleDetaljer.Administrator>>(it) }
        ?: emptyList()
}

private fun Row.toGjennomforingEnkeltplass(): GjennomforingEnkeltplass {
    return GjennomforingEnkeltplass(
        id = uuid("id"),
        artskontokode = stringOrNull("artskontokode")?.let { Artskontokode.valueOf(it) },
        lopenummer = Tiltaksnummer(string("lopenummer")),
        opprettetTidspunkt = instant("opprettet_tidspunkt"),
        oppdatertTidspunkt = instant("oppdatert_tidspunkt"),
        arrangor = Gjennomforing.ArrangorUnderenhet(
            id = uuid("arrangor_id"),
            organisasjonsnummer = Organisasjonsnummer(string("arrangor_organisasjonsnummer")),
            navn = string("arrangor_navn"),
            slettet = boolean("arrangor_slettet"),
        ),
        tiltakstype = Gjennomforing.Tiltakstype(
            id = uuid("tiltakstype_id"),
            navn = string("tiltakstype_navn"),
            tiltakskode = Tiltakskode.valueOf(string("tiltakstype_tiltakskode")),
        ),
        arena = stringOrNull("arena_tiltaksnummer")?.let {
            Gjennomforing.ArenaData(
                tiltaksnummer = Tiltaksnummer(it),
                ansvarligNavEnhet = stringOrNull("arena_nav_enhet_enhetsnummer"),
            )
        },
        navn = string("navn"),
        startDato = localDateOrNull("start_dato"),
        sluttDato = localDateOrNull("slutt_dato"),
        status = GjennomforingEnkeltplassStatus.from(GjennomforingStatusType.valueOf(string("status"))),
        deltidsprosent = doubleOrNull("deltidsprosent"),
        antallPlasser = int("antall_plasser"),
        prismodell = toPrismodell(),
        oppstart = GjennomforingOppstartstype.valueOf(string("oppstart")),
        pameldingType = GjennomforingPameldingType.valueOf(string("pamelding_type")),
        ansvarligEnhet = toAnsvarligEnhet(),
    )
}

private fun Row.toAnsvarligEnhet(): AnsvarligEnhet = AnsvarligEnhet(
    enhetsnummer = NavEnhetNummer(string("ansvarlig_enhet_enhetsnummer")),
    navn = string("ansvarlig_enhet_navn"),
)

private fun Row.toGjennomforingArena(): GjennomforingArena {
    return GjennomforingArena(
        id = uuid("id"),
        artskontokode = stringOrNull("artskontokode")?.let { Artskontokode.valueOf(it) },
        lopenummer = Tiltaksnummer(string("lopenummer")),
        opprettetTidspunkt = instant("opprettet_tidspunkt"),
        oppdatertTidspunkt = instant("oppdatert_tidspunkt"),
        arrangor = Gjennomforing.ArrangorUnderenhet(
            id = uuid("arrangor_id"),
            organisasjonsnummer = Organisasjonsnummer(string("arrangor_organisasjonsnummer")),
            navn = string("arrangor_navn"),
            slettet = boolean("arrangor_slettet"),
        ),
        tiltakstype = Gjennomforing.Tiltakstype(
            id = uuid("tiltakstype_id"),
            navn = string("tiltakstype_navn"),
            tiltakskode = Tiltakskode.valueOf(string("tiltakstype_tiltakskode")),
        ),
        arena = stringOrNull("arena_tiltaksnummer")?.let {
            Gjennomforing.ArenaData(
                tiltaksnummer = Tiltaksnummer(it),
                ansvarligNavEnhet = stringOrNull("arena_nav_enhet_enhetsnummer"),
            )
        },
        navn = string("navn"),
        startDato = localDate("start_dato"),
        sluttDato = localDateOrNull("slutt_dato"),
        status = toGjennomforingAvtaleStatus(),
        deltidsprosent = double("deltidsprosent"),
        antallPlasser = int("antall_plasser"),
        oppstart = GjennomforingOppstartstype.valueOf(string("oppstart")),
        pameldingType = GjennomforingPameldingType.valueOf(string("pamelding_type")),
    )
}
