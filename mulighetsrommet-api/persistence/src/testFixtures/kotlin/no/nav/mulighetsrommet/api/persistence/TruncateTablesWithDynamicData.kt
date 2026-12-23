package no.nav.mulighetsrommet.api.persistence

import kotliquery.Session
import kotliquery.queryOf
import no.nav.mulighetsrommet.database.createTextArray

/**
 * Sletter innholdet i alle standard databasetabell som _ikke_ inneholder hardkodet applikasjonsdata.
 * Tabeller som beholdes av denne rutinen inkluderer
 *   - Databasemigrasjoner (alle tester går mot samme database)
 *   - Kodeverk som eies av applikasjonen og er definert som repeterbare migrasjoner
 *   - Enum-tabeller
 */
fun truncateTablesWithDynamicData(session: Session) {
    val excludedTables = setOf(
        "flyway_schema_history",
        "arrangor_type",
        "opplaring_kategorisering_bransje",
        "opplaring_kategorisering_kurstype",
        "opplaring_forerkort",
        "opplaring_innhold_element",
        "deltaker_registrering_innholdselement",
        "personopplysning",
        "kostnadssted",
        "endringshistorikk_type",
        "nav_ansatt_rolle_type",
        "utbetaling_blokkering_type",
        "utbetaling_status_type",
        "utbetaling_linje_status_type",
        "gjennomforing_status_type",
        "prismodell_type",
        "tilsagn_type",
        "tilsagn_status_type",
        "tilsagn_beregning_type",
        "vedtak_resultat",
        "tilskudd_opplaering",
        "tilskudd_behandling_status",
        "tilskudd_behandling_type",
        "totrinnskontroll_type",
        "totrinnskontroll_status_type",
        "bruker_utbetaling_type",
    )

    val query = """
        select string_agg(format('%I.%I', table_schema, table_name), ', ') as tables
        from information_schema.tables
        where table_schema = 'public' and table_type = 'BASE TABLE'
          and table_name <> all(?)
    """.trimIndent()
    val tables = session.single(queryOf(query, session.createTextArray(excludedTables))) {
        it.stringOrNull("tables")
    } ?: return

    session.execute(queryOf("truncate table $tables restart identity cascade"))
}
