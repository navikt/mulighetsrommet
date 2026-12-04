import {
  DataElementStatusVariant,
  LabeledDataElementType,
  TilsagnStatus,
  TilsagnType,
  Tilskuddstype,
  TotrinnskontrollDtoUtfall,
  UtbetalingBeregningDto,
  UtbetalingBeregningType,
  UtbetalingDto,
  UtbetalingKompaktDto,
  UtbetalingLinjeDto,
  UtbetalingLinjeHandling,
  UtbetalingLinjeStatus,
  UtbetalingStatusDtoType,
  UtbetalingTypeDto,
  Valuta,
} from "@tiltaksadministrasjon/api-client";
import { mockEnheter } from "./mock_enheter";

const utbetalingType: Record<"KORRIGERING" | "INVESTERING" | "INNSENDING", UtbetalingTypeDto> = {
  KORRIGERING: {
    displayName: "Korrigering",
    displayNameLong: null,
    tagName: "KOR",
  },
  INVESTERING: {
    displayName: "Korrigering",
    displayNameLong: "Utbetaling for investering",
    tagName: "INV",
  },
  INNSENDING: {
    displayName: "Innsending",
    displayNameLong: null,
    tagName: null,
  },
};

export const mockUtbetalinger: UtbetalingDto[] = [
  {
    avbruttBegrunnelse: null,
    id: "123e4567-e89b-12d3-a456-426614174000",
    gjennomforingId: "a7d63fb0-4366-412c-84b7-7c15518ee361",
    periode: {
      start: "2024-01-01",
      slutt: "2024-06-30",
    },
    status: {
      type: UtbetalingStatusDtoType.KLAR_TIL_BEHANDLING,
      status: {
        value: "Klar til behandling",
        variant: DataElementStatusVariant.WARNING,
        description: null,
      },
    },
    innsendtAvArrangorDato: null,
    utbetalesTidligstDato: "2024-08-07",
    beregning: { belop: 15000, valuta: Valuta.NOK },
    utbetalt: null,
    betalingsinformasjon: {
      type: "BBan",
      kontonummer: "1234.56.78900",
      referanse: {
        type: "KidNummer",
        kid: "12345678901",
      },
    },
    kommentar: null,
    korreksjon: null,
    journalpostId: "JP123456",
    tilskuddstype: Tilskuddstype.TILTAK_DRIFTSTILSKUDD,
    type: utbetalingType.INNSENDING,
    begrunnelseMindreBetalt: null,
    kommentarTilArrangor: null,
    avbrytelse: null,
    blokkeringer: [],
  },
  {
    id: "123e4567-e89b-12d3-a456-426614174001",
    gjennomforingId: "a7d63fb0-4366-412c-84b7-7c15518ee361",
    periode: {
      start: "2025-01-01",
      slutt: "2025-06-30",
    },
    status: {
      type: UtbetalingStatusDtoType.TIL_GODKJENNING,
      status: {
        value: "Til godkjenning",
        variant: DataElementStatusVariant.WARNING,
        description: null,
      },
    },
    innsendtAvArrangorDato: "2024-07-02",
    utbetalesTidligstDato: "2024-08-07",
    beregning: { belop: 18000, valuta: Valuta.NOK },
    utbetalt: null,
    betalingsinformasjon: {
      type: "BBan",
      kontonummer: "1234.56.78900",
      referanse: {
        type: "KidNummer",
        kid: "98765432109",
      },
    },
    kommentar: null,
    korreksjon: null,
    journalpostId: "JP123457",
    tilskuddstype: Tilskuddstype.TILTAK_DRIFTSTILSKUDD,
    type: utbetalingType.INNSENDING,
    begrunnelseMindreBetalt: null,
    kommentarTilArrangor: null,
    avbruttBegrunnelse: null,
    avbrytelse: null,
    blokkeringer: [],
  },
  {
    avbruttBegrunnelse: null,
    id: "123e4567-e89b-12d3-a456-426614174002",
    gjennomforingId: "a7d63fb0-4366-412c-84b7-7c15518ee361",
    periode: {
      start: "2025-01-01",
      slutt: "2025-03-31",
    },
    status: {
      type: UtbetalingStatusDtoType.RETURNERT,
      status: { value: "Returnert", variant: DataElementStatusVariant.ERROR, description: null },
    },
    innsendtAvArrangorDato: null,
    utbetalesTidligstDato: "2025-05-07",
    beregning: { belop: 9000, valuta: Valuta.NOK },
    utbetalt: null,
    betalingsinformasjon: {
      type: "BBan",
      kontonummer: "1111.22.33333",
      referanse: {
        type: "KidNummer",
        kid: "11122233344",
      },
    },
    kommentar: null,
    korreksjon: null,
    journalpostId: "JP123458",
    tilskuddstype: Tilskuddstype.TILTAK_DRIFTSTILSKUDD,
    type: utbetalingType.INNSENDING,
    begrunnelseMindreBetalt: null,
    kommentarTilArrangor: null,
    avbrytelse: null,
    blokkeringer: [],
  },
  {
    avbruttBegrunnelse: null,
    id: "129e4567-e89b-12d3-a456-426614174002",
    gjennomforingId: "a7d63fb0-4366-412c-84b7-7c15518ee361",
    periode: {
      start: "2025-03-01",
      slutt: "2025-03-31",
    },
    status: {
      type: UtbetalingStatusDtoType.OVERFORT_TIL_UTBETALING,
      status: {
        value: "Overført til utbetaling",
        variant: DataElementStatusVariant.SUCCESS,
        description: null,
      },
    },
    innsendtAvArrangorDato: null,
    utbetalesTidligstDato: "2025-05-07",
    beregning: { belop: 9000, valuta: Valuta.NOK },
    utbetalt: { belop: 9000, valuta: Valuta.NOK },
    betalingsinformasjon: {
      type: "BBan",
      kontonummer: "1234.56.78900",
      referanse: {
        type: "KidNummer",
        kid: "98765432109",
      },
    },
    kommentar: null,
    korreksjon: null,
    journalpostId: "JP123458",
    tilskuddstype: Tilskuddstype.TILTAK_DRIFTSTILSKUDD,
    type: utbetalingType.INNSENDING,
    begrunnelseMindreBetalt: null,
    kommentarTilArrangor: null,
    avbrytelse: null,
    blokkeringer: [],
  },
];

export const mockUtbetalingerKompakt: UtbetalingKompaktDto[] = [
  {
    id: "123e4567-e89b-12d3-a456-426614174000",
    periode: {
      start: "2024-01-01",
      slutt: "2024-06-30",
    },
    status: {
      type: UtbetalingStatusDtoType.KLAR_TIL_BEHANDLING,
      status: {
        value: "Klar til behandling",
        variant: DataElementStatusVariant.WARNING,
        description: null,
      },
    },
    belopUtbetalt: null,
    kostnadssteder: [mockEnheter._0105, mockEnheter._0106],
    type: utbetalingType.INNSENDING,
  },
  {
    kostnadssteder: [mockEnheter._0105, mockEnheter._0106],
    id: "123e4567-e89b-12d3-a456-426614174001",
    periode: {
      start: "2025-01-01",
      slutt: "2025-06-30",
    },
    status: {
      type: UtbetalingStatusDtoType.TIL_GODKJENNING,
      status: {
        value: "Til godkjenning",
        variant: DataElementStatusVariant.WARNING,
        description: null,
      },
    },
    belopUtbetalt: null,
    type: utbetalingType.INNSENDING,
  },
  {
    id: "129e4567-e89b-12d3-a456-426614174002",
    periode: {
      start: "2025-03-01",
      slutt: "2025-03-31",
    },
    kostnadssteder: [mockEnheter._0105, mockEnheter._0106],
    belopUtbetalt: { belop: 13400, valuta: Valuta.NOK },
    status: {
      type: UtbetalingStatusDtoType.OVERFORT_TIL_UTBETALING,
      status: {
        value: "Overført til utbetaling",
        variant: DataElementStatusVariant.SUCCESS,
        description: null,
      },
    },
    type: utbetalingType.INNSENDING,
  },
  {
    id: "123e4567-e89b-12d3-a456-426614174002",
    periode: {
      start: "2025-01-01",
      slutt: "2025-03-31",
    },
    status: {
      type: UtbetalingStatusDtoType.RETURNERT,
      status: { value: "Returnert", variant: DataElementStatusVariant.ERROR, description: null },
    },
    kostnadssteder: [mockEnheter._0105, mockEnheter._0106],
    belopUtbetalt: null,
    type: utbetalingType.INNSENDING,
  },
];

export const mockUtbetalingLinjer: UtbetalingLinjeDto[] = [
  {
    id: "456e4567-e89b-12d3-a456-426614174000",
    deltakere: [],
    tilsagn: {
      id: "10e393b0-1b7c-4c68-9a42-b541b2f114b8",
      type: TilsagnType.TILSAGN,
      periode: {
        start: "2024-01-01",
        slutt: "2024-06-30",
      },
      kostnadssted: {
        enhetsnummer: "0300",
        navn: "Nav Oslo",
      },
      pris: { belop: 14_000, valuta: Valuta.NOK },
      belopBrukt: { belop: 4_000, valuta: Valuta.NOK },
      belopGjenstaende: { belop: 10_000, valuta: Valuta.NOK },
      status: {
        type: TilsagnStatus.TIL_GODKJENNING,
        status: {
          value: "Til godkjenning",
          variant: DataElementStatusVariant.WARNING,
          description: null,
        },
      },
      bestillingsnummer: "A-2024/123",
      kommentar: "Min kommentar",
      beskrivelse: null,
    },
    status: {
      type: UtbetalingLinjeStatus.TIL_GODKJENNING,
      status: {
        value: "Til godkjenning",
        variant: DataElementStatusVariant.WARNING,
        description: null,
      },
    },
    pris: { belop: 5000, valuta: Valuta.NOK },
    gjorOppTilsagn: true,
    opprettelse: {
      type: "TotrinnskontrollDto.TilBeslutning",
      id: "10000000-0000-0000-0000-000000000001",
      behandling: {
        utfortAv: {
          agent: "B123456",
          navn: "Bertil Bengtson",
        },
        tidspunkt: "2024-01-01T22:00:00",
        begrunnelse: "Utbetaling for tilsagn",
        aarsaker: ["ANNET"],
      },
    },
    handlinger: [UtbetalingLinjeHandling.GODKJENN, UtbetalingLinjeHandling.RETURNER],
    valgtAvArrangor: true,
  },
  {
    handlinger: [UtbetalingLinjeHandling.GODKJENN, UtbetalingLinjeHandling.RETURNER],
    id: "456e4567-e89b-12d3-a456-426614174001",
    deltakere: [],
    tilsagn: {
      id: "fd1825aa-1951-4de2-9b72-12d22f121e92",
      type: TilsagnType.TILSAGN,
      periode: {
        start: "2024-01-01",
        slutt: "2024-06-30",
      },
      kostnadssted: {
        enhetsnummer: "0300",
        navn: "Nav Oslo",
      },
      pris: { belop: 14_000, valuta: Valuta.NOK },
      belopBrukt: { belop: 4_000, valuta: Valuta.NOK },
      belopGjenstaende: { belop: 10_000, valuta: Valuta.NOK },
      status: {
        type: TilsagnStatus.TIL_ANNULLERING,
        status: {
          value: "Til annullering",
          variant: DataElementStatusVariant.ERROR,
          description: null,
        },
      },
      bestillingsnummer: "A-2024/123",
      kommentar: "Min kommentar",
      beskrivelse: null,
    },
    status: {
      type: UtbetalingLinjeStatus.RETURNERT,
      status: { value: "Returnert", variant: DataElementStatusVariant.ERROR, description: null },
    },
    pris: { belop: 7500, valuta: Valuta.NOK },
    gjorOppTilsagn: false,
    opprettelse: {
      type: "TotrinnskontrollDto.Besluttet",
      behandling: {
        utfortAv: {
          agent: "B123456",
          navn: "Bertil Bengtson",
        },
        tidspunkt: "2024-01-01T22:00:00",
        begrunnelse: null,
        aarsaker: [],
      },
      beslutning: {
        utfortAv: {
          agent: "P123456",
          navn: "Per Haraldsen",
        },
        tidspunkt: "2024-01-02T10:00:00",
        begrunnelse: "Beløpet er feil. Du må justere antall deltakere",
        aarsaker: ["FEIL_BELOP"],
        utfall: TotrinnskontrollDtoUtfall.RETURNERT,
      },
      id: "10000000-0000-0000-0000-000000000002",
    },
    valgtAvArrangor: true,
  },
  {
    handlinger: [UtbetalingLinjeHandling.GODKJENN, UtbetalingLinjeHandling.RETURNER],
    deltakere: [],
    id: "456e4567-e89b-12d3-a456-426614174002",
    tilsagn: {
      id: "3ac22799-6af6-47c7-a3f4-bb4eaa7bad07",
      type: TilsagnType.TILSAGN,
      periode: {
        start: "2025-01-01",
        slutt: "2025-03-31",
      },
      kostnadssted: {
        enhetsnummer: "0300",
        navn: "Nav Oslo",
      },
      pris: { belop: 14_000, valuta: Valuta.NOK },
      belopBrukt: { belop: 4_000, valuta: Valuta.NOK },
      belopGjenstaende: { belop: 10_000, valuta: Valuta.NOK },
      status: {
        type: TilsagnStatus.GODKJENT,
        status: { value: "Godkjent", variant: DataElementStatusVariant.SUCCESS, description: null },
      },
      bestillingsnummer: "A-2025/123",
      kommentar: null,
      beskrivelse: null,
    },
    status: {
      type: UtbetalingLinjeStatus.RETURNERT,
      status: { value: "Returnert", variant: DataElementStatusVariant.ERROR, description: null },
    },
    pris: { belop: 3000, valuta: Valuta.NOK },
    gjorOppTilsagn: true,
    opprettelse: {
      type: "TotrinnskontrollDto.Besluttet",
      behandling: {
        utfortAv: {
          agent: "B123456",
          navn: "Bertil Bengtson",
        },
        tidspunkt: "2024-01-01T22:00:00",
        begrunnelse: null,
        aarsaker: [],
      },
      beslutning: {
        utfortAv: {
          agent: "P123456",
          navn: "Per Haraldsen",
        },
        tidspunkt: "2024-01-02T10:00:00",
        begrunnelse: "Beløpet er feil, og bør fikses ved å endre antall deltakere",
        aarsaker: ["FEIL_BELOP"],
        utfall: TotrinnskontrollDtoUtfall.RETURNERT,
      },
      id: "10000000-0000-0000-0000-000000000003",
    },
    valgtAvArrangor: false,
  },
  {
    handlinger: [UtbetalingLinjeHandling.GODKJENN, UtbetalingLinjeHandling.RETURNER],
    deltakere: [],
    id: "456e4567-e89b-12d3-a456-426614174002",
    tilsagn: {
      id: "3ac22799-6af6-47c7-a3f4-bb4eaa7bad07",
      type: TilsagnType.TILSAGN,
      periode: {
        start: "2025-01-01",
        slutt: "2025-06-30",
      },

      kostnadssted: {
        enhetsnummer: "0300",
        navn: "Nav Oslo",
      },
      pris: { belop: 14_000, valuta: Valuta.NOK },
      belopBrukt: { belop: 4_000, valuta: Valuta.NOK },
      belopGjenstaende: { belop: 10_000, valuta: Valuta.NOK },
      status: {
        type: TilsagnStatus.GODKJENT,
        status: { value: "Godkjent", variant: DataElementStatusVariant.SUCCESS, description: null },
      },
      bestillingsnummer: "A-2025/123",
      kommentar: null,
      beskrivelse: null,
    },

    status: {
      type: UtbetalingLinjeStatus.TIL_GODKJENNING,
      status: {
        value: "Til godkjenning",
        variant: DataElementStatusVariant.WARNING,
        description: null,
      },
    },
    pris: { belop: 3000, valuta: Valuta.NOK },
    gjorOppTilsagn: false,
    opprettelse: {
      type: "TotrinnskontrollDto.TilBeslutning",
      id: "10000000-0000-0000-0000-000000000004",
      behandling: {
        utfortAv: {
          agent: "B123456",
          navn: "Bertil Bengtson",
        },
        tidspunkt: "2025-01-01T10:00:00",
        begrunnelse: "Utbetaling for første halvår 2025",
        aarsaker: [],
      },
    },
    valgtAvArrangor: false,
  },
  {
    handlinger: [UtbetalingLinjeHandling.GODKJENN, UtbetalingLinjeHandling.RETURNER],
    id: "456e4567-e89b-12d3-a456-426614174002",
    deltakere: [],
    tilsagn: {
      id: "3ac22799-6af6-47c7-a3f4-bb4eaa7bad07",
      type: TilsagnType.TILSAGN,
      periode: {
        start: "2025-03-01",
        slutt: "2025-03-31",
      },
      kostnadssted: {
        enhetsnummer: "0300",
        navn: "Nav Oslo",
      },
      pris: { belop: 14_000, valuta: Valuta.NOK },
      belopBrukt: { belop: 4_000, valuta: Valuta.NOK },
      belopGjenstaende: { belop: 10_000, valuta: Valuta.NOK },
      status: {
        type: TilsagnStatus.GODKJENT,
        status: { value: "Godkjent", variant: DataElementStatusVariant.SUCCESS, description: null },
      },
      bestillingsnummer: "A-2025/123",
      kommentar: null,
      beskrivelse: null,
    },
    status: {
      type: UtbetalingLinjeStatus.OVERFORT_TIL_UTBETALING,
      status: {
        value: "Overført til utbetaling",
        variant: DataElementStatusVariant.SUCCESS,
        description: null,
      },
    },
    pris: { belop: 3000, valuta: Valuta.NOK },
    gjorOppTilsagn: false,
    opprettelse: {
      type: "TotrinnskontrollDto.Besluttet",
      id: "10000000-0000-0000-0000-000000000005",
      behandling: {
        utfortAv: {
          agent: "B123456",
          navn: "Bertil Bengtson",
        },
        tidspunkt: "2025-01-01T10:00:00",
        begrunnelse: "Utbetaling for første halvår 2025",
        aarsaker: [],
      },
      beslutning: {
        utfortAv: {
          agent: "P123456",
          navn: "Per Haraldsen",
        },
        tidspunkt: "2025-01-01T10:00:00",
        begrunnelse: null,
        aarsaker: [],
        utfall: TotrinnskontrollDtoUtfall.GODKJENT,
      },
    },
    valgtAvArrangor: false,
  },
];

export const mockBeregning: UtbetalingBeregningDto = {
  heading: "Annen avtalt pris",
  deltakerRegioner: [],
  type: UtbetalingBeregningType.FRI,
  deltakere: [],
  pris: { belop: 24000, valuta: Valuta.NOK },
  satsDetaljer: [
    {
      header: "Periode mars",
      entries: [
        {
          label: "Sats",
          type: LabeledDataElementType.INLINE,
          value: { value: "25000", type: "DATA_ELEMENT_MONEY_AMOUNT", currency: "NOK" },
        },
        {
          label: "Antall månedsverk",
          type: LabeledDataElementType.INLINE,
          value: { value: "50", type: "DATA_ELEMENT_TEXT", format: null },
        },
      ],
    },
  ],
  advarsler: [],
};
