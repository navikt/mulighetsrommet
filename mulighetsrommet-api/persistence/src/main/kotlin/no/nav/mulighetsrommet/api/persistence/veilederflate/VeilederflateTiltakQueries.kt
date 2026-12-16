package no.nav.mulighetsrommet.api.persistence.veilederflate

import kotlinx.serialization.json.Json
import kotliquery.Row
import kotliquery.Session
import kotliquery.queryOf
import no.nav.mulighetsrommet.api.clients.norg2.Norg2Type
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhetDto
import no.nav.mulighetsrommet.api.veilederflate.EstimertVentetid
import no.nav.mulighetsrommet.api.veilederflate.VeilederflateArrangor
import no.nav.mulighetsrommet.api.veilederflate.VeilederflateArrangorKontaktperson
import no.nav.mulighetsrommet.api.veilederflate.VeilederflateKontaktinfo
import no.nav.mulighetsrommet.api.veilederflate.VeilederflateKontaktinfoTiltaksansvarlig
import no.nav.mulighetsrommet.api.veilederflate.VeilederflateNavEnhet
import no.nav.mulighetsrommet.api.veilederflate.VeilederflateTiltakBeskrivelse
import no.nav.mulighetsrommet.api.veilederflate.VeilederflateTiltakDbo
import no.nav.mulighetsrommet.api.veilederflate.VeilederflateTiltakGruppeStatus
import no.nav.mulighetsrommet.api.veilederflate.VeilederflateTiltakQueryHandler
import no.nav.mulighetsrommet.database.createArrayOfValue
import no.nav.mulighetsrommet.database.createTextArray
import no.nav.mulighetsrommet.database.utils.toFTSPrefixQuery
import no.nav.mulighetsrommet.model.GjennomforingOppstartstype
import no.nav.mulighetsrommet.model.GjennomforingStatusType
import no.nav.mulighetsrommet.model.Innsatsgruppe
import no.nav.mulighetsrommet.model.NavEnhetNummer
import no.nav.mulighetsrommet.model.Personopplysning
import no.nav.mulighetsrommet.model.Tiltakskode
import org.intellij.lang.annotations.Language
import java.util.UUID

class VeilederflateTiltakQueries(private val session: Session) : VeilederflateTiltakQueryHandler {

    override fun get(id: UUID): VeilederflateTiltakDbo? {
        @Language("PostgreSQL")
        val query = """
            select *
            from view_veilederflate_tiltak
            where id = ?::uuid
        """.trimIndent()

        return session.single(queryOf(query, id)) { it.toTiltaksgjennomforing() }
    }

    override fun getAll(
        innsatsgruppe: Innsatsgruppe,
        brukersEnheter: List<NavEnhetNummer>,
        search: String?,
        apentForPamelding: Boolean?,
        tiltakskoder: List<Tiltakskode>?,
        erSykmeldtMedArbeidsgiver: Boolean,
    ): List<VeilederflateTiltakDbo> = with(session) {
        val parameters = mapOf(
            "innsatsgruppe" to innsatsgruppe.name,
            "brukers_enheter" to createArrayOfValue(brukersEnheter) { it.value },
            "search" to search?.toFTSPrefixQuery(),
            "apent_for_pamelding" to apentForPamelding,
            "tiltakskoder" to tiltakskoder?.let { createTextArray(it) },
            "er_sykmeldt_med_arbeidsgiver" to erSykmeldtMedArbeidsgiver,
        )

        @Language("PostgreSQL")
        val query = """
            select *
            from view_veilederflate_tiltak
            where publisert
              and (
                (:innsatsgruppe::innsatsgruppe = any(tiltakstype_innsatsgrupper))
                or (
                    :er_sykmeldt_med_arbeidsgiver = true
                    and tiltakstype_tiltakskode = 'ARBEIDSRETTET_REHABILITERING'
                    and :innsatsgruppe::innsatsgruppe = 'TRENGER_VEILEDNING'
                   )
              )
              and exists(select true
                          from jsonb_array_elements(nav_enheter_json) as VeilederflateNavEnheter
                          where VeilederflateNavEnheter ->> 'enhetsnummer' = any(:brukers_enheter)
                          )
              and (:search::text is null or fts @@ to_tsquery('norwegian', :search))
              and (:tiltakskoder::text[] is null or tiltakstype_tiltakskode = any(:tiltakskoder))
              and (:apent_for_pamelding::boolean is null or apent_for_pamelding = :apent_for_pamelding)
        """.trimIndent()

        return list(queryOf(query, parameters)) { it.toTiltaksgjennomforing() }
    }

    override fun getAllTiltakBeskrivelse(
        brukersEnheter: List<NavEnhetNummer>,
        tiltakskoder: List<Tiltakskode>?,
    ): List<VeilederflateTiltakBeskrivelse> = with(session) {
        val parameters = mapOf(
            "brukers_enheter" to createArrayOfValue(brukersEnheter) { it.value },
            "tiltakskoder" to tiltakskoder?.let { createTextArray(it) },
        )

        @Language("PostgreSQL")
        val query = """
        select *
        from view_tiltak_beskrivelse
        where publisert
            and (:tiltakskoder::text[] is null or tiltakstype_tiltakskode = any(:tiltakskoder))
            and exists(select true
            from jsonb_array_elements(nav_enheter_json) as doc_enhet
                where doc_enhet ->> 'enhetsnummer' = any(:brukers_enheter)
                   or (jsonb_array_length(nav_enheter_json) = 1
                       and doc_enhet ->> 'enhetsnummer' in (
                           select overordnet_enhet from nav_enhet_kodeverk
                           where enhetsnummer = any(:brukers_enheter)
                             and overordnet_enhet is not null
                       )))
        """.trimIndent()

        return list(queryOf(query, parameters)) { toVeilederflateTiltakBeskrivelse(it) }
    }

    override fun getTiltakBeskrivelse(id: UUID): VeilederflateTiltakBeskrivelse? = with(session) {
        @Language("PostgreSQL")
        val query = """
            select * from view_tiltak_beskrivelse
            where id = ?::uuid or sanity_id = ?::uuid
        """.trimIndent()

        return single(queryOf(query, id, id)) { toVeilederflateTiltakBeskrivelse(it) }
    }
}

private fun Row.toTiltaksgjennomforing(): VeilederflateTiltakDbo {
    val navEnheter = stringOrNull("nav_enheter_json")
        ?.let { Json.decodeFromString<List<VeilederflateNavEnhet>>(it) }
        ?: emptyList()
    val fylker = navEnheter.filter { it.type == Norg2Type.FYLKE }.map { it.enhetsnummer }
    val enheter = navEnheter.filter { it.type != Norg2Type.FYLKE }.map { it.enhetsnummer }
    val personopplysningerSomKanBehandles = stringOrNull("personopplysninger_json")
        ?.let { Json.decodeFromString<List<Personopplysning>>(it) }
        ?: emptyList()
    val tiltaksansvarlige = stringOrNull("nav_kontaktpersoner_json")
        ?.let { Json.decodeFromString<List<VeilederflateKontaktinfoTiltaksansvarlig>>(it) }
        ?: emptyList()
    val arrangorKontaktpersoner = stringOrNull("arrangor_kontaktpersoner_json")
        ?.let { Json.decodeFromString<List<VeilederflateArrangorKontaktperson>>(it) }
        ?: emptyList()
    val stengt = stringOrNull("stengt_perioder_json")
        ?.let { Json.decodeFromString<List<VeilederflateTiltakDbo.StengtPeriode>>(it) }
        ?: emptyList()

    val status = GjennomforingStatusType.valueOf(string("status"))

    return VeilederflateTiltakDbo(
        id = uuid("id"),
        tiltakskode = Tiltakskode.valueOf(string("tiltakstype_tiltakskode")),
        navn = string("navn"),
        apentForPamelding = boolean("apent_for_pamelding"),
        tiltaksnummer = stringOrNull("arena_tiltaksnummer"),
        oppstart = GjennomforingOppstartstype.valueOf(string("oppstart")),
        oppstartsdato = localDate("start_dato"),
        sluttdato = localDateOrNull("slutt_dato"),
        kontaktinfo = VeilederflateKontaktinfo(
            tiltaksansvarlige = tiltaksansvarlige,
        ),
        arrangor = VeilederflateArrangor(
            organisasjonsnummer = string("arrangor_organisasjonsnummer"),
            selskapsnavn = stringOrNull("arrangor_navn"),
            kontaktpersoner = arrangorKontaktpersoner,
        ),
        fylker = fylker,
        enheter = enheter,
        beskrivelse = stringOrNull("beskrivelse"),
        faneinnhold = stringOrNull("faneinnhold")?.let { Json.decodeFromString(it) },
        estimertVentetid = intOrNull("estimert_ventetid_verdi")?.let {
            EstimertVentetid(
                verdi = int("estimert_ventetid_verdi"),
                enhet = string("estimert_ventetid_enhet"),
            )
        },
        personvernBekreftet = boolean("personvern_bekreftet"),
        personopplysningerSomKanBehandles = personopplysningerSomKanBehandles,
        oppmoteSted = stringOrNull("oppmote_sted"),
        status = VeilederflateTiltakGruppeStatus(
            type = status,
            beskrivelse = status.beskrivelse,
        ),
        lopenummer = string("lopenummer"),
        stengt = stengt,
    )
}

private fun toVeilederflateTiltakBeskrivelse(row: Row): VeilederflateTiltakBeskrivelse {
    val arrangorId = row.uuidOrNull("arrangor_id")

    val navEnheter = row.stringOrNull("nav_enheter_json")
        ?.let { json ->
            Json.decodeFromString<List<NavEnhetDto>>(json).map {
                VeilederflateTiltakBeskrivelse.NavEnhet(
                    enhetsnummer = it.enhetsnummer,
                    navn = it.navn,
                    overordnetEnhet = it.overordnetEnhet,
                    egenskaper = it.egenskaper,
                )
            }
        }
        ?: emptyList()

    return VeilederflateTiltakBeskrivelse(
        id = row.uuid("id"),
        sanityId = row.uuidOrNull("sanity_id"),
        navn = row.string("navn"),
        beskrivelse = row.stringOrNull("beskrivelse"),
        faneinnhold = row.stringOrNull("faneinnhold")?.let { Json.decodeFromString(it) },
        tiltaksnummer = row.stringOrNull("tiltaksnummer"),
        tiltakskode = Tiltakskode.valueOf(row.string("tiltakstype_tiltakskode")),
        stedForGjennomforing = row.stringOrNull("sted_for_gjennomforing"),
        navEnheter = navEnheter,
        kontaktpersoner = row.stringOrNull("kontaktpersoner_json")
            ?.let { Json.decodeFromString<List<VeilederflateTiltakBeskrivelse.Kontaktperson>>(it) }
            ?: emptyList(),
        arrangor = arrangorId?.let {
            VeilederflateTiltakBeskrivelse.Arrangor(
                id = it,
                navn = row.string("arrangor_navn"),
                organisasjonsnummer = row.string("arrangor_organisasjonsnummer"),
            )
        },
        arrangorKontaktpersoner = row.stringOrNull("arrangor_kontaktpersoner_json")
            ?.let { Json.decodeFromString<List<VeilederflateTiltakBeskrivelse.ArrangorKontaktperson>>(it) }
            ?: emptyList(),
    )
}
