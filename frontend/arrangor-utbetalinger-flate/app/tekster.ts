import { formaterDato } from "@mr/frontend-common/utils/date";
import { TilsagnType } from "@arrangor-utbetalinger/api-client";

export const tekster = {
  bokmal: {
    tilsagn: {
      detaljer: {
        headingTitle: "Detaljer for tilsagn",
        tilbakeLenke: "Tilbake til tilsagnsoversikt",
      },
      tilsagntype: (type: TilsagnType) => {
        switch (type) {
          case TilsagnType.TILSAGN:
            return "Tilsagn";
          case TilsagnType.EKSTRATILSAGN:
            return "Ekstratilsagn";
          case TilsagnType.INVESTERING:
            return "Tilsagn for investeringer";
          case TilsagnType.TILSKUDD_TIL_OPPLAERING:
            return "Tilskudd til opplæring";
        }
      },
      innsending: {
        tilgjengeligeTilsagn:
          "Under vises informasjon om antatt forbruk. Hva som blir utbetalt avhenger imidlertid av faktisk forbruk i perioden.",
        velgTilgjengeligTilsagn: "Huk av for hvilke tilsagn du skal fakturere for.",
        ingenGodkjente:
          "Det finnes ingen godkjente tilsagn for dette kravet. Dere kan ikke sende inn kravet før Nav har godkjent et tilsagn for utbetalingsperioden.",
      },
    },
    gjennomforing: {
      headingTitle: "Tilgjengelige tiltak",
      oversiktFaner: {
        aktive: "Aktive",
        historiske: "Historiske",
      },
    },
    utbetaling: {
      headingTitle: "Oversikt over innsendinger",
      oversiktFaner: {
        aktive: "Aktive",
        historiske: "Historiske",
        tilsagnsoversikt: "Tilsagnsoversikt",
      },
      opprettUtbetaling: {
        actionLabel: "Opprett krav om utbetaling",
        investering: "Opprett investeringstilskudd",
        driftstilskudd: "Opprett driftstilskudd",
      },
      tilbakeTilBeregning: "Tilbake til beregning",
      beregning: {
        infotekstDeltakerliste: {
          intro:
            "Hvis noen av opplysningene om deltakerne ikke stemmer må dere sende forslag til Nav om endring via",
          utro: " Opplysninger om deltakerne må være riktig oppdatert før dere sender inn kravet.",
        },
        stengtHosArrangor: "Det er registrert stengt hos arrangør i følgende perioder:",
      },
      oppsummering: {
        bekreftelse:
          "Det erklæres herved at alle opplysninger er gitt i henhold til de faktiske forhold",
      },
      feilmeldinger: {
        vedleggForStort:
          "Vedleggene er for store til å lastes opp. Reduser størrelsen på filene, og prøv å sende inn på nytt.",
        tidsavbrudd:
          "Det tok for lang tid å sende inn kravet. Vent litt, og prøv å sende inn på nytt.",
      },
      kvittering: {
        headingTitle: "Innsendingen er mottatt",
        successMelding:
          "Vi har mottatt ditt krav om utbetaling, og utbetalingen er nå til behandling hos Nav. Vi vil ta kontakt med deg dersom vi trenger mer informasjon.",
        kvitteringTitle: "Kvittering for innsending",
        mottattAv: (dato: Date | string) => `Mottatt av Nav: ${formaterDato(dato)}`,
        orgnr: (orgnr: string) => `Organisasjonsnummer: ${orgnr}`,
        utbetalesTidligstDato: (dato: Date | string) => `Utbetales tidligst: ${formaterDato(dato)}`,
        statusLenkeIntro: "Her kan du se",
        statusLenkeTekst: "Status på utbetalingen",
        pdfKvitteringLenke: "Innsendingskvittering (åpnes i ny fane)",
        kontoTitle: "Konto for utbetaling",
        kontonummerRegistrert: "Vi har registrert følgende kontonummer: ",
      },
      pdfNavn: (tidspunkt: Date | string) => `utbetaling-${formaterDato(tidspunkt)}.pdf`,
    },
    ingenTreff: {
      tiltak: {
        header: "Fant ingen registrerte tiltak",
        description: "Vi fant ingen registrerte tiltak du kan sende inn utbetalingskrav for.",
      },
      utbetaling: {
        header: "Fant ingen utbetalingskrav",
        description: "Vi fant ingen tilgjengelige utbetalingskrav.",
      },
      tilsagn: {
        header: "Fant ingen registrerte tilsagn",
        description: "Vi fant ingen registrerte tilsagn.",
      },
    },
    tilbakeTilOversikt: "Tilbake til oversikten",
  },
};
