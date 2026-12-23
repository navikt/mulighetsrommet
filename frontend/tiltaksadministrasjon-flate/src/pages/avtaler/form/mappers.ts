import {
  AvtaleDetaljerOutputValues,
  AvtaleFormValues,
  PersonopplysningerOutputValues,
  PrismodellValues,
  VeilederinfoOutputValues,
} from "@/pages/avtaler/form/validation";
import {
  DetaljerRequest,
  KurstypeKode,
  OpplaringKategoriseringDetaljer,
  OpplaringKategoriseringRequest,
  OpprettAvtaleRequest,
  PersonvernRequest,
  PrismodellRequest,
  VeilederinfoRequest,
} from "@tiltaksadministrasjon/api-client";
import { v4 } from "uuid";

export function toOpprettAvtaleRequest(id: string, data: AvtaleFormValues): OpprettAvtaleRequest {
  return {
    id,
    detaljer: toDetaljerRequest(data),
    veilederinformasjon: toVeilederinfoRequest(data),
    personvern: toPersonvernRequest(data),
    prismodeller: toPrismodellRequest(data),
  };
}

export function toPrismodellRequest(data: PrismodellValues): PrismodellRequest[] {
  return data.prismodeller.map((prismodell) => ({
    ...prismodell,
    prisbetingelser: prismodell.prisbetingelser || null,
    id: prismodell.id ?? v4(),
    satser: prismodell.satser ?? [],
  }));
}

export function toPersonvernRequest(data: PersonopplysningerOutputValues): PersonvernRequest {
  return {
    ...data.personvern,
    annetBeskrivelse: data.personvern.annetBeskrivelse ?? null,
  };
}

export function toDetaljerRequest(data: AvtaleDetaljerOutputValues): DetaljerRequest {
  const detaljer = data.detaljer;
  return {
    ...detaljer,
    sakarkivNummer: detaljer.sakarkivNummer || null,
    sluttDato: detaljer.sluttDato || null,
    arrangor: detaljer.arrangor?.hovedenhet ? { ...detaljer.arrangor } : null,
    opplaring: medNorskprove(detaljer.opplaring),
    opsjonsmodell: {
      type: detaljer.opsjonsmodell.type,
      opsjonMaksVarighet: detaljer.opsjonsmodell.opsjonMaksVarighet || null,
      customOpsjonsmodellNavn: detaljer.opsjonsmodell.customOpsjonsmodellNavn || null,
    },
  };
}

export function toVeilederinfoRequest(data: VeilederinfoOutputValues): VeilederinfoRequest {
  const veilederinformasjon = data.veilederinformasjon;
  return {
    beskrivelse: veilederinformasjon.beskrivelse,
    faneinnhold: veilederinformasjon.faneinnhold
      ? {
          forHvemInfoboks: veilederinformasjon.faneinnhold.forHvemInfoboks || null,
          forHvem: veilederinformasjon.faneinnhold.forHvem || null,
          detaljerOgInnholdInfoboks:
            veilederinformasjon.faneinnhold.detaljerOgInnholdInfoboks || null,
          detaljerOgInnhold: veilederinformasjon.faneinnhold.detaljerOgInnhold || null,
          pameldingOgVarighetInfoboks:
            veilederinformasjon.faneinnhold.pameldingOgVarighetInfoboks || null,
          pameldingOgVarighet: veilederinformasjon.faneinnhold.pameldingOgVarighet || null,
          kontaktinfo: veilederinformasjon.faneinnhold.kontaktinfo || null,
          kontaktinfoInfoboks: veilederinformasjon.faneinnhold.kontaktinfoInfoboks || null,
          lenker: veilederinformasjon.faneinnhold.lenker || null,
          oppskrift: veilederinformasjon.faneinnhold.oppskrift || null,
          delMedBruker: veilederinformasjon.faneinnhold.delMedBruker || null,
        }
      : null,
    navEnheter: veilederinformasjon.navRegioner
      .concat(veilederinformasjon.navKontorer)
      .concat(veilederinformasjon.navAndreEnheter),
  };
}

export function medNorskprove(
  opplaring: OpplaringKategoriseringRequest | null | undefined,
): OpplaringKategoriseringRequest | null {
  if (!opplaring) return null;
  return {
    ...opplaring,
    norskprove:
      opplaring.kurstype === KurstypeKode.NORSKOPPLAERING ? (opplaring.norskprove ?? false) : null,
  };
}

export function toOpplaringKategoriseringRequest(
  opplaring: OpplaringKategoriseringDetaljer | null,
): OpplaringKategoriseringRequest | null {
  if (!opplaring?.kurstype && !opplaring?.utdanningslop) return null;

  const kurstype = opplaring.kurstype?.kode ?? null;
  const bransjerettet = kurstype === KurstypeKode.BRANSJE_OG_YRKESRETTET;
  const { utdanningslop } = opplaring;
  return medNorskprove({
    kurstype,
    bransje: bransjerettet ? (opplaring.bransje?.kode ?? null) : null,
    sertifiseringer: bransjerettet ? opplaring.sertifiseringer : null,
    forerkort: bransjerettet ? opplaring.forerkort.map((f) => f.kode) : null,
    innholdElementer:
      kurstype && kurstype !== KurstypeKode.STUDIESPESIALISERING
        ? opplaring.innholdElementer.map((e) => e.kode)
        : null,
    norskprove: opplaring.norskprove,
    utdanningslop: utdanningslop
      ? {
          utdanningsprogram: utdanningslop.utdanningsprogram.id,
          utdanninger: utdanningslop.utdanninger.map((utdanning) => utdanning.id),
        }
      : null,
  });
}
