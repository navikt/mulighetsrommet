import {
  DataElementTextFormat,
  LabeledDataElementType,
  GuidePanelType,
  Periode,
  TilsagnStatus,
  TilsagnType,
  Valuta,
  Tiltakskode,
  OpprettKravInnsendingSteg,
} from "@arrangor-utbetalinger/api-client";
import { formaterPeriode, subDuration, yyyyMMddFormatting } from "@mr/frontend-common/utils/date";
import {
  arrangorMock,
  gjennomforingAFT,
  gjennomforingAvklaring,
  gjennomforingIdAFT,
  gjennomforingIdAvklaring,
  gjennomforingIdOppfolging,
  gjennomforingOppfolging,
} from "./gjennomforingMocks";

const today: Date = new Date();

export const innsendingsInformasjonAFT: OpprettKravInnsendingSteg = {
  guidePanel: GuidePanelType.INVESTERING_VTA_AFT,
  definisjonsListe: [
    {
      label: "Arrangør",
      type: LabeledDataElementType.INLINE,
      value: {
        value: arrangorMock.navn,
        type: "DATA_ELEMENT_TEXT",
        format: null,
      },
    },
    {
      label: "Tiltaksnavn",
      type: LabeledDataElementType.INLINE,
      value: {
        value: gjennomforingAFT.gjennomforing.navn,
        type: "DATA_ELEMENT_TEXT",
        format: null,
      },
    },
    {
      label: "Tiltakstype",
      type: LabeledDataElementType.INLINE,
      value: {
        value: gjennomforingAFT.tiltakstype.navn,
        type: "DATA_ELEMENT_TEXT",
        format: null,
      },
    },
  ],
  tilsagn: [
    {
      id: "df4553e5-6a42-4a21-85a1-e0db8b5cb70a",
      deltakere: [],
      tiltakstype: {
        navn: gjennomforingAFT.tiltakstype.navn,
        tiltakskode: Tiltakskode.ARBEIDSFORBEREDENDE_TRENING,
      },
      gjennomforing: {
        id: gjennomforingAFT.gjennomforing.id,
        navn: gjennomforingAFT.gjennomforing.navn,
        lopenummer: "2025/10000",
      },
      arrangor: arrangorMock,
      kostnadssted: { navn: "Nav Sagene", enhetsnummer: "0314" },
      type: TilsagnType.INVESTERING,
      periode: tilsagnsPeriode(),
      status: TilsagnStatus.GODKJENT,
      bruktBelop: { belop: 7455, valuta: Valuta.NOK },
      gjenstaendeBelop: { belop: 276722, valuta: Valuta.NOK },
      beregning: {
        header: null,
        entries: [
          {
            label: "Tilsagnsperiode",
            type: LabeledDataElementType.INLINE,
            value: {
              value: formaterPeriode(tilsagnsPeriode()),
              type: "DATA_ELEMENT_TEXT",
              format: null,
            },
          },
          {
            label: "Antall plasser",
            type: LabeledDataElementType.INLINE,
            value: {
              value: "14",
              type: "DATA_ELEMENT_TEXT",
              format: DataElementTextFormat.NUMBER,
            },
          },
          {
            label: "Sats per tiltaksplass per måned",
            type: LabeledDataElementType.INLINE,
            value: {
              value: "20975",
              type: "DATA_ELEMENT_MONEY_AMOUNT",
              currency: "NOK",
            },
          },
          {
            label: "Totalbeløp",
            type: LabeledDataElementType.INLINE,
            value: {
              value: "284177",
              type: "DATA_ELEMENT_MONEY_AMOUNT",
              currency: "NOK",
            },
          },
          {
            label: "Gjenstående beløp",
            type: LabeledDataElementType.INLINE,
            value: {
              value: "276722",
              type: "DATA_ELEMENT_MONEY_AMOUNT",
              currency: "NOK",
            },
          },
        ],
      },
      bestillingsnummer: "A-2025/12345-1",
      beskrivelse: null,
    },
  ],
  datoVelger: { type: "DatoVelgerRange", maksSluttdato: yyyyMMddFormatting(new Date())! },
  velgTilsagnEnabled: true,
};

const innsendingsInformasjonAvklaring: OpprettKravInnsendingSteg = {
  guidePanel: GuidePanelType.AVTALT_PRIS,
  definisjonsListe: [
    {
      label: "Arrangør",
      type: LabeledDataElementType.INLINE,
      value: {
        value: arrangorMock.navn,
        type: "DATA_ELEMENT_TEXT",
        format: null,
      },
    },
    {
      label: "Tiltaksnavn",
      type: LabeledDataElementType.INLINE,
      value: {
        value: gjennomforingAvklaring.gjennomforing.navn,
        type: "DATA_ELEMENT_TEXT",
        format: null,
      },
    },
    {
      label: "Tiltakstype",
      type: LabeledDataElementType.INLINE,
      value: {
        value: gjennomforingAvklaring.tiltakstype.navn,
        type: "DATA_ELEMENT_TEXT",
        format: null,
      },
    },
  ],
  tilsagn: [
    {
      id: "b0a3c090-1f8c-44f3-b334-2b22022b3ce9",
      deltakere: [],
      tiltakstype: {
        navn: gjennomforingAvklaring.tiltakstype.navn,
        tiltakskode: Tiltakskode.AVKLARING,
      },
      gjennomforing: {
        id: gjennomforingAvklaring.gjennomforing.id,
        navn: gjennomforingAvklaring.gjennomforing.navn,
        lopenummer: "2025/10001",
      },
      arrangor: arrangorMock,
      kostnadssted: { navn: "Nav Ullern", enhetsnummer: "0335" },
      type: TilsagnType.TILSAGN,
      periode: tilsagnsPeriode(),
      status: TilsagnStatus.GODKJENT,
      bruktBelop: { belop: 13000, valuta: Valuta.NOK },
      gjenstaendeBelop: { belop: 351058, valuta: Valuta.NOK },
      beregning: {
        header: null,
        entries: [
          {
            type: LabeledDataElementType.INLINE,
            label: "Tilsagnsperiode",
            value: {
              type: "DATA_ELEMENT_PERIODE",
              start: "01.11.2025",
              slutt: "31.12.2025",
            },
          },
          {
            type: LabeledDataElementType.INLINE,
            label: "Totalbeløp",
            value: {
              type: "DATA_ELEMENT_MONEY_AMOUNT",
              value: "364058",
              currency: "NOK",
            },
          },
          {
            type: LabeledDataElementType.INLINE,
            label: "Gjenstående beløp",
            value: {
              type: "DATA_ELEMENT_MONEY_AMOUNT",
              value: "351058",
              currency: "NOK",
            },
          },
        ],
      },
      bestillingsnummer: "A-2025/82143-1",
      beskrivelse: null,
    },
  ],
  datoVelger: {
    type: "DatoVelgerRange",
    maksSluttdato: new Date(31, 12, today.getFullYear()).toISOString().slice(0, 8),
  },
  velgTilsagnEnabled: true,
};

const innsendingsInformasjonOppfolging: OpprettKravInnsendingSteg = {
  guidePanel: GuidePanelType.TIMESPRIS,
  definisjonsListe: [
    {
      label: "Arrangør",
      type: LabeledDataElementType.INLINE,
      value: {
        value: arrangorMock.navn,
        format: null,
        type: "DATA_ELEMENT_TEXT",
      },
    },
    {
      label: "Tiltaksnavn",
      type: LabeledDataElementType.INLINE,
      value: {
        value: gjennomforingOppfolging.gjennomforing.navn,
        type: "DATA_ELEMENT_TEXT",
        format: null,
      },
    },
    {
      label: "Tiltakstype",
      type: LabeledDataElementType.INLINE,
      value: {
        value: gjennomforingOppfolging.tiltakstype.navn,
        type: "DATA_ELEMENT_TEXT",
        format: null,
      },
    },
  ],
  tilsagn: [
    {
      id: "6e716b3b-6a85-4791-a8bf-fa90a5dfb6be",
      tiltakstype: {
        navn: gjennomforingOppfolging.tiltakstype.navn,
        tiltakskode: Tiltakskode.OPPFOLGING,
      },
      gjennomforing: {
        id: gjennomforingOppfolging.gjennomforing.id,
        navn: gjennomforingOppfolging.gjennomforing.navn,
        lopenummer: "2025/10002",
      },
      arrangor: arrangorMock,
      kostnadssted: { navn: "Nav Alna", enhetsnummer: "0326" },
      type: TilsagnType.TILSAGN,
      periode: tilsagnsPeriode(),
      status: TilsagnStatus.GODKJENT,
      bruktBelop: { belop: 0, valuta: Valuta.NOK },
      gjenstaendeBelop: { belop: 30720, valuta: Valuta.NOK },
      beregning: {
        header: null,
        entries: [
          {
            type: LabeledDataElementType.INLINE,
            label: "Tilsagnsperiode",
            value: {
              type: "DATA_ELEMENT_PERIODE",
              start: "01.10.2025",
              slutt: "31.12.2025",
            },
          },
          {
            type: LabeledDataElementType.INLINE,
            label: "Antall plasser",
            value: {
              type: "DATA_ELEMENT_TEXT",
              value: "20",
              format: DataElementTextFormat.NUMBER,
            },
          },
          {
            type: LabeledDataElementType.INLINE,
            label: "Pris per time oppfølging",
            value: {
              type: "DATA_ELEMENT_MONEY_AMOUNT",
              value: "768",
              currency: "NOK",
            },
          },
          {
            type: LabeledDataElementType.INLINE,
            label: "Totalbeløp",
            value: {
              type: "DATA_ELEMENT_MONEY_AMOUNT",
              value: "30720",
              currency: "NOK",
            },
          },
          {
            type: LabeledDataElementType.INLINE,
            label: "Gjenstående beløp",
            value: {
              type: "DATA_ELEMENT_MONEY_AMOUNT",
              value: "30720",
              currency: "NOK",
            },
          },
        ],
      },
      bestillingsnummer: "A-2025/9123-1",
      beskrivelse: null,
      deltakere: [],
    },
  ],
  datoVelger: {
    type: "DatoVelgerSelect",
    periodeForslag: utbetalingsPerioder(),
  },
  velgTilsagnEnabled: true,
};

function tilsagnsPeriode(): Periode {
  if (today.getMonth() > 6) {
    return {
      start: yyyyMMddFormatting(new Date(today.getFullYear(), 6, 1))!,
      slutt: yyyyMMddFormatting(new Date(today.getFullYear(), 11, 31))!,
    };
  }

  return {
    start: yyyyMMddFormatting(new Date(today.getFullYear(), 1, 1))!,
    slutt: yyyyMMddFormatting(new Date(today.getFullYear(), 5, 30))!,
  };
}

function utbetalingsPerioder(): Periode[] {
  const ekslusivSluttDato = new Date(today.getFullYear(), today.getMonth(), 1);
  const periodeList = [];
  for (let i = 0; i < 6; i++) {
    const sluttdato = subDuration(ekslusivSluttDato, { months: i });
    periodeList.push({
      start: yyyyMMddFormatting(subDuration(sluttdato, { months: 1 }))!,
      slutt: yyyyMMddFormatting(sluttdato)!,
    });
  }

  return periodeList.sort();
}

export const innsendingsInformasjon: Record<string, OpprettKravInnsendingSteg> = {
  [gjennomforingIdAFT]: innsendingsInformasjonAFT,
  [gjennomforingIdAvklaring]: innsendingsInformasjonAvklaring,
  [gjennomforingIdOppfolging]: innsendingsInformasjonOppfolging,
};
