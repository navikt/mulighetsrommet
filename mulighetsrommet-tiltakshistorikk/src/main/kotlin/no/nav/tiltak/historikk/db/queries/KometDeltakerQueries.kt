package no.nav.tiltak.historikk.db.queries

import kotlinx.serialization.json.Json
import kotliquery.Row
import kotliquery.Session
import kotliquery.queryOf
import no.nav.mulighetsrommet.database.createArrayOfValue
import no.nav.mulighetsrommet.model.DeltakerStatusAarsakType
import no.nav.mulighetsrommet.model.DeltakerStatusType
import no.nav.mulighetsrommet.model.NorskIdent
import no.nav.mulighetsrommet.model.Organisasjonsnummer
import no.nav.tiltak.historikk.TiltakshistorikkV2Dto
import no.nav.tiltak.historikk.model.KometDeltaker
import no.nav.tiltak.historikk.util.Tiltaksnavn
import org.intellij.lang.annotations.Language
import java.util.UUID

class KometDeltakerQueries(private val session: Session) {

    fun upsertKometDeltaker(deltaker: KometDeltaker) {
        @Language("PostgreSQL")
        val query = """
            insert into komet_deltaker (
                id,
                gjennomforing_id,
                person_ident,
                start_dato,
                slutt_dato,
                status_type,
                status_opprettet_tidspunkt,
                status_aarsak,
                opprettet_tidspunkt,
                oppdatert_tidspunkt,
                dager_per_uke,
                deltakelsesprosent,
                deltakelsesmengder
            ) values (
                :id::uuid,
                :gjennomforing_id::uuid,
                :person_ident,
                :start_dato,
                :slutt_dato,
                :status_type,
                :status_opprettet_tidspunkt,
                :status_aarsak,
                :opprettet_tidspunkt,
                :oppdatert_tidspunkt,
                :dager_per_uke,
                :deltakelsesprosent,
                :deltakelsesmengder::jsonb
            )
            on conflict (id) do update set
                gjennomforing_id            = excluded.gjennomforing_id,
                person_ident                = excluded.person_ident,
                start_dato                  = excluded.start_dato,
                slutt_dato                  = excluded.slutt_dato,
                status_type                 = excluded.status_type,
                status_opprettet_tidspunkt  = excluded.status_opprettet_tidspunkt,
                status_aarsak               = excluded.status_aarsak,
                opprettet_tidspunkt         = excluded.opprettet_tidspunkt,
                oppdatert_tidspunkt         = excluded.oppdatert_tidspunkt,
                dager_per_uke               = excluded.dager_per_uke,
                deltakelsesprosent          = excluded.deltakelsesprosent,
                deltakelsesmengder          = excluded.deltakelsesmengder
        """.trimIndent()

        val params = mapOf(
            "id" to deltaker.id,
            "gjennomforing_id" to deltaker.gjennomforingId,
            "person_ident" to deltaker.personIdent,
            "start_dato" to deltaker.startDato,
            "slutt_dato" to deltaker.sluttDato,
            "status_type" to deltaker.statusType.name,
            "status_opprettet_tidspunkt" to deltaker.statusOpprettetTidspunkt,
            "status_aarsak" to deltaker.statusAarsak?.name,
            "opprettet_tidspunkt" to deltaker.opprettetTidspunkt,
            "oppdatert_tidspunkt" to deltaker.oppdatertTidspunkt,
            "dager_per_uke" to deltaker.dagerPerUke,
            "deltakelsesprosent" to deltaker.deltakelsesprosent,
            "deltakelsesmengder" to Json.encodeToString(
                deltaker.deltakelsesmengder.sortedWith(compareBy({ it.gyldigFraDato }, { it.opprettetTidspunkt })),
            ),
        )

        session.execute(queryOf(query, params))
    }

    fun getKometHistorikk(
        identer: List<NorskIdent>,
    ): List<TiltakshistorikkV2Dto.TeamKometDeltakelse> {
        @Language("PostgreSQL")
        val query = """
                select
                    deltaker.person_ident as norsk_ident,
                    deltaker.id,
                    deltaker.start_dato,
                    deltaker.slutt_dato,
                    deltaker.status_type,
                    deltaker.status_aarsak,
                    deltaker.status_opprettet_tidspunkt,
                    deltaker.deltakelsesprosent,
                    deltaker.dager_per_uke,
                    deltaker.deltakelsesmengder,
                    deltaker.opprettet_tidspunkt,
                    deltaker.oppdatert_tidspunkt,
                    gjennomforing.id as gjennomforing_id,
                    gjennomforing.navn as gjennomforing_navn,
                    gjennomforing.deltidsprosent as gjennomforing_deltidsprosent,
                    tiltakstype.tiltakskode as tiltakstype_tiltakskode,
                    tiltakstype.navn as tiltakstype_navn,
                    arrangor.organisasjonsnummer as arrangor_organisasjonsnummer,
                    arrangor.navn as arrangor_navn,
                    arrangor_hovedenhet.organisasjonsnummer as arrangor_hovedenhet_organisasjonsnummer,
                    arrangor_hovedenhet.navn as arrangor_hovedenhet_navn
                from komet_deltaker deltaker
                    join gjennomforing on deltaker.gjennomforing_id = gjennomforing.id
                    join tiltakstype on tiltakstype.tiltakskode = gjennomforing.tiltakskode
                    join virksomhet arrangor on gjennomforing.arrangor_organisasjonsnummer = arrangor.organisasjonsnummer
                    left join virksomhet arrangor_hovedenhet on arrangor.overordnet_enhet_organisasjonsnummer = arrangor_hovedenhet.organisasjonsnummer
                where deltaker.person_ident = any(:identer)
                order by deltaker.start_dato desc nulls last;
        """.trimIndent()

        val params = mapOf(
            "identer" to session.createArrayOfValue(identer) { it.value },
        )

        return session.list(queryOf(query, params)) { it.toTeamKometDeltakelse() }
    }

    fun deleteKometDeltaker(id: UUID) {
        @Language("PostgreSQL")
        val query = """
            delete from komet_deltaker
            where id = ?::uuid
        """.trimIndent()

        session.execute(queryOf(query, id))
    }

    fun get(id: UUID): KometDeltaker? {
        @Language("PostgreSQL")
        val query = """
            select *
            from komet_deltaker
            where id = ?::uuid
        """.trimIndent()

        return session.single(queryOf(query, id)) { it.toTiltakshistorikkKometDeltaker() }
    }
}

private fun Row.toTiltakshistorikkKometDeltaker(): KometDeltaker {
    return KometDeltaker(
        id = uuid("id"),
        gjennomforingId = uuid("gjennomforing_id"),
        personIdent = string("person_ident"),
        startDato = localDateOrNull("start_dato"),
        sluttDato = localDateOrNull("slutt_dato"),
        statusType = DeltakerStatusType.valueOf(string("status_type")),
        statusAarsak = stringOrNull("status_aarsak")?.let { DeltakerStatusAarsakType.valueOf(it) },
        statusOpprettetTidspunkt = localDateTime("status_opprettet_tidspunkt"),
        opprettetTidspunkt = localDateTime("opprettet_tidspunkt"),
        oppdatertTidspunkt = localDateTime("oppdatert_tidspunkt"),
        dagerPerUke = floatOrNull("dager_per_uke"),
        deltakelsesprosent = floatOrNull("deltakelsesprosent"),
        deltakelsesmengder = deltakelsesmengder(),
    )
}

private fun Row.toTeamKometDeltakelse(): TiltakshistorikkV2Dto.TeamKometDeltakelse {
    val tiltakstype = TiltakshistorikkV2Dto.TeamKometDeltakelse.Tiltakstype(
        tiltakskode = TiltakshistorikkV2Dto.TeamKometDeltakelse.Tiltakskode.valueOf(string("tiltakstype_tiltakskode")),
        navn = string("tiltakstype_navn"),
    )
    val arrangor = TiltakshistorikkV2Dto.Arrangor(
        hovedenhet = stringOrNull("arrangor_hovedenhet_organisasjonsnummer")?.let {
            TiltakshistorikkV2Dto.Virksomhet(
                organisasjonsnummer = Organisasjonsnummer(it),
                navn = stringOrNull("arrangor_hovedenhet_navn"),
            )
        },
        underenhet = TiltakshistorikkV2Dto.Virksomhet(
            organisasjonsnummer = Organisasjonsnummer(string("arrangor_organisasjonsnummer")),
            navn = stringOrNull("arrangor_navn"),
        ),
    )
    return TiltakshistorikkV2Dto.TeamKometDeltakelse(
        norskIdent = NorskIdent(string("norsk_ident")),
        id = uuid("id"),
        startDato = localDateOrNull("start_dato"),
        sluttDato = localDateOrNull("slutt_dato"),
        opprettetTidspunkt = instant("opprettet_tidspunkt"),
        oppdatertTidspunkt = instant("oppdatert_tidspunkt"),
        tittel = Tiltaksnavn.hosTitleCaseVirksomhet(
            tiltakstype.navn,
            arrangor.hovedenhet?.navn ?: arrangor.underenhet.navn,
        ),
        status = TiltakshistorikkV2Dto.TeamKometDeltakelse.Status(
            type = DeltakerStatusType.valueOf(string("status_type")),
            aarsak = stringOrNull("status_aarsak")?.let { aarsak ->
                DeltakerStatusAarsakType.valueOf(aarsak)
            },
            opprettetTidspunkt = localDateTime("status_opprettet_tidspunkt"),
        ),
        tiltakstype = tiltakstype,
        gjennomforing = TiltakshistorikkV2Dto.Gjennomforing(
            id = uuid("gjennomforing_id"),
            navn = stringOrNull("gjennomforing_navn"),
            deltidsprosent = floatOrNull("gjennomforing_deltidsprosent"),
        ),
        arrangor = arrangor,
        deltidsprosent = floatOrNull("deltakelsesprosent"),
        dagerPerUke = floatOrNull("dager_per_uke"),
        deltakelsesmengder = deltakelsesmengder().map {
            TiltakshistorikkV2Dto.TeamKometDeltakelse.Deltakelsesmengde(
                deltakelsesprosent = it.deltakelsesprosent,
                dagerPerUke = it.dagerPerUke,
                gyldigFraDato = it.gyldigFraDato,
            )
        },
    )
}

private fun Row.deltakelsesmengder(): List<KometDeltaker.Deltakelsesmengde> {
    return Json.decodeFromString(string("deltakelsesmengder"))
}
