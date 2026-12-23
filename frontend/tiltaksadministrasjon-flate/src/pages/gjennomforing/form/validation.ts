import { z } from "zod";
import {
  GjennomforingOppstartstype,
  GjennomforingPameldingType,
  OpplaringKategoriseringRequest,
} from "@tiltaksadministrasjon/api-client";
import { VeilederinformasjonSchema } from "@/pages/avtaler/form/validation";

export const gjennomforingDetaljerSchema = z
  .object({
    navn: z.string().min(1, "Navn er påkrevd"),
    startDato: z.string({ error: "Du må sette en startdato" }).min(1, "Du må sette en startdato"),
    sluttDato: z.string({ error: "Du må sette en startdato" }).nullable(),
    antallPlasser: z
      .number({ error: "Du må legge inn antall plasser" })
      .int()
      .positive("Antall plasser må være større enn 0"),
    administratorer: z.string().array().min(1, "Du må velge minst én administrator"),
    oppstart: z.enum(GjennomforingOppstartstype, { error: "Oppstartstype må være satt" }),
    pameldingType: z.enum(GjennomforingPameldingType, { error: "Påmeldingstype må være satt" }),
    prismodellId: z
      .string({ error: "Du må velge en prismodell fra avtalen" })
      .min(1, "Du må velge en prismodell fra avtalen"),
    arrangorId: z.string({ error: "Du må velge arrangør" }).min(1, "Du må velge arrangør"),
    ansvarligEnhet: z
      .string({ error: "Du må velge ansvarlig enhet" })
      .min(1, "Du må velge ansvarlig enhet"),
    arrangorKontaktpersoner: z.string().array(),
    oppmoteSted: z.string().nullable(),
    deltidsprosent: z.number({ error: "Du må velge en deltidsprosent mellom 0 og 100" }).nullable(),
    tilgjengeligForArrangorDato: z.string().nullable(),
    opplaring: z.custom<OpplaringKategoriseringRequest>().nullish(),
  })
  .loose();

export type GjennomforingDetaljerInputValues = z.input<typeof gjennomforingDetaljerSchema>;
export type GjennomforingDetaljerOutputValues = z.infer<typeof gjennomforingDetaljerSchema>;

export const gjennomforingVeilederinfoSchema = z
  .object({
    veilederinformasjon: VeilederinformasjonSchema.extend({
      kontaktpersoner: z
        .object({
          navIdent: z.string(),
          beskrivelse: z.string().nullable(),
        })
        .array(),
    }),
  })
  .loose();

export type GjennomforingVeilederinfoInputValues = z.input<typeof gjennomforingVeilederinfoSchema>;
export type GjennomforingVeilederinfoOutputValues = z.infer<typeof gjennomforingVeilederinfoSchema>;

export const gjennomforingWizardSchema = gjennomforingDetaljerSchema.extend(
  gjennomforingVeilederinfoSchema.shape,
);

export type GjennomforingFormInput = z.input<typeof gjennomforingWizardSchema>;
export type GjennomforingFormValues = z.infer<typeof gjennomforingWizardSchema>;
