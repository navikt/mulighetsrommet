package no.nav.mulighetsrommet.api.persistence.navenhet

import kotliquery.Session
import kotliquery.queryOf
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhet
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhetEgenskap
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhetRepository
import no.nav.mulighetsrommet.database.createTextArray
import no.nav.mulighetsrommet.model.NavEnhetNummer

class NavEnhetQueries(private val session: Session) : NavEnhetRepository {
    fun save(enhet: NavEnhet) {
        session.execute(
            queryOf(
                """
                insert into nav_enhet_kodeverk (enhetsnummer, overordnet_enhet, navn, egenskaper)
                values (:enhetsnummer, :overordnet_enhet, :navn, :egenskaper::text[])
                on conflict (enhetsnummer) do update set overordnet_enhet = excluded.overordnet_enhet,
                    navn = excluded.navn, egenskaper = excluded.egenskaper
                """.trimIndent(),
                mapOf(
                    "enhetsnummer" to enhet.enhetsnummer.value,
                    "overordnet_enhet" to enhet.overordnetEnhet?.value,
                    "navn" to enhet.navn,
                    "egenskaper" to session.createTextArray(enhet.egenskaper.map { it.name }.sorted()),
                ),
            ),
        )
    }

    override fun getAll(): List<NavEnhet> = getAll(inkluderUtilgjengelige = false)

    fun getAllInkludertUtilgjengelige(): List<NavEnhet> = getAll(inkluderUtilgjengelige = true)

    private fun getAll(inkluderUtilgjengelige: Boolean): List<NavEnhet> = session.list(
        queryOf(
            """
            select k.enhetsnummer, k.overordnet_enhet, k.egenskaper, k.navn, false as utilgjengelig
            from nav_enhet_kodeverk k
            union all
            select n.enhetsnummer, n.overordnet_enhet, '{}'::text[], n.navn, true as utilgjengelig
            from nav_enhet n
            where :inkluder_utilgjengelige and not exists (
                select 1 from nav_enhet_kodeverk k where k.enhetsnummer = n.enhetsnummer
            )
            order by navn, enhetsnummer
            """.trimIndent(),
            mapOf("inkluder_utilgjengelige" to inkluderUtilgjengelige),
        ),
    ) { row ->
        NavEnhet(
            enhetsnummer = NavEnhetNummer(row.string("enhetsnummer")),
            navn = row.string("navn"),
            overordnetEnhet = row.stringOrNull("overordnet_enhet")?.let(::NavEnhetNummer),
            egenskaper = row.array<String>("egenskaper").map { NavEnhetEgenskap.valueOf(it) }.toSet(),
            utilgjengelig = row.boolean("utilgjengelig"),
        )
    }

    fun getManglendeNorgEnheter(): List<NavEnhetNummer> = session.list(
        queryOf(
            """
            select k.enhetsnummer from nav_enhet_kodeverk k
            left join nav_enhet n on n.enhetsnummer = k.enhetsnummer
            where k.enhetsnummer <> ? and n.enhetsnummer is null
            order by k.enhetsnummer
            """.trimIndent(),
            NavEnhet.INTERN_GRUPPE.value,
        ),
    ) { NavEnhetNummer(it.string("enhetsnummer")) }

    fun harInternNummerKollisjon(): Boolean = session.single(
        queryOf("select exists(select 1 from nav_enhet where enhetsnummer = ?) as kollisjon", NavEnhet.INTERN_GRUPPE.value),
    ) { it.boolean("kollisjon") } == true
}
