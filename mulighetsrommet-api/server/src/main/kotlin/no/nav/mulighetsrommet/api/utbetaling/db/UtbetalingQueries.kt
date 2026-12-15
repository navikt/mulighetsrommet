package no.nav.mulighetsrommet.api.utbetaling.db

import kotlinx.serialization.json.Json
import kotliquery.Row
import kotliquery.Session
import kotliquery.TransactionalSession
import kotliquery.queryOf
import no.nav.mulighetsrommet.admin.totrinnskontroll.TotrinnskontrollDto
import no.nav.mulighetsrommet.api.domain.arrangor.Betalingsinformasjon
import no.nav.mulighetsrommet.api.domain.arrangor.Betalingsreferanse
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingType
import no.nav.mulighetsrommet.api.persistence.totrinnskontroll.TotrinnskontrollQueries
import no.nav.mulighetsrommet.api.shared.PaginatedResult
import no.nav.mulighetsrommet.api.shared.Pagination
import no.nav.mulighetsrommet.api.tilsagn.api.KostnadsstedDto
import no.nav.mulighetsrommet.api.utbetaling.api.InnsendingKompaktDto
import no.nav.mulighetsrommet.api.utbetaling.api.UtbetalingDto
import no.nav.mulighetsrommet.api.utbetaling.api.UtbetalingKompaktDto
import no.nav.mulighetsrommet.api.utbetaling.api.UtbetalingStatusDto
import no.nav.mulighetsrommet.api.utbetaling.api.UtbetalingSum
import no.nav.mulighetsrommet.api.utbetaling.api.UtbetalingType
import no.nav.mulighetsrommet.api.utbetaling.api.toDto
import no.nav.mulighetsrommet.api.utbetaling.model.DeltakelseDeltakelsesprosentPerioder
import no.nav.mulighetsrommet.api.utbetaling.model.DeltakelsePeriode
import no.nav.mulighetsrommet.api.utbetaling.model.DeltakelsesprosentPeriode
import no.nav.mulighetsrommet.api.utbetaling.model.SatsPeriode
import no.nav.mulighetsrommet.api.utbetaling.model.StengtPeriode
import no.nav.mulighetsrommet.api.utbetaling.model.Tilskuddstype
import no.nav.mulighetsrommet.api.utbetaling.model.Utbetaling
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregning
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerHeleUke
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerManed
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerUke
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningAvtaltPrisPerTimeOppfolging
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningFastSatsPerAvtaltTiltaksplassPerManed
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningFastSatsPerBenyttetPlassPerManed
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningFri
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningOutputDeltakelse
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningType
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingStatusType
import no.nav.mulighetsrommet.api.utils.DatoUtils.tilNorskDato
import no.nav.mulighetsrommet.database.createArrayOfValue
import no.nav.mulighetsrommet.database.createTextArray
import no.nav.mulighetsrommet.database.datatypes.periode
import no.nav.mulighetsrommet.database.datatypes.toDaterange
import no.nav.mulighetsrommet.database.requireSingle
import no.nav.mulighetsrommet.database.utils.mapPaginated
import no.nav.mulighetsrommet.database.utils.parameters
import no.nav.mulighetsrommet.database.withTransaction
import no.nav.mulighetsrommet.model.JournalpostId
import no.nav.mulighetsrommet.model.Kid
import no.nav.mulighetsrommet.model.Kontonummer
import no.nav.mulighetsrommet.model.NavEnhetNummer
import no.nav.mulighetsrommet.model.Organisasjonsnummer
import no.nav.mulighetsrommet.model.Periode
import no.nav.mulighetsrommet.model.Tiltakskode
import no.nav.mulighetsrommet.model.Tiltaksnummer
import no.nav.mulighetsrommet.model.Valuta
import no.nav.mulighetsrommet.model.ValutaBelop
import no.nav.mulighetsrommet.model.withValuta
import org.intellij.lang.annotations.Language
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

class UtbetalingQueries(private val session: Session) {
    fun save(utbetaling: Utbetaling) {
        utbetaling.avbrytelse?.let { TotrinnskontrollQueries(session).upsert(it.totrinnskontroll) }
        upsert(utbetaling.toDbo())
    }

    fun upsert(dbo: UtbetalingDbo) = withTransaction(session) {
        @Language("PostgreSQL")
        val utbetalingQuery = """
            insert into utbetaling (
                id,
                gjennomforing_id,
                kontonummer,
                betalingsreferanse_kid,
                betalingsreferanse_melding,
                bic,
                iban,
                bank_land_kode,
                bank_navn,
                periode,
                beregning_type,
                belop_beregnet,
                valuta,
                tilskuddstype,
                journalpost_id,
                kommentar,
                korreksjon_gjelder_utbetaling_id,
                korreksjon_begrunnelse,
                innsendt_av_arrangor_tidspunkt,
                utbetales_tidligst_tidspunkt,
                status,
                datastream_periode_start,
                datastream_periode_slutt
            ) values (
                :id::uuid,
                :gjennomforing_id::uuid,
                :kontonummer,
                :betalingsreferanse_kid,
                :betalingsreferanse_melding,
                :bic,
                :iban,
                :bank_land_kode,
                :bank_navn,
                :periode::daterange,
                :beregning_type::utbetaling_beregning_type,
                :belop_beregnet,
                :valuta::currency,
                :tilskuddstype::tilskuddstype,
                :journalpost_id,
                :kommentar,
                :korreksjon_gjelder_utbetaling_id,
                :korreksjon_begrunnelse,
                :innsendt_av_arrangor_tidspunkt,
                :utbetales_tidligst_tidspunkt,
                :status,
                :datastream_periode_start::date,
                :datastream_periode_slutt::date
            ) on conflict (id) do update set
                gjennomforing_id = excluded.gjennomforing_id,
                kontonummer = excluded.kontonummer,
                betalingsreferanse_kid = excluded.betalingsreferanse_kid,
                betalingsreferanse_melding = excluded.betalingsreferanse_melding,
                bic = excluded.bic,
                iban = excluded.iban,
                bank_land_kode = excluded.bank_land_kode,
                bank_navn = excluded.bank_navn,
                periode = excluded.periode,
                beregning_type = excluded.beregning_type,
                belop_beregnet = excluded.belop_beregnet,
                valuta = excluded.valuta,
                tilskuddstype = excluded.tilskuddstype,
                kommentar = excluded.kommentar,
                korreksjon_gjelder_utbetaling_id = excluded.korreksjon_gjelder_utbetaling_id,
                korreksjon_begrunnelse = excluded.korreksjon_begrunnelse,
                innsendt_av_arrangor_tidspunkt = excluded.innsendt_av_arrangor_tidspunkt,
                utbetales_tidligst_tidspunkt = excluded.utbetales_tidligst_tidspunkt,
                status = excluded.status,
                datastream_periode_start = excluded.datastream_periode_start,
                datastream_periode_slutt = excluded.datastream_periode_slutt
        """.trimIndent()

        val params = mapOf(
            "id" to dbo.id,
            "gjennomforing_id" to dbo.gjennomforingId,
            "periode" to dbo.periode.toDaterange(),
            "kommentar" to dbo.kommentar,
            "korreksjon_gjelder_utbetaling_id" to dbo.korreksjonGjelderUtbetalingId,
            "korreksjon_begrunnelse" to dbo.korreksjonBegrunnelse,
            "tilskuddstype" to dbo.tilskuddstype.name,
            "journalpost_id" to dbo.journalpostId?.value,
            "innsendt_av_arrangor_tidspunkt" to dbo.innsendtAvArrangorTidspunkt,
            "utbetales_tidligst_tidspunkt" to dbo.utbetalesTidligstTidspunkt,
            "status" to dbo.status.name,
            "datastream_periode_start" to dbo.periode.start,
            "datastream_periode_slutt" to dbo.periode.getLastInclusiveDate(),
        ) + getBeregningParams(dbo.id, dbo.beregning) + bankKontoParams(dbo.betalingsinformasjon)

        execute(queryOf(utbetalingQuery, params))
        setBeregning(dbo.id, dbo.beregning)
        setAvbrytelse(dbo.id, dbo.avbrytelse)
    }

    private fun setAvbrytelse(
        utbetalingId: UUID,
        avbrytelse: UtbetalingTilstandsendringDbo?,
    ) = withTransaction(session) {
        if (avbrytelse == null) {
            @Language("PostgreSQL")
            val utbetalingQuery = """
            delete from utbetaling_avbrytelse
            where utbetaling_id = :id::uuid
        """
            execute(queryOf(utbetalingQuery, mapOf("utbetaling_id" to utbetalingId)))
        } else {
            @Language("PostgreSQL")
            val utbetalingQuery = """
            insert into utbetaling_avbrytelse (
                utbetaling_id,
                totrinnskontroll_id,
                returnert
            ) values (
                :utbetaling_id::uuid,
                :totrinnskontroll_id::uuid,
                :returnert
            ) on conflict (utbetaling_id) do update set
                totrinnskontroll_id = excluded.totrinnskontroll_id,
                returnert = excluded.returnert
            """.trimIndent()

            val params = mapOf(
                "utbetaling_id" to utbetalingId,
                "totrinnskontroll_id" to avbrytelse.totrinnskontrollId,
                "returnert" to avbrytelse.returnert.name,
            )

            execute(queryOf(utbetalingQuery, params))
        }
    }

    fun setBeregning(id: UUID, beregning: UtbetalingBeregning) = withTransaction(session) {
        @Language("PostgreSQL")
        val query = """
            update utbetaling
            set beregning_type = :beregning_type::utbetaling_beregning_type,
                belop_beregnet = :belop_beregnet,
                valuta = :valuta::currency
            where id = :id
        """.trimIndent()

        execute(queryOf(query, getBeregningParams(id, beregning)))

        when (beregning) {
            is UtbetalingBeregningFri -> Unit

            is UtbetalingBeregningFastSatsPerAvtaltTiltaksplassPerManed -> {
                upsertUtbetalingTilsagnBidrag(id, beregning)
            }

            is UtbetalingBeregningFastSatsPerBenyttetPlassPerManed -> {
                upsertUtbetalingBeregningInputSats(id, beregning.input.satser)
                upsertUtbetalingBeregningInputStengt(id, beregning.input.stengt)
                upsertUtbetalingBeregningInputDeltakelsesprosentPerioder(id, beregning.input.deltakelser)
                upsertUtbetalingBeregningOutputDeltakelseFaktor(id, beregning.output.deltakelser)
            }

            is UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerManed -> upsertBeregning(
                id,
                beregning.input.satser,
                beregning.input.stengt,
                beregning.input.deltakelser,
                beregning.output.deltakelser,
            )

            is UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerUke -> upsertBeregning(
                id,
                beregning.input.satser,
                beregning.input.stengt,
                beregning.input.deltakelser,
                beregning.output.deltakelser,
            )

            is UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerHeleUke -> upsertBeregning(
                id,
                beregning.input.satser,
                beregning.input.stengt,
                beregning.input.deltakelser,
                beregning.output.deltakelser,
            )

            is UtbetalingBeregningAvtaltPrisPerTimeOppfolging -> {
                upsertUtbetalingBeregningInputSats(id, beregning.input.satser)
                upsertUtbetalingBeregningInputStengt(id, beregning.input.stengt)
                upsertUtbetalingBeregningInputDeltakelsePerioder(id, beregning.input.deltakelser)
            }
        }
    }

    private fun TransactionalSession.upsertBeregning(
        utbetalingId: UUID,
        satser: Set<SatsPeriode>,
        stengtPerioder: Set<StengtPeriode>,
        deltakelserPeriode: Set<DeltakelsePeriode>,
        deltakelserFaktor: Set<UtbetalingBeregningOutputDeltakelse>,
    ) {
        upsertUtbetalingBeregningInputSats(utbetalingId, satser)
        upsertUtbetalingBeregningInputStengt(utbetalingId, stengtPerioder)
        upsertUtbetalingBeregningInputDeltakelsePerioder(utbetalingId, deltakelserPeriode)
        upsertUtbetalingBeregningOutputDeltakelseFaktor(utbetalingId, deltakelserFaktor)
    }

    private fun Session.upsertUtbetalingBeregningInputSats(id: UUID, satser: Set<SatsPeriode>) {
        @Language("PostgreSQL")
        val deleteSatsPerioder = """
            delete
            from utbetaling_sats_periode
            where utbetaling_id = ?::uuid
        """.trimIndent()
        execute(queryOf(deleteSatsPerioder, id))

        @Language("PostgreSQL")
        val insertSatsPeriode = """
            insert into utbetaling_sats_periode (
                utbetaling_id,
                sats,
                valuta,
                periode
            ) values (
                :utbetaling_id::uuid,
                :sats,
                :valuta::currency,
                :periode::daterange
            )
        """.trimIndent()
        val perioder = satser.map {
            mapOf(
                "utbetaling_id" to id,
                "sats" to it.sats.belop,
                "valuta" to it.sats.valuta.name,
                "periode" to it.periode.toDaterange(),
            )
        }
        batchPreparedNamedStatement(insertSatsPeriode, perioder)
    }

    private fun Session.upsertUtbetalingBeregningInputStengt(id: UUID, stengt: Set<StengtPeriode>) {
        @Language("PostgreSQL")
        val deleteStengtHosArrangorQuery = """
            delete
            from utbetaling_stengt_hos_arrangor
            where utbetaling_id = ?::uuid
        """.trimIndent()
        execute(queryOf(deleteStengtHosArrangorQuery, id))

        @Language("PostgreSQL")
        val insertStengtHosArrangorQuery = """
            insert into utbetaling_stengt_hos_arrangor (utbetaling_id, periode, beskrivelse)
            values (:utbetaling_id::uuid, :periode::daterange, :beskrivelse)
        """.trimIndent()
        val perioder = stengt.map {
            mapOf(
                "utbetaling_id" to id,
                "periode" to it.periode.toDaterange(),
                "beskrivelse" to it.beskrivelse,
            )
        }
        batchPreparedNamedStatement(insertStengtHosArrangorQuery, perioder)
    }

    private fun TransactionalSession.upsertUtbetalingBeregningInputDeltakelsePerioder(
        utbetalingId: UUID,
        deltakelser: Set<DeltakelsePeriode>,
    ) {
        // TODO: lagre disse periodene uten deltakelsesprosent i stedet?
        val perioder = deltakelser
            .map {
                DeltakelseDeltakelsesprosentPerioder(
                    it.deltakelseId,
                    listOf(DeltakelsesprosentPeriode(it.periode, 100.0)),
                )
            }
            .toSet()
        upsertUtbetalingBeregningInputDeltakelsesprosentPerioder(utbetalingId, perioder)
    }

    private fun Session.upsertUtbetalingBeregningInputDeltakelsesprosentPerioder(
        id: UUID,
        perioder: Set<DeltakelseDeltakelsesprosentPerioder>,
    ) {
        @Language("PostgreSQL")
        val deletePerioderQuery = """
            delete
            from utbetaling_deltakelse_periode
            where utbetaling_id = ?::uuid;
        """
        execute(queryOf(deletePerioderQuery, id))

        @Language("PostgreSQL")
        val insertPeriodeQuery = """
            insert into utbetaling_deltakelse_periode (utbetaling_id, deltakelse_id, periode, deltakelsesprosent)
            values (:utbetaling_id, :deltakelse_id, :periode::daterange, :deltakelsesprosent)
        """.trimIndent()
        val perioderParams = perioder.flatMap { deltakelse ->
            deltakelse.perioder.map { periode ->
                mapOf(
                    "utbetaling_id" to id,
                    "deltakelse_id" to deltakelse.deltakelseId,
                    "periode" to periode.periode.toDaterange(),
                    "deltakelsesprosent" to periode.deltakelsesprosent,
                )
            }
        }
        batchPreparedNamedStatement(insertPeriodeQuery, perioderParams)
    }

    private fun Session.upsertUtbetalingBeregningOutputDeltakelseFaktor(
        id: UUID,
        deltakelser: Set<UtbetalingBeregningOutputDeltakelse>,
    ) {
        @Language("PostgreSQL")
        val deleteDeltakelseFaktor = """
            delete
            from utbetaling_deltakelse_faktor
            where utbetaling_id = ?::uuid
        """
        execute(queryOf(deleteDeltakelseFaktor, id))

        @Language("PostgreSQL")
        val insertDeltakelseFaktor = """
            insert into utbetaling_deltakelse_faktor (
                utbetaling_id,
                deltakelse_id,
                faktor,
                periode,
                sats,
                valuta
            )
            values (
                :utbetaling_id,
                :deltakelse_id,
                :faktor,
                :periode::daterange,
                :sats,
                :valuta::currency
            )
        """.trimIndent()

        val deltakelseFaktorParams = deltakelser.flatMap { deltakelse ->
            deltakelse.perioder.map { periode ->
                mapOf(
                    "utbetaling_id" to id,
                    "deltakelse_id" to deltakelse.deltakelseId,
                    "faktor" to periode.faktor,
                    "periode" to periode.periode.toDaterange(),
                    "sats" to periode.sats.belop,
                    "valuta" to periode.sats.valuta.name,
                )
            }
        }
        batchPreparedNamedStatement(insertDeltakelseFaktor, deltakelseFaktorParams)
    }

    fun getAndAcquireLock(id: UUID): Utbetaling {
        @Language("PostgreSQL")
        val query = """
            select id from utbetaling where id = ?::uuid for update
        """.trimIndent()

        session.execute(queryOf(query, id))

        return getOrError(id)
    }

    fun setStatus(id: UUID, status: UtbetalingStatusType) {
        @Language("PostgreSQL")
        val query = """
            update utbetaling set
                status = :status
            where id = :id::uuid
        """.trimIndent()

        session.execute(queryOf(query, mapOf("id" to id, "status" to status.name)))
    }

    fun setBlokkeringer(id: UUID, blokkeringer: Set<Utbetaling.Blokkering>) {
        @Language("PostgreSQL")
        val delete = """
            delete from utbetaling_blokkering where utbetaling_id = :id::uuid
        """.trimIndent()

        @Language("PostgreSQL")
        val insert = """
            insert into utbetaling_blokkering (utbetaling_id, blokkering)
            values (:id::uuid, :blokkering)
            on conflict do nothing
        """.trimIndent()

        session.execute(queryOf(delete, mapOf("id" to id)))
        blokkeringer.forEach { blokkering ->
            session.execute(queryOf(insert, mapOf("id" to id, "blokkering" to blokkering.name)))
        }
    }

    fun setInnsendtAvArrangor(id: UUID, tidspunkt: LocalDateTime) {
        @Language("PostgreSQL")
        val query = """
            update utbetaling set
                innsendt_av_arrangor_tidspunkt = :tidspunkt
            where id = :id::uuid
        """.trimIndent()

        session.execute(queryOf(query, mapOf("id" to id, "tidspunkt" to tidspunkt)))
    }

    fun avbrytUtbetaling(id: UUID, begrunnelse: String, tidspunkt: Instant) {
        @Language("PostgreSQL")
        val query = """
            update utbetaling set
                avbrutt_tidspunkt = :tidspunkt,
                avbrutt_begrunnelse = :begrunnelse,
                status = 'AVBRUTT'
            where id = :id::uuid
        """.trimIndent()

        session.execute(
            queryOf(
                query,
                mapOf(
                    "id" to id,
                    "begrunnelse" to begrunnelse,
                    "tidspunkt" to tidspunkt,
                ),
            ),
        )
    }

    fun setKontonummer(id: UUID, kontonummer: Kontonummer) {
        @Language("PostgreSQL")
        val query = """
            update utbetaling
            set kontonummer = ?
            where id = ?::uuid
        """.trimIndent()

        session.execute(queryOf(query, kontonummer.value, id))
    }

    fun setBetalingsreferanse(id: UUID, referanse: Betalingsreferanse?) {
        @Language("PostgreSQL")
        val query = """
            update utbetaling
            set betalingsreferanse_kid = :betalingsreferanse_kid,
                betalingsreferanse_melding = :betalingsreferanse_melding
            where id = :id::uuid
        """.trimIndent()
        val params = when (referanse) {
            is Betalingsreferanse.KidNummer ->
                mapOf(
                    "betalingsreferanse_kid" to referanse.kid.value,
                    "betalingsreferanse_melding" to null,
                )

            is Betalingsreferanse.MeldingTilMottaker ->
                mapOf(
                    "betalingsreferanse_kid" to null,
                    "betalingsreferanse_melding" to referanse.melding,
                )

            null ->
                mapOf(
                    "betalingsreferanse_kid" to null,
                    "betalingsreferanse_melding" to null,
                )
        }
        session.execute(queryOf(query, params + mapOf("id" to id)))
    }

    fun setJournalpostId(id: UUID, journalpostId: JournalpostId) {
        @Language("PostgreSQL")
        val query = """
            update utbetaling
            set journalpost_id = :journalpost_id
            where id = :id::uuid
        """.trimIndent()

        val params = mapOf("id" to id, "journalpost_id" to journalpostId.value)

        session.execute(queryOf(query, params))
    }

    fun setBegrunnelseMindreBetalt(id: UUID, begrunnelse: String?) {
        @Language("PostgreSQL")
        val query = """
            update utbetaling set
                begrunnelse_mindre_betalt = :begrunnelse
            where id = :id::uuid
        """.trimIndent()

        session.execute(queryOf(query, mapOf("id" to id, "begrunnelse" to begrunnelse)))
    }

    fun setKommentarAvvik(id: UUID, kommentar: String?) {
        @Language("PostgreSQL")
        val query = """
            update utbetaling set
                kommentar_avvik = :kommentar
            where id = :id::uuid
        """.trimIndent()

        session.execute(queryOf(query, mapOf("id" to id, "kommentar" to kommentar)))
    }

    fun getOrError(id: UUID): Utbetaling {
        return checkNotNull(get(id)) { "Utbetaling med id $id finnes ikke" }
    }

    fun get(id: UUID): Utbetaling? {
        @Language("PostgreSQL")
        val utbetalingQuery = """
            select *
            from view_utbetaling
            where id = ?::uuid
        """.trimIndent()

        return session.single(queryOf(utbetalingQuery, id)) { it.toUtbetaling() }
    }

    fun getByArrangorIds(
        organisasjonsnummer: Organisasjonsnummer,
    ): List<Utbetaling> {
        @Language("PostgreSQL")
        val query = """
            select *
            from view_utbetaling
            where arrangor_organisasjonsnummer = ?
            order by periode desc
        """.trimIndent()

        return session.list(queryOf(query, organisasjonsnummer.value)) { it.toUtbetaling() }
    }

    fun getByGjennomforing(
        gjennomforingId: UUID,
        statuser: Set<UtbetalingStatusType>? = emptySet(),
    ): List<Utbetaling> = with(session) {
        @Language("PostgreSQL")
        val query = """
            select *
            from view_utbetaling
            where gjennomforing_id = :id::uuid
            and (:statuser::text[] is null or status = any (:statuser))
            order by created_at desc
        """.trimIndent()

        val params = mapOf(
            "id" to gjennomforingId,
            "statuser" to statuser?.ifEmpty { null }?.let { createTextArray(it) },
        )

        return list(queryOf(query, params)) { it.toUtbetaling() }
    }

    fun getGjennomforingKostnadssteder(gjennomforingId: UUID): List<NavEnhetNummer> {
        @Language("PostgreSQL")
        val query = """
            select distinct tilsagn.kostnadssted
            from utbetaling
            inner join utbetaling_linje on utbetaling_linje.utbetaling_id = utbetaling.id
            inner join tilsagn on tilsagn.id = utbetaling_linje.tilsagn_id
            where utbetaling.gjennomforing_id = :gjennomforing_id::uuid
            order by tilsagn.kostnadssted
        """.trimIndent()

        return session.list(queryOf(query, mapOf("gjennomforing_id" to gjennomforingId))) {
            NavEnhetNummer(it.string("kostnadssted"))
        }
    }

    fun getAllPaginated(
        gjennomforingId: UUID? = null,
        statuser: Set<UtbetalingStatusDto.Type>? = null,
        typer: Set<UtbetalingType>? = null,
        kostnadssteder: Set<NavEnhetNummer>? = null,
        sortering: String? = null,
        pagination: Pagination,
    ): PaginatedResult<UtbetalingKompaktDto> = with(session) {
        val order = when (sortering) {
            "periodeStart-ascending" -> "lower(periode) asc"
            "periodeStart-descending" -> "lower(periode) desc"
            "periodeSlutt-ascending" -> "upper(periode) asc"
            "periodeSlutt-descending" -> "upper(periode) desc"
            "kostnadssteder-ascending" -> "(kostnadssteder_json -> 0 ->> 'navn') asc nulls last"
            "kostnadssteder-descending" -> "(kostnadssteder_json -> 0 ->> 'navn') desc nulls last"
            "belopUtbetalt-ascending" -> "belop_utbetalt asc nulls last"
            "belopUtbetalt-descending" -> "belop_utbetalt desc nulls last"
            "statusType-ascending" -> "status_type asc"
            "statusType-descending" -> "status_type desc"
            else -> null
        }
        val orderBy = listOfNotNull(order, "created_at desc", "id desc").joinToString()

        @Language("PostgreSQL")
        val query = """
            select id,
                   periode,
                   status_type,
                   utbetaling_type,
                   kostnadssteder_json,
                   belop_utbetalt,
                   valuta,
                   count(*) over () as total_count
            from view_utbetaling_dto
            ${getAllWhere()}
            order by $orderBy
            limit :limit
            offset :offset
        """.trimIndent()

        return queryOf(query, getAllParams(gjennomforingId, statuser, typer, kostnadssteder) + pagination.parameters)
            .mapPaginated { it.toUtbetalingKompaktDto() }
            .runWithSession(this)
    }

    fun getDto(id: UUID): UtbetalingDto? {
        @Language("PostgreSQL")
        val query = """
            select *
            from view_utbetaling_dto
            where id = ?::uuid
        """.trimIndent()

        return session.single(queryOf(query, id)) { row ->
            val avbrytelse = row.uuidOrNull("utbetaling_avbrytelse_totrinnskontroll_id")?.let {
                TotrinnskontrollQueries(session).getDtoByIdOrError(it)
            }
            row.toUtbetalingDto(avbrytelse)
        }
    }

    fun getDtoOrError(id: UUID): UtbetalingDto {
        return checkNotNull(getDto(id)) { "Utbetaling med id $id finnes ikke" }
    }

    fun getSumUtbetalt(
        gjennomforingId: UUID,
        statuser: Set<UtbetalingStatusDto.Type>? = null,
        typer: Set<UtbetalingType>? = null,
        kostnadssteder: Set<NavEnhetNummer>? = null,
    ): List<UtbetalingSum> = with(session) {
        @Language("PostgreSQL")
        val query = """
            select coalesce(sum(belop_utbetalt), 0)::bigint as belop, valuta
            from view_utbetaling_dto
            ${getAllWhere()}
            group by valuta
            order by valuta
        """.trimIndent()

        val params = getAllParams(gjennomforingId, statuser, typer, kostnadssteder)
        return list(queryOf(query, params)) {
            UtbetalingSum(
                belop = it.long("belop"),
                valuta = Valuta.valueOf(it.string("valuta")),
            )
        }
    }

    private fun getAllParams(
        gjennomforingId: UUID?,
        statuser: Set<UtbetalingStatusDto.Type>?,
        typer: Set<UtbetalingType>?,
        kostnadssteder: Set<NavEnhetNummer>?,
    ) = mapOf(
        "gjennomforing_id" to gjennomforingId,
        "statuser" to statuser?.ifEmpty { null }?.let { session.createTextArray(it) },
        "typer" to typer?.ifEmpty { null }?.let { session.createTextArray(it) },
        "kostnadssteder" to kostnadssteder?.ifEmpty { null }?.let { session.createArrayOfValue(it) { it.value } },
    )

    private fun getAllWhere() = """
        where (:gjennomforing_id::uuid is null or gjennomforing_id = :gjennomforing_id::uuid)
          and (:statuser::text[] is null or status_type = any(:statuser))
          and (:typer::text[] is null or utbetaling_type = any(:typer))
          and (
            :kostnadssteder::text[] is null
            or exists (
              select 1
              from jsonb_array_elements(kostnadssteder_json) kostnadssted
              where kostnadssted ->> 'enhetsnummer' = any(:kostnadssteder)
            )
          )
    """.trimIndent()

    fun getByTilskuddVedtak(tilskuddVedtakId: UUID): Utbetaling? = with(session) {
        @Language("PostgreSQL")
        val query = """
            select *
            from view_utbetaling
            inner join tilskudd_vedtak on tilskudd_vedtak.utbetaling_id = view_utbetaling.id
            where tilskudd_vedtak.id = :id::uuid
        """.trimIndent()

        val params = mapOf(
            "id" to tilskuddVedtakId,
        )

        return single(queryOf(query, params)) { it.toUtbetaling() }
    }

    fun getByPeriode(periode: Periode): List<Utbetaling> {
        @Language("PostgreSQL")
        val query = """
            select *
            from view_utbetaling
            where periode = :periode::daterange
        """.trimIndent()

        val params = mapOf("periode" to periode.toDaterange())

        return session.list(queryOf(query, params)) { it.toUtbetaling() }
    }

    fun getAll(
        tiltakskoder: List<Tiltakskode> = emptyList(),
        navEnheter: List<NavEnhetNummer> = emptyList(),
        sortering: String? = null,
    ): List<InnsendingKompaktDto> = with(session) {
        val parameters = mapOf(
            "nav_enheter" to navEnheter.ifEmpty { null }?.let { createArrayOfValue(it) { it.value } },
            "tiltakskoder" to tiltakskoder.ifEmpty { null }?.let { createTextArray(it) },
        )

        val order = when (sortering) {
            "arrangor-ascending" -> "arrangor_navn asc"
            "arrangor-descending" -> "arrangor_navn desc"
            "periode-ascending" -> "periode asc"
            "periode-descending" -> "periode desc"
            "tiltakstype-ascending" -> "tiltakstype_navn asc, arrangor_navn asc"
            "tiltakstype-descending" -> "tiltakstype_navn desc, arrangor_navn desc"
            else -> "arrangor_navn asc"
        }

        @Language("PostgreSQL")
        val query = """
            select utbetaling.id,
                   utbetaling.gjennomforing_id,
                   utbetaling.periode,
                   utbetaling.belop_beregnet,
                   utbetaling.valuta,
                   utbetaling.status_type,
                   arrangor.navn as arrangor_navn,
                   tiltakstype.navn as tiltakstype_navn,
                   tiltakstype.tiltakskode,
                   innsending_kostnadssteder.kostnadssteder_json
            from view_utbetaling_dto utbetaling
                     inner join gjennomforing on gjennomforing.id = utbetaling.gjennomforing_id
                     inner join arrangor on gjennomforing.arrangor_id = arrangor.id
                     inner join tiltakstype on gjennomforing.tiltakstype_id = tiltakstype.id
                      left join lateral (
                          select jsonb_agg(
                                     distinct jsonb_build_object(
                                         'enhetsnummer', nav_enhet.enhetsnummer,
                                         'navn', nav_enhet.navn
                                     )
                                 ) as kostnadssteder_json
                          from (
                              select tilsagn.kostnadssted as enhetsnummer
                              from tilsagn
                              where utbetaling.gjennomforing_id = tilsagn.gjennomforing_id
                                and utbetaling.periode && tilsagn.periode
                              union
                              select gjennomforing.ansvarlig_enhet as enhetsnummer
                          ) kostnadssteder
                                   join nav_enhet on nav_enhet.enhetsnummer = kostnadssteder.enhetsnummer
                      ) innsending_kostnadssteder on true
            where (utbetaling.status = 'GENERERT')
              and (:tiltakskoder::text[] is null or tiltakstype.tiltakskode = any (:tiltakskoder))
              and (:nav_enheter::text[] is null or (
                       exists(select true
                              from jsonb_array_elements(innsending_kostnadssteder.kostnadssteder_json) as nav_enhet
                              where nav_enhet ->> 'enhetsnummer' = any (:nav_enheter))))
            order by $order
        """.trimIndent()
        return session.list(queryOf(query, parameters)) { it.toInnsendingKompaktDto() }
    }

    fun getSisteGodkjenteUtbetaling(gjennomforingId: UUID): Utbetaling? {
        @Language("PostgreSQL")
        val query = """
            select *
            from view_utbetaling
            where gjennomforing_id = ?::uuid
            order by innsendt_av_arrangor_tidspunkt desc
            limit 1
        """.trimIndent()

        return session.single(queryOf(query, gjennomforingId)) {
            it.toUtbetaling()
        }
    }

    fun delete(ud: UUID) {
        @Language("PostgreSQL")
        val query = """
            delete from utbetaling
            where id = ?::uuid
        """.trimIndent()

        session.execute(queryOf(query, ud))
    }

    fun setValgteTilsagnFraInnsending(utbetalingId: UUID, tilsagnIds: Set<UUID>) = withTransaction(session) {
        @Language("PostgreSQL")
        val deleteQuery = """
            delete from utbetaling_tilsagn_innsending
            where utbetaling_id = :utbetaling_id::uuid
        """.trimIndent()

        @Language("PostgreSQL")
        val insertQuery = """
            insert into utbetaling_tilsagn_innsending (utbetaling_id, tilsagn_id)
            values (:utbetaling_id::uuid, :tilsagn_id::uuid)
            on conflict do nothing
        """.trimIndent()
        val params = tilsagnIds.distinct().map { tilsagnId ->
            mapOf(
                "utbetaling_id" to utbetalingId,
                "tilsagn_id" to tilsagnId,
            )
        }
        execute(queryOf(deleteQuery, mapOf("utbetaling_id" to utbetalingId)))
        if (params.isNotEmpty()) {
            batchPreparedNamedStatement(insertQuery, params)
        }
    }

    private fun Row.toUtbetaling(): Utbetaling {
        val id = uuid("id")
        val valuta = string("valuta").let { Valuta.valueOf(it) }
        val beregning = context(session) {
            getBeregning(
                id,
                valuta,
                UtbetalingBeregningType.valueOf(string("beregning_type")),
            )
        }

        val avbrytelse = uuidOrNull("utbetaling_avbrytelse_totrinnskontroll_id")?.let {
            context(session) {
                val totrinnskontroll = TotrinnskontrollQueries(session).getById(it)
                Utbetaling.Tilstandsendring(
                    totrinnskontroll = totrinnskontroll,
                    returnert = UtbetalingStatusType.valueOf(string("utbetaling_avbrytelse_returnert")),
                )
            }
        }

        return Utbetaling(
            id = id,
            gjennomforing = Utbetaling.Gjennomforing(
                id = uuid("gjennomforing_id"),
                lopenummer = Tiltaksnummer(string("gjennomforing_lopenummer")),
                type = GjennomforingType.valueOf(string("gjennomforing_type")),
            ),
            arrangor = Utbetaling.Arrangor(
                id = uuid("arrangor_id"),
                organisasjonsnummer = Organisasjonsnummer(string("arrangor_organisasjonsnummer")),
                navn = string("arrangor_navn"),
                slettet = boolean("arrangor_slettet"),
            ),
            tiltakstype = Utbetaling.Tiltakstype(
                navn = string("tiltakstype_navn"),
                tiltakskode = Tiltakskode.valueOf(string("tiltakskode")),
            ),
            korreksjon = uuidOrNull("korreksjon_gjelder_utbetaling_id")?.let { gjelderUtbetalingId ->
                Utbetaling.Korreksjon(
                    gjelderUtbetalingId = gjelderUtbetalingId,
                    begrunnelse = string("korreksjon_begrunnelse"),
                )
            },
            innsending = localDateTimeOrNull("innsendt_av_arrangor_tidspunkt")?.let { tidspunkt ->
                Utbetaling.Innsending(
                    tidspunkt,
                    valgteTilsagn = array<UUID>("valgt_tilsagn_innsending").toSet(),
                )
            },
            status = UtbetalingStatusType.valueOf(string("status")),
            valuta = valuta,
            beregning = beregning,
            betalingsinformasjon = this.toBankKonto(),
            journalpostId = stringOrNull("journalpost_id")?.let { JournalpostId.parse(it) },
            periode = periode("periode"),
            createdAt = localDateTime("created_at"),
            updatedAt = localDateTime("updated_at"),
            kommentar = stringOrNull("kommentar"),
            begrunnelseMindreBetalt = stringOrNull("begrunnelse_mindre_betalt"),
            kommentarAvvik = stringOrNull("kommentar_avvik"),
            tilskuddstype = Tilskuddstype.valueOf(string("tilskuddstype")),
            utbetalesTidligstTidspunkt = instantOrNull("utbetales_tidligst_tidspunkt"),
            avbruttBegrunnelse = stringOrNull("avbrutt_begrunnelse"),
            avbruttTidspunkt = instantOrNull("avbrutt_tidspunkt"),
            blokkeringer = array<String>("blokkeringer").map { Utbetaling.Blokkering.valueOf(it) }.toSet(),
            avbrytelse = avbrytelse,
        )
    }

    private fun Row.toBankKonto(): Betalingsinformasjon? = when (val iban = stringOrNull("iban")) {
        null -> stringOrNull("kontonummer")?.let {
            val kid = stringOrNull("betalingsreferanse_kid")?.let { kid -> Kid.parseOrThrow(kid) }

            Betalingsinformasjon.BBan(
                kontonummer = Kontonummer(it),
                referanse = when (kid) {
                    is Kid -> Betalingsreferanse.KidNummer(kid)
                    else -> stringOrNull("betalingsreferanse_melding")?.let { melding -> Betalingsreferanse.MeldingTilMottaker(melding) }
                },
            )
        }

        else -> Betalingsinformasjon.IBan(
            iban = iban,
            bic = string("bic"),
            bankLandKode = string("bank_land_kode"),
            bankNavn = string("bank_navn"),
        )
    }

    private fun Row.toUtbetalingKompaktDto() = UtbetalingKompaktDto(
        id = uuid("id"),
        status = toUtbetalingStatusDto(),
        periode = periode("periode"),
        kostnadssteder = Json.decodeFromString<List<KostnadsstedDto>>(string("kostnadssteder_json")),
        belopUtbetalt = toBelopUtbetalt(),
        type = UtbetalingType.valueOf(string("utbetaling_type")).toDto(),
    )

    private fun Row.toUtbetalingDto(avbrytelse: TotrinnskontrollDto?): UtbetalingDto {
        val valuta = Valuta.valueOf(string("valuta"))
        return UtbetalingDto(
            id = uuid("id"),
            gjennomforingId = uuid("gjennomforing_id"),
            type = UtbetalingType.valueOf(string("utbetaling_type")).toDto(),
            status = toUtbetalingStatusDto(),
            periode = periode("periode"),
            beregning = int("belop_beregnet").withValuta(valuta),
            utbetalt = toBelopUtbetalt(),
            innsendtAvArrangorDato = localDateTimeOrNull("innsendt_av_arrangor_tidspunkt")?.toLocalDate(),
            utbetalesTidligstDato = instantOrNull("utbetales_tidligst_tidspunkt")?.tilNorskDato(),
            betalingsinformasjon = toBankKonto(),
            kommentar = stringOrNull("kommentar"),
            kommentarAvvik = stringOrNull("kommentar_avvik"),
            korreksjon = uuidOrNull("korreksjon_gjelder_utbetaling_id")?.let {
                UtbetalingDto.Korreksjon(it, string("korreksjon_begrunnelse"))
            },
            begrunnelseMindreBetalt = stringOrNull("begrunnelse_mindre_betalt"),
            avbruttBegrunnelse = stringOrNull("avbrutt_begrunnelse"),
            journalpostId = stringOrNull("journalpost_id")?.let { JournalpostId.parse(it) },
            tilskuddstype = Tilskuddstype.valueOf(string("tilskuddstype")),
            avbrytelse = avbrytelse,
            blokkeringer = array<String>("blokkeringer").map { Utbetaling.Blokkering.valueOf(it) }.toSet(),
        )
    }

    private fun Row.toUtbetalingStatusDto(): UtbetalingStatusDto {
        return UtbetalingStatusDto.from(UtbetalingStatusDto.Type.valueOf(string("status_type")))
    }

    private fun Row.toBelopUtbetalt(): ValutaBelop? {
        return intOrNull("belop_utbetalt")?.withValuta(Valuta.valueOf(string("valuta")))
    }

    private fun Row.toInnsendingKompaktDto() = InnsendingKompaktDto(
        id = uuid("id"),
        gjennomforingId = uuid("gjennomforing_id"),
        periode = periode("periode"),
        pris = intOrNull("belop_beregnet")?.withValuta(string("valuta").let { Valuta.valueOf(it) }),
        status = toUtbetalingStatusDto(),
        arrangor = string("arrangor_navn"),
        tiltakstype = Utbetaling.Tiltakstype(
            navn = string("tiltakstype_navn"),
            tiltakskode = Tiltakskode.valueOf(string("tiltakskode")),
        ),
        kostnadssteder = stringOrNull("kostnadssteder_json")
            ?.let { Json.decodeFromString<List<KostnadsstedDto>>(it) }
            ?: emptyList(),
    )

    companion object {

        context(session: Session)
        fun getBeregning(id: UUID, valuta: Valuta, beregning: UtbetalingBeregningType): UtbetalingBeregning {
            return when (beregning) {
                UtbetalingBeregningType.FRI -> getBeregningFri(id, valuta)

                UtbetalingBeregningType.FAST_SATS_PER_TILTAKSPLASS_PER_MANED -> {
                    getBeregningFastSatsPerTiltaksplassPerManed(id, valuta)
                }

                UtbetalingBeregningType.FAST_SATS_PER_AVTALT_TILTAKSPLASS_PER_MANED -> getBeregningPrisFraTilsagn(
                    id,
                    valuta,
                )

                UtbetalingBeregningType.PRIS_PER_MANEDSVERK -> getBeregningPrisPerManedsverk(id, valuta)

                UtbetalingBeregningType.PRIS_PER_UKESVERK -> getBeregningPrisPerUkesverk(id, valuta)

                UtbetalingBeregningType.PRIS_PER_HELE_UKESVERK -> getBeregningPrisPerHeleUkesverk(id, valuta)

                UtbetalingBeregningType.PRIS_PER_TIME_OPPFOLGING -> getBeregningPrisPerTimeOppfolging(id, valuta)
            }
        }

        context(session: Session)
        private fun getBeregningPrisFraTilsagn(
            id: UUID,
            valuta: Valuta,
        ): UtbetalingBeregningFastSatsPerAvtaltTiltaksplassPerManed {
            @Language("PostgreSQL")
            val belopQuery = """
            select belop_beregnet
            from utbetaling
            where id = ?::uuid
            """.trimIndent()

            val belopBeregnet = session.requireSingle(queryOf(belopQuery, id)) { row ->
                row.int("belop_beregnet")
            }

            @Language("PostgreSQL")
            val bidragQuery = """
            select tilsagn_id,
                   tilsagn_periode,
                   tilsagn_belop,
                   tilsagn_gjenstaende_belop,
                   bidrag_periode,
                   bidrag_belop
            from utbetaling_tilsagn_bidrag
            where utbetaling_id = ?::uuid
            """.trimIndent()

            data class TilsagnRow(
                val input: UtbetalingBeregningFastSatsPerAvtaltTiltaksplassPerManed.TilsagnInput,
                val bidrag: UtbetalingBeregningFastSatsPerAvtaltTiltaksplassPerManed.TilsagnBidrag,
            )

            val rows = session.list(queryOf(bidragQuery, id)) { row ->
                TilsagnRow(
                    input = UtbetalingBeregningFastSatsPerAvtaltTiltaksplassPerManed.TilsagnInput(
                        tilsagnId = row.uuid("tilsagn_id"),
                        periode = row.periode("tilsagn_periode"),
                        beregnetBelop = row.int("tilsagn_belop").withValuta(valuta),
                        gjenstaendeBelop = row.int("tilsagn_gjenstaende_belop").withValuta(valuta),
                    ),
                    bidrag = UtbetalingBeregningFastSatsPerAvtaltTiltaksplassPerManed.TilsagnBidrag(
                        tilsagnId = row.uuid("tilsagn_id"),
                        periode = row.periode("bidrag_periode"),
                        bidrag = row.int("bidrag_belop").withValuta(valuta),
                    ),
                )
            }

            return UtbetalingBeregningFastSatsPerAvtaltTiltaksplassPerManed(
                input = UtbetalingBeregningFastSatsPerAvtaltTiltaksplassPerManed.Input(
                    tilsagn = rows.map { it.input },
                ),
                output = UtbetalingBeregningFastSatsPerAvtaltTiltaksplassPerManed.Output(
                    pris = belopBeregnet.withValuta(valuta),
                    tilsagnBidrag = rows.map { it.bidrag },
                ),
            )
        }

        context(session: Session)
        private fun upsertUtbetalingTilsagnBidrag(
            utbetalingId: UUID,
            beregning: UtbetalingBeregningFastSatsPerAvtaltTiltaksplassPerManed,
        ) {
            @Language("PostgreSQL")
            val deleteQuery = """
            delete from utbetaling_tilsagn_bidrag
            where utbetaling_id = ?::uuid
            """.trimIndent()

            session.execute(queryOf(deleteQuery, utbetalingId))

            @Language("PostgreSQL")
            val insertQuery = """
            insert into utbetaling_tilsagn_bidrag (
                utbetaling_id,
                tilsagn_id,
                tilsagn_periode,
                tilsagn_belop,
                tilsagn_gjenstaende_belop,
                bidrag_periode,
                bidrag_belop
            ) values (
                :utbetaling_id::uuid,
                :tilsagn_id::uuid,
                :tilsagn_periode::daterange,
                :tilsagn_belop,
                :tilsagn_gjenstaende_belop,
                :bidrag_periode::daterange,
                :bidrag_belop
            )
            """.trimIndent()

            val inputById = beregning.input.tilsagn.associateBy { it.tilsagnId }
            val params = beregning.output.tilsagnBidrag.map { bidrag ->
                val input = requireNotNull(inputById[bidrag.tilsagnId]) {
                    "Mangler input for tilsagn ${bidrag.tilsagnId}"
                }
                mapOf(
                    "utbetaling_id" to utbetalingId,
                    "tilsagn_id" to bidrag.tilsagnId,
                    "tilsagn_periode" to input.periode.toDaterange(),
                    "tilsagn_belop" to input.beregnetBelop.belop,
                    "tilsagn_gjenstaende_belop" to input.gjenstaendeBelop.belop,
                    "bidrag_periode" to bidrag.periode.toDaterange(),
                    "bidrag_belop" to bidrag.bidrag.belop,
                )
            }
            session.batchPreparedNamedStatement(insertQuery, params)
        }

        context(session: Session)
        private fun getBeregningFri(id: UUID, valuta: Valuta): UtbetalingBeregningFri {
            @Language("PostgreSQL")
            val query = """
            select belop_beregnet
            from utbetaling
            where id = ?::uuid
            """.trimIndent()

            return session.requireSingle(queryOf(query, id)) { row ->
                UtbetalingBeregningFri(
                    input = UtbetalingBeregningFri.Input(
                        pris = row.int("belop_beregnet").withValuta(valuta),
                    ),
                    output = UtbetalingBeregningFri.Output(
                        pris = row.int("belop_beregnet").withValuta(valuta),
                    ),
                )
            }
        }

        context(session: Session)
        private fun getBeregningFastSatsPerTiltaksplassPerManed(id: UUID, valuta: Valuta): UtbetalingBeregning {
            @Language("PostgreSQL")
            val query = """
            select utbetaling.belop_beregnet,
                   satser.perioder_json as sats_perioder_json,
                   coalesce(stengt.perioder_json, '[]'::jsonb) as stengt_perioder_json,
                   coalesce(deltakelser_input.perioder_json, '[]'::jsonb) as deltakelser_input_json,
                   coalesce(deltakelser_output.perioder_json, '[]'::jsonb) as deltakelser_output_json
            from utbetaling
                     join view_utbetaling_input_satser_json satser on utbetaling.id = satser.utbetaling_id
                     left join view_utbetaling_input_stengt_json stengt on utbetaling.id = stengt.utbetaling_id
                     left join view_utbetaling_input_deltakelsesprosent_perioder_json deltakelser_input on utbetaling.id = deltakelser_input.utbetaling_id
                     left join view_utbetaling_output_deltakelse_perioder_json deltakelser_output on utbetaling.id = deltakelser_output.utbetaling_id
            where id = ?::uuid
            """.trimIndent()

            return session.requireSingle(queryOf(query, id)) { row ->
                UtbetalingBeregningFastSatsPerBenyttetPlassPerManed(
                    input = UtbetalingBeregningFastSatsPerBenyttetPlassPerManed.Input(
                        satser = Json.decodeFromString(row.string("sats_perioder_json")),
                        stengt = Json.decodeFromString(row.string("stengt_perioder_json")),
                        deltakelser = Json.decodeFromString(row.string("deltakelser_input_json")),
                    ),
                    output = UtbetalingBeregningFastSatsPerBenyttetPlassPerManed.Output(
                        deltakelser = Json.decodeFromString(row.string("deltakelser_output_json")),
                        pris = row.int("belop_beregnet").withValuta(valuta),
                    ),
                )
            }
        }

        context(session: Session)
        private fun getBeregningPrisPerManedsverk(id: UUID, valuta: Valuta): UtbetalingBeregning {
            return getBeregningDeltakelsesfaktor(id) { row ->
                UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerManed(
                    input = UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerManed.Input(
                        satser = Json.decodeFromString(row.string("sats_perioder_json")),
                        stengt = Json.decodeFromString(row.string("stengt_perioder_json")),
                        deltakelser = Json.decodeFromString(row.string("deltakelser_input_json")),
                    ),
                    output = UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerManed.Output(
                        deltakelser = Json.decodeFromString(row.string("deltakelser_output_json")),
                        pris = row.int("belop_beregnet").withValuta(valuta),
                    ),
                )
            }
        }

        context(session: Session)
        private fun getBeregningPrisPerUkesverk(id: UUID, valuta: Valuta): UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerUke {
            return getBeregningDeltakelsesfaktor(id) { row ->
                UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerUke(
                    input = UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerUke.Input(
                        satser = Json.decodeFromString(row.string("sats_perioder_json")),
                        stengt = Json.decodeFromString(row.string("stengt_perioder_json")),
                        deltakelser = Json.decodeFromString(row.string("deltakelser_input_json")),
                    ),
                    output = UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerUke.Output(
                        deltakelser = Json.decodeFromString(row.string("deltakelser_output_json")),
                        pris = row.int("belop_beregnet").withValuta(valuta),
                    ),
                )
            }
        }

        context(session: Session)
        private fun getBeregningPrisPerHeleUkesverk(id: UUID, valuta: Valuta): UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerHeleUke {
            return getBeregningDeltakelsesfaktor(id) { row ->
                UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerHeleUke(
                    input = UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerHeleUke.Input(
                        satser = Json.decodeFromString(row.string("sats_perioder_json")),
                        stengt = Json.decodeFromString(row.string("stengt_perioder_json")),
                        deltakelser = Json.decodeFromString(row.string("deltakelser_input_json")),
                    ),
                    output = UtbetalingBeregningAvtaltPrisPerBenyttetPlassPerHeleUke.Output(
                        deltakelser = Json.decodeFromString(row.string("deltakelser_output_json")),
                        pris = row.int("belop_beregnet").withValuta(valuta),
                    ),
                )
            }
        }

        context(session: Session)
        private inline fun <T> getBeregningDeltakelsesfaktor(
            id: UUID,
            crossinline mapper: (Row) -> T,
        ): T {
            @Language("PostgreSQL")
            val query = """
            select utbetaling.belop_beregnet,
                   satser.perioder_json as sats_perioder_json,
                   coalesce(stengt.perioder_json, '[]'::jsonb) as stengt_perioder_json,
                   coalesce(deltakelser_input.perioder_json, '[]'::jsonb) as deltakelser_input_json,
                   coalesce(deltakelser_output.perioder_json, '[]'::jsonb) as deltakelser_output_json
            from utbetaling
                     join view_utbetaling_input_satser_json satser on utbetaling.id = satser.utbetaling_id
                     left join view_utbetaling_input_stengt_json stengt on utbetaling.id = stengt.utbetaling_id
                     left join view_utbetaling_input_deltakelse_perioder_json deltakelser_input on utbetaling.id = deltakelser_input.utbetaling_id
                     left join view_utbetaling_output_deltakelse_perioder_json deltakelser_output on utbetaling.id = deltakelser_output.utbetaling_id
            where id = ?::uuid
            """.trimIndent()
            return session.requireSingle(queryOf(query, id)) { row -> mapper.invoke(row) }
        }

        context(session: Session)
        private fun getBeregningPrisPerTimeOppfolging(
            id: UUID,
            valuta: Valuta,
        ): UtbetalingBeregningAvtaltPrisPerTimeOppfolging {
            @Language("PostgreSQL")
            val query = """
            select utbetaling.belop_beregnet,
                   satser.perioder_json as sats_perioder_json,
                   coalesce(stengt.perioder_json, '[]'::jsonb) as stengt_perioder_json,
                   coalesce(deltakelser_input.perioder_json, '[]'::jsonb) as deltakelser_input_json
            from utbetaling
                     join view_utbetaling_input_satser_json satser on utbetaling.id = satser.utbetaling_id
                     left join view_utbetaling_input_stengt_json stengt on utbetaling.id = stengt.utbetaling_id
                     left join view_utbetaling_input_deltakelse_perioder_json deltakelser_input on utbetaling.id = deltakelser_input.utbetaling_id
            where id = ?::uuid
            """.trimIndent()
            return session.requireSingle(queryOf(query, id)) { row ->
                UtbetalingBeregningAvtaltPrisPerTimeOppfolging(
                    input = UtbetalingBeregningAvtaltPrisPerTimeOppfolging.Input(
                        satser = Json.decodeFromString(row.string("sats_perioder_json")),
                        stengt = Json.decodeFromString(row.string("stengt_perioder_json")),
                        deltakelser = Json.decodeFromString(row.string("deltakelser_input_json")),
                        pris = row.int("belop_beregnet").withValuta(valuta),
                    ),
                    output = UtbetalingBeregningAvtaltPrisPerTimeOppfolging.Output(
                        pris = row.int("belop_beregnet").withValuta(valuta),
                    ),
                )
            }
        }
    }
}

private fun getBeregningParams(id: UUID, beregning: UtbetalingBeregning) = mapOf(
    "id" to id,
    "beregning_type" to UtbetalingBeregningType.from(beregning).name,
    "belop_beregnet" to beregning.output.pris.belop,
    "valuta" to beregning.output.pris.valuta.name,
)

private fun bankKontoParams(betalingsinformasjon: Betalingsinformasjon?) = when (betalingsinformasjon) {
    is Betalingsinformasjon.BBan -> mapOf(
        "kontonummer" to betalingsinformasjon.kontonummer.value,
        "betalingsreferanse_kid" to (betalingsinformasjon.referanse as? Betalingsreferanse.KidNummer)?.kid?.value,
        "betalingsreferanse_melding" to (betalingsinformasjon.referanse as? Betalingsreferanse.MeldingTilMottaker)?.melding,
        "bic" to null,
        "iban" to null,
        "bank_land_kode" to null,
        "bank_navn" to null,
    )

    is Betalingsinformasjon.IBan -> mapOf(
        "kontonummer" to null,
        "betalingsreferanse_kid" to null,
        "betalingsreferanse_melding" to null,
        "bic" to betalingsinformasjon.bic,
        "iban" to betalingsinformasjon.iban,
        "bank_land_kode" to betalingsinformasjon.bankLandKode,
        "bank_navn" to betalingsinformasjon.bankNavn,
    )

    null -> mapOf(
        "kontonummer" to null,
        "betalingsreferanse_kid" to null,
        "betalingsreferanse_melding" to null,
        "bic" to null,
        "iban" to null,
        "bank_land_kode" to null,
        "bank_navn" to null,
    )
}

fun Utbetaling.toDbo(): UtbetalingDbo = UtbetalingDbo(
    id = id,
    gjennomforingId = gjennomforing.id,
    status = status,
    valuta = valuta,
    journalpostId = journalpostId,
    beregning = beregning,
    betalingsinformasjon = betalingsinformasjon,
    periode = periode,
    kommentar = kommentar,
    korreksjonGjelderUtbetalingId = korreksjon?.gjelderUtbetalingId,
    korreksjonBegrunnelse = korreksjon?.begrunnelse,
    tilskuddstype = tilskuddstype,
    innsendtAvArrangorTidspunkt = innsending?.tidspunkt,
    utbetalesTidligstTidspunkt = utbetalesTidligstTidspunkt,
    avbrytelse = avbrytelse?.let {
        UtbetalingTilstandsendringDbo(
            totrinnskontrollId = it.totrinnskontroll.id,
            returnert = it.returnert,
        )
    },
)
