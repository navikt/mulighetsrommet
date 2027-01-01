package no.nav.tiltak.historikk.service

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import no.nav.mulighetsrommet.model.NorskIdent
import no.nav.mulighetsrommet.model.Organisasjonsnummer
import no.nav.mulighetsrommet.model.Tiltakskode
import no.nav.tiltak.historikk.TiltakshistorikkV1Request
import no.nav.tiltak.historikk.TiltakshistorikkV1Response
import no.nav.tiltak.historikk.TiltakshistorikkV2Dto
import no.nav.tiltak.historikk.TiltakshistorikkV2Request
import no.nav.tiltak.historikk.TiltakshistorikkV2Response
import no.nav.tiltak.historikk.db.TiltakshistorikkDatabase
import no.nav.tiltak.historikk.model.ArbeidsgiverAvtale
import no.nav.tiltak.historikk.model.ArrangorDeltakerHistorikkKilde
import no.nav.tiltak.historikk.model.EkspertbistandDeltakelse
import no.nav.tiltak.historikk.model.Tiltakstype
import no.nav.tiltak.historikk.model.Virksomhet
import no.nav.tiltak.historikk.replikering.VirksomhetReplikering
import no.nav.tiltak.historikk.util.Tiltaksnavn
import org.slf4j.LoggerFactory
import java.time.LocalDate

class TiltakshistorikkService(
    private val config: Config,
    private val db: TiltakshistorikkDatabase,
    private val virksomheter: VirksomhetReplikering,
) {
    data class Config(
        val arbeidsgiverTiltakCutoffDatoer: Map<Tiltakskode, LocalDate> = emptyMap(),
        val arrangorTiltakHistorikkKilder: Map<Tiltakskode, ArrangorDeltakerHistorikkKilde> = emptyMap(),
    )

    private val log = LoggerFactory.getLogger(javaClass)
    private val arenaTiltakskoderFraKomet = config.arrangorTiltakHistorikkKilder
        .filterValues { it == ArrangorDeltakerHistorikkKilde.KOMET }
        .keys.mapNotNull { it.arenakode }.toSet()

    suspend fun getTiltakshistorikk(request: TiltakshistorikkV1Request): TiltakshistorikkV1Response {
        return getTiltakshistorikk(TiltakshistorikkV2Request(request.identer)).toV1()
    }

    suspend fun getTiltakshistorikk(request: TiltakshistorikkV2Request): TiltakshistorikkV2Response = coroutineScope {
        val (identer) = request

        val arenaDeltakelser = async { getHistorikkArena(identer) }
        val teamKometDeltakelser = async { getHistorikkTeamKomet(identer) }
        val teamTiltakAvtaler = async { getHistorikkTeamTiltak(identer) }
        val ekspertbistandDeltakelser = async { getHistorikkEkspertbistand(identer) }

        val historikk = listOf(arenaDeltakelser, teamKometDeltakelser, teamTiltakAvtaler, ekspertbistandDeltakelser)
            .flatMap { it.await() }
            .sortedWith(compareBy(nullsLast()) { it.startDato })

        TiltakshistorikkV2Response(historikk)
    }

    private fun getHistorikkTeamKomet(
        identer: List<NorskIdent>,
    ): List<TiltakshistorikkV2Dto.TeamKometDeltakelse> = db.session {
        queries.kometDeltaker.getKometHistorikk(identer).filter { deltakelse ->
            val tiltakskode = Tiltakskode.valueOf(deltakelse.tiltakstype.tiltakskode.name)
            config.arrangorTiltakHistorikkKilder[tiltakskode] != ArrangorDeltakerHistorikkKilde.ARENA
        }
    }

    private fun getHistorikkArena(
        identer: List<NorskIdent>,
    ): List<TiltakshistorikkV2Dto.ArenaDeltakelse> = db.session {
        val deltakelser = queries.arenaDeltaker.getArenaHistorikk(identer)

        deltakelser.filter { deltakelse ->
            if (deltakelse.tiltakstype.tiltakskode in arenaTiltakskoderFraKomet) {
                return@filter false
            }
            val tiltakskode = arenaKodeToTeamTiltakKode(deltakelse.tiltakstype.tiltakskode) ?: return@filter true
            !belongsToTeamTiltak(tiltakskode, config.arbeidsgiverTiltakCutoffDatoer, deltakelse.sluttDato)
        }
    }

    private suspend fun getHistorikkTeamTiltak(
        identer: List<NorskIdent>,
    ): List<TiltakshistorikkV2Dto.TeamTiltakAvtale> {
        val avtaler = db.session {
            queries.arbeidsgiverAvtale.getByNorskIdent(identer)
        }

        return avtaler
            .filter { avtale ->
                belongsToTeamTiltak(avtale.tiltakstype, config.arbeidsgiverTiltakCutoffDatoer, avtale.sluttDato)
            }
            .map { avtale ->
                val tiltakstype = getTiltakstype(avtale.tiltakstype)
                val arbeidsgiver = getArbeidsgiver(avtale.organisasjonsnummer)
                toTiltakshistorikk(avtale, tiltakstype, arbeidsgiver)
            }
    }

    private suspend fun getHistorikkEkspertbistand(
        identer: List<NorskIdent>,
    ): List<TiltakshistorikkV2Dto.EkspertbistandDeltakelse> {
        val deltakelser = db.session {
            queries.ekspertbistandDeltakelse.getByNorskIdent(identer)
        }
        if (deltakelser.isEmpty()) {
            return emptyList()
        }

        val tiltakstype = getTiltakstype(Tiltakskode.EKSPERTBISTAND)
        return deltakelser.map { deltakelse ->
            val arbeidsgiver = getArbeidsgiver(deltakelse.organisasjonsnummer)
            toTiltakshistorikk(deltakelse, tiltakstype, arbeidsgiver)
        }
    }

    private suspend fun getArbeidsgiver(organisasjonsnummer: Organisasjonsnummer): Virksomhet? {
        return virksomheter.getOrSyncVirksomhetIfNotExists(organisasjonsnummer)
            .onLeft { log.warn("Klarte ikke utlede arbeidsgiver for organisasjonsnummer=${organisasjonsnummer.value}") }
            .getOrNull()
    }

    private fun getTiltakstype(tiltakskode: Tiltakskode): Tiltakstype = db.session {
        queries.tiltakstype.getByTiltakskode(tiltakskode)
    }
}

private fun belongsToTeamTiltak(
    tiltakstype: Tiltakskode,
    cutOffDateMap: Map<Tiltakskode, LocalDate>,
    sluttDato: LocalDate?,
): Boolean {
    val cutOffDate = cutOffDateMap[tiltakstype] ?: return false
    return sluttDato == null || sluttDato.isAfter(cutOffDate) || sluttDato == cutOffDate
}

private fun arenaKodeToTeamTiltakKode(arenaKode: String): Tiltakskode? {
    return when (arenaKode) {
        "ARBTREN" -> Tiltakskode.ARBEIDSTRENING
        "MIDLONTIL" -> Tiltakskode.MIDLERTIDIG_LONNSTILSKUDD
        "VARLONTIL" -> Tiltakskode.VARIG_LONNSTILSKUDD
        "MENTOR" -> Tiltakskode.MENTOR
        "INKLUTILS" -> Tiltakskode.INKLUDERINGSTILSKUDD
        "VATIAROR" -> Tiltakskode.VTAO
        else -> null
    }
}

private fun toTiltakshistorikk(avtale: ArbeidsgiverAvtale, tiltakstype: Tiltakstype, arbeidsgiver: Virksomhet?) = TiltakshistorikkV2Dto.TeamTiltakAvtale(
    norskIdent = avtale.norskIdent,
    startDato = avtale.startDato,
    sluttDato = avtale.sluttDato,
    opprettetTidspunkt = avtale.opprettetTidspunkt,
    oppdatertTidspunkt = avtale.oppdatertTidspunkt,
    id = avtale.avtaleId,
    tittel = Tiltaksnavn.hosTitleCaseVirksomhet(tiltakstype.navn, arbeidsgiver?.navn),
    tiltakstype = TiltakshistorikkV2Dto.TeamTiltakAvtale.Tiltakstype(
        tiltakskode = when (avtale.tiltakstype) {
            Tiltakskode.ARBEIDSTRENING -> TiltakshistorikkV2Dto.TeamTiltakAvtale.Tiltakskode.ARBEIDSTRENING
            Tiltakskode.MIDLERTIDIG_LONNSTILSKUDD -> TiltakshistorikkV2Dto.TeamTiltakAvtale.Tiltakskode.MIDLERTIDIG_LONNSTILSKUDD
            Tiltakskode.VARIG_LONNSTILSKUDD -> TiltakshistorikkV2Dto.TeamTiltakAvtale.Tiltakskode.VARIG_LONNSTILSKUDD
            Tiltakskode.MENTOR -> TiltakshistorikkV2Dto.TeamTiltakAvtale.Tiltakskode.MENTOR
            Tiltakskode.INKLUDERINGSTILSKUDD -> TiltakshistorikkV2Dto.TeamTiltakAvtale.Tiltakskode.INKLUDERINGSTILSKUDD
            Tiltakskode.SOMMERJOBB -> TiltakshistorikkV2Dto.TeamTiltakAvtale.Tiltakskode.SOMMERJOBB
            Tiltakskode.VTAO -> TiltakshistorikkV2Dto.TeamTiltakAvtale.Tiltakskode.VTAO
            Tiltakskode.FIREARIG_LONNSTILSKUDD -> TiltakshistorikkV2Dto.TeamTiltakAvtale.Tiltakskode.FIREARIG_LONNSTILSKUDD
            else -> throw IllegalStateException("${avtale.tiltakstype} er ikke støttet for avtale hos arbeidsgiver")
        },
        navn = tiltakstype.navn,
    ),
    status = when (avtale.status) {
        ArbeidsgiverAvtale.Status.ANNULLERT -> TiltakshistorikkV2Dto.TeamTiltakAvtale.Status.ANNULLERT
        ArbeidsgiverAvtale.Status.AVBRUTT -> TiltakshistorikkV2Dto.TeamTiltakAvtale.Status.AVBRUTT
        ArbeidsgiverAvtale.Status.PAABEGYNT -> TiltakshistorikkV2Dto.TeamTiltakAvtale.Status.PAABEGYNT
        ArbeidsgiverAvtale.Status.MANGLER_GODKJENNING -> TiltakshistorikkV2Dto.TeamTiltakAvtale.Status.MANGLER_GODKJENNING
        ArbeidsgiverAvtale.Status.KLAR_FOR_OPPSTART -> TiltakshistorikkV2Dto.TeamTiltakAvtale.Status.KLAR_FOR_OPPSTART
        ArbeidsgiverAvtale.Status.GJENNOMFORES -> TiltakshistorikkV2Dto.TeamTiltakAvtale.Status.GJENNOMFORES
        ArbeidsgiverAvtale.Status.AVSLUTTET -> TiltakshistorikkV2Dto.TeamTiltakAvtale.Status.AVSLUTTET
    },
    stillingsprosent = avtale.stillingsprosent,
    dagerPerUke = avtale.dagerPerUke,
    arbeidsgiver = TiltakshistorikkV2Dto.Virksomhet(avtale.organisasjonsnummer, arbeidsgiver?.navn),
)

private fun toTiltakshistorikk(
    deltakelse: EkspertbistandDeltakelse,
    tiltakstype: Tiltakstype,
    arbeidsgiver: Virksomhet?,
) = TiltakshistorikkV2Dto.EkspertbistandDeltakelse(
    norskIdent = deltakelse.norskIdent,
    startDato = deltakelse.startDato,
    sluttDato = deltakelse.sluttDato,
    opprettetTidspunkt = deltakelse.opprettetTidspunkt,
    oppdatertTidspunkt = deltakelse.oppdatertTidspunkt,
    id = deltakelse.deltakelseId,
    tittel = Tiltaksnavn.hosTitleCaseVirksomhet(tiltakstype.navn, arbeidsgiver?.navn),
    tiltakstype = TiltakshistorikkV2Dto.EkspertbistandDeltakelse.Tiltakstype(
        tiltakskode = TiltakshistorikkV2Dto.EkspertbistandDeltakelse.Tiltakskode.EKSPERTBISTAND,
        navn = tiltakstype.navn,
    ),
    status = when (deltakelse.status) {
        EkspertbistandDeltakelse.Status.KLAR_FOR_OPPSTART -> TiltakshistorikkV2Dto.EkspertbistandDeltakelse.Status.KLAR_FOR_OPPSTART
        EkspertbistandDeltakelse.Status.GJENNOMFORES -> TiltakshistorikkV2Dto.EkspertbistandDeltakelse.Status.GJENNOMFORES
        EkspertbistandDeltakelse.Status.AVSLUTTET -> TiltakshistorikkV2Dto.EkspertbistandDeltakelse.Status.AVSLUTTET
        EkspertbistandDeltakelse.Status.AVBRUTT -> TiltakshistorikkV2Dto.EkspertbistandDeltakelse.Status.AVBRUTT
        EkspertbistandDeltakelse.Status.ANNULLERT -> TiltakshistorikkV2Dto.EkspertbistandDeltakelse.Status.ANNULLERT
    },
    arbeidsgiver = TiltakshistorikkV2Dto.Virksomhet(deltakelse.organisasjonsnummer, arbeidsgiver?.navn),
)
