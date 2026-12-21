package no.nav.mulighetsrommet.api.tilskuddbehandling.db

import kotliquery.Row
import kotliquery.Session
import kotliquery.TransactionalSession
import kotliquery.queryOf
import no.nav.mulighetsrommet.api.domain.opplaring.Opplaeringtilskudd
import no.nav.mulighetsrommet.api.tilsagn.api.KostnadsstedDto
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.ArrangorReferanse
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.TilskuddBehandling
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.TilskuddBehandlingDto
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.TilskuddBehandlingStatusDto
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.TilskuddMottaker
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.TilskuddVedtakDto
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.VedtakResultat
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.VedtakResultatDto
import no.nav.mulighetsrommet.api.tilskuddbehandling.model.samletVedtakResultatStatusTag
import no.nav.mulighetsrommet.database.createUuidArray
import no.nav.mulighetsrommet.database.datatypes.toDaterange
import no.nav.mulighetsrommet.database.datatypes.toPeriode
import no.nav.mulighetsrommet.database.withTransaction
import no.nav.mulighetsrommet.model.Fakturanummer
import no.nav.mulighetsrommet.model.JournalpostId
import no.nav.mulighetsrommet.model.Kid
import no.nav.mulighetsrommet.model.NavEnhetNummer
import no.nav.mulighetsrommet.model.Tiltaksnummer
import no.nav.mulighetsrommet.model.Valuta
import no.nav.mulighetsrommet.model.ValutaBelop
import org.intellij.lang.annotations.Language
import org.postgresql.util.PSQLException
import org.postgresql.util.PSQLState
import java.util.UUID

private const val VEDTAK_MED_UTBETALING = "Vedtak med tilknyttet utbetaling kan ikke slettes"

class TilskuddBehandlingQueries(private val session: Session) {
    fun upsert(dbo: TilskuddBehandling): Unit = withTransaction(session) {
        require(dbo.tilskudd.isNotEmpty()) { "En behandling må ha minst ett vedtak" }

        upsertBehandling(dbo)

        val innsendteVedtakIds = dbo.tilskudd.map { it.id }.toSet()
        val eksisterendeVedtak = hentVedtakReferanser(dbo.id)
        val vedtakSomSkalSlettes = eksisterendeVedtak.keys - innsendteVedtakIds
        lockTilskudd(eksisterendeVedtak.values + dbo.tilskudd.map { it.tilskuddId })
        if (eksisterendeVedtak.isNotEmpty()) {
            validerRedigering(dbo.id, vedtakSomSkalSlettes)
        }

        upsertTilskuddOgVedtak(dbo)
        slettUtelatteVedtak(dbo.id, vedtakSomSkalSlettes)
    }

    private fun TransactionalSession.upsertBehandling(dbo: TilskuddBehandling) {
        @Language("PostgreSQL")
        val query = """
            insert into tilskudd_behandling (
                id,
                gjennomforing_id,
                status,
                type,
                behandlende_enhet
            ) values (
                :id::uuid,
                :gjennomforing_id::uuid,
                :status,
                :type,
                :behandlende_enhet
            ) on conflict (id) do update set
                status = excluded.status,
                type = excluded.type,
                behandlende_enhet = excluded.behandlende_enhet
            where tilskudd_behandling.status = 'RETURNERT'
              and tilskudd_behandling.gjennomforing_id = excluded.gjennomforing_id
            returning id
        """.trimIndent()

        val params = mapOf(
            "id" to dbo.id,
            "gjennomforing_id" to dbo.gjennomforingId,
            "status" to dbo.status.name,
            "type" to dbo.type.name,
            "behandlende_enhet" to dbo.behandlendeEnhet?.value,
        )

        requireNotNull(single(queryOf(query, params)) { it.uuid("id") }) {
            "Behandlingen må være returnert og tilhøre samme gjennomføring"
        }
    }

    private fun Session.hentVedtakReferanser(behandlingId: UUID): Map<UUID, UUID> {
        val query = "select id, tilskudd_id from tilskudd_vedtak where tilskudd_behandling_id = ?::uuid"
        return list(queryOf(query, behandlingId)) { it.uuid("id") to it.uuid("tilskudd_id") }.toMap()
    }

    private fun TransactionalSession.lockTilskudd(tilskuddIds: Collection<UUID>): List<UUID> {
        val query = "select id from tilskudd where id = any(?::uuid[]) order by id for update"
        return list(queryOf(query, createUuidArray(tilskuddIds.distinct()))) { it.uuid("id") }
    }

    private fun TransactionalSession.upsertTilskuddOgVedtak(dbo: TilskuddBehandling) {
        val [tiltaksnummer, sisteTilskuddLopenummer] = getTiltaksnummerBase(dbo.gjennomforingId)
        dbo.tilskudd.forEachIndexed { index, tilskuddVedtak ->
            val nesteLopenummer = sisteTilskuddLopenummer + index + 1
            val nyttTilskuddsnummer = Tilskuddsnummer.from(tiltaksnummer, nesteLopenummer)
            upsertTilskudd(behandling = dbo, tilskuddVedtak = tilskuddVedtak, nyttTilskuddsnummer = nyttTilskuddsnummer)
        }
    }

    private data class Vedtaksstatus(val id: UUID, val journalfort: Boolean, val harArrangorUtbetaling: Boolean)

    private fun TransactionalSession.hentVedtaksstatuser(behandlingId: UUID): List<Vedtaksstatus> {
        @Language("PostgreSQL")
        val query = """
            select id,
                   vedtak_journalpost_id is not null as journalfort,
                   utbetaling_id is not null as har_arrangor_utbetaling
            from tilskudd_vedtak
            where tilskudd_behandling_id = ?::uuid
            order by id for update
        """.trimIndent()
        return list(queryOf(query, behandlingId)) { row ->
            Vedtaksstatus(row.uuid("id"), row.boolean("journalfort"), row.boolean("har_arrangor_utbetaling"))
        }
    }

    private fun TransactionalSession.validerRedigering(behandlingId: UUID, vedtakSomSkalSlettes: Set<UUID>) {
        val vedtak = hentVedtaksstatuser(behandlingId)
        require(vedtak.none { it.journalfort }) { "En journalført tilskuddsbehandling kan ikke redigeres" }
        require(vedtak.none { it.id in vedtakSomSkalSlettes && it.harArrangorUtbetaling }) { VEDTAK_MED_UTBETALING }
    }

    private fun TransactionalSession.slettUtelatteVedtak(behandlingId: UUID, vedtakIds: Set<UUID>) {
        if (vedtakIds.isEmpty()) return

        try {
            val berorteTilskuddIds = slettVedtak(behandlingId, vedtakIds)
            slettTilskuddUtenVedtak(berorteTilskuddIds)
        } catch (e: PSQLException) {
            if (e.sqlState != PSQLState.FOREIGN_KEY_VIOLATION.state) throw e
            val melding = when (e.serverErrorMessage?.constraint) {
                "bruker_utbetaling_tilskudd_vedtak_id_fkey" -> VEDTAK_MED_UTBETALING
                else -> "Vedtak eller tilskudd med tilknyttede referanser kan ikke slettes"
            }
            throw IllegalArgumentException(melding)
        }
    }

    private fun TransactionalSession.slettVedtak(behandlingId: UUID, vedtakIds: Set<UUID>): Set<UUID> {
        val query = """
            delete from tilskudd_vedtak
            where tilskudd_behandling_id = ?::uuid and id = any(?::uuid[])
            returning tilskudd_id
        """.trimIndent()
        return list(queryOf(query, behandlingId, createUuidArray(vedtakIds))) { it.uuid("tilskudd_id") }.toSet()
    }

    private fun TransactionalSession.slettTilskuddUtenVedtak(tilskuddIds: Set<UUID>) {
        val query = """
            delete from tilskudd t
            where t.id = any(?::uuid[])
              and not exists(select 1 from tilskudd_vedtak tv where tv.tilskudd_id = t.id)
        """.trimIndent()
        execute(queryOf(query, createUuidArray(tilskuddIds)))
    }

    private fun Session.getTiltaksnummerBase(gjennomforingId: UUID): Pair<Tiltaksnummer, Int> {
        @Language("PostgreSQL")
        val tilskuddsnummerQuery = """
            select
                g.lopenummer,
                (
                    select coalesce(max(split_part(t.tilskuddsnummer, '-', 2)::int), 0)
                    from tilskudd t
                    where t.gjennomforing_id = g.id
                ) as siste_tilskudd_lopenummer
            from gjennomforing g
            where g.id = ?::uuid
        """.trimIndent()

        val nyTilskuddsnummer = single(queryOf(tilskuddsnummerQuery, gjennomforingId)) { row ->
            val tiltaksnummer = Tiltaksnummer(row.string("lopenummer"))
            val sisteTilskuddLopenummer = row.int("siste_tilskudd_lopenummer")
            Pair(tiltaksnummer, sisteTilskuddLopenummer)
        }
        return requireNotNull(nyTilskuddsnummer) { "Mangler gjennomforing med id $gjennomforingId" }
    }

    private fun TransactionalSession.upsertTilskudd(
        behandling: TilskuddBehandling,
        tilskuddVedtak: TilskuddVedtak,
        nyttTilskuddsnummer: Tilskuddsnummer,
    ) {
        @Language("PostgreSQL")
        val tilskuddQuery = """
            insert into tilskudd (
                id,
                tilskudd_opplaering_id,
                tilskuddsnummer,
                gjennomforing_id
            ) values (
                :id::uuid,
                (select id from tilskudd_opplaering where kode = :tilskudd_opplaering_kode),
                :tilskuddsnummer,
                :gjennomforing_id::uuid
            ) on conflict (id) do update set
                tilskudd_opplaering_id = excluded.tilskudd_opplaering_id
            where tilskudd.gjennomforing_id = excluded.gjennomforing_id
            returning id
        """.trimIndent()

        val tilskuddParams = mapOf(
            "id" to tilskuddVedtak.tilskuddId,
            "tilskudd_opplaering_kode" to tilskuddVedtak.tilskuddOpplaeringType.name,
            "tilskuddsnummer" to nyttTilskuddsnummer.value,
            "gjennomforing_id" to behandling.gjennomforingId,
        )

        requireNotNull(single(queryOf(tilskuddQuery, tilskuddParams)) { it.uuid("id") }) {
            "Tilskuddet tilhører ikke denne gjennomføringen"
        }

        @Language("PostgreSQL")
        val vedtakQuery = """
            with neste_lopenummer as (
                     select coalesce(max(tv.lopenummer), 0) + 1 as nytt_lopenummer
                     from tilskudd_vedtak tv
                     where tv.tilskudd_id = :tilskudd_id::uuid
                 ),
            update as (insert into tilskudd_vedtak (
                id,
                tilskudd_id,
                tilskudd_behandling_id,
                lopenummer,
                periode,
                kostnadssted,
                soknad_journalpost_id,
                soknad_dato,
                soknad_belop,
                soknad_valuta,
                vedtak_resultat,
                kommentar_vedtaksbrev,
                kommentar_intern,
                utbetaling_mottaker,
                betalingsreferanse_kid,
                betalingsreferanse_melding,
                bruker_utbetaling_type,
                belop,
                valuta
            ) values (
             :id::uuid,
             :tilskudd_id::uuid,
             :tilskudd_behandling_id::uuid,
             (select nytt_lopenummer from neste_lopenummer),
             :periode::daterange,
             :kostnadssted,
             :soknad_journalpost_id,
             :soknad_dato,
             :soknad_belop,
             :soknad_valuta::currency,
             :vedtak_resultat,
             :kommentar_vedtaksbrev,
             :kommentar_intern,
             :utbetaling_mottaker,
             :betalingsreferanse_kid,
             :betalingsreferanse_melding,
             :bruker_utbetaling_type,
             :belop,
             :valuta::currency
         ) on conflict (id) do update set
              periode = excluded.periode,
              kostnadssted = excluded.kostnadssted,
              soknad_journalpost_id = excluded.soknad_journalpost_id,
              soknad_dato = excluded.soknad_dato,
              soknad_belop = excluded.soknad_belop,
              soknad_valuta = excluded.soknad_valuta,
              vedtak_resultat = excluded.vedtak_resultat,
              kommentar_vedtaksbrev = excluded.kommentar_vedtaksbrev,
              kommentar_intern = excluded.kommentar_intern,
              utbetaling_mottaker = excluded.utbetaling_mottaker,
              betalingsreferanse_kid = excluded.betalingsreferanse_kid,
              betalingsreferanse_melding = excluded.betalingsreferanse_melding,
              bruker_utbetaling_type = excluded.bruker_utbetaling_type,
              belop = excluded.belop,
              valuta = excluded.valuta
          where tilskudd_vedtak.tilskudd_behandling_id = excluded.tilskudd_behandling_id
            and tilskudd_vedtak.tilskudd_id = excluded.tilskudd_id
         returning id)
         select id from update
        """.trimIndent()

        val mottakerParams = when (val mottaker = tilskuddVedtak.utbetalingMottaker) {
            is TilskuddMottaker.Arrangor -> {
                mapOf(
                    "utbetaling_mottaker" to mottaker.toType().name,
                    "betalingsreferanse_kid" to if (mottaker.referanse is ArrangorReferanse.Kid) mottaker.referanse.kid?.value else null,
                    "betalingsreferanse_melding" to if (mottaker.referanse is ArrangorReferanse.Fakturanummer) mottaker.referanse.fakturanummer.value else null,
                )
            }

            is TilskuddMottaker.Bruker ->
                mapOf(
                    "utbetaling_mottaker" to mottaker.toType().name,
                    "bruker_utbetaling_type" to mottaker.utbetalingType.name,
                )
        }

        val vedtakParams = mapOf(
            "id" to tilskuddVedtak.id,
            "tilskudd_id" to tilskuddVedtak.tilskuddId,
            "tilskudd_behandling_id" to behandling.id,
            "periode" to tilskuddVedtak.periode.toDaterange(),
            "kostnadssted" to tilskuddVedtak.kostnadssted.value,
            "soknad_journalpost_id" to tilskuddVedtak.soknadJournalpostId.value,
            "soknad_dato" to tilskuddVedtak.soknadDato,
            "soknad_belop" to tilskuddVedtak.soknadBelop.belop,
            "soknad_valuta" to tilskuddVedtak.soknadBelop.valuta.name,
            "vedtak_resultat" to tilskuddVedtak.vedtakResultat.name,
            "kommentar_vedtaksbrev" to tilskuddVedtak.kommentarVedtaksbrev,
            "kommentar_intern" to tilskuddVedtak.kommentarIntern,
            "belop" to tilskuddVedtak.utbetalingBelop?.belop,
            "valuta" to tilskuddVedtak.utbetalingBelop?.valuta?.name,
            "datastream_periode_start" to tilskuddVedtak.periode.start,
            "datastream_periode_slutt" to tilskuddVedtak.periode.getLastInclusiveDate(),
        ) + mottakerParams

        requireNotNull(single(queryOf(vedtakQuery, vedtakParams)) { it.uuid("id") }) {
            "Vedtaket kan ikke flyttes til en annen behandling eller et annet tilskudd"
        }
    }

    fun acquireLockTilskudd(id: UUID) {
        check(session is TransactionalSession) { "Må kalles i en transaksjon" }
        require(session.lockTilskudd(listOf(id)).isNotEmpty()) { "Tilskuddet finnes ikke lenger" }
    }

    fun setJournalpostId(tilskuddBehandlingId: UUID, journalpostId: String) {
        @Language("PostgreSQL")
        val query = """
            update tilskudd_vedtak
              set vedtak_journalpost_id = :journalpost_id,
              vedtak_journalfort_tidspunkt = now()
            where
              tilskudd_behandling_id = :behandling_id::uuid
        """.trimIndent()

        val params = mapOf(
            "behandling_id" to tilskuddBehandlingId,
            "journalpost_id" to journalpostId,
        )
        session.execute(queryOf(query, params))
    }

    fun setJournalpostDistribueringId(tilskuddBehandlingId: UUID, journalpostDistribueringId: String) {
        @Language("PostgreSQL")
        val query = """
            update tilskudd_vedtak
              set vedtak_journalpost_distribuering_id = :journalpost_distribuering_id,
              vedtak_distribuert_tidspunkt = now()
            where
              tilskudd_behandling_id = :behandling_id::uuid
        """.trimIndent()

        val params = mapOf(
            "behandling_id" to tilskuddBehandlingId,
            "journalpost_distribuering_id" to journalpostDistribueringId,
        )
        session.execute(queryOf(query, params))
    }

    fun setStatus(id: UUID, status: TilskuddBehandlingStatus) {
        @Language("PostgreSQL")
        val query = """
            update tilskudd_behandling
            set status = :status
            where id = :id::uuid
        """.trimIndent()

        session.execute(queryOf(query, mapOf("id" to id, "status" to status.name)))
    }

    fun setUtbetalingTilskuddVedtak(id: UUID, utbetalingId: UUID) {
        @Language("PostgreSQL")
        val query = """
            update tilskudd_vedtak
            set utbetaling_id = :utbetaling_id::uuid
            where id = :id::uuid
            returning id
        """.trimIndent()

        val params = mapOf("id" to id, "utbetaling_id" to utbetalingId)
        requireNotNull(session.single(queryOf(query, params)) { it.uuid("id") }) {
            "Vedtaket finnes ikke lenger"
        }
    }

    fun get(id: UUID): TilskuddBehandlingDto? = withTransaction(session) {
        getBehandling(id, forUpdate = false)
    }

    fun getAndAcquireLock(id: UUID): TilskuddBehandlingDto {
        check(session is TransactionalSession) { "Behandlingen må låses i en transaksjon" }
        return checkNotNull(session.getBehandling(id, forUpdate = true)) { "Fant ikke tilskuddsbehandlingen" }
    }

    private fun Session.getBehandling(id: UUID, forUpdate: Boolean): TilskuddBehandlingDto? {
        @Language("PostgreSQL")
        val query = """
            select id, status, type, gjennomforing_id, behandlende_enhet
            from tilskudd_behandling
            where id = :id::uuid
        """.trimIndent()

        val sql = if (forUpdate) "$query for update" else query
        val behandling = single(queryOf(sql, mapOf("id" to id))) { it.toTilskuddBehandlingDbo() } ?: return null
        val vedtak = getVedtakForBehandlingIds(listOf(id))
        return behandling.toDto(vedtak.map { it.dto })
    }

    private fun Session.getVedtakForBehandlingIds(behandlingIds: Collection<UUID>): List<TilskuddVedtakRow> {
        if (behandlingIds.isEmpty()) return emptyList()

        @Language("PostgreSQL")
        val query = """
        select *
        from view_tilskudd_vedtak v
        where v.tilskudd_behandling_id = any(:behandling_ids::uuid[])
        order by v.lopenummer, v.tilskuddsnummer
        """.trimIndent()

        val behandlingIdsArray = createUuidArray(behandlingIds.toList())
        return list(queryOf(query, mapOf("behandling_ids" to behandlingIdsArray))) { row ->
            TilskuddVedtakRow(
                behandlingId = row.uuid("tilskudd_behandling_id"),
                dto = row.toTilskuddVedtakDto(),
            )
        }
    }

    fun getVedtakJournalpostDistribueringId(behandlingId: UUID): String? {
        @Language("PostgreSQL")
        val query = """
            select vedtak_journalpost_distribuering_id
            from tilskudd_vedtak
            where tilskudd_behandling_id = :behandling_id::uuid
        """.trimIndent()

        return session.single(
            queryOf(
                query,
                mapOf("behandling_id" to behandlingId),
            ),
        ) { it.stringOrNull("vedtak_journalpost_distribuering_id") }
    }

    fun getVedtakJournalpostId(behandlingId: UUID): String? {
        @Language("PostgreSQL")
        val query = """
            select vedtak_journalpost_id
            from tilskudd_vedtak
            where tilskudd_behandling_id = :behandling_id::uuid
        """.trimIndent()

        return session.single(
            queryOf(
                query,
                mapOf("behandling_id" to behandlingId),
            ),
        ) { it.stringOrNull("vedtak_journalpost_id") }
    }

    fun getOrError(id: UUID): TilskuddBehandlingDto {
        return checkNotNull(get(id)) { "Tilskuddsbehadling med id $id finnes ikke" }
    }

    fun getByGjennomforingId(gjennomforingId: UUID): List<TilskuddBehandlingKompakt> {
        @Language("PostgreSQL")
        val query = """
            select *
            from view_tilskudd_behandling_kompakt
            where gjennomforing_id = :gjennomforing_id::uuid
        """.trimIndent()

        return session.list(
            queryOf(
                query,
                mapOf("gjennomforing_id" to gjennomforingId),
            ),
        ) { it.toTilskuddBehandlingKompakt() }
    }
}

private fun Row.toTilskuddBehandlingKompakt(): TilskuddBehandlingKompakt {
    return TilskuddBehandlingKompakt(
        id = uuid("id"),
        status = TilskuddBehandlingStatus.valueOf(string("status")),
        type = TilskuddBehandlingType.valueOf(string("type")),
        tilskuddVedtakId = uuid("tilskudd_vedtak_id"),
        soknadDato = localDate("tilskudd_vedtak_soknad_dato"),
        journalpostId = JournalpostId(string("tilskudd_vedtak_soknad_journalpost_id")),
        tilskuddtype = Opplaeringtilskudd.Kode.valueOf(string("tilskudd_opplaering_kode")),
        periode = string("tilskudd_vedtak_periode").toPeriode(),
        kostnadssted = KostnadsstedDto(
            navn = string("tilskudd_vedtak_kostnadssted_navn"),
            enhetsnummer = NavEnhetNummer(string("tilskudd_vedtak_kostnadssted")),
        ),

        vedtakResultat = VedtakResultat.valueOf(string("tilskudd_vedtak_resultat")),
    )
}

private data class TilskuddVedtakRow(
    val behandlingId: UUID,
    val dto: TilskuddVedtakDto,
)

private fun Row.toTilskuddBehandlingDbo(): TilskuddBehandlingDbo {
    return TilskuddBehandlingDbo(
        id = uuid("id"),
        status = TilskuddBehandlingStatus.valueOf(string("status")),
        type = TilskuddBehandlingType.valueOf(string("type")),
        gjennomforingId = uuid("gjennomforing_id"),
        behandlendeEnhet = stringOrNull("behandlende_enhet")?.let { NavEnhetNummer(it) },
    )
}

private fun Row.toTilskuddVedtakDto(): TilskuddVedtakDto {
    val soknadBelop = ValutaBelop(
        belop = int("soknad_belop"),
        valuta = Valuta.valueOf(string("soknad_valuta")),
    )
    val utbetalingBelop = intOrNull("belop")?.let { belop ->
        ValutaBelop(
            belop = belop,
            valuta = Valuta.valueOf(string("valuta")),
        )
    }

    val mottaker = when (TilskuddMottakerType.valueOf(string("utbetaling_mottaker"))) {
        TilskuddMottakerType.BRUKER -> TilskuddMottaker.Bruker(
            utbetalingType = BrukerUtbetalingType.valueOf(string("bruker_utbetaling_type")),
        )

        TilskuddMottakerType.ARRANGOR -> {
            val kid = stringOrNull("betalingsreferanse_kid")?.let(Kid::parse)
            val fakturanummer = stringOrNull("betalingsreferanse_melding")?.let(Fakturanummer::parse)
            val referanse = if (fakturanummer != null) {
                ArrangorReferanse.Fakturanummer(fakturanummer)
            } else {
                ArrangorReferanse.Kid(kid)
            }
            TilskuddMottaker.Arrangor(referanse)
        }
    }

    return TilskuddVedtakDto(
        id = uuid("id"),
        tilskuddId = uuid("tilskudd_id"),
        tilskuddsnummer = Tilskuddsnummer(string("tilskuddsnummer")),
        tilskuddOpplaeringType = Opplaeringtilskudd.Kode.valueOf(string("tilskudd_opplaering_type")),
        soknadDato = localDate("soknad_dato"),
        soknadJournalpostId = JournalpostId(string("soknad_journalpost_id")),
        soknadBelop = soknadBelop,
        periode = string("periode").toPeriode(),
        kostnadssted = KostnadsstedDto(
            navn = string("kostnadssted_navn"),
            enhetsnummer = NavEnhetNummer(string("kostnadssted")),
        ),
        vedtakResultat = VedtakResultatDto(VedtakResultat.valueOf(string("vedtak_resultat"))),
        kommentarVedtaksbrev = stringOrNull("kommentar_vedtaksbrev"),
        utbetalingMottaker = mottaker,
        utbetalingBelop = utbetalingBelop,
        kommentarIntern = stringOrNull("kommentar_intern"),
        vedtakJournalpostId = stringOrNull("vedtak_journalpost_id"),
    )
}

private fun TilskuddBehandlingDbo.toDto(tilskuddVedtak: List<TilskuddVedtakDto>): TilskuddBehandlingDto {
    require(tilskuddVedtak.isNotEmpty()) { "Tilskuddsbehandling med id $id mangler vedtak" }

    return TilskuddBehandlingDto(
        id = id,
        gjennomforingId = gjennomforingId,
        tilskuddVedtak = tilskuddVedtak,
        status = TilskuddBehandlingStatusDto(status),
        type = type,
        samletVedtakResultat = samletVedtakResultatStatusTag(tilskuddVedtak.map { it.vedtakResultat.type }),
        behandlendeEnhet = behandlendeEnhet,
    )
}
