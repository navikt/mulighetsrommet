package no.nav.tiltak.historikk.db.queries

import kotliquery.Row
import kotliquery.Session
import kotliquery.queryOf
import no.nav.mulighetsrommet.database.createArrayOfValue
import no.nav.mulighetsrommet.model.NorskIdent
import no.nav.mulighetsrommet.model.Organisasjonsnummer
import no.nav.tiltak.historikk.model.EkspertbistandDeltakelse
import org.intellij.lang.annotations.Language
import java.util.UUID

class EkspertbistandDeltakelseQueries(private val session: Session) {

    fun upsert(deltakelse: EkspertbistandDeltakelse) {
        @Language("PostgreSQL")
        val query = """
            insert into ekspertbistand_deltakelse (
                deltakelse_id,
                norsk_ident,
                organisasjonsnummer,
                start_dato,
                slutt_dato,
                status,
                opprettet_tidspunkt,
                oppdatert_tidspunkt
            ) values (
                :deltakelse_id::uuid,
                :norsk_ident,
                :organisasjonsnummer,
                :start_dato,
                :slutt_dato,
                :status,
                :opprettet_tidspunkt,
                :oppdatert_tidspunkt
            )
            on conflict (deltakelse_id) do update set
                norsk_ident         = excluded.norsk_ident,
                organisasjonsnummer = excluded.organisasjonsnummer,
                start_dato          = excluded.start_dato,
                slutt_dato          = excluded.slutt_dato,
                status              = excluded.status,
                opprettet_tidspunkt = excluded.opprettet_tidspunkt,
                oppdatert_tidspunkt = excluded.oppdatert_tidspunkt
        """.trimIndent()

        val params = mapOf(
            "deltakelse_id" to deltakelse.deltakelseId,
            "norsk_ident" to deltakelse.norskIdent.value,
            "organisasjonsnummer" to deltakelse.organisasjonsnummer.value,
            "start_dato" to deltakelse.startDato,
            "slutt_dato" to deltakelse.sluttDato,
            "status" to deltakelse.status.name,
            "opprettet_tidspunkt" to deltakelse.opprettetTidspunkt,
            "oppdatert_tidspunkt" to deltakelse.oppdatertTidspunkt,
        )

        session.execute(queryOf(query, params))
    }

    fun delete(deltakelseId: UUID) {
        @Language("PostgreSQL")
        val query = """
            delete from ekspertbistand_deltakelse
            where deltakelse_id = ?::uuid
        """.trimIndent()

        session.execute(queryOf(query, deltakelseId))
    }

    fun get(deltakelseId: UUID): EkspertbistandDeltakelse? {
        @Language("PostgreSQL")
        val query = """
            select *
            from ekspertbistand_deltakelse
            where deltakelse_id = ?::uuid
        """.trimIndent()

        return session.single(queryOf(query, deltakelseId)) { it.toEkspertbistandDeltakelse() }
    }

    fun getByNorskIdent(identer: List<NorskIdent>): List<EkspertbistandDeltakelse> {
        @Language("PostgreSQL")
        val query = """
            select *
            from ekspertbistand_deltakelse
            where norsk_ident = any(:identer)
        """.trimIndent()

        val params = mapOf(
            "identer" to session.createArrayOfValue(identer) { it.value },
        )

        return session.list(queryOf(query, params)) { it.toEkspertbistandDeltakelse() }
    }
}

private fun Row.toEkspertbistandDeltakelse(): EkspertbistandDeltakelse {
    return EkspertbistandDeltakelse(
        deltakelseId = uuid("deltakelse_id"),
        norskIdent = NorskIdent(string("norsk_ident")),
        organisasjonsnummer = Organisasjonsnummer(string("organisasjonsnummer")),
        startDato = localDate("start_dato"),
        sluttDato = localDate("slutt_dato"),
        status = EkspertbistandDeltakelse.Status.valueOf(string("status")),
        opprettetTidspunkt = instant("opprettet_tidspunkt"),
        oppdatertTidspunkt = instant("oppdatert_tidspunkt"),
    )
}
