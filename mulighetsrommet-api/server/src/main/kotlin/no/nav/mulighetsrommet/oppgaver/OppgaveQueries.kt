package no.nav.mulighetsrommet.oppgaver

import kotlinx.serialization.json.Json
import kotliquery.Row
import kotliquery.Session
import kotliquery.queryOf
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingType
import no.nav.mulighetsrommet.api.domain.navenhet.Kontorstruktur
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhetDto
import no.nav.mulighetsrommet.api.persistence.avtale.createArrayOfAvtaleStatus
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnStatus
import no.nav.mulighetsrommet.api.tilskuddbehandling.db.TilskuddBehandlingStatus
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingLinjeStatus
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingStatusType
import no.nav.mulighetsrommet.database.createArrayOfValue
import no.nav.mulighetsrommet.database.createTextArray
import no.nav.mulighetsrommet.database.createUuidArray
import no.nav.mulighetsrommet.database.datatypes.periode
import no.nav.mulighetsrommet.model.Agent
import no.nav.mulighetsrommet.model.AvtaleStatusType
import no.nav.mulighetsrommet.model.NavEnhetNummer
import no.nav.mulighetsrommet.model.Organisasjonsnummer
import no.nav.mulighetsrommet.model.Periode
import no.nav.mulighetsrommet.model.Tiltakskode
import no.nav.mulighetsrommet.model.Tiltaksnummer
import no.nav.mulighetsrommet.model.toAgent
import org.intellij.lang.annotations.Language
import java.time.LocalDateTime
import java.util.UUID

class OppgaveQueries(private val session: Session) {
    fun getEnkeltplassOppgaveData(
        tiltakskoder: Set<Tiltakskode>?,
        navEnheter: Set<NavEnhetNummer>?,
        arrangorer: Set<UUID>?,
    ): List<EnkeltplassOppgaveData> {
        @Language("PostgreSQL")
        val query = """
            SELECT
                gjennomforing.id,
                gjennomforing.lopenummer,
                gjennomforing.gjennomforing_type,
                nav_enhet.enhetsnummer AS ansvarlig_enhet_enhetsnummer,
                nav_enhet.navn AS ansvarlig_enhet_navn,
                tiltakstype.tiltakskode AS tiltakstype_tiltakskode,
                tiltakstype.navn AS tiltakstype_navn,
                coalesce(prisendring.behandlet_av, okonomi.behandlet_av) as behandlet_av,
                coalesce(prisendring.behandlet_tidspunkt, okonomi.behandlet_tidspunkt) as behandlet_tidspunkt,
                arrangor.navn as arrangor_navn,
                arrangor.id as arrangor_id,
                arrangor.organisasjonsnummer as arrangor_organisasjonsnummer
            FROM gjennomforing
            INNER JOIN arrangor on gjennomforing.arrangor_id = arrangor.id
            INNER JOIN tiltakstype ON tiltakstype.id = gjennomforing.tiltakstype_id
            INNER JOIN nav_enhet ON nav_enhet.enhetsnummer = gjennomforing.ansvarlig_enhet
            LEFT JOIN (
                SELECT DISTINCT ON (entity_id) *
                FROM totrinnskontroll
                WHERE type = 'ENKELTPLASS_PRISENDRING'
                ORDER BY entity_id, behandlet_tidspunkt DESC
            ) prisendring ON prisendring.entity_id = gjennomforing.id
            LEFT JOIN (
                SELECT DISTINCT ON (entity_id) *
                FROM totrinnskontroll
                WHERE type = 'ENKELTPLASS_OKONOMI'
                ORDER BY entity_id, behandlet_tidspunkt DESC
            ) okonomi ON okonomi.entity_id = gjennomforing.id
            WHERE gjennomforing.gjennomforing_type = 'ENKELTPLASS'
                AND coalesce(prisendring.status, okonomi.status) = 'TIL_BEHANDLING'
                AND EXISTS (
                    SELECT 1
                    FROM deltaker
                    WHERE deltaker.gjennomforing_id = gjennomforing.id
                )
                AND (:tiltakskoder::text[] IS NULL OR tiltakstype.tiltakskode = ANY(:tiltakskoder))
                AND (
                    :nav_enheter::text[] IS NULL
                    OR gjennomforing.ansvarlig_enhet = ANY(:nav_enheter)
                    OR EXISTS (
                        SELECT 1
                        FROM nav_enhet valgt_nav_enhet
                        WHERE valgt_nav_enhet.enhetsnummer = ANY(:nav_enheter)
                            AND valgt_nav_enhet.overordnet_enhet = gjennomforing.ansvarlig_enhet
                    )
                )
                AND (:arrangorer::uuid[] IS NULL OR arrangor.id = ANY(:arrangorer))
        """.trimIndent()

        val params = mapOf(
            "tiltakskoder" to tiltakskoder?.let { session.createTextArray(it) },
            "nav_enheter" to navEnheter?.let { session.createArrayOfValue(it) { it.value } },
            "arrangorer" to arrangorer?.let { session.createUuidArray(it) },
        )

        return session.list(queryOf(query, params)) { row ->
            EnkeltplassOppgaveData(
                ansvarligEnhet = OppgaveEnhet(
                    nummer = NavEnhetNummer(row.string("ansvarlig_enhet_enhetsnummer")),
                    navn = row.string("ansvarlig_enhet_navn"),
                ),
                behandletAv = row.string("behandlet_av").toAgent(),
                behandletTidspunkt = row.localDateTime("behandlet_tidspunkt"),
                tiltakstype = row.toOppgaveTiltakstype(),
                gjennomforing = OppgaveGjennomforing.Enkeltplass(
                    id = row.uuid("id"),
                    lopenummer = Tiltaksnummer(row.string("lopenummer")),
                ),
                arrangor = OppgaveArrangor(
                    Organisasjonsnummer(row.string("arrangor_organisasjonsnummer")),
                    row.string("arrangor_navn"),
                    row.uuid("arrangor_id"),
                ),
            )
        }
    }

    fun getEnkeltplassSattPaVentOppgaveData(
        tiltakskoder: Set<Tiltakskode>?,
        navEnheter: Set<NavEnhetNummer>?,
        arrangorer: Set<UUID>?,
    ): List<EnkeltplassSattPaVentOppgaveData> {
        @Language("PostgreSQL")
        val query = """
            SELECT
                gjennomforing.id,
                gjennomforing.lopenummer,
                gjennomforing.gjennomforing_type,
                nav_enhet.enhetsnummer AS ansvarlig_enhet_enhetsnummer,
                nav_enhet.navn AS ansvarlig_enhet_navn,
                tiltakstype.tiltakskode AS tiltakstype_tiltakskode,
                tiltakstype.navn AS tiltakstype_navn,
                coalesce(prisendring.besluttet_tidspunkt, okonomi.besluttet_tidspunkt) as besluttet_tidspunkt,
                arrangor.navn as arrangor_navn,
                arrangor.id as arrangor_id,
                arrangor.organisasjonsnummer as arrangor_organisasjonsnummer
            FROM gjennomforing
            INNER JOIN arrangor on gjennomforing.arrangor_id = arrangor.id
            INNER JOIN tiltakstype ON tiltakstype.id = gjennomforing.tiltakstype_id
            INNER JOIN nav_enhet ON nav_enhet.enhetsnummer = gjennomforing.ansvarlig_enhet
            LEFT JOIN (
                SELECT DISTINCT ON (entity_id) *
                FROM totrinnskontroll
                WHERE type = 'ENKELTPLASS_PRISENDRING'
                ORDER BY entity_id, behandlet_tidspunkt DESC
            ) prisendring ON prisendring.entity_id = gjennomforing.id
            LEFT JOIN (
                SELECT DISTINCT ON (entity_id) *
                FROM totrinnskontroll
                WHERE type = 'ENKELTPLASS_OKONOMI'
                ORDER BY entity_id, behandlet_tidspunkt DESC
            ) okonomi ON okonomi.entity_id = gjennomforing.id
            WHERE gjennomforing.gjennomforing_type = 'ENKELTPLASS'
                AND coalesce(prisendring.status, okonomi.status) = 'SATT_PA_VENT'
                AND (:tiltakskoder::text[] IS NULL OR tiltakstype.tiltakskode = ANY(:tiltakskoder))
                AND (
                    :nav_enheter::text[] IS NULL
                    OR gjennomforing.ansvarlig_enhet = ANY(:nav_enheter)
                    OR EXISTS (
                        SELECT 1
                        FROM nav_enhet valgt_nav_enhet
                        WHERE valgt_nav_enhet.enhetsnummer = ANY(:nav_enheter)
                            AND valgt_nav_enhet.overordnet_enhet = gjennomforing.ansvarlig_enhet
                    )
                )
                AND (:arrangorer::uuid[] IS NULL OR arrangor.id = ANY(:arrangorer))
        """.trimIndent()

        val params = mapOf(
            "tiltakskoder" to tiltakskoder?.let { session.createTextArray(it) },
            "nav_enheter" to navEnheter?.let { session.createArrayOfValue(it) { it.value } },
            "arrangorer" to arrangorer?.let { session.createUuidArray(it) },
        )
        return session.list(queryOf(query, params)) { row ->
            EnkeltplassSattPaVentOppgaveData(
                ansvarligEnhet = OppgaveEnhet(
                    nummer = NavEnhetNummer(row.string("ansvarlig_enhet_enhetsnummer")),
                    navn = row.string("ansvarlig_enhet_navn"),
                ),
                besluttetTidspunkt = requireNotNull(row.localDateTimeOrNull("besluttet_tidspunkt")),
                tiltakstype = row.toOppgaveTiltakstype(),
                gjennomforing = OppgaveGjennomforing.Enkeltplass(
                    id = row.uuid("id"),
                    lopenummer = Tiltaksnummer(row.string("lopenummer")),
                ),
                arrangor = OppgaveArrangor(
                    Organisasjonsnummer(row.string("arrangor_organisasjonsnummer")),
                    row.string("arrangor_navn"),
                    row.uuid("arrangor_id"),
                ),
            )
        }
    }

    fun getGjennomforingManglerAdministratorOppgaveData(
        tiltakskoder: Set<Tiltakskode>,
        navEnheter: Set<NavEnhetNummer>,
        arrangorer: Set<UUID>?,
    ): List<GjennomforingManglerAdministratorOppgaveData> {
        @Language("PostgreSQL")
        val query = """
            select
                id,
                navn,
                oppdatert_tidspunkt,
                tiltakstype_tiltakskode,
                tiltakstype_navn,
                nav_enheter_json,
                arrangor_organisasjonsnummer,
                arrangor_navn,
                arrangor_id,
                ansvarlig_enhet_enhetsnummer,
                ansvarlig_enhet_navn
            from view_gjennomforing
            where (:tiltakskoder::text[] is null or tiltakstype_tiltakskode = any(:tiltakskoder))
                and gjennomforing_type = 'AVTALE'
                and status = 'GJENNOMFORES'
                and (:nav_enheter::text[] is null or
                   exists(select true
                          from jsonb_array_elements(nav_enheter_json) as nav_enhet
                          where nav_enhet ->> 'enhetsnummer' = any (:nav_enheter)))
                and jsonb_array_length(coalesce(administratorer_json, '[]')) = 0
                and (:arrangorer::uuid[] is null or arrangor_id = any(:arrangorer))
        """.trimIndent()

        val params = mapOf(
            "tiltakskoder" to tiltakskoder.ifEmpty { null }?.let { session.createTextArray(it) },
            "nav_enheter" to navEnheter.ifEmpty { null }?.let { session.createArrayOfValue(it) { it.value } },
            "arrangorer" to arrangorer?.let { session.createUuidArray(it) },
        )

        return session.list(queryOf(query, params)) { row ->
            val navEnheter = row.stringOrNull("nav_enheter_json")
                ?.let { json -> Json.decodeFromString<List<NavEnhetDto>>(json) }
                ?: emptyList()
            GjennomforingManglerAdministratorOppgaveData(
                id = row.uuid("id"),
                navn = row.string("navn"),
                ansvarligEnhet = OppgaveEnhet(
                    nummer = NavEnhetNummer(row.string("ansvarlig_enhet_enhetsnummer")),
                    navn = row.string("ansvarlig_enhet_navn"),
                ),
                oppdatertTidspunkt = row.localDateTime("oppdatert_tidspunkt"),
                kontorstruktur = Kontorstruktur.fromNavEnheter(navEnheter),
                tiltakstype = row.toOppgaveTiltakstype(),
                arrangor = OppgaveArrangor(
                    Organisasjonsnummer(row.string("arrangor_organisasjonsnummer")),
                    row.string("arrangor_navn"),
                    row.uuid("arrangor_id"),
                ),
            )
        }
    }

    fun getUtbetalingLinjeOppgaveData(
        kostnadssteder: Set<NavEnhetNummer>?,
        tiltakskoder: Set<Tiltakskode>?,
        arrangorer: Set<UUID>?,
    ): List<UtbetalingLinjeOppgaveData> {
        @Language("PostgreSQL")
        val query = """
            SELECT
                utbetaling_linje.id,
                utbetaling_linje.tilsagn_id,
                utbetaling_linje.utbetaling_id,
                utbetaling_linje.status,
                utbetaling_linje.belop,
                utbetaling_linje.gjor_opp_tilsagn,
                utbetaling_linje.periode,
                utbetaling_linje.lopenummer,
                utbetaling_linje.fakturanummer,
                utbetaling_linje.faktura_status,
                nav_enhet.navn AS kostnadssted_navn,
                nav_enhet.enhetsnummer AS kostnadssted_enhetsnummer,
                gjennomforing.id as gjennomforing_id,
                gjennomforing.lopenummer as gjennomforing_lopenummer,
                gjennomforing.navn as gjennomforing_navn,
                gjennomforing.gjennomforing_type,
                tiltakstype.tiltakskode as tiltakstype_tiltakskode,
                tiltakstype.navn AS tiltakstype_navn,
                tk.besluttet_tidspunkt,
                tk.behandlet_tidspunkt,
                tk.behandlet_av,
                arrangor.navn as arrangor_navn,
                arrangor.id as arrangor_id,
                arrangor.organisasjonsnummer as arrangor_organisasjonsnummer
            FROM utbetaling_linje
            INNER JOIN utbetaling ON utbetaling.id = utbetaling_linje.utbetaling_id
            INNER JOIN tilsagn ON tilsagn.id = utbetaling_linje.tilsagn_id
            INNER JOIN nav_enhet ON tilsagn.kostnadssted = nav_enhet.enhetsnummer
            INNER JOIN gjennomforing ON gjennomforing.id = tilsagn.gjennomforing_id
            LEFT JOIN arrangor on gjennomforing.arrangor_id = arrangor.id
            INNER JOIN tiltakstype ON tiltakstype.id = gjennomforing.tiltakstype_id
            INNER JOIN (
                SELECT DISTINCT ON (entity_id) *
                FROM totrinnskontroll
                WHERE type = 'UTBETALING_LINJE_OPPRETTELSE'
                ORDER BY entity_id, behandlet_tidspunkt DESC
            ) tk ON tk.entity_id = utbetaling_linje.id
            WHERE
                utbetaling.status NOT IN ('TIL_AVBRYTELSE', 'AVBRUTT')
                AND (:tiltakskoder::text[] IS NULL OR tiltakstype.tiltakskode = ANY(:tiltakskoder))
                AND (:kostnadssteder::text[] IS NULL OR tilsagn.kostnadssted = ANY(:kostnadssteder))
                AND (:arrangorer::uuid[] IS NULL OR arrangor.id = ANY(:arrangorer))
        """.trimIndent()

        val params = mapOf(
            "tiltakskoder" to tiltakskoder?.let { session.createTextArray(it) },
            "kostnadssteder" to kostnadssteder?.let { session.createArrayOfValue(it) { it.value } },
            "arrangorer" to arrangorer?.let { session.createUuidArray(it) },
        )

        return session.list(queryOf(query, params)) { row ->
            UtbetalingLinjeOppgaveData(
                tilsagnId = row.uuid("tilsagn_id"),
                utbetalingId = row.uuid("utbetaling_id"),
                id = row.uuid("id"),
                periode = row.periode("periode"),
                status = UtbetalingLinjeStatus.valueOf(row.string("status")),
                kostnadssted = OppgaveEnhet(
                    navn = row.string("kostnadssted_navn"),
                    nummer = NavEnhetNummer(row.string("kostnadssted_enhetsnummer")),
                ),
                opprettelse = UtbetalingLinjeOppgaveData.Opprettelse(
                    behandletAv = row.string("behandlet_av").toAgent(),
                    behandletTidspunkt = row.localDateTime("behandlet_tidspunkt"),
                    besluttetTidspunkt = row.localDateTimeOrNull("besluttet_tidspunkt"),
                ),
                tiltakstype = row.toOppgaveTiltakstype(),
                gjennomforing = row.toOppgaveGjennomforing(),
                arrangor = OppgaveArrangor(
                    Organisasjonsnummer(row.string("arrangor_organisasjonsnummer")),
                    row.string("arrangor_navn"),
                    row.uuid("arrangor_id"),
                ),
            )
        }
    }

    fun getTilsagnOppgaveData(arrangorer: Set<UUID>?): List<TilsagnOppgaveData> {
        @Language("PostgreSQL")
        val query = """
            select
                tilsagn.id,
                tilsagn.bestillingsnummer,
                tilsagn.bestilling_status,
                tilsagn.belop_brukt,
                tilsagn.kostnadssted,
                tilsagn.status,
                nav_enhet.navn                    as kostnadssted_navn,
                gjennomforing.id                  as gjennomforing_id,
                gjennomforing.lopenummer          as gjennomforing_lopenummer,
                gjennomforing.navn                as gjennomforing_navn,
                gjennomforing.gjennomforing_type,
                tiltakstype.tiltakskode           as tiltakstype_tiltakskode,
                tiltakstype.navn                  as tiltakstype_navn,
                arrangor.navn as arrangor_navn,
                arrangor.id as arrangor_id,
                arrangor.organisasjonsnummer as arrangor_organisasjonsnummer
            from tilsagn
                inner join nav_enhet on nav_enhet.enhetsnummer = tilsagn.kostnadssted
                inner join gjennomforing on gjennomforing.id = tilsagn.gjennomforing_id
                inner join arrangor on gjennomforing.arrangor_id = arrangor.id
                inner join tiltakstype on tiltakstype.id = gjennomforing.tiltakstype_id
            where
                (:statuser::text[] is null or tilsagn.status = any(:statuser))
                and (:arrangorer::uuid[] is null or arrangor.id = any(:arrangorer))
            order by tilsagn.created_at desc
        """.trimIndent()

        val params = mapOf(
            "statuser" to listOf(
                TilsagnStatus.TIL_GODKJENNING,
                TilsagnStatus.TIL_ANNULLERING,
                TilsagnStatus.TIL_OPPGJOR,
                TilsagnStatus.RETURNERT,
            ).let { session.createTextArray(it) },
            "arrangorer" to arrangorer?.let { session.createUuidArray(it) },
        )

        return session.list(queryOf(query, params)) { row ->
            TilsagnOppgaveData(
                id = row.uuid("id"),
                status = TilsagnStatus.valueOf(row.string("status")),
                belopBrukt = row.int("belop_brukt"),
                kostnadssted = OppgaveEnhet(
                    navn = row.string("kostnadssted_navn"),
                    nummer = NavEnhetNummer(row.string("kostnadssted")),
                ),
                bestillingsnummer = row.string("bestillingsnummer"),
                tiltakstype = row.toOppgaveTiltakstype(),
                gjennomforing = row.toOppgaveGjennomforing(),
                arrangor = OppgaveArrangor(
                    Organisasjonsnummer(row.string("arrangor_organisasjonsnummer")),
                    row.string("arrangor_navn"),
                    row.uuid("arrangor_id"),
                ),
            )
        }
    }

    fun getUtbetalingBehandlingOppgaveData(
        tiltakskoder: Set<Tiltakskode>?,
        arrangorer: Set<UUID>?,
    ): List<UtbetalingBehandlingOppgaveData> {
        @Language("PostgreSQL")
        val utbetalingQuery = """
            select
                utbetaling.id,
                utbetaling.periode,
                utbetaling.created_at,
                utbetaling.innsendt_av_arrangor_tidspunkt,
                utbetaling.status,
                gjennomforing.id as gjennomforing_id,
                gjennomforing.lopenummer as gjennomforing_lopenummer,
                gjennomforing.navn as gjennomforing_navn,
                gjennomforing.gjennomforing_type,
                gjennomforing.ansvarlig_enhet as ansvarlig_enhet_enhetsnummer,
                nav_enhet.navn as ansvarlig_enhet_navn,
                tiltakstype.navn as tiltakstype_navn,
                tiltakstype.tiltakskode as tiltakstype_tiltakskode,
                coalesce(ks.kostnadssteder, enheter.enheter) as kostnadssteder,
                arrangor.navn as arrangor_navn,
                arrangor.id as arrangor_id,
                arrangor.organisasjonsnummer as arrangor_organisasjonsnummer,
                avbrytelse.avbrytelse_behandlet_tidspunkt,
                avbrytelse.avbrytelse_behandlet_av
            from utbetaling
                join gjennomforing on gjennomforing.id = utbetaling.gjennomforing_id
                inner join nav_enhet on gjennomforing.ansvarlig_enhet = nav_enhet.enhetsnummer
                inner join arrangor on gjennomforing.arrangor_id = arrangor.id
                join tiltakstype on gjennomforing.tiltakstype_id = tiltakstype.id
                left join lateral (
                    select array_agg(tilsagn.kostnadssted) as kostnadssteder
                    from tilsagn
                    where tilsagn.gjennomforing_id = utbetaling.gjennomforing_id
                      and tilsagn.periode && utbetaling.periode
                ) ks on true
                left join lateral (
                    select array_agg(gjennomforing_nav_enhet.enhetsnummer) as enheter
                    from gjennomforing_nav_enhet
                    where gjennomforing_nav_enhet.gjennomforing_id = utbetaling.gjennomforing_id
                ) enheter on true
                left join lateral (
                    select
                        t.behandlet_tidspunkt as avbrytelse_behandlet_tidspunkt,
                        t.behandlet_av as avbrytelse_behandlet_av
                    from utbetaling_avbrytelse
                    inner join totrinnskontroll t on utbetaling_avbrytelse.totrinnskontroll_id = t.id
                    where utbetaling_avbrytelse.utbetaling_id = utbetaling.id
                ) avbrytelse on true
            where
                (:tiltakskoder::text[] is null or tiltakstype.tiltakskode = any(:tiltakskoder))
                and (:arrangorer::uuid[] is null or arrangor.id = any(:arrangorer))
                and utbetaling.status in ('TIL_AVBRYTELSE', 'TIL_BEHANDLING');
        """.trimIndent()

        val params = mapOf(
            "tiltakskoder" to tiltakskoder?.let { session.createTextArray(it) },
            "arrangorer" to arrangorer?.let { session.createUuidArray(it) },
        )

        return session.list(queryOf(utbetalingQuery, params)) { row ->
            UtbetalingBehandlingOppgaveData(
                id = row.uuid("id"),
                periode = row.periode("periode"),
                createdAt = row.localDateTime("created_at"),
                ansvarligEnhet = OppgaveEnhet(
                    nummer = NavEnhetNummer(row.string("ansvarlig_enhet_enhetsnummer")),
                    navn = row.string("ansvarlig_enhet_navn"),
                ),
                godkjentAvArrangorTidspunkt = row.localDateTimeOrNull("innsendt_av_arrangor_tidspunkt"),
                status = UtbetalingStatusType.valueOf(row.string("status")),
                kostnadssteder = row.arrayOrNull<String>("kostnadssteder")?.map { NavEnhetNummer(it) } ?: emptyList(),
                tiltakstype = row.toOppgaveTiltakstype(),
                gjennomforing = row.toOppgaveGjennomforing(),
                arrangor = OppgaveArrangor(
                    Organisasjonsnummer(row.string("arrangor_organisasjonsnummer")),
                    row.string("arrangor_navn"),
                    row.uuid("arrangor_id"),
                ),
                avbrytelseBehandletTidspunkt = row.localDateTimeOrNull("avbrytelse_behandlet_tidspunkt"),
                avbrytelseBehandletAv = row.stringOrNull("avbrytelse_behandlet_av")?.toAgent(),
            )
        }
    }

    fun getUtbetalingManglerTilsagnOppgaveData(
        tiltakskoder: Set<Tiltakskode>?,
        arrangorer: Set<UUID>?,
    ): List<UtbetalingManglerTilsagnOppgaveData> {
        @Language("PostgreSQL")
        val utbetalingQuery = """
            select
                utbetaling.id,
                utbetaling.periode,
                utbetaling.created_at,
                utbetaling.innsendt_av_arrangor_tidspunkt,
                utbetaling.status,
                gjennomforing.id as gjennomforing_id,
                gjennomforing.lopenummer as gjennomforing_lopenummer,
                gjennomforing.navn as gjennomforing_navn,
                gjennomforing.gjennomforing_type,
                tiltakstype.navn as tiltakstype_navn,
                tiltakstype.tiltakskode as tiltakstype_tiltakskode,
                enheter.enheter,
                arrangor.navn as arrangor_navn,
                arrangor.id as arrangor_id,
                arrangor.organisasjonsnummer as arrangor_organisasjonsnummer
            from utbetaling
                join gjennomforing on gjennomforing.id = utbetaling.gjennomforing_id
                inner join arrangor on gjennomforing.arrangor_id = arrangor.id
                join tiltakstype on gjennomforing.tiltakstype_id = tiltakstype.id
                left join lateral (
                    select array_agg(gjennomforing_nav_enhet.enhetsnummer) as enheter
                    from gjennomforing_nav_enhet
                    where gjennomforing_nav_enhet.gjennomforing_id = utbetaling.gjennomforing_id
                ) enheter on true
                inner join utbetaling_blokkering on utbetaling_blokkering.utbetaling_id = utbetaling.id
            where
                (:tiltakskoder::text[] is null or tiltakstype.tiltakskode = any(:tiltakskoder))
                and (:arrangorer::uuid[] is null or arrangor.id = any(:arrangorer))
                and utbetaling_blokkering.blokkering = 'MANGLER_TILSAGN'
                and utbetaling.status = 'GENERERT';
        """.trimIndent()

        val params = mapOf(
            "tiltakskoder" to tiltakskoder?.let { session.createTextArray(it) },
            "arrangorer" to arrangorer?.let { session.createUuidArray(it) },
        )

        return session.list(queryOf(utbetalingQuery, params)) { row ->
            UtbetalingManglerTilsagnOppgaveData(
                id = row.uuid("id"),
                periode = row.periode("periode"),
                createdAt = row.localDateTime("created_at"),
                godkjentAvArrangorTidspunkt = row.localDateTimeOrNull("innsendt_av_arrangor_tidspunkt"),
                status = UtbetalingStatusType.valueOf(row.string("status")),
                gjennomforingNavEnheter = row.arrayOrNull<String>("enheter")?.map { NavEnhetNummer(it) } ?: emptyList(),
                tiltakstype = row.toOppgaveTiltakstype(),
                gjennomforing = row.toOppgaveGjennomforing(),
                arrangor = OppgaveArrangor(
                    Organisasjonsnummer(row.string("arrangor_organisasjonsnummer")),
                    row.string("arrangor_navn"),
                    row.uuid("arrangor_id"),
                ),
            )
        }
    }

    fun getDeltakerManglerTilsagnOppgaveData(
        tiltakskoder: Set<Tiltakskode>?,
        arrangorer: Set<UUID>?,
        navEnheter: Set<NavEnhetNummer>?,
    ): List<DeltakerManglerTilsagnOppgaveData> {
        @Language("PostgreSQL")
        val query = """
            with aktuell_gjennomforing as not materialized (
                select
                    gjennomforing.id as gjennomforing_id,
                    gjennomforing.created_at as gjennomforing_created_at,
                    gjennomforing.start_dato as gjennomforing_start_dato,
                    gjennomforing.slutt_dato as gjennomforing_slutt_dato,
                    gjennomforing.lopenummer as gjennomforing_lopenummer,
                    gjennomforing.navn as gjennomforing_navn,
                    gjennomforing.gjennomforing_type,
                    prismodell.prismodell_type,
                    nav_enhet.enhetsnummer as ansvarlig_enhet_enhetsnummer,
                    nav_enhet.navn as ansvarlig_enhet_navn,
                    tiltakstype.tiltakskode as tiltakstype_tiltakskode,
                    tiltakstype.navn as tiltakstype_navn,
                    arrangor.navn as arrangor_navn,
                    arrangor.id as arrangor_id,
                    arrangor.organisasjonsnummer as arrangor_organisasjonsnummer
                from gjennomforing
                    inner join arrangor on gjennomforing.arrangor_id = arrangor.id
                    inner join tiltakstype on gjennomforing.tiltakstype_id = tiltakstype.id
                    inner join nav_enhet on nav_enhet.enhetsnummer = gjennomforing.ansvarlig_enhet
                    inner join prismodell on gjennomforing.prismodell_id = prismodell.id
                where
                    prismodell.prismodell_type in ('ANSKAFFET_ENKELTPLASS', 'TILSAGN_PER_DELTAKER')
                    and (:tiltakskoder::text[] is null or tiltakstype.tiltakskode = any(:tiltakskoder))
                    and (:arrangorer::uuid[] is null or arrangor.id = any(:arrangorer))
                    and (
                        :nav_enheter::text[] is null
                        or gjennomforing.ansvarlig_enhet = any(:nav_enheter)
                        or exists (
                            select 1
                            from nav_enhet valgt_nav_enhet
                            where valgt_nav_enhet.enhetsnummer = any(:nav_enheter)
                                and valgt_nav_enhet.overordnet_enhet = gjennomforing.ansvarlig_enhet
                        )
                    )
            ),
            aktiv_deltaker as not materialized (
                select deltaker.id, deltaker.gjennomforing_id, deltaker.endret_tidspunkt, deltaker.start_dato, deltaker.slutt_dato
                from deltaker
                where deltaker.status_type in ('DELTAR', 'VENTER_PA_OPPSTART', 'FULLFORT')
                    and deltaker.start_dato is not null
                    and deltaker.slutt_dato is not null
            )
            select
                aktuell_gjennomforing.gjennomforing_id as id,
                coalesce(
                    (
                        select max(totrinnskontroll.besluttet_tidspunkt)
                        from totrinnskontroll
                        where totrinnskontroll.entity_id = aktuell_gjennomforing.gjennomforing_id
                            and totrinnskontroll.type in ('ENKELTPLASS_OKONOMI', 'ENKELTPLASS_PRISENDRING')
                            and totrinnskontroll.status = 'GODKJENT'
                    ),
                    aktuell_gjennomforing.gjennomforing_created_at
                ) as created_at,
                aktuell_gjennomforing.gjennomforing_start_dato as start_dato,
                aktuell_gjennomforing.gjennomforing_slutt_dato as slutt_dato,
                null::uuid as deltaker_id,
                aktuell_gjennomforing.*
            from aktuell_gjennomforing
            where aktuell_gjennomforing.prismodell_type = 'ANSKAFFET_ENKELTPLASS'
                and exists (
                    select 1
                    from aktiv_deltaker
                    where aktiv_deltaker.gjennomforing_id = aktuell_gjennomforing.gjennomforing_id
                )
                and not exists (
                    select 1
                    from totrinnskontroll
                    where totrinnskontroll.entity_id = aktuell_gjennomforing.gjennomforing_id
                        and totrinnskontroll.type in ('ENKELTPLASS_OKONOMI','ENKELTPLASS_PRISENDRING')
                        and totrinnskontroll.status in ('TIL_BEHANDLING', 'SATT_PA_VENT')
                )
                and not exists (
                    select 1
                    from tilsagn
                    where tilsagn.gjennomforing_id = aktuell_gjennomforing.gjennomforing_id
                        and tilsagn.tilsagn_type = 'TILSAGN'
                        and tilsagn.status != 'ANNULLERT'
                )

            union all

            select
                aktiv_deltaker.id,
                aktiv_deltaker.endret_tidspunkt at time zone 'Europe/Oslo' as created_at,
                aktiv_deltaker.start_dato,
                aktiv_deltaker.slutt_dato,
                aktiv_deltaker.id as deltaker_id,
                aktuell_gjennomforing.*
            from aktuell_gjennomforing
                inner join aktiv_deltaker on aktiv_deltaker.gjennomforing_id = aktuell_gjennomforing.gjennomforing_id
            where aktuell_gjennomforing.prismodell_type = 'TILSAGN_PER_DELTAKER'
                and not exists (
                    select 1
                    from tilsagn
                        inner join tilsagn_deltaker on tilsagn_deltaker.tilsagn_id = tilsagn.id
                    where tilsagn.gjennomforing_id = aktuell_gjennomforing.gjennomforing_id
                        and tilsagn.tilsagn_type = 'TILSAGN'
                        and tilsagn.status != 'ANNULLERT'
                        and tilsagn_deltaker.deltaker_id = aktiv_deltaker.id
                )
        """.trimIndent()

        val params = mapOf(
            "tiltakskoder" to tiltakskoder?.let { session.createTextArray(it) },
            "arrangorer" to arrangorer?.let { session.createUuidArray(it) },
            "nav_enheter" to navEnheter?.let { session.createArrayOfValue(it) { it.value } },
        )

        return session.list(queryOf(query, params)) { row ->
            DeltakerManglerTilsagnOppgaveData(
                id = row.uuid("id"),
                createdAt = row.localDateTime("created_at"),
                ansvarligEnhet = OppgaveEnhet(
                    nummer = NavEnhetNummer(row.string("ansvarlig_enhet_enhetsnummer")),
                    navn = row.string("ansvarlig_enhet_navn"),
                ),
                periode = Periode.fromInclusiveDates(
                    row.localDate("start_dato"),
                    row.localDate("slutt_dato"),
                ),
                gjennomforing = row.toOppgaveGjennomforing(),
                tiltakstype = row.toOppgaveTiltakstype(),
                arrangor = OppgaveArrangor(
                    Organisasjonsnummer(row.string("arrangor_organisasjonsnummer")),
                    row.string("arrangor_navn"),
                    row.uuid("arrangor_id"),
                ),
                deltakerId = row.uuidOrNull("deltaker_id"),
            )
        }
    }

    fun getAvtaleManglerAdministratorOppgaveData(
        tiltakskoder: Set<Tiltakskode>,
        navEnheter: Set<NavEnhetNummer>,
        arrangorer: Set<UUID>?,
    ): List<AvtaleManglerAdministratorOppgaveData> = with(session) {
        val statuser = listOf(AvtaleStatusType.UTKAST, AvtaleStatusType.AKTIV)

        val parameters = mapOf(
            "nav_enheter" to navEnheter.ifEmpty { null }?.let { createArrayOfValue(it) { it.value } },
            "tiltakskoder" to tiltakskoder.ifEmpty { null }?.let { session.createTextArray(it) },
            "statuser" to statuser.ifEmpty { null }?.let { createArrayOfAvtaleStatus(statuser) },
            "arrangorer" to arrangorer?.let { session.createUuidArray(it) },
        )

        @Language("PostgreSQL")
        val query = """
            select
                id,
                oppdatert_tidspunkt,
                navn,
                tiltakstype_navn,
                tiltakstype_tiltakskode,
                nav_enheter_json,
                arrangor_hovedenhet_organisasjonsnummer,
                arrangor_hovedenhet_navn,
                arrangor_hovedenhet_id
            from view_avtale
            where
                (:tiltakskoder::text[] is null or tiltakstype_tiltakskode = any(:tiltakskoder))
                and (:statuser::text[] is null or status = any(:statuser))
                and (:nav_enheter::text[] is null or
                   exists(select true
                          from jsonb_array_elements(nav_enheter_json) as nav_enhet
                          where nav_enhet ->> 'enhetsnummer' = any (:nav_enheter)))
                and jsonb_array_length(coalesce(administratorer_json, '[]')) = 0
                and (:arrangorer::uuid[] is null or arrangor_hovedenhet_id = any(:arrangorer))
        """.trimIndent()
        return session.list(queryOf(query, parameters)) {
            val navEnheter = it.stringOrNull("nav_enheter_json")
                ?.let { Json.decodeFromString<List<NavEnhetDto>>(it) }
                ?: emptyList()
            AvtaleManglerAdministratorOppgaveData(
                id = it.uuid("id"),
                navn = it.string("navn"),
                kontorstruktur = Kontorstruktur.fromNavEnheter(navEnheter),
                tiltakstype = it.toOppgaveTiltakstype(),
                oppdatertTidspunkt = it.localDateTime("oppdatert_tidspunkt"),
                arrangor = it.stringOrNull("arrangor_hovedenhet_organisasjonsnummer")?.let { orgnr ->
                    OppgaveArrangor(
                        Organisasjonsnummer(orgnr),
                        it.string("arrangor_hovedenhet_navn"),
                        it.uuid("arrangor_hovedenhet_id"),
                    )
                },
            )
        }
    }

    fun getTilskuddBehandlingOppgaveData(
        tiltakskoder: Set<Tiltakskode>?,
        kostnadssteder: Set<NavEnhetNummer>?,
        arrangorer: Set<UUID>?,
    ): List<TilskuddBehandlingOppgaveData> {
        @Language("PostgreSQL")
        val query = """
            select
                tb.id,
                tb.status,
                tv.periode,
                ks.kostnadssteder_json,
                gjennomforing.id as gjennomforing_id,
                gjennomforing.lopenummer as gjennomforing_lopenummer,
                gjennomforing.navn as gjennomforing_navn,
                gjennomforing.gjennomforing_type,
                tiltakstype.tiltakskode as tiltakstype_tiltakskode,
                tiltakstype.navn as tiltakstype_navn,
                tk.behandlet_av,
                tk.behandlet_tidspunkt,
                tk.besluttet_tidspunkt,
                arrangor.navn as arrangor_navn,
                arrangor.id as arrangor_id,
                arrangor.organisasjonsnummer as arrangor_organisasjonsnummer
            from tilskudd_behandling tb
                inner join lateral (
                    select periode
                    from tilskudd_vedtak
                    where tilskudd_behandling_id = tb.id
                    order by lopenummer
                    limit 1
                ) tv on true
                inner join lateral (
                    select jsonb_agg(
                        jsonb_build_object('nummer', v.kostnadssted, 'navn', enhet.navn)
                    ) as kostnadssteder_json
                    from tilskudd_vedtak v
                    inner join nav_enhet enhet on enhet.enhetsnummer = v.kostnadssted
                    where v.tilskudd_behandling_id = tb.id
                ) ks on true
                inner join gjennomforing on gjennomforing.id = tb.gjennomforing_id
                inner join arrangor on gjennomforing.arrangor_id = arrangor.id
                inner join tiltakstype on tiltakstype.id = gjennomforing.tiltakstype_id
                inner join (
                    select distinct on (entity_id) *
                    from totrinnskontroll
                    where type = 'TILSKUDD_OPPRETTELSE'
                    order by entity_id, behandlet_tidspunkt desc
                ) tk on tk.entity_id = tb.id
            where
                tb.status in ('TIL_GODKJENNING', 'RETURNERT')
                and (:tiltakskoder::text[] is null or tiltakstype.tiltakskode = any(:tiltakskoder))
                and (:kostnadssteder::text[] is null or exists (
                    select 1
                    from tilskudd_vedtak v
                    where v.tilskudd_behandling_id = tb.id
                      and v.kostnadssted = any(:kostnadssteder)
                ))
                and (:arrangorer::uuid[] is null or arrangor.id = any(:arrangorer))
        """.trimIndent()

        val params = mapOf(
            "tiltakskoder" to tiltakskoder?.let { session.createTextArray(it) },
            "kostnadssteder" to kostnadssteder?.let { session.createArrayOfValue(it) { it.value } },
            "arrangorer" to arrangorer?.let { session.createUuidArray(it) },
        )

        return session.list(queryOf(query, params)) { row ->
            TilskuddBehandlingOppgaveData(
                id = row.uuid("id"),
                status = TilskuddBehandlingStatus.valueOf(row.string("status")),
                periode = row.periode("periode"),
                kostnadssteder = Json.decodeFromString<List<OppgaveEnhet>>(row.string("kostnadssteder_json")),
                opprettelse = TilskuddBehandlingOppgaveData.Opprettelse(
                    behandletAv = row.string("behandlet_av").toAgent(),
                    behandletTidspunkt = row.localDateTime("behandlet_tidspunkt"),
                    besluttetTidspunkt = row.localDateTimeOrNull("besluttet_tidspunkt"),
                ),
                tiltakstype = row.toOppgaveTiltakstype(),
                gjennomforing = row.toOppgaveGjennomforing(),
                arrangor = OppgaveArrangor(
                    Organisasjonsnummer(row.string("arrangor_organisasjonsnummer")),
                    row.string("arrangor_navn"),
                    row.uuid("arrangor_id"),
                ),
            )
        }
    }
}

private fun Row.toOppgaveTiltakstype(): OppgaveTiltakstype = OppgaveTiltakstype(
    navn = string("tiltakstype_navn"),
    tiltakskode = Tiltakskode.valueOf(string("tiltakstype_tiltakskode")),
)

data class GjennomforingManglerAdministratorOppgaveData(
    val id: UUID,
    val navn: String,
    val kontorstruktur: List<Kontorstruktur>,
    val ansvarligEnhet: OppgaveEnhet,
    val oppdatertTidspunkt: LocalDateTime,
    val tiltakstype: OppgaveTiltakstype,
    val arrangor: OppgaveArrangor,
)

data class UtbetalingLinjeOppgaveData(
    val id: UUID,
    val status: UtbetalingLinjeStatus,
    val periode: Periode,
    val utbetalingId: UUID,
    val tilsagnId: UUID,
    val kostnadssted: OppgaveEnhet,
    val opprettelse: Opprettelse,
    val tiltakstype: OppgaveTiltakstype,
    val gjennomforing: OppgaveGjennomforing,
    val arrangor: OppgaveArrangor,
) {
    data class Opprettelse(
        val behandletTidspunkt: LocalDateTime,
        val besluttetTidspunkt: LocalDateTime?,
        val behandletAv: Agent,
    )
}

data class TilsagnOppgaveData(
    val id: UUID,
    val belopBrukt: Int,
    val status: TilsagnStatus,
    val kostnadssted: OppgaveEnhet,
    val bestillingsnummer: String,
    val tiltakstype: OppgaveTiltakstype,
    val gjennomforing: OppgaveGjennomforing,
    val arrangor: OppgaveArrangor,
)

data class UtbetalingBehandlingOppgaveData(
    val id: UUID,
    val status: UtbetalingStatusType,
    val periode: Periode,
    val ansvarligEnhet: OppgaveEnhet,
    val createdAt: LocalDateTime,
    val godkjentAvArrangorTidspunkt: LocalDateTime?,
    val kostnadssteder: List<NavEnhetNummer>,
    val tiltakstype: OppgaveTiltakstype,
    val gjennomforing: OppgaveGjennomforing,
    val arrangor: OppgaveArrangor,
    val avbrytelseBehandletTidspunkt: LocalDateTime?,
    val avbrytelseBehandletAv: Agent?,
)

data class UtbetalingManglerTilsagnOppgaveData(
    val id: UUID,
    val status: UtbetalingStatusType,
    val periode: Periode,
    val createdAt: LocalDateTime,
    val godkjentAvArrangorTidspunkt: LocalDateTime?,
    val gjennomforingNavEnheter: List<NavEnhetNummer>,
    val tiltakstype: OppgaveTiltakstype,
    val gjennomforing: OppgaveGjennomforing,
    val arrangor: OppgaveArrangor,
)

data class DeltakerManglerTilsagnOppgaveData(
    val id: UUID,
    val createdAt: LocalDateTime,
    val periode: Periode,
    val ansvarligEnhet: OppgaveEnhet,
    val gjennomforing: OppgaveGjennomforing,
    val tiltakstype: OppgaveTiltakstype,
    val arrangor: OppgaveArrangor,
    val deltakerId: UUID?,
)

data class AvtaleManglerAdministratorOppgaveData(
    val id: UUID,
    val navn: String,
    val oppdatertTidspunkt: LocalDateTime,
    val kontorstruktur: List<Kontorstruktur>,
    val tiltakstype: OppgaveTiltakstype,
    val arrangor: OppgaveArrangor?,
)

data class EnkeltplassOppgaveData(
    val ansvarligEnhet: OppgaveEnhet,
    val behandletAv: Agent,
    val behandletTidspunkt: LocalDateTime,
    val tiltakstype: OppgaveTiltakstype,
    val gjennomforing: OppgaveGjennomforing.Enkeltplass,
    val arrangor: OppgaveArrangor,
)

data class EnkeltplassSattPaVentOppgaveData(
    val ansvarligEnhet: OppgaveEnhet,
    val besluttetTidspunkt: LocalDateTime,
    val tiltakstype: OppgaveTiltakstype,
    val gjennomforing: OppgaveGjennomforing.Enkeltplass,
    val arrangor: OppgaveArrangor,
)

data class TilskuddBehandlingOppgaveData(
    val id: UUID,
    val status: TilskuddBehandlingStatus,
    val periode: Periode,
    val kostnadssteder: List<OppgaveEnhet>,
    val opprettelse: Opprettelse,
    val tiltakstype: OppgaveTiltakstype,
    val gjennomforing: OppgaveGjennomforing,
    val arrangor: OppgaveArrangor,
) {
    data class Opprettelse(
        val behandletAv: Agent,
        val behandletTidspunkt: LocalDateTime,
        val besluttetTidspunkt: LocalDateTime?,
    )
}

private fun Row.toOppgaveGjennomforing(): OppgaveGjennomforing {
    val id = uuid("gjennomforing_id")
    return when (GjennomforingType.valueOf(string("gjennomforing_type"))) {
        GjennomforingType.ARENA -> throw IllegalStateException("Oppgaver er ikke støttet for gjennomføring av typen ARENA id=$id")

        GjennomforingType.AVTALE -> OppgaveGjennomforing.Gruppetiltak(
            id = id,
            lopenummer = Tiltaksnummer(string("gjennomforing_lopenummer")),
            navn = string("gjennomforing_navn"),
        )

        GjennomforingType.ENKELTPLASS -> OppgaveGjennomforing.Enkeltplass(
            id = id,
            lopenummer = Tiltaksnummer(string("gjennomforing_lopenummer")),
        )
    }
}

sealed class OppgaveGjennomforing {
    abstract val id: UUID
    abstract val lopenummer: Tiltaksnummer

    data class Gruppetiltak(
        override val id: UUID,
        override val lopenummer: Tiltaksnummer,
        val navn: String,
    ) : OppgaveGjennomforing()

    data class Enkeltplass(
        override val id: UUID,
        override val lopenummer: Tiltaksnummer,
    ) : OppgaveGjennomforing()
}
