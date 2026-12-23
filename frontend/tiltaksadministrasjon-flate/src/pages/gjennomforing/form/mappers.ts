import {
  AvtaleDto,
  Faneinnhold,
  GjennomforingDetaljerRequest,
  GjennomforingRequest,
  GjennomforingVeilederinfoRequest,
} from "@tiltaksadministrasjon/api-client";
import { medNorskprove } from "@/pages/avtaler/form/mappers";
import {
  GjennomforingDetaljerOutputValues,
  GjennomforingFormValues,
  GjennomforingVeilederinfoOutputValues,
} from "@/pages/gjennomforing/form/validation";

export function toCreateGjennomforingRequest(
  id: string,
  data: GjennomforingFormValues,
  avtale: AvtaleDto,
): GjennomforingRequest {
  return {
    id,
    avtaleId: avtale.id,
    detaljer: toGjennomforingDetaljerRequest(data),
    veilederinformasjon: toGjennomforingVeilederinfoRequest(data),
  };
}

export function toGjennomforingDetaljerRequest(
  data: GjennomforingDetaljerOutputValues,
): GjennomforingDetaljerRequest {
  return {
    navn: data.navn,
    startDato: data.startDato,
    sluttDato: data.sluttDato || null,
    antallPlasser: data.antallPlasser,
    arrangorId: data.arrangorId,
    ansvarligEnhet: data.ansvarligEnhet || null,
    arrangorKontaktpersoner: data.arrangorKontaktpersoner,
    administratorer: data.administratorer,
    oppstart: data.oppstart,
    pameldingType: data.pameldingType,
    oppmoteSted: data.oppmoteSted || null,
    deltidsprosent: data.deltidsprosent,
    tilgjengeligForArrangorDato: data.tilgjengeligForArrangorDato || null,
    opplaring: medNorskprove(data.opplaring),
    prismodellId: data.prismodellId || null,
  };
}

export function toGjennomforingVeilederinfoRequest(
  data: GjennomforingVeilederinfoOutputValues,
): GjennomforingVeilederinfoRequest {
  return {
    navRegioner: data.veilederinformasjon.navRegioner,
    navKontorer: data.veilederinformasjon.navKontorer,
    navAndreEnheter: data.veilederinformasjon.navAndreEnheter,
    beskrivelse: data.veilederinformasjon.beskrivelse ?? null,
    faneinnhold: (data.veilederinformasjon.faneinnhold as Faneinnhold | null) ?? null,
    kontaktpersoner: data.veilederinformasjon.kontaktpersoner
      .filter((k) => k.navIdent !== "")
      .map((k) => ({ navIdent: k.navIdent, beskrivelse: k.beskrivelse || null })),
  };
}
