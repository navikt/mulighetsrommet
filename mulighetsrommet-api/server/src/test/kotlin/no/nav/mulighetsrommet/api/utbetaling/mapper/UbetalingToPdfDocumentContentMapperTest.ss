╔═ arrangør-PDF utelater hele seksjonen når ingen tilsagn er valgt ═╗
{
  "title": "Utbetalingsdetaljer",
  "subject": "Utbetaling til Nav",
  "description": "Detaljer om utbetaling for gjennomføring av Oppfølging",
  "author": "Nav",
  "sections": [
    {
      "title": {
        "text": "Detaljer om utbetaling",
        "level": 1
      }
    },
    {
      "title": {
        "text": "Innsending",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Arrangør",
              "value": "Nav (123456789)"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Dato innsendt",
              "value": "2025-01-02",
              "format": "DATE"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Tiltaksnavn",
              "value": "OPPFOLGING (2025/10000)"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Tiltakstype",
              "value": "Oppfølging"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Utbetaling",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Stengt periode",
              "value": "07.01.2025 - 13.01.2025"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Sats",
              "value": "1000",
              "currency": "NOK"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Antall månedsverk",
              "value": "4.25"
            }
          ]
        },
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Utbetalingsperiode",
              "value": "01.01.2025 - 31.01.2025"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Beløp",
              "value": "100",
              "currency": "NOK"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Betalingsinformasjon",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Kontonummer",
              "value": "1234 56 78901"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "KID-nummer",
              "value": "-"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Utbetalingsstatus",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Status",
              "value": "Overført til utbetaling"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Godkjent beløp til utbetaling",
              "value": "100",
              "currency": "NOK"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Tilsagn som er brukt til utbetaling",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "description": "Tilsagn A-1-1",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Tilsagn",
              "value": "A-1-1"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Beløp til utbetaling",
              "value": "99",
              "currency": "NOK"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Status",
              "value": "Overført til utbetaling"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Status endret",
              "value": "2025-01-03",
              "format": "DATE"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Enhet",
              "value": "Nav Sagene"
            }
          ]
        },
        {
          "type": "description-list",
          "description": "Tilsagn A-1-2",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Tilsagn",
              "value": "A-1-2"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Beløp til utbetaling",
              "value": "1",
              "currency": "NOK"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Status",
              "value": "Overført til utbetaling"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Status endret",
              "value": "2025-01-03",
              "format": "DATE"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Enhet",
              "value": "Nav Gjøvik"
            }
          ]
        }
      ]
    }
  ]
}
╔═ arrangør-PDF viser valgte tilsagn med totalbeløp og uten deltakeropplysninger ═╗
{
  "title": "Utbetalingsdetaljer",
  "subject": "Utbetaling til Nav",
  "description": "Detaljer om utbetaling for gjennomføring av Oppfølging",
  "author": "Nav",
  "sections": [
    {
      "title": {
        "text": "Detaljer om utbetaling",
        "level": 1
      }
    },
    {
      "title": {
        "text": "Innsending",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Arrangør",
              "value": "Nav (123456789)"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Dato innsendt",
              "value": "2025-01-02",
              "format": "DATE"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Tiltaksnavn",
              "value": "OPPFOLGING (2025/10000)"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Tiltakstype",
              "value": "Oppfølging"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Valgte tilsagn",
        "level": 2
      },
      "blocks": [
        {
          "type": "table",
          "table": {
            "columns": [
              {
                "title": "Type"
              },
              {
                "title": "Enhet"
              },
              {
                "title": "Periode"
              },
              {
                "title": "Totalbeløp",
                "align": "RIGHT"
              }
            ],
            "rows": [
              {
                "cells": [
                  {
                    "value": "Tilsagn (A-2026/42-1)"
                  },
                  {
                    "value": "Nav Gjøvik"
                  },
                  {
                    "value": "01.01.2026 - 31.12.2026"
                  },
                  {
                    "value": "5 555 NOK"
                  }
                ]
              }
            ]
          }
        }
      ]
    },
    {
      "title": {
        "text": "Utbetaling",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Stengt periode",
              "value": "07.01.2025 - 13.01.2025"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Sats",
              "value": "1000",
              "currency": "NOK"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Antall månedsverk",
              "value": "4.25"
            }
          ]
        },
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Utbetalingsperiode",
              "value": "01.01.2025 - 31.01.2025"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Beløp",
              "value": "100",
              "currency": "NOK"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Betalingsinformasjon",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Kontonummer",
              "value": "1234 56 78901"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "KID-nummer",
              "value": "-"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Utbetalingsstatus",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Status",
              "value": "Overført til utbetaling"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Godkjent beløp til utbetaling",
              "value": "100",
              "currency": "NOK"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Tilsagn som er brukt til utbetaling",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "description": "Tilsagn A-1-1",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Tilsagn",
              "value": "A-1-1"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Beløp til utbetaling",
              "value": "99",
              "currency": "NOK"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Status",
              "value": "Overført til utbetaling"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Status endret",
              "value": "2025-01-03",
              "format": "DATE"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Enhet",
              "value": "Nav Sagene"
            }
          ]
        },
        {
          "type": "description-list",
          "description": "Tilsagn A-1-2",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Tilsagn",
              "value": "A-1-2"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Beløp til utbetaling",
              "value": "1",
              "currency": "NOK"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Status",
              "value": "Overført til utbetaling"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Status endret",
              "value": "2025-01-03",
              "format": "DATE"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Enhet",
              "value": "Nav Gjøvik"
            }
          ]
        }
      ]
    }
  ]
}
╔═ avtalt pris per time oppfølging per deltaker/journalpostTimesPris ═╗
{
  "title": "Utbetaling",
  "subject": "Krav om utbetaling fra Nav",
  "description": "Krav om utbetaling fra Nav",
  "author": "Tiltaksadministrasjon",
  "sections": [
    {
      "title": {
        "text": "Innsendt krav om utbetaling",
        "level": 1
      }
    },
    {
      "title": {
        "text": "Innsending",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Arrangør",
              "value": "Nav (123456789)"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Dato innsendt",
              "value": "2025-01-02",
              "format": "DATE"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Tiltaksnavn",
              "value": "OPPFOLGING (2025/10000)"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Tiltakstype",
              "value": "Oppfolging"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Utbetaling",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Stengt periode",
              "value": "07.01.2025 - 13.01.2025"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Avtalt pris per time oppfølging",
              "value": "34",
              "currency": "NOK"
            }
          ]
        },
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Utbetalingsperiode",
              "value": "01.01.2025 - 31.01.2025"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Beløp",
              "value": "100",
              "currency": "NOK"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Betalingsinformasjon",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Kontonummer",
              "value": "1234 56 78901"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "KID-nummer",
              "value": "-"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Det er registrert stengt hos arrangør i følgende perioder:",
        "level": 2
      },
      "blocks": [
        {
          "type": "item-list",
          "items": [
            "07.01.2025 - 13.01.2025: Stengt for ferie"
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Deltakerperioder",
        "level": 2
      },
      "blocks": [
        {
          "type": "table",
          "table": {
            "columns": [
              {
                "title": "Navn"
              },
              {
                "title": "Fødselsnr.",
                "align": "RIGHT"
              },
              {
                "title": "Startdato i perioden",
                "align": "RIGHT"
              },
              {
                "title": "Sluttdato i perioden",
                "align": "RIGHT"
              }
            ],
            "rows": [
              {
                "cells": [
                  {
                    "value": "Skjermet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "01.01.2025"
                  },
                  {
                    "value": "31.01.2025"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Ola Nordmann"
                  },
                  {
                    "value": "01010199999"
                  },
                  {
                    "value": "01.01.2025"
                  },
                  {
                    "value": "31.01.2025"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Adressebeskyttet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "01.01.2025"
                  },
                  {
                    "value": "31.01.2025"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Adressebeskyttet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "01.01.2025"
                  },
                  {
                    "value": "31.01.2025"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Adressebeskyttet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "01.01.2025"
                  },
                  {
                    "value": "31.01.2025"
                  }
                ]
              }
            ]
          }
        }
      ]
    }
  ]
}
╔═ avtalt pris per time oppfølging per deltaker/utbetalingsdetaljerTimesPris ═╗
{
  "title": "Utbetalingsdetaljer",
  "subject": "Utbetaling til Nav",
  "description": "Detaljer om utbetaling for gjennomføring av Oppfolging",
  "author": "Nav",
  "sections": [
    {
      "title": {
        "text": "Detaljer om utbetaling",
        "level": 1
      }
    },
    {
      "title": {
        "text": "Innsending",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Arrangør",
              "value": "Nav (123456789)"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Dato innsendt",
              "value": "2025-01-02",
              "format": "DATE"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Tiltaksnavn",
              "value": "OPPFOLGING (2025/10000)"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Tiltakstype",
              "value": "Oppfolging"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Utbetaling",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Stengt periode",
              "value": "07.01.2025 - 13.01.2025"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Avtalt pris per time oppfølging",
              "value": "34",
              "currency": "NOK"
            }
          ]
        },
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Utbetalingsperiode",
              "value": "01.01.2025 - 31.01.2025"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Beløp",
              "value": "100",
              "currency": "NOK"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Betalingsinformasjon",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Kontonummer",
              "value": "1234 56 78901"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "KID-nummer",
              "value": "-"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Utbetalingsstatus",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Status",
              "value": "Overført til utbetaling"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Godkjent beløp til utbetaling",
              "value": "100",
              "currency": "NOK"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Tilsagn som er brukt til utbetaling",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "description": "Tilsagn A-1-1",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Tilsagn",
              "value": "A-1-1"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Beløp til utbetaling",
              "value": "99",
              "currency": "NOK"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Status",
              "value": "Overført til utbetaling"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Status endret",
              "value": "2025-01-03",
              "format": "DATE"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Enhet",
              "value": "Nav Sagene"
            }
          ]
        },
        {
          "type": "description-list",
          "description": "Tilsagn A-1-2",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Tilsagn",
              "value": "A-1-2"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Beløp til utbetaling",
              "value": "1",
              "currency": "NOK"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Status",
              "value": "Overført til utbetaling"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Status endret",
              "value": "2025-01-03",
              "format": "DATE"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Enhet",
              "value": "Nav Gjøvik"
            }
          ]
        }
      ]
    }
  ]
}
╔═ fast sats per tiltaksplass per maned/journalpostFastSats ═╗
{
  "title": "Utbetaling",
  "subject": "Krav om utbetaling fra Nav",
  "description": "Krav om utbetaling fra Nav",
  "author": "Tiltaksadministrasjon",
  "sections": [
    {
      "title": {
        "text": "Innsendt krav om utbetaling",
        "level": 1
      }
    },
    {
      "title": {
        "text": "Innsending",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Arrangør",
              "value": "Nav (123456789)"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Dato innsendt",
              "value": "2025-01-02",
              "format": "DATE"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Tiltaksnavn",
              "value": "OPPFOLGING (2025/10000)"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Tiltakstype",
              "value": "Oppfølging"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Utbetaling",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Stengt periode",
              "value": "07.01.2025 - 13.01.2025"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Sats",
              "value": "1000",
              "currency": "NOK"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Antall månedsverk",
              "value": "4.25"
            }
          ]
        },
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Utbetalingsperiode",
              "value": "01.01.2025 - 31.01.2025"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Beløp",
              "value": "100",
              "currency": "NOK"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Betalingsinformasjon",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Kontonummer",
              "value": "1234 56 78901"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "KID-nummer",
              "value": "-"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Det er registrert stengt hos arrangør i følgende perioder:",
        "level": 2
      },
      "blocks": [
        {
          "type": "item-list",
          "items": [
            "07.01.2025 - 13.01.2025: Stengt for ferie"
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Deltakerperioder",
        "level": 2
      },
      "blocks": [
        {
          "type": "table",
          "table": {
            "columns": [
              {
                "title": "Navn"
              },
              {
                "title": "Fødselsnr.",
                "align": "RIGHT"
              },
              {
                "title": "Startdato i perioden",
                "align": "RIGHT"
              },
              {
                "title": "Sluttdato i perioden",
                "align": "RIGHT"
              },
              {
                "title": "Deltakelsesprosent",
                "align": "RIGHT"
              }
            ],
            "rows": [
              {
                "cells": [
                  {
                    "value": "Skjermet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "01.01.2025"
                  },
                  {
                    "value": "31.01.2025"
                  },
                  {
                    "value": "100.0",
                    "format": "PERCENT"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Ola Nordmann"
                  },
                  {
                    "value": "01010199999"
                  },
                  {
                    "value": "01.01.2025"
                  },
                  {
                    "value": "31.01.2025"
                  },
                  {
                    "value": "100.0",
                    "format": "PERCENT"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Adressebeskyttet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "01.01.2025"
                  },
                  {
                    "value": "14.01.2025"
                  },
                  {
                    "value": "50.0",
                    "format": "PERCENT"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Adressebeskyttet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "15.01.2025"
                  },
                  {
                    "value": "31.01.2025"
                  },
                  {
                    "value": "100.0",
                    "format": "PERCENT"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Adressebeskyttet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "01.01.2025"
                  },
                  {
                    "value": "14.01.2025"
                  },
                  {
                    "value": "50.0",
                    "format": "PERCENT"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Adressebeskyttet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "15.01.2025"
                  },
                  {
                    "value": "31.01.2025"
                  },
                  {
                    "value": "100.0",
                    "format": "PERCENT"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Adressebeskyttet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "01.01.2025"
                  },
                  {
                    "value": "14.01.2025"
                  },
                  {
                    "value": "50.0",
                    "format": "PERCENT"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Adressebeskyttet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "15.01.2025"
                  },
                  {
                    "value": "31.01.2025"
                  },
                  {
                    "value": "100.0",
                    "format": "PERCENT"
                  }
                ]
              }
            ]
          }
        }
      ]
    },
    {
      "title": {
        "text": "Beregnet månedsverk",
        "level": 2
      },
      "blocks": [
        {
          "type": "table",
          "table": {
            "columns": [
              {
                "title": "Navn"
              },
              {
                "title": "Fødselsnr.",
                "align": "RIGHT"
              },
              {
                "title": "Månedsverk",
                "align": "RIGHT"
              }
            ],
            "rows": [
              {
                "cells": [
                  {
                    "value": "Skjermet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "1.0"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Ola Nordmann"
                  },
                  {
                    "value": "01010199999"
                  },
                  {
                    "value": "1.0"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Adressebeskyttet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "0.75"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Adressebeskyttet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "0.75"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Adressebeskyttet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "0.75"
                  }
                ]
              }
            ]
          }
        }
      ]
    }
  ]
}
╔═ fast sats per tiltaksplass per maned/utbetalingsdetaljerFastSats ═╗
{
  "title": "Utbetalingsdetaljer",
  "subject": "Utbetaling til Nav",
  "description": "Detaljer om utbetaling for gjennomføring av Oppfølging",
  "author": "Nav",
  "sections": [
    {
      "title": {
        "text": "Detaljer om utbetaling",
        "level": 1
      }
    },
    {
      "title": {
        "text": "Innsending",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Arrangør",
              "value": "Nav (123456789)"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Dato innsendt",
              "value": "2025-01-02",
              "format": "DATE"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Tiltaksnavn",
              "value": "OPPFOLGING (2025/10000)"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Tiltakstype",
              "value": "Oppfølging"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Utbetaling",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Stengt periode",
              "value": "07.01.2025 - 13.01.2025"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Sats",
              "value": "1000",
              "currency": "NOK"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Antall månedsverk",
              "value": "4.25"
            }
          ]
        },
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Utbetalingsperiode",
              "value": "01.01.2025 - 31.01.2025"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Beløp",
              "value": "100",
              "currency": "NOK"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Betalingsinformasjon",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Kontonummer",
              "value": "1234 56 78901"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "KID-nummer",
              "value": "-"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Utbetalingsstatus",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Status",
              "value": "Overført til utbetaling"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Godkjent beløp til utbetaling",
              "value": "100",
              "currency": "NOK"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Tilsagn som er brukt til utbetaling",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "description": "Tilsagn A-1-1",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Tilsagn",
              "value": "A-1-1"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Beløp til utbetaling",
              "value": "99",
              "currency": "NOK"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Status",
              "value": "Overført til utbetaling"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Status endret",
              "value": "2025-01-03",
              "format": "DATE"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Enhet",
              "value": "Nav Sagene"
            }
          ]
        },
        {
          "type": "description-list",
          "description": "Tilsagn A-1-2",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Tilsagn",
              "value": "A-1-2"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Beløp til utbetaling",
              "value": "1",
              "currency": "NOK"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Status",
              "value": "Overført til utbetaling"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Status endret",
              "value": "2025-01-03",
              "format": "DATE"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Enhet",
              "value": "Nav Gjøvik"
            }
          ]
        }
      ]
    }
  ]
}
╔═ fast sats per tiltaksplass per maned, med kid/utbetalingsdetaljerFastSats ═╗
{
  "title": "Utbetalingsdetaljer",
  "subject": "Utbetaling til Nav",
  "description": "Detaljer om utbetaling for gjennomføring av Oppfølging",
  "author": "Nav",
  "sections": [
    {
      "title": {
        "text": "Detaljer om utbetaling",
        "level": 1
      }
    },
    {
      "title": {
        "text": "Innsending",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Arrangør",
              "value": "Nav (123456789)"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Dato innsendt",
              "value": "2025-01-02",
              "format": "DATE"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Tiltaksnavn",
              "value": "OPPFOLGING (2025/10000)"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Tiltakstype",
              "value": "Oppfølging"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Utbetaling",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Stengt periode",
              "value": "07.01.2025 - 13.01.2025"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Sats",
              "value": "1000",
              "currency": "NOK"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Antall månedsverk",
              "value": "4.25"
            }
          ]
        },
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Utbetalingsperiode",
              "value": "01.01.2025 - 31.01.2025"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Beløp",
              "value": "100",
              "currency": "NOK"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Betalingsinformasjon",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Kontonummer",
              "value": "1234 56 78901"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "KID-nummer",
              "value": "116"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Utbetalingsstatus",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Status",
              "value": "Overført til utbetaling"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Godkjent beløp til utbetaling",
              "value": "100",
              "currency": "NOK"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Tilsagn som er brukt til utbetaling",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "description": "Tilsagn A-1-1",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Tilsagn",
              "value": "A-1-1"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Beløp til utbetaling",
              "value": "99",
              "currency": "NOK"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Status",
              "value": "Overført til utbetaling"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Status endret",
              "value": "2025-01-03",
              "format": "DATE"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Enhet",
              "value": "Nav Sagene"
            }
          ]
        },
        {
          "type": "description-list",
          "description": "Tilsagn A-1-2",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Tilsagn",
              "value": "A-1-2"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Beløp til utbetaling",
              "value": "1",
              "currency": "NOK"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Status",
              "value": "Overført til utbetaling"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Status endret",
              "value": "2025-01-03",
              "format": "DATE"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Enhet",
              "value": "Nav Gjøvik"
            }
          ]
        }
      ]
    }
  ]
}
╔═ fast sats per tiltaksplass per maned, med melding til mottaker/utbetalingsdetaljerFastSats ═╗
{
  "title": "Utbetalingsdetaljer",
  "subject": "Utbetaling til Nav",
  "description": "Detaljer om utbetaling for gjennomføring av Oppfølging",
  "author": "Nav",
  "sections": [
    {
      "title": {
        "text": "Detaljer om utbetaling",
        "level": 1
      }
    },
    {
      "title": {
        "text": "Innsending",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Arrangør",
              "value": "Nav (123456789)"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Dato innsendt",
              "value": "2025-01-02",
              "format": "DATE"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Tiltaksnavn",
              "value": "OPPFOLGING (2025/10000)"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Tiltakstype",
              "value": "Oppfølging"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Utbetaling",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Stengt periode",
              "value": "07.01.2025 - 13.01.2025"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Sats",
              "value": "1000",
              "currency": "NOK"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Antall månedsverk",
              "value": "4.25"
            }
          ]
        },
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Utbetalingsperiode",
              "value": "01.01.2025 - 31.01.2025"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Beløp",
              "value": "100",
              "currency": "NOK"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Betalingsinformasjon",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Kontonummer",
              "value": "1234 56 78901"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Referanse",
              "value": "FAKTURA-ABC-123"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Utbetalingsstatus",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Status",
              "value": "Overført til utbetaling"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Godkjent beløp til utbetaling",
              "value": "100",
              "currency": "NOK"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Tilsagn som er brukt til utbetaling",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "description": "Tilsagn A-1-1",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Tilsagn",
              "value": "A-1-1"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Beløp til utbetaling",
              "value": "99",
              "currency": "NOK"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Status",
              "value": "Overført til utbetaling"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Status endret",
              "value": "2025-01-03",
              "format": "DATE"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Enhet",
              "value": "Nav Sagene"
            }
          ]
        },
        {
          "type": "description-list",
          "description": "Tilsagn A-1-2",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Tilsagn",
              "value": "A-1-2"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Beløp til utbetaling",
              "value": "1",
              "currency": "NOK"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Status",
              "value": "Overført til utbetaling"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Status endret",
              "value": "2025-01-03",
              "format": "DATE"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Enhet",
              "value": "Nav Gjøvik"
            }
          ]
        }
      ]
    }
  ]
}
╔═ journalpost-PDF utelater hele seksjonen når ingen tilsagn er valgt ═╗
{
  "title": "Utbetaling",
  "subject": "Krav om utbetaling fra Nav",
  "description": "Krav om utbetaling fra Nav",
  "author": "Tiltaksadministrasjon",
  "sections": [
    {
      "title": {
        "text": "Innsendt krav om utbetaling",
        "level": 1
      }
    },
    {
      "title": {
        "text": "Innsending",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Arrangør",
              "value": "Nav (123456789)"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Dato innsendt",
              "value": "2025-01-02",
              "format": "DATE"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Tiltaksnavn",
              "value": "OPPFOLGING (2025/10000)"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Tiltakstype",
              "value": "Oppfølging"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Utbetaling",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Stengt periode",
              "value": "07.01.2025 - 13.01.2025"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Sats",
              "value": "1000",
              "currency": "NOK"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Antall månedsverk",
              "value": "4.25"
            }
          ]
        },
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Utbetalingsperiode",
              "value": "01.01.2025 - 31.01.2025"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Beløp",
              "value": "100",
              "currency": "NOK"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Betalingsinformasjon",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Kontonummer",
              "value": "1234 56 78901"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "KID-nummer",
              "value": "-"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Det er registrert stengt hos arrangør i følgende perioder:",
        "level": 2
      },
      "blocks": [
        {
          "type": "item-list",
          "items": [
            "07.01.2025 - 13.01.2025: Stengt for ferie"
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Deltakerperioder",
        "level": 2
      },
      "blocks": [
        {
          "type": "table",
          "table": {
            "columns": [
              {
                "title": "Navn"
              },
              {
                "title": "Fødselsnr.",
                "align": "RIGHT"
              },
              {
                "title": "Startdato i perioden",
                "align": "RIGHT"
              },
              {
                "title": "Sluttdato i perioden",
                "align": "RIGHT"
              },
              {
                "title": "Deltakelsesprosent",
                "align": "RIGHT"
              }
            ],
            "rows": [
              {
                "cells": [
                  {
                    "value": "Skjermet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "01.01.2025"
                  },
                  {
                    "value": "31.01.2025"
                  },
                  {
                    "value": "100.0",
                    "format": "PERCENT"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Ola Nordmann"
                  },
                  {
                    "value": "01010199999"
                  },
                  {
                    "value": "01.01.2025"
                  },
                  {
                    "value": "31.01.2025"
                  },
                  {
                    "value": "100.0",
                    "format": "PERCENT"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Adressebeskyttet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "01.01.2025"
                  },
                  {
                    "value": "14.01.2025"
                  },
                  {
                    "value": "50.0",
                    "format": "PERCENT"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Adressebeskyttet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "15.01.2025"
                  },
                  {
                    "value": "31.01.2025"
                  },
                  {
                    "value": "100.0",
                    "format": "PERCENT"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Adressebeskyttet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "01.01.2025"
                  },
                  {
                    "value": "14.01.2025"
                  },
                  {
                    "value": "50.0",
                    "format": "PERCENT"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Adressebeskyttet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "15.01.2025"
                  },
                  {
                    "value": "31.01.2025"
                  },
                  {
                    "value": "100.0",
                    "format": "PERCENT"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Adressebeskyttet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "01.01.2025"
                  },
                  {
                    "value": "14.01.2025"
                  },
                  {
                    "value": "50.0",
                    "format": "PERCENT"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Adressebeskyttet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "15.01.2025"
                  },
                  {
                    "value": "31.01.2025"
                  },
                  {
                    "value": "100.0",
                    "format": "PERCENT"
                  }
                ]
              }
            ]
          }
        }
      ]
    },
    {
      "title": {
        "text": "Beregnet månedsverk",
        "level": 2
      },
      "blocks": [
        {
          "type": "table",
          "table": {
            "columns": [
              {
                "title": "Navn"
              },
              {
                "title": "Fødselsnr.",
                "align": "RIGHT"
              },
              {
                "title": "Månedsverk",
                "align": "RIGHT"
              }
            ],
            "rows": [
              {
                "cells": [
                  {
                    "value": "Skjermet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "1.0"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Ola Nordmann"
                  },
                  {
                    "value": "01010199999"
                  },
                  {
                    "value": "1.0"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Adressebeskyttet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "0.75"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Adressebeskyttet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "0.75"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Adressebeskyttet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "0.75"
                  }
                ]
              }
            ]
          }
        }
      ]
    }
  ]
}
╔═ journalpost-PDF viser valgte tilsagn med totalbeløp og uten deltakeropplysninger ═╗
{
  "title": "Utbetaling",
  "subject": "Krav om utbetaling fra Nav",
  "description": "Krav om utbetaling fra Nav",
  "author": "Tiltaksadministrasjon",
  "sections": [
    {
      "title": {
        "text": "Innsendt krav om utbetaling",
        "level": 1
      }
    },
    {
      "title": {
        "text": "Innsending",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Arrangør",
              "value": "Nav (123456789)"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Dato innsendt",
              "value": "2025-01-02",
              "format": "DATE"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Tiltaksnavn",
              "value": "OPPFOLGING (2025/10000)"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Tiltakstype",
              "value": "Oppfølging"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Valgte tilsagn",
        "level": 2
      },
      "blocks": [
        {
          "type": "table",
          "table": {
            "columns": [
              {
                "title": "Type"
              },
              {
                "title": "Enhet"
              },
              {
                "title": "Periode"
              },
              {
                "title": "Totalbeløp",
                "align": "RIGHT"
              }
            ],
            "rows": [
              {
                "cells": [
                  {
                    "value": "Tilsagn (A-2026/42-1)"
                  },
                  {
                    "value": "Nav Gjøvik"
                  },
                  {
                    "value": "01.01.2026 - 31.12.2026"
                  },
                  {
                    "value": "5 555 NOK"
                  }
                ]
              }
            ]
          }
        }
      ]
    },
    {
      "title": {
        "text": "Utbetaling",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Stengt periode",
              "value": "07.01.2025 - 13.01.2025"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Sats",
              "value": "1000",
              "currency": "NOK"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Antall månedsverk",
              "value": "4.25"
            }
          ]
        },
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Utbetalingsperiode",
              "value": "01.01.2025 - 31.01.2025"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.MoneyAmount",
              "label": "Beløp",
              "value": "100",
              "currency": "NOK"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Betalingsinformasjon",
        "level": 2
      },
      "blocks": [
        {
          "type": "description-list",
          "entries": [
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "Kontonummer",
              "value": "1234 56 78901"
            },
            {
              "type": "no.nav.mulighetsrommet.api.pdfgen.DescriptionListBlock.Entry.Text",
              "label": "KID-nummer",
              "value": "-"
            }
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Det er registrert stengt hos arrangør i følgende perioder:",
        "level": 2
      },
      "blocks": [
        {
          "type": "item-list",
          "items": [
            "07.01.2025 - 13.01.2025: Stengt for ferie"
          ]
        }
      ]
    },
    {
      "title": {
        "text": "Deltakerperioder",
        "level": 2
      },
      "blocks": [
        {
          "type": "table",
          "table": {
            "columns": [
              {
                "title": "Navn"
              },
              {
                "title": "Fødselsnr.",
                "align": "RIGHT"
              },
              {
                "title": "Startdato i perioden",
                "align": "RIGHT"
              },
              {
                "title": "Sluttdato i perioden",
                "align": "RIGHT"
              },
              {
                "title": "Deltakelsesprosent",
                "align": "RIGHT"
              }
            ],
            "rows": [
              {
                "cells": [
                  {
                    "value": "Skjermet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "01.01.2025"
                  },
                  {
                    "value": "31.01.2025"
                  },
                  {
                    "value": "100.0",
                    "format": "PERCENT"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Ola Nordmann"
                  },
                  {
                    "value": "01010199999"
                  },
                  {
                    "value": "01.01.2025"
                  },
                  {
                    "value": "31.01.2025"
                  },
                  {
                    "value": "100.0",
                    "format": "PERCENT"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Adressebeskyttet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "01.01.2025"
                  },
                  {
                    "value": "14.01.2025"
                  },
                  {
                    "value": "50.0",
                    "format": "PERCENT"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Adressebeskyttet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "15.01.2025"
                  },
                  {
                    "value": "31.01.2025"
                  },
                  {
                    "value": "100.0",
                    "format": "PERCENT"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Adressebeskyttet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "01.01.2025"
                  },
                  {
                    "value": "14.01.2025"
                  },
                  {
                    "value": "50.0",
                    "format": "PERCENT"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Adressebeskyttet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "15.01.2025"
                  },
                  {
                    "value": "31.01.2025"
                  },
                  {
                    "value": "100.0",
                    "format": "PERCENT"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Adressebeskyttet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "01.01.2025"
                  },
                  {
                    "value": "14.01.2025"
                  },
                  {
                    "value": "50.0",
                    "format": "PERCENT"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Adressebeskyttet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "15.01.2025"
                  },
                  {
                    "value": "31.01.2025"
                  },
                  {
                    "value": "100.0",
                    "format": "PERCENT"
                  }
                ]
              }
            ]
          }
        }
      ]
    },
    {
      "title": {
        "text": "Beregnet månedsverk",
        "level": 2
      },
      "blocks": [
        {
          "type": "table",
          "table": {
            "columns": [
              {
                "title": "Navn"
              },
              {
                "title": "Fødselsnr.",
                "align": "RIGHT"
              },
              {
                "title": "Månedsverk",
                "align": "RIGHT"
              }
            ],
            "rows": [
              {
                "cells": [
                  {
                    "value": "Skjermet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "1.0"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Ola Nordmann"
                  },
                  {
                    "value": "01010199999"
                  },
                  {
                    "value": "1.0"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Adressebeskyttet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "0.75"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Adressebeskyttet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "0.75"
                  }
                ]
              },
              {
                "cells": [
                  {
                    "value": "Adressebeskyttet"
                  },
                  {
                    "value": null
                  },
                  {
                    "value": "0.75"
                  }
                ]
              }
            ]
          }
        }
      ]
    }
  ]
}
╔═ [end of file] ═╗
