package no.nav.tiltak.historikk.service

import no.nav.tiltak.historikk.TiltakshistorikkV1Dto
import no.nav.tiltak.historikk.TiltakshistorikkV1Response
import no.nav.tiltak.historikk.TiltakshistorikkV2Dto
import no.nav.tiltak.historikk.TiltakshistorikkV2Response

/**
 * V1 er låst til kildesystemene som fantes da kontrakten ble publisert, så deltakelser fra nyere kildesystemer utelates.
 */
fun TiltakshistorikkV2Response.toV1(): TiltakshistorikkV1Response {
    return TiltakshistorikkV1Response(historikk.mapNotNull { it.toV1() })
}

private fun TiltakshistorikkV2Dto.toV1(): TiltakshistorikkV1Dto? = when (this) {
    is TiltakshistorikkV2Dto.ArenaDeltakelse -> TiltakshistorikkV1Dto.ArenaDeltakelse(
        norskIdent = norskIdent,
        startDato = startDato,
        sluttDato = sluttDato,
        opprettetTidspunkt = opprettetTidspunkt,
        oppdatertTidspunkt = oppdatertTidspunkt,
        id = id,
        tittel = tittel,
        arenaId = arenaId,
        status = status,
        tiltakstype = TiltakshistorikkV1Dto.ArenaDeltakelse.Tiltakstype(
            tiltakskode = tiltakstype.tiltakskode,
            navn = tiltakstype.navn,
        ),
        gjennomforing = gjennomforing.toV1(),
        arrangor = arrangor.toV1(),
        deltidsprosent = deltidsprosent,
        dagerPerUke = dagerPerUke,
    )

    is TiltakshistorikkV2Dto.TeamKometDeltakelse -> TiltakshistorikkV1Dto.TeamKometDeltakelse(
        norskIdent = norskIdent,
        startDato = startDato,
        sluttDato = sluttDato,
        opprettetTidspunkt = opprettetTidspunkt,
        oppdatertTidspunkt = oppdatertTidspunkt,
        id = id,
        tittel = tittel,
        status = TiltakshistorikkV1Dto.TeamKometDeltakelse.Status(
            type = status.type,
            aarsak = status.aarsak,
            opprettetTidspunkt = status.opprettetTidspunkt,
        ),
        tiltakstype = TiltakshistorikkV1Dto.TeamKometDeltakelse.Tiltakstype(
            tiltakskode = TiltakshistorikkV1Dto.TeamKometDeltakelse.Tiltakskode.valueOf(tiltakstype.tiltakskode.name),
            navn = tiltakstype.navn,
        ),
        gjennomforing = gjennomforing.toV1(),
        arrangor = arrangor.toV1(),
        deltidsprosent = deltidsprosent,
        dagerPerUke = dagerPerUke,
    )

    is TiltakshistorikkV2Dto.TeamTiltakAvtale -> TiltakshistorikkV1Dto.TeamTiltakAvtale(
        norskIdent = norskIdent,
        startDato = startDato,
        sluttDato = sluttDato,
        opprettetTidspunkt = opprettetTidspunkt,
        oppdatertTidspunkt = oppdatertTidspunkt,
        id = id,
        tittel = tittel,
        tiltakstype = TiltakshistorikkV1Dto.TeamTiltakAvtale.Tiltakstype(
            tiltakskode = TiltakshistorikkV1Dto.TeamTiltakAvtale.Tiltakskode.valueOf(tiltakstype.tiltakskode.name),
            navn = tiltakstype.navn,
        ),
        status = TiltakshistorikkV1Dto.TeamTiltakAvtale.Status.valueOf(status.name),
        stillingsprosent = stillingsprosent,
        dagerPerUke = dagerPerUke,
        arbeidsgiver = arbeidsgiver.toV1(),
    )

    is TiltakshistorikkV2Dto.EkspertbistandDeltakelse -> null
}

private fun TiltakshistorikkV2Dto.Virksomhet.toV1() = TiltakshistorikkV1Dto.Virksomhet(
    organisasjonsnummer = organisasjonsnummer,
    navn = navn,
)

private fun TiltakshistorikkV2Dto.Arrangor.toV1() = TiltakshistorikkV1Dto.Arrangor(
    hovedenhet = hovedenhet?.toV1(),
    underenhet = underenhet.toV1(),
)

private fun TiltakshistorikkV2Dto.Gjennomforing.toV1() = TiltakshistorikkV1Dto.Gjennomforing(
    id = id,
    navn = navn,
    deltidsprosent = deltidsprosent,
)
