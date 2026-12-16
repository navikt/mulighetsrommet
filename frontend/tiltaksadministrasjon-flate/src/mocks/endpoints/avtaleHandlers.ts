import { http, HttpResponse, PathParams } from "msw";
import {
  AvtaleDto,
  AvtaleHandling,
  AvtaletypeInfo,
  Avtaletype,
  EndringshistorikkDto,
  PaginatedResponseAvtaleDto,
  PrismodellInfo,
  PrismodellType,
  Tiltakskode,
  RammedetaljerDto,
  OpprettAvtaleRequest,
  ValidationError,
  FieldError,
  AvtaleStatusType,
  DataElementStatusVariant,
} from "@tiltaksadministrasjon/api-client";
import { mockAvtaler } from "../fixtures/mock_avtaler";
import { mockEndringshistorikkAvtaler } from "../fixtures/mock_endringshistorikk_avtaler";
import { kontorstruktur } from "../fixtures/mock_enheter";

export const avtaleHandlers = [
  http.get<PathParams, undefined, Record<string, AvtaletypeInfo[]>>(
    "*/api/tiltaksadministrasjon/kodeverk/avtaletyper",
    () => {
      const avtaletyper: AvtaletypeInfo[] = [
        { type: Avtaletype.FORHANDSGODKJENT, tittel: "Forhåndsgodkjent" },
        { type: Avtaletype.RAMMEAVTALE, tittel: "Rammeavtale" },
        { type: Avtaletype.AVTALE, tittel: "Avtale" },
        { type: Avtaletype.OFFENTLIG_OFFENTLIG, tittel: "Offentlig-offentlig samarbeid" },
      ];
      return HttpResponse.json(
        Object.fromEntries(Object.values(Tiltakskode).map((k) => [k, avtaletyper])),
      );
    },
  ),

  http.get<PathParams, undefined, Record<string, PrismodellInfo[]>>(
    "*/api/tiltaksadministrasjon/kodeverk/prismodeller",
    () => {
      const prismodeller: PrismodellInfo[] = [
        {
          type: PrismodellType.FAST_SATS_PER_BENYTTET_PLASS_PER_MANED,
          navn: "Fast sats per benyttet tiltaksplass per måned",
          beskrivelse: [],
        },
        {
          type: PrismodellType.AVTALT_PRIS_PER_BENYTTET_PLASS_PER_MANED,
          navn: "Avtalt månedspris per tiltaksplass",
          beskrivelse: [],
        },
        {
          type: PrismodellType.AVTALT_PRIS_PER_BENYTTET_PLASS_PER_UKE,
          navn: "Avtalt ukespris per tiltaksplass",
          beskrivelse: [],
        },
        {
          type: PrismodellType.AVTALT_PRIS_PER_BENYTTET_PLASS_PER_HELE_UKE,
          navn: "Avtalt pris per uke med påbegynt oppfølging per deltaker",
          beskrivelse: [],
        },
        {
          type: PrismodellType.AVTALT_PRIS_PER_TIME_OPPFOLGING_PER_DELTAKER,
          navn: "Avtalt pris per time oppfølging per deltaker",
          beskrivelse: [],
        },
        { type: PrismodellType.ANNEN_AVTALT_PRIS, navn: "Annen avtalt pris", beskrivelse: [] },
        {
          type: PrismodellType.TILSAGN_PER_DELTAKER,
          navn: "Annen avtalt pris, tilsagn per deltaker",
          beskrivelse: [],
        },
      ];
      return HttpResponse.json(
        Object.fromEntries(Object.values(Tiltakskode).map((k) => [k, prismodeller])),
      );
    },
  ),

  http.get<PathParams, undefined, AvtaleHandling[]>(
    "*/api/tiltaksadministrasjon/avtaler/handlinger",
    () => {
      return HttpResponse.json([AvtaleHandling.OPPRETT]);
    },
  ),

  http.get<PathParams, undefined, AvtaleHandling[]>(
    "*/api/tiltaksadministrasjon/avtaler/:id/handlinger",
    () => {
      return HttpResponse.json([
        AvtaleHandling.REDIGER,
        AvtaleHandling.AVBRYT,
        AvtaleHandling.OPPRETT_GJENNOMFORING,
        AvtaleHandling.DUPLISER,
        AvtaleHandling.REGISTRER_OPSJON,
        AvtaleHandling.OPPDATER_PRIS,
      ]);
    },
  ),

  http.get<PathParams, undefined, RammedetaljerDto>(
    "*/api/tiltaksadministrasjon/avtaler/:id/rammedetaljer",
    () => {
      return HttpResponse.json({
        type: "TOTALT_UTBETALT",
        utbetaltArena: null,
        utbetaltTiltaksadmin: [],
        totaltUtbetalt: null,
        reservert: [],
      });
    },
  ),

  http.post<PathParams, undefined, PaginatedResponseAvtaleDto>(
    "*/api/tiltaksadministrasjon/avtaler",
    () => {
      const data = mockAvtaler;
      return HttpResponse.json({
        pagination: {
          pageSize: 15,
          totalCount: data.length,
          totalPages: 1,
        },
        data,
      });
    },
  ),

  http.post("*/api/tiltaksadministrasjon/avtaler/excel", () => {
    return new HttpResponse(new Blob(["mock excel"]), {
      status: 200,
      headers: {
        "Content-Type": "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "Content-Disposition": 'attachment; filename="avtaler.xlsx"',
      },
    });
  }),

  http.put<{ id: string }, number>("*/api/tiltaksadministrasjon/avtaler/:id/avbryt", () => {
    return HttpResponse.json(1);
  }),

  http.get<PathParams, undefined, AvtaleDto>(
    "*/api/tiltaksadministrasjon/avtaler/:id",
    ({ params }) => {
      const { id } = params;
      const avtale = mockAvtaler.find((a) => a.id === id) ?? undefined;
      return HttpResponse.json(avtale);
    },
  ),

  http.put<PathParams, OpprettAvtaleRequest, AvtaleDto | ValidationError>(
    "*/api/tiltaksadministrasjon/avtaler",
    async ({ request }) => {
      const body = await request.json();
      const valgte = new Set(body.veilederinformasjon.navEnheter);
      const enheter = kontorstruktur.flatMap(({ region, kontorer }) => [region, ...kontorer]);
      const errors: FieldError[] = [];

      if (
        enheter.filter((enhet) => !enhet.utilgjengelig && valgte.has(enhet.enhetsnummer)).length !==
        valgte.size
      ) {
        errors.push({
          pointer: "/veilederinformasjon/navKontorer",
          detail:
            "En eller flere Nav-enheter er utilgjengelige. Fjern eller erstatt dem før du lagrer.",
        });
      } else {
        if (valgte.size === 0) {
          errors.push({
            pointer: "/veilederinformasjon/navRegioner",
            detail: "Du må velge minst én Nav-region",
          });
        }
        if (
          !kontorstruktur.some(({ kontorer }) =>
            kontorer.some((enhet) => valgte.has(enhet.enhetsnummer)),
          )
        ) {
          errors.push({
            pointer: "/veilederinformasjon/navKontorer",
            detail: "Du må velge minst én Nav-enhet",
          });
        }
      }

      if (errors.length > 0) {
        return HttpResponse.json(
          {
            type: "validation-error",
            title: "Valideringsfeil",
            status: 400,
            detail: "Avtalen kunne ikke opprettes",
            instance: null,
            extensions: {},
            errors,
          },
          { status: 400 },
        );
      }

      const mal =
        mockAvtaler.find(
          (avtale) => avtale.tiltakstype.tiltakskode === body.detaljer.tiltakskode,
        ) ?? mockAvtaler[0];
      const avtale: AvtaleDto = {
        ...mal,
        id: body.id,
        navn: body.detaljer.navn,
        avtalenummer: null,
        sakarkivNummer: body.detaljer.sakarkivNummer,
        startDato: body.detaljer.startDato,
        sluttDato: body.detaljer.sluttDato,
        avtaletype: body.detaljer.avtaletype,
        status: {
          type: AvtaleStatusType.AKTIV,
          status: { value: "Aktiv", variant: DataElementStatusVariant.SUCCESS, description: null },
        },
        opsjonsmodell: body.detaljer.opsjonsmodell,
        opsjonerRegistrert: [],
        beskrivelse: body.veilederinformasjon.beskrivelse,
        faneinnhold: body.veilederinformasjon.faneinnhold,
        personvernBekreftet: body.personvern.personvernBekreftet,
        kontorstruktur: kontorstruktur
          .map(({ region, kontorer }) => ({
            region,
            kontorer: kontorer.filter((enhet) => valgte.has(enhet.enhetsnummer)),
          }))
          .filter(({ region, kontorer }) => valgte.has(region.enhetsnummer) || kontorer.length > 0),
      };
      mockAvtaler.push(avtale);
      return HttpResponse.json(avtale);
    },
  ),

  http.get<PathParams, undefined, EndringshistorikkDto>(
    "*/api/tiltaksadministrasjon/avtaler/:id/historikk",
    () => {
      return HttpResponse.json(mockEndringshistorikkAvtaler);
    },
  ),
];
