package no.nav.mulighetsrommet.api.tiltakshistorikk

import arrow.core.getOrElse
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import no.nav.mulighetsrommet.api.clients.amtDeltaker.AmtDeltakerClient
import no.nav.mulighetsrommet.api.clients.amtDeltaker.DeltakelseFraKomet
import no.nav.mulighetsrommet.api.clients.amtDeltaker.DeltakelserRequest
import no.nav.mulighetsrommet.api.clients.pdl.GraphqlRequest
import no.nav.mulighetsrommet.api.clients.pdl.HentHistoriskeIdenterPdlQuery
import no.nav.mulighetsrommet.api.clients.pdl.IdentGruppe
import no.nav.mulighetsrommet.api.clients.pdl.PdlError
import no.nav.mulighetsrommet.api.clients.pdl.PdlIdent
import no.nav.mulighetsrommet.api.veilederflate.Deltakelse
import no.nav.mulighetsrommet.api.veilederflate.Deltakelse.TiltaksadministrasjonDeltakelse.InfoMeldingStatus
import no.nav.mulighetsrommet.api.veilederflate.DeltakelsePeriode
import no.nav.mulighetsrommet.api.veilederflate.DeltakelseStatus
import no.nav.mulighetsrommet.api.veilederflate.DeltakelseTilstand
import no.nav.mulighetsrommet.api.veilederflate.DeltakelseTiltakstype
import no.nav.mulighetsrommet.model.ArenaDeltakerStatus
import no.nav.mulighetsrommet.model.DataElement
import no.nav.mulighetsrommet.model.DeltakerStatusType
import no.nav.mulighetsrommet.model.NorskIdent
import no.nav.mulighetsrommet.tokenprovider.AccessType
import no.nav.tiltak.historikk.TiltakshistorikkClient
import no.nav.tiltak.historikk.TiltakshistorikkV2Dto
import org.slf4j.Logger
import org.slf4j.LoggerFactory

class TiltakshistorikkService(
    private val historiskeIdenterQuery: HentHistoriskeIdenterPdlQuery,
    private val amtDeltakerClient: AmtDeltakerClient,
    private val tiltakshistorikkClient: TiltakshistorikkClient,
) {
    val log: Logger = LoggerFactory.getLogger(javaClass)

    suspend fun hentHistorikk(norskIdent: NorskIdent, obo: AccessType.OBO.AzureAd): Deltakelser = coroutineScope {
        val tiltakshistorikk = async { getTiltakshistorikk(norskIdent, obo) }
        val deltakelserFraKomet = async { getDeltakelserKomet(norskIdent, obo) }
        deltakelserFraKomet.await().mergeWith(tiltakshistorikk.await())
    }

    private suspend fun getTiltakshistorikk(
        norskIdent: NorskIdent,
        obo: AccessType.OBO,
    ): Deltakelser = coroutineScope {
        val identer = hentHistoriskeNorskIdent(norskIdent, obo)
        tiltakshistorikkClient.getHistorikk(identer).fold(
            { error ->
                log.warn("Feil oppstå ved henting av tiltakshistorikken: $error")
                Deltakelser(
                    meldinger = setOf(DeltakelserMelding.MANGLER_DELTAKELSER_FRA_TILTAKSHISTORIKKEN),
                    aktive = listOf(),
                    historiske = listOf(),
                )
            },
            { response ->
                val [aktive, historiske] = response.historikk
                    .mapNotNull { toDeltakelse(it) }
                    .partition { erAktiv(it.tilstand) }

                Deltakelser(
                    meldinger = setOf(),
                    aktive = aktive,
                    historiske = historiske,
                )
            },
        )
    }

    /**
     * TODO: Ideelt sett hadde dette endepunktet kun delt `KLADD` deltakelser,
     * slik at vi kunne sydd dem inn i historikken uten å måtte filtere vekk duplikater
     * som returneres både fra dette endepunktet og tiltakshistorikken
     */
    suspend fun getDeltakelserKomet(
        norskIdent: NorskIdent,
        obo: AccessType.OBO.AzureAd,
    ): Deltakelser {
        return amtDeltakerClient.hentDeltakelser(DeltakelserRequest(norskIdent), obo).fold({ error ->
            log.warn("Klarte ikke hente deltakelser fra Komet: $error")
            Deltakelser(
                meldinger = setOf(DeltakelserMelding.MANGLER_SISTE_DELTAKELSER_FRA_TEAM_KOMET),
                aktive = emptyList(),
                historiske = emptyList(),
            )
        }, { response ->
            Deltakelser(
                meldinger = setOf(),
                aktive = response.aktive.map {
                    toDeltakelse(it)
                },
                historiske = response.historikk.map {
                    toDeltakelse(it)
                },
            )
        })
    }

    /**
     * TODO: Vi henter alle komet deltakelser synkront, siden de ikke deler 'KLADD' status via kafka
     * Ideelt sett hadde vi bare mappet disse komet deltakelsene fra tiltakshistorikken
     * Se [TiltakshistorikkService.getDeltakelserKomet]
     */
    private fun toDeltakelse(it: TiltakshistorikkV2Dto): Deltakelse? = when (it) {
        is TiltakshistorikkV2Dto.ArenaDeltakelse -> toDeltakelse(it)
        is TiltakshistorikkV2Dto.TeamKometDeltakelse -> null
        is TiltakshistorikkV2Dto.TeamTiltakAvtale -> toDeltakelse(it)
        is TiltakshistorikkV2Dto.EkspertbistandDeltakelse -> toDeltakelse(it)
    }

    private fun toDeltakelse(deltakelse: TiltakshistorikkV2Dto.ArenaDeltakelse): Deltakelse {
        return Deltakelse.ArenaDeltakelse(
            id = deltakelse.id,
            periode = DeltakelsePeriode(
                startDato = deltakelse.startDato,
                sluttDato = deltakelse.sluttDato,
            ),
            status = DeltakelseStatus(
                type = deltakelse.status.toDataElement(),
                aarsak = null,
            ),
            tittel = deltakelse.tittel,
            tiltakstype = DeltakelseTiltakstype(deltakelse.tiltakstype.navn),
            tilstand = getTilstand(deltakelse.status),
        )
    }

    private fun toDeltakelse(deltakelse: TiltakshistorikkV2Dto.TeamTiltakAvtale): Deltakelse {
        return Deltakelse.TiltakArbeidsgiverDeltakelse(
            id = deltakelse.id,
            periode = DeltakelsePeriode(
                startDato = deltakelse.startDato,
                sluttDato = deltakelse.sluttDato,
            ),
            status = DeltakelseStatus(
                type = getStatusDataElement(deltakelse.status),
                aarsak = null,
            ),
            tittel = deltakelse.tittel,
            tiltakstype = DeltakelseTiltakstype(deltakelse.tiltakstype.navn),
            tilstand = getTilstand(deltakelse.status),
        )
    }

    private fun toDeltakelse(deltakelse: TiltakshistorikkV2Dto.EkspertbistandDeltakelse): Deltakelse {
        return Deltakelse.EkspertbistandDeltakelse(
            id = deltakelse.id,
            periode = DeltakelsePeriode(
                startDato = deltakelse.startDato,
                sluttDato = deltakelse.sluttDato,
            ),
            status = DeltakelseStatus(
                type = getStatusDataElement(deltakelse.status),
                aarsak = null,
            ),
            tittel = deltakelse.tittel,
            tiltakstype = DeltakelseTiltakstype(deltakelse.tiltakstype.navn),
            tilstand = getTilstand(deltakelse.status),
        )
    }

    private fun toDeltakelse(deltakelse: DeltakelseFraKomet): Deltakelse {
        val tilstand = getTilstand(deltakelse.status.type)
        return Deltakelse.TiltaksadministrasjonDeltakelse(
            id = deltakelse.deltakerId,
            periode = DeltakelsePeriode(
                startDato = deltakelse.periode?.startdato,
                sluttDato = deltakelse.periode?.sluttdato,
            ),
            tilstand = tilstand,
            tittel = deltakelse.tittel,
            tiltakstype = DeltakelseTiltakstype(deltakelse.tiltakstype.navn),
            tiltakskode = deltakelse.tiltakstype.tiltakskode,
            status = DeltakelseStatus(
                type = deltakelse.status.type.toDataElement(),
                aarsak = deltakelse.status.aarsak,
            ),
            innsoktDato = deltakelse.innsoktDato,
            sistEndretDato = deltakelse.sistEndretDato,
            gjennomforingId = deltakelse.deltakerlisteId,
            infoMeldingStatus = getInfoMeldingType(deltakelse.status.type),
            oppstartstype = deltakelse.oppstartstype,
        )
    }

    private fun erAktiv(tilstand: DeltakelseTilstand): Boolean = when (tilstand) {
        DeltakelseTilstand.KLADD,
        DeltakelseTilstand.UTKAST,
        DeltakelseTilstand.AKTIV,
        -> true

        DeltakelseTilstand.AVSLUTTET,
        -> false
    }

    private suspend fun hentHistoriskeNorskIdent(
        norskIdent: NorskIdent,
        obo: AccessType.OBO,
    ): List<NorskIdent> {
        val request = GraphqlRequest.HentHistoriskeIdenter(
            ident = PdlIdent(norskIdent.value),
            grupper = listOf(IdentGruppe.FOLKEREGISTERIDENT),
        )
        return historiskeIdenterQuery.hentHistoriskeIdenter(request, obo)
            .map { identer -> identer.map { NorskIdent(it.ident.value) } }
            .getOrElse {
                when (it) {
                    PdlError.Error -> throw Exception("Feil mot pdl!")
                    PdlError.NotFound -> listOf(norskIdent)
                }
            }
    }
}

private fun getInfoMeldingType(status: DeltakerStatusType): InfoMeldingStatus? = when (status) {
    DeltakerStatusType.VENTER_PA_OPPSTART -> InfoMeldingStatus.VENTER_PA_OPPSTART

    DeltakerStatusType.DELTAR -> InfoMeldingStatus.DELTAR

    DeltakerStatusType.UTKAST_TIL_PAMELDING -> InfoMeldingStatus.UTKAST_TIL_PAMELDING

    DeltakerStatusType.KLADD -> InfoMeldingStatus.KLADD

    DeltakerStatusType.SOKT_INN -> InfoMeldingStatus.SOKT_INN

    DeltakerStatusType.VENTELISTE -> InfoMeldingStatus.VENTELISTE

    DeltakerStatusType.VURDERES -> InfoMeldingStatus.VURDERES

    DeltakerStatusType.AVBRUTT,
    DeltakerStatusType.AVBRUTT_UTKAST,
    DeltakerStatusType.FEILREGISTRERT,
    DeltakerStatusType.FULLFORT,
    DeltakerStatusType.HAR_SLUTTET,
    DeltakerStatusType.IKKE_AKTUELL,
    DeltakerStatusType.PABEGYNT_REGISTRERING,
    -> null
}

private fun getTilstand(type: ArenaDeltakerStatus): DeltakelseTilstand = when (type) {
    ArenaDeltakerStatus.AKTUELL,
    ArenaDeltakerStatus.VENTELISTE,
    ArenaDeltakerStatus.TILBUD,
    ArenaDeltakerStatus.GJENNOMFORES,
    ArenaDeltakerStatus.INFORMASJONSMOTE,
    ArenaDeltakerStatus.TAKKET_JA_TIL_TILBUD,
    -> DeltakelseTilstand.AKTIV

    ArenaDeltakerStatus.AVSLAG,
    ArenaDeltakerStatus.DELTAKELSE_AVBRUTT,
    ArenaDeltakerStatus.FEILREGISTRERT,
    ArenaDeltakerStatus.FULLFORT,
    ArenaDeltakerStatus.GJENNOMFORING_AVBRUTT,
    ArenaDeltakerStatus.GJENNOMFORING_AVLYST,
    ArenaDeltakerStatus.IKKE_AKTUELL,
    ArenaDeltakerStatus.IKKE_MOTT,
    ArenaDeltakerStatus.TAKKET_NEI_TIL_TILBUD,
    -> DeltakelseTilstand.AVSLUTTET
}

private fun getTilstand(type: DeltakerStatusType): DeltakelseTilstand = when (type) {
    DeltakerStatusType.KLADD,
    -> DeltakelseTilstand.KLADD

    DeltakerStatusType.UTKAST_TIL_PAMELDING,
    DeltakerStatusType.PABEGYNT_REGISTRERING,
    -> DeltakelseTilstand.UTKAST

    DeltakerStatusType.VENTER_PA_OPPSTART,
    DeltakerStatusType.DELTAR,
    DeltakerStatusType.VURDERES,
    DeltakerStatusType.VENTELISTE,
    DeltakerStatusType.SOKT_INN,
    -> DeltakelseTilstand.AKTIV

    DeltakerStatusType.AVBRUTT,
    DeltakerStatusType.AVBRUTT_UTKAST,
    DeltakerStatusType.FEILREGISTRERT,
    DeltakerStatusType.FULLFORT,
    DeltakerStatusType.HAR_SLUTTET,
    DeltakerStatusType.IKKE_AKTUELL,
    -> DeltakelseTilstand.AVSLUTTET
}

private fun getTilstand(status: TiltakshistorikkV2Dto.TeamTiltakAvtale.Status): DeltakelseTilstand = when (status) {
    TiltakshistorikkV2Dto.TeamTiltakAvtale.Status.PAABEGYNT,
    -> DeltakelseTilstand.KLADD

    TiltakshistorikkV2Dto.TeamTiltakAvtale.Status.MANGLER_GODKJENNING,
    -> DeltakelseTilstand.UTKAST

    TiltakshistorikkV2Dto.TeamTiltakAvtale.Status.KLAR_FOR_OPPSTART,
    TiltakshistorikkV2Dto.TeamTiltakAvtale.Status.GJENNOMFORES,
    -> DeltakelseTilstand.AKTIV

    TiltakshistorikkV2Dto.TeamTiltakAvtale.Status.AVSLUTTET,
    TiltakshistorikkV2Dto.TeamTiltakAvtale.Status.AVBRUTT,
    TiltakshistorikkV2Dto.TeamTiltakAvtale.Status.ANNULLERT,
    -> DeltakelseTilstand.AVSLUTTET
}

private fun getStatusDataElement(status: TiltakshistorikkV2Dto.TeamTiltakAvtale.Status): DataElement.Status = when (status) {
    TiltakshistorikkV2Dto.TeamTiltakAvtale.Status.PAABEGYNT,
    -> DataElement.Status("Påbegynt", DataElement.Status.Variant.WARNING)

    TiltakshistorikkV2Dto.TeamTiltakAvtale.Status.MANGLER_GODKJENNING,
    -> DataElement.Status("Mangler godkjenning", DataElement.Status.Variant.INFO)

    TiltakshistorikkV2Dto.TeamTiltakAvtale.Status.KLAR_FOR_OPPSTART,
    -> DataElement.Status("Klar for oppstart", DataElement.Status.Variant.INFO)

    TiltakshistorikkV2Dto.TeamTiltakAvtale.Status.GJENNOMFORES,
    -> DataElement.Status("Gjennomføres", DataElement.Status.Variant.BLANK)

    TiltakshistorikkV2Dto.TeamTiltakAvtale.Status.AVSLUTTET,
    -> DataElement.Status("Avsluttet", DataElement.Status.Variant.ALT_1)

    TiltakshistorikkV2Dto.TeamTiltakAvtale.Status.AVBRUTT,
    -> DataElement.Status("Avbrutt", DataElement.Status.Variant.NEUTRAL)

    TiltakshistorikkV2Dto.TeamTiltakAvtale.Status.ANNULLERT,
    -> DataElement.Status("Annullert", DataElement.Status.Variant.NEUTRAL)
}

private fun getTilstand(status: TiltakshistorikkV2Dto.EkspertbistandDeltakelse.Status): DeltakelseTilstand = when (status) {
    TiltakshistorikkV2Dto.EkspertbistandDeltakelse.Status.KLAR_FOR_OPPSTART,
    TiltakshistorikkV2Dto.EkspertbistandDeltakelse.Status.GJENNOMFORES,
    -> DeltakelseTilstand.AKTIV

    TiltakshistorikkV2Dto.EkspertbistandDeltakelse.Status.AVSLUTTET,
    TiltakshistorikkV2Dto.EkspertbistandDeltakelse.Status.AVBRUTT,
    TiltakshistorikkV2Dto.EkspertbistandDeltakelse.Status.ANNULLERT,
    -> DeltakelseTilstand.AVSLUTTET
}

private fun getStatusDataElement(status: TiltakshistorikkV2Dto.EkspertbistandDeltakelse.Status): DataElement.Status = when (status) {
    TiltakshistorikkV2Dto.EkspertbistandDeltakelse.Status.KLAR_FOR_OPPSTART,
    -> DataElement.Status("Klar for oppstart", DataElement.Status.Variant.INFO)

    TiltakshistorikkV2Dto.EkspertbistandDeltakelse.Status.GJENNOMFORES,
    -> DataElement.Status("Gjennomføres", DataElement.Status.Variant.BLANK)

    TiltakshistorikkV2Dto.EkspertbistandDeltakelse.Status.AVSLUTTET,
    -> DataElement.Status("Avsluttet", DataElement.Status.Variant.ALT_1)

    TiltakshistorikkV2Dto.EkspertbistandDeltakelse.Status.AVBRUTT,
    -> DataElement.Status("Avbrutt", DataElement.Status.Variant.NEUTRAL)

    TiltakshistorikkV2Dto.EkspertbistandDeltakelse.Status.ANNULLERT,
    -> DataElement.Status("Annullert", DataElement.Status.Variant.NEUTRAL)
}

enum class DeltakelserMelding {
    MANGLER_SISTE_DELTAKELSER_FRA_TEAM_KOMET,
    MANGLER_DELTAKELSER_FRA_TILTAKSHISTORIKKEN,
}

data class Deltakelser(
    val meldinger: Set<DeltakelserMelding>,
    val aktive: List<Deltakelse>,
    val historiske: List<Deltakelse>,
) {
    /**
     * Kombinerer deltakelser. Ved konflikter på id så kastes deltakelse fra [other].
     */
    fun mergeWith(other: Deltakelser) = Deltakelser(
        meldinger = meldinger + other.meldinger,
        aktive = (aktive + other.aktive).distinctBy { it.id }.sortedWith(deltakelseComparator),
        historiske = (historiske + other.historiske).distinctBy { it.id }.sortedWith(deltakelseComparator),
    )

    fun filter(predicate: (deltakelse: Deltakelse) -> Boolean): Deltakelser {
        return Deltakelser(
            meldinger = meldinger,
            aktive = aktive.filter(predicate),
            historiske = historiske.filter(predicate),
        )
    }
}

/**
 * Sorterer deltakelser basert på nyeste startdato først
 */
private val deltakelseComparator: Comparator<Deltakelse> = Comparator { a, b ->
    val startDatoA = a.periode.startDato
    val startDatoB = b.periode.startDato

    when {
        startDatoA == null && startDatoB == null -> 0
        startDatoA == null -> -1
        startDatoB == null -> 1
        else -> startDatoB.compareTo(startDatoA)
    }
}
