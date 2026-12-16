package no.nav.mulighetsrommet.api.persistence.navenhet

import kotliquery.Session
import kotliquery.queryOf
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhet
import no.nav.mulighetsrommet.api.domain.navenhet.NorgEnhet
import no.nav.mulighetsrommet.api.domain.navenhet.NorgEnhetRepository
import org.intellij.lang.annotations.Language

// Norg-replikaen heter fortsatt nav_enhet i databasen frem til neste PR.
class NorgEnhetQueries(private val session: Session) : NorgEnhetRepository {

    override fun save(navEnhet: NorgEnhet) {
        check(navEnhet.enhetsnummer != NavEnhet.INTERN_GRUPPE) { "Norg-enhet kolliderer med reservert internt gruppenummer" }
        @Language("PostgreSQL")
        val query = """
            insert into nav_enhet(navn, enhetsnummer, status, type, overordnet_enhet)
            values (:navn, :enhetsnummer, :status, :type, :overordnet_enhet)
            on conflict (enhetsnummer)
                do update set   navn            = excluded.navn,
                                enhetsnummer    = excluded.enhetsnummer,
                                status          = excluded.status,
                                type            = excluded.type,
                                overordnet_enhet = excluded.overordnet_enhet
        """.trimIndent()

        val params = mapOf(
            "navn" to navEnhet.navn,
            "enhetsnummer" to navEnhet.enhetsnummer.value,
            "status" to navEnhet.status.name,
            "type" to navEnhet.type.name,
            "overordnet_enhet" to navEnhet.overordnetEnhet?.value,
        )

        session.execute(queryOf(query, params))
    }
}
