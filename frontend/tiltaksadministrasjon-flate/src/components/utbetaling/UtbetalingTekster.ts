import {
  TilsagnType,
  UtbetalingLinjeReturnertAarsak,
  UtbetalingStatusAarsak,
} from "@tiltaksadministrasjon/api-client";
import { tilsagnTekster } from "@/components/tilsagn/TilsagnTekster";

export const utbetalingTekster = {
  title: "Utbetalinger",
  header: (gjennomforingNavn: string) => `Utbetaling for ${gjennomforingNavn}`,
  metadata: {
    header: "Til utbetaling",
    status: "Status",
    periode: "Utbetalingsperiode",
    utbetalesTidligstDato: "Utbetales tidligst",
    utbetalesTidligstDatoHelpText:
      "Oppfølging, Avklaring, og Digitalt jobbsøkerkurs utbetales tidligst 37 dager etter siste dag i utbetalingsperioden",
    type: "Type",
    kommentar: "Kommentar",
    beskrivelse: "Begrunnelse for utbetaling",
    begrunnelseMindreBetalt: "Begrunnelse for mindre utbetalt",
    kommentarAvvik: "Kommentar",
    avbruttBegrunnelse: "Avbrutt av arrangør begrunnelse",
  },
  korreksjon: {
    gjelderUtbetaling: "Korrigerer",
    begrunnelse: "Begrunnelse for korreksjon",
  },
  periode: {
    label: "Periode",
    start: {
      label: "Periodestart",
    },
    slutt: {
      label: "Periodeslutt",
    },
  },
  beregning: {
    belop: {
      label: "Beløp",
    },
    utbetales: {
      label: "Utbetales",
    },
  },
  utbetalt: {
    label: "Utbetalt",
  },
  avbrutt: {
    handling: {
      sendTilAvbrytelse: {
        label: "Avbryt utbetalingskrav",
      },
      godkjenn: {
        label: "Godkjenn avbrytelse",
      },
      avsla: {
        label: "Avslå avbrytelse",
      },
    },
    modal: {
      sendTilAvbrytning: {
        header: "Du er i ferd med å avbryte et utbetalingskrav",
        ingress: "Arrangør vil ikke få noen utbetaling for perioden.",
        button: {
          label: "Send til godkjenning",
        },
      },
      avsla: {
        header: "Avslå avbrytelse med begrunnelse",
        button: {
          label: "Avslå avbrytelse",
        },
      },
    },
    fraAarsak: (aarsak: UtbetalingStatusAarsak): string => {
      switch (aarsak) {
        case UtbetalingStatusAarsak.TILSAGN_GJORT_OPP:
          return "Tilsagnsmidler er brukt opp";
        case UtbetalingStatusAarsak.ANNET:
          return "Annet";
      }
    },
  },
  linje: {
    header: "Utbetalingslinjer",
    tilsagnHeader: {
      tilgjengelige: "Tilgjengelige tilsagn",
      arrangorvalgte: "Tilsagn valgt av arrangør",
    },
    alert: {
      ingenTilsagn: "Det finnes ingen godkjente tilsagn for utbetalingsperioden",
      kunArrangorvalgteTilsagn:
        "Tabellen viser bare tilsagn som arrangøren har valgt. Velg «Hent godkjente tilsagn» under Handlinger for å se alle godkjente tilsagn for perioden.",
    },
    handlinger: {
      opprettTilsagn: (tilsagnsType: TilsagnType) => {
        return `Opprett ${tilsagnTekster.type.beskrivelse(tilsagnsType)}`;
      },
      hentGodkjenteTilsagn: "Hent godkjente tilsagn",
      sendTilGodkjenning: "Send til godkjenning",
      fjern: "Fjern",
      returner: "Send i retur",
      godkjenn: "Godkjenn",
    },
    aarsak: {
      modal: {
        header: "Send i retur med begrunnelse",
        ingress: "Ved å sende en linje i retur vil andre linjer også returneres",
        button: {
          label: "Send i retur",
        },
      },
      fraRetunertAarsak: (aarsak: UtbetalingLinjeReturnertAarsak): string => {
        switch (aarsak) {
          case UtbetalingLinjeReturnertAarsak.FEIL_BELOP:
            return "Feil beløp";
          case UtbetalingLinjeReturnertAarsak.ANNET:
            return "Annet";
          case UtbetalingLinjeReturnertAarsak.PROPAGERT_RETUR:
            return "Automatisk returnert som følge av at en annen utbetalingslinje ble returnert";
          case UtbetalingLinjeReturnertAarsak.TILSAGN_FEIL_STATUS:
            return "Tilsagnet har ikke lenger status godkjent og kan derfor ikke benyttes for utbetaling";
        }
      },
    },
    gjorOpp: {
      checkbox: {
        label: "Gjør opp tilsagn",
        helpText:
          "Hvis du huker av for å gjøre opp tilsagnet, betyr det at det ikke kan gjøres flere utbetalinger på tilsagnet etter at denne utbetalingen er godkjent",
      },
    },
    belop: {
      label: "Utbetales",
    },
  },
} as const;
