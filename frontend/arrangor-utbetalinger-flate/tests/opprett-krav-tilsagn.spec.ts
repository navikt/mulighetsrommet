import { expect, Page, test } from "@playwright/test";
import {
  OpprettKravData,
  OpprettKravVeiviserSteg,
  TilsagnStatus,
  TilsagnType,
  Tiltakskode,
  Valuta,
} from "@arrangor-utbetalinger/api-client";

const opprettKravData: OpprettKravData = {
  steg: [
    { type: OpprettKravVeiviserSteg.INFORMASJON, navn: "Innsendingsinformasjon", order: 1 },
    { type: OpprettKravVeiviserSteg.UTBETALING, navn: "Utbetalingsinformasjon", order: 2 },
    { type: OpprettKravVeiviserSteg.OPPSUMMERING, navn: "Oppsummering", order: 3 },
  ],
  innsendingSteg: {
    guidePanel: null,
    definisjonsListe: [],
    velgTilsagnEnabled: true,
    datoVelger: {
      type: "DatoVelgerSelect",
      periodeForslag: [{ start: "2026-01-01", slutt: "2026-02-01" }],
    },
    tilsagn: [
      {
        id: "df4553e5-6a42-4a21-85a1-e0db8b5cb70a",
        tiltakstype: {
          navn: "Jobbklubb",
          tiltakskode: Tiltakskode.JOBBKLUBB,
        },
        gjennomforing: {
          id: "54d0d2af-f329-480d-a427-30de446fea10",
          navn: "Testtiltak",
          lopenummer: "2026/10000",
        },
        arrangor: {
          id: "cc04c391-d733-4762-8208-b0dd4387a126",
          navn: "Testarrangør",
          organisasjonsnummer: "123456789",
        },
        kostnadssted: { navn: "Nav Sagene", enhetsnummer: "0314" },
        type: TilsagnType.INVESTERING,
        periode: { start: "2026-01-01", slutt: "2026-02-01" },
        status: TilsagnStatus.GODKJENT,
        bruktBelop: { belop: 0, valuta: Valuta.NOK },
        gjenstaendeBelop: { belop: 10000, valuta: Valuta.NOK },
        beregning: { header: null, entries: [] },
        bestillingsnummer: "A-2026/10000-1",
        beskrivelse: null,
        deltakere: [{ navn: "Testdeltaker", norskIdent: null }],
      },
    ],
  },
  utbetalingSteg: { kontonummer: "10002427740", valuta: Valuta.NOK },
  vedleggSteg: { guidePanel: null, minAntallVedlegg: 0 },
};

async function apneOpprettKrav(page: Page, velgTilsagnEnabled: boolean) {
  await page.route(
    "**/api-proxy/api/arrangorflate/arrangor/123456789/gjennomforing/54d0d2af-f329-480d-a427-30de446fea10/opprett-krav",
    (route) =>
      route.fulfill({
        json: {
          ...opprettKravData,
          innsendingSteg: { ...opprettKravData.innsendingSteg, velgTilsagnEnabled },
        },
      }),
  );

  await page.goto("/123456789/opprett-krav/54d0d2af-f329-480d-a427-30de446fea10");
  await page.getByLabel("Hvilken periode gjelder kravet for?").selectOption("0");
  await expect(page.getByRole("columnheader", { name: "Deltakere", exact: true })).toBeVisible();
  await expect(
    page.getByRole("row").filter({ hasText: "A-2026/10000-1" }).getByText("Testdeltaker"),
  ).toBeVisible();
}

test("krever et valgt tilsagn før brukeren kan gå videre", async ({ page }) => {
  await apneOpprettKrav(page, true);
  const tilsagnRad = page.getByRole("row").filter({ hasText: "A-2026/10000-1" });
  await expect(tilsagnRad.getByRole("checkbox")).not.toBeChecked();

  await page.getByRole("button", { name: "Neste", exact: true }).click();

  await expect(page.getByRole("heading", { name: "Innsendingsinformasjon" })).toBeVisible();
  await expect(page.getByRole("heading", { name: "Utbetalingsinformasjon" })).toHaveCount(0);
  await expect(
    page.locator("#valgteTilsagn").getByText("Du må velge minst ett tilsagn", { exact: true }),
  ).toBeVisible();
  const feillenke = page.getByRole("link", { name: "Du må velge minst ett tilsagn" });
  await expect(feillenke).toHaveAttribute("href", "#valgteTilsagn");
  await feillenke.click();
  await expect(page.locator("#valgteTilsagn")).toBeFocused();

  await tilsagnRad.getByRole("checkbox").check();
  await page.getByRole("button", { name: "Neste", exact: true }).click();

  await expect(page.getByRole("heading", { name: "Utbetalingsinformasjon" })).toBeVisible();
  await expect(page.getByText("Du må velge minst ett tilsagn", { exact: true })).toHaveCount(0);
});

test("krever ikke et valgt tilsagn når tilsagnsvalg er deaktivert", async ({ page }) => {
  await apneOpprettKrav(page, false);
  await expect(
    page.getByRole("row").filter({ hasText: "A-2026/10000-1" }).getByRole("checkbox"),
  ).toHaveCount(0);

  await page.getByRole("button", { name: "Neste", exact: true }).click();

  await expect(page.getByRole("heading", { name: "Utbetalingsinformasjon" })).toBeVisible();
  await expect(page.getByText("Du må velge minst ett tilsagn", { exact: true })).toHaveCount(0);
});
