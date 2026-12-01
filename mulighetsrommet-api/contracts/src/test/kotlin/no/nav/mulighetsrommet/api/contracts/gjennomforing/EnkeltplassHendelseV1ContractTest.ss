╔═ godkjent prisinformasjon uten kostnader ═╗
{
  "type": "PrisinformasjonGodkjent",
  "hendelseId": "00000000-0000-0000-0000-000000000001",
  "gjennomforingId": "00000000-0000-0000-0000-000000000002",
  "tidspunkt": "2026-11-18T12:00:00.123456Z",
  "payload": {
    "totrinnskontrollId": "00000000-0000-0000-0000-000000000003",
    "prisinformasjon": {
      "type": "IngenKostnader",
      "tilleggsopplysninger": "Ingen utgifter"
    },
    "behandletAv": {
      "type": "NAV_ANSATT",
      "navIdent": "A123456"
    },
    "behandletBegrunnelse": "Oppdatert pris",
    "besluttetAv": {
      "type": "NAV_ANSATT",
      "navIdent": "B654321"
    },
    "besluttetBegrunnelse": null
  }
}
╔═ godkjent tilskudd til opplæring ═╗
{
  "type": "PrisinformasjonGodkjent",
  "hendelseId": "00000000-0000-0000-0000-000000000001",
  "gjennomforingId": "00000000-0000-0000-0000-000000000002",
  "tidspunkt": "2026-11-18T12:00:00.123456Z",
  "payload": {
    "totrinnskontrollId": "00000000-0000-0000-0000-000000000003",
    "prisinformasjon": {
      "type": "Tilskudd",
      "tilskudd": {
        "SKOLEPENGER": 12000
      },
      "tilleggsopplysninger": "Dekker skoleåret"
    },
    "behandletAv": {
      "type": "NAV_ANSATT",
      "navIdent": "A123456"
    },
    "behandletBegrunnelse": "Oppdatert pris",
    "besluttetAv": {
      "type": "NAV_ANSATT",
      "navIdent": "B654321"
    },
    "besluttetBegrunnelse": null
  }
}
╔═ innsending uten begrunnelse ═╗
{
  "type": "PrisinformasjonTilBehandling",
  "hendelseId": "00000000-0000-0000-0000-000000000001",
  "gjennomforingId": "00000000-0000-0000-0000-000000000002",
  "tidspunkt": "2026-11-18T12:00:00.123456Z",
  "payload": {
    "totrinnskontrollId": "00000000-0000-0000-0000-000000000003",
    "prisinformasjon": {
      "type": "Anskaffelse",
      "pris": 4200
    },
    "behandletAv": {
      "type": "NAV_ANSATT",
      "navIdent": "A123456"
    },
    "behandletBegrunnelse": null
  }
}
╔═ prisinformasjon godkjent ═╗
{
  "type": "PrisinformasjonGodkjent",
  "hendelseId": "00000000-0000-0000-0000-000000000001",
  "gjennomforingId": "00000000-0000-0000-0000-000000000002",
  "tidspunkt": "2026-11-18T12:00:00.123456Z",
  "payload": {
    "totrinnskontrollId": "00000000-0000-0000-0000-000000000003",
    "prisinformasjon": {
      "type": "Anskaffelse",
      "pris": 4200
    },
    "behandletAv": {
      "type": "NAV_ANSATT",
      "navIdent": "A123456"
    },
    "behandletBegrunnelse": "Oppdatert pris",
    "besluttetAv": {
      "type": "NAV_ANSATT",
      "navIdent": "B654321"
    },
    "besluttetBegrunnelse": null
  }
}
╔═ prisinformasjon godkjent av systemet ved migrering ═╗
{
  "type": "PrisinformasjonGodkjent",
  "hendelseId": "00000000-0000-0000-0000-000000000001",
  "gjennomforingId": "00000000-0000-0000-0000-000000000002",
  "tidspunkt": "2026-11-18T12:00:00.123456Z",
  "payload": {
    "totrinnskontrollId": "00000000-0000-0000-0000-000000000003",
    "prisinformasjon": {
      "type": "Anskaffelse",
      "pris": 4200
    },
    "behandletAv": {
      "type": "NAV_ANSATT",
      "navIdent": "A123456"
    },
    "behandletBegrunnelse": "Migrert fra Arena",
    "besluttetAv": {
      "type": "SYSTEM",
      "system": "Tiltaksadministrasjon"
    },
    "besluttetBegrunnelse": null
  }
}
╔═ prisinformasjon returnert ═╗
{
  "type": "PrisinformasjonReturnert",
  "hendelseId": "00000000-0000-0000-0000-000000000001",
  "gjennomforingId": "00000000-0000-0000-0000-000000000002",
  "tidspunkt": "2026-11-18T12:00:00.123456Z",
  "payload": {
    "totrinnskontrollId": "00000000-0000-0000-0000-000000000003",
    "prisinformasjon": {
      "type": "Anskaffelse",
      "pris": 4200
    },
    "behandletAv": {
      "type": "NAV_ANSATT",
      "navIdent": "A123456"
    },
    "behandletBegrunnelse": "Oppdatert pris",
    "besluttetAv": {
      "type": "NAV_ANSATT",
      "navIdent": "A123456"
    },
    "besluttetBegrunnelse": null
  }
}
╔═ prisinformasjon returnert av systemet ═╗
{
  "type": "PrisinformasjonReturnert",
  "hendelseId": "00000000-0000-0000-0000-000000000001",
  "gjennomforingId": "00000000-0000-0000-0000-000000000002",
  "tidspunkt": "2026-11-18T12:00:00.123456Z",
  "payload": {
    "totrinnskontrollId": "00000000-0000-0000-0000-000000000003",
    "prisinformasjon": {
      "type": "Anskaffelse",
      "pris": 4200
    },
    "behandletAv": {
      "type": "NAV_ANSATT",
      "navIdent": "A123456"
    },
    "behandletBegrunnelse": "Oppdatert pris",
    "besluttetAv": {
      "type": "SYSTEM",
      "system": "Tiltaksadministrasjon"
    },
    "besluttetBegrunnelse": "Kan ikke endre prismodelltype etter at økonomien er godkjent"
  }
}
╔═ prisinformasjon satt på vent ═╗
{
  "type": "PrisinformasjonSattPaVent",
  "hendelseId": "00000000-0000-0000-0000-000000000001",
  "gjennomforingId": "00000000-0000-0000-0000-000000000002",
  "tidspunkt": "2026-11-18T12:00:00.123456Z",
  "payload": {
    "totrinnskontrollId": "00000000-0000-0000-0000-000000000003",
    "prisinformasjon": {
      "type": "Anskaffelse",
      "pris": 4200
    },
    "behandletAv": {
      "type": "NAV_ANSATT",
      "navIdent": "A123456"
    },
    "behandletBegrunnelse": "Oppdatert pris",
    "besluttetAv": {
      "type": "NAV_ANSATT",
      "navIdent": "B654321"
    },
    "besluttetBegrunnelse": "Trenger dokumentasjon"
  }
}
╔═ prisinformasjon sendt til godkjenning ═╗
{
  "type": "PrisinformasjonTilBehandling",
  "hendelseId": "00000000-0000-0000-0000-000000000001",
  "gjennomforingId": "00000000-0000-0000-0000-000000000002",
  "tidspunkt": "2026-11-18T12:00:00.123456Z",
  "payload": {
    "totrinnskontrollId": "00000000-0000-0000-0000-000000000003",
    "prisinformasjon": {
      "type": "Anskaffelse",
      "pris": 4200
    },
    "behandletAv": {
      "type": "NAV_ANSATT",
      "navIdent": "A123456"
    },
    "behandletBegrunnelse": "Oppdatert pris"
  }
}
╔═ prisinformasjon uten kostnader sendt til godkjenning ═╗
{
  "type": "PrisinformasjonTilBehandling",
  "hendelseId": "00000000-0000-0000-0000-000000000001",
  "gjennomforingId": "00000000-0000-0000-0000-000000000002",
  "tidspunkt": "2026-11-18T12:00:00.123456Z",
  "payload": {
    "totrinnskontrollId": "00000000-0000-0000-0000-000000000003",
    "prisinformasjon": {
      "type": "IngenKostnader",
      "tilleggsopplysninger": "Ingen utgifter"
    },
    "behandletAv": {
      "type": "NAV_ANSATT",
      "navIdent": "A123456"
    },
    "behandletBegrunnelse": "Oppdatert pris"
  }
}
╔═ tilskudd sendt til godkjenning ═╗
{
  "type": "PrisinformasjonTilBehandling",
  "hendelseId": "00000000-0000-0000-0000-000000000001",
  "gjennomforingId": "00000000-0000-0000-0000-000000000002",
  "tidspunkt": "2026-11-18T12:00:00.123456Z",
  "payload": {
    "totrinnskontrollId": "00000000-0000-0000-0000-000000000003",
    "prisinformasjon": {
      "type": "Tilskudd",
      "tilskudd": {
        "SKOLEPENGER": 12000
      },
      "tilleggsopplysninger": "Dekker skoleåret"
    },
    "behandletAv": {
      "type": "NAV_ANSATT",
      "navIdent": "A123456"
    },
    "behandletBegrunnelse": "Oppdatert pris"
  }
}
╔═ [end of file] ═╗
