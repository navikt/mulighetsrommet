import { Oppgave, OppgaveTag, OppgaveType, Tiltakskode } from "@tiltaksadministrasjon/api-client";

export const mockOppgaver: Oppgave[] = [
  {
    id: "1",
    enheter: [],
    type: OppgaveType.TILSAGN_TIL_ANNULLERING,
    tags: [],
    navn: "Tilsagn til annullering",
    title: "Tilsagn til godkjenning",
    description: "Tilsagn opprettet av Benny Beslutter er klar og venter annullering",
    tiltakstype: {
      tiltakskode: Tiltakskode.ARBEIDSFORBEREDENDE_TRENING,
      navn: "Arbeidsforberedende trening",
    },
    link: {
      linkText: "Gå til tilsagnet",
      link: "https://nav.no/",
    },
    createdAt: new Date(Date.now() - 5 * 24 * 60 * 60 * 1000).toString(),
    arrangor: {
      id: "1",
      navn: "Fretex",
      organisasjonsnummer: "12345678901",
    },
  },
  {
    id: "2",
    enheter: [],
    type: OppgaveType.TILSAGN_TIL_GODKJENNING,
    tags: [],
    navn: "Tilsagn til godkjenning",
    title: "Send tilsagn til godkjenning",
    description: "Tilsagn opprettet av Benny Beslutter er klar og venter godkjenning",
    tiltakstype: {
      tiltakskode: Tiltakskode.ARBEIDSFORBEREDENDE_TRENING,
      navn: "Arbeidsforberedende trening",
    },
    link: {
      linkText: "Gå til tilsagnet",
      link: "https://nav.no/",
    },
    createdAt: new Date(Date.now() - 4 * 24 * 60 * 60 * 1000).toString(),
    arrangor: {
      id: "1",
      navn: "Fretex",
      organisasjonsnummer: "12345678901",
    },
  },
  {
    id: "3",
    enheter: [],
    type: OppgaveType.TILSAGN_TIL_GODKJENNING,
    tags: [OppgaveTag.ENKELTPLASS],
    navn: "Tilsagn til godkjenning",
    title: "Send tilsagn til godkjenning",
    description: "Tilsagn opprettet av Benny Beslutter er klar og venter godkjenning",
    tiltakstype: {
      tiltakskode: Tiltakskode.ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING,
      navn: "Arbeidsmarkedsopplæring (enkeltplass)",
    },
    link: {
      linkText: "Gå til tilsagnet",
      link: "https://nav.no/",
    },
    createdAt: new Date(Date.now() - 3 * 24 * 60 * 60 * 1000).toString(),
    arrangor: {
      id: "1",
      navn: "Fretex",
      organisasjonsnummer: "12345678901",
    },
  },
  {
    id: "4",
    enheter: [],
    type: OppgaveType.UTBETALING_TIL_GODKJENNING,
    tags: [],
    navn: "Utbetaling til godkjenning",
    title: "Utbetaling til godkjenning",
    description: `Utbetaling for <gjennomføringsnavn> er sendt til godkjenning`,
    tiltakstype: {
      tiltakskode: Tiltakskode.ARBEIDSFORBEREDENDE_TRENING,
      navn: "Arbeidsforberedende trening",
    },
    link: {
      linkText: "Se utbetaling",
      link: "https://nav.no/",
    },
    createdAt: new Date(Date.now() - 3 * 24 * 60 * 60 * 1000).toString(),
    arrangor: {
      id: "1",
      navn: "Fretex",
      organisasjonsnummer: "12345678901",
    },
  },
];
