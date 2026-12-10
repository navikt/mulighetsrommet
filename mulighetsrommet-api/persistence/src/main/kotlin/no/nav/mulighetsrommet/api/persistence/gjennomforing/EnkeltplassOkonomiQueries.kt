package no.nav.mulighetsrommet.api.persistence.gjennomforing

import kotliquery.Row
import kotliquery.Session
import kotliquery.queryOf
import org.intellij.lang.annotations.Language
import java.util.UUID

data class EnkeltplassOkonomiDbo(
    val gjennomforingId: UUID,
    val totrinnskontrollId: UUID,
    val prisendringTotrinnskontrollId: UUID?,
    val prisendringPrismodellId: UUID?,
)

class EnkeltplassOkonomiQueries(private val session: Session) {
    fun upsert(dbo: EnkeltplassOkonomiDbo) {
        @Language("PostgreSQL")
        val query = """
            insert into enkeltplass_okonomi (
                gjennomforing_id,
                totrinnskontroll_id,
                prisendring_totrinnskontroll_id,
                prisendring_prismodell_id
            ) values (
                :gjennomforing_id::uuid,
                :totrinnskontroll_id::uuid,
                :prisendring_totrinnskontroll_id::uuid,
                :prisendring_prismodell_id::uuid
            )
            on conflict (gjennomforing_id) do update set
                totrinnskontroll_id = excluded.totrinnskontroll_id,
                prisendring_totrinnskontroll_id = excluded.prisendring_totrinnskontroll_id,
                prisendring_prismodell_id = excluded.prisendring_prismodell_id
        """.trimIndent()

        val params = mapOf(
            "gjennomforing_id" to dbo.gjennomforingId,
            "totrinnskontroll_id" to dbo.totrinnskontrollId,
            "prisendring_totrinnskontroll_id" to dbo.prisendringTotrinnskontrollId,
            "prisendring_prismodell_id" to dbo.prisendringPrismodellId,
        )
        session.execute(queryOf(query, params))
    }

    fun get(gjennomforingId: UUID): EnkeltplassOkonomiDbo? {
        @Language("PostgreSQL")
        val query = """
            select gjennomforing_id, totrinnskontroll_id, prisendring_totrinnskontroll_id, prisendring_prismodell_id
            from enkeltplass_okonomi
            where gjennomforing_id = ?::uuid
        """.trimIndent()

        return session.single(queryOf(query, gjennomforingId)) { it.toEnkeltplassOkonomiDbo() }
    }

    private fun Row.toEnkeltplassOkonomiDbo() = EnkeltplassOkonomiDbo(
        gjennomforingId = uuid("gjennomforing_id"),
        totrinnskontrollId = uuid("totrinnskontroll_id"),
        prisendringTotrinnskontrollId = uuidOrNull("prisendring_totrinnskontroll_id"),
        prisendringPrismodellId = uuidOrNull("prisendring_prismodell_id"),
    )
}
