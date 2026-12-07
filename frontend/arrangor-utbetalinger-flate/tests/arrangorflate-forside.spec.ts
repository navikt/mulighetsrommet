import { test, expect, Page } from "@playwright/test";
import AxeBuilder from "@axe-core/playwright";
import {
  TilsagnStatus,
  type ArrangorflateNavEnhetDto,
  type ArrangorflateTilsagnRadDto,
} from "@arrangor-utbetalinger/api-client";

test.beforeEach(async ({ page }) => {
  await page.setViewportSize({ width: 1920, height: 1920 });
  await page.goto("/");
});

const sjekkUU = async (page: Page) => {
  const accessibilityScanResults = await new AxeBuilder({ page })
    .disableRules(["svg-img-alt"])
    .withTags(["wcag2a", "wcag2aa", "wcag21a", "wcag21aa"])
    .analyze();

  expect(accessibilityScanResults.violations).toEqual([]);
};

test("Kan navigere til forsiden", async ({ page }) => {
  await page.goto("/");
  await expect(page).toHaveTitle("Utbetalinger til tiltaksarrangør");
  await expect(page.getByRole("heading", { name: "Oversikt over innsendinger" })).toBeVisible();

  await sjekkUU(page);
});

test("Kan navigere gjennom hele innsendingen", async ({ page }) => {
  await page.goto("/");
  await page.getByRole("link", { name: "Start innsending" }).first().click();

  await expect(page.getByRole("heading", { name: "Innsendingsinformasjon" })).toBeVisible();
  await sjekkUU(page);

  await page.getByRole("button", { name: "Neste" }).click();
  await expect(page.getByRole("heading", { name: "Deltakere" })).toBeVisible();
  await expect(
    page.getByText(
      "Hvis noen av opplysningene om deltakerne ikke stemmer må dere sende forslag til Nav om endring via Deltakeroversikten. Opplysninger om deltakerne må være riktig oppdatert før dere sender inn kravet.",
    ),
  ).toBeVisible();
  await sjekkUU(page);

  await page.getByRole("button", { name: "Neste" }).click();
  await expect(page.getByRole("heading", { name: "Betalingsinformasjon" })).toBeVisible();
  await sjekkUU(page);

  await page.getByRole("button", { name: "Neste" }).click();
  await expect(page.getByRole("heading", { name: "Oppsummering" })).toBeVisible();
  await page
    .getByRole("checkbox", {
      name: "Det erklæres herved at alle opplysninger er gitt i henhold til de faktiske forhold",
    })
    .check();
  await sjekkUU(page);
  //await page.getByRole("button", { name: "Bekreft og send inn" }).click();
  //await expect(page.getByRole("heading", { name: "Innsendingen er mottatt" })).toBeVisible();

  //await sjekkUU(page);
});

const organisasjonsnummer = "12345678901";

const tilsagnRader: ArrangorflateTilsagnRadDto[] = [
  {
    id: "ad77762c-eebb-4623-be6d-0c64da79f2dd",
    organisasjonsnummer,
    tiltakTypeNavn: "Arbeidsforberedende trening",
    tiltakNavn: "Tilsagnstest Sagene",
    arrangorNavn: "Testarrangør",
    kostnadssted: { navn: "Nav Sagene", enhetsnummer: "0314" },
    periode: { start: "2025-01-01", slutt: "2025-12-31" },
    tilsagnType: "Tilsagn",
    bestillingsnummer: "A-TEST-0314",
    status: TilsagnStatus.GODKJENT,
  },
  {
    id: "5b08cd43-102e-4845-889e-99c5de2bc252",
    organisasjonsnummer,
    tiltakTypeNavn: "Avklaring",
    tiltakNavn: "Tilsagnstest Ullern",
    arrangorNavn: "Testarrangør",
    kostnadssted: { navn: "Nav Ullern", enhetsnummer: "0335" },
    periode: { start: "2025-01-01", slutt: "2025-11-30" },
    tilsagnType: "Tilsagn",
    bestillingsnummer: "A-TEST-0335",
    status: TilsagnStatus.GODKJENT,
  },
  {
    id: "a7e0df87-f37e-4f6a-92d6-a25a1cded9e7",
    organisasjonsnummer,
    tiltakTypeNavn: "Arbeidsforberedende trening",
    tiltakNavn: "Tilsagnstest Alna",
    arrangorNavn: "Testarrangør",
    kostnadssted: { navn: "Nav Alna", enhetsnummer: "0326" },
    periode: { start: "2025-01-01", slutt: "2025-10-31" },
    tilsagnType: "Tilsagn",
    bestillingsnummer: "A-TEST-0326",
    status: TilsagnStatus.GODKJENT,
  },
];

test("Tilsagnsoversikten viser kostnadssted og detaljene for valgt tilsagn", async ({ page }) => {
  await page.route("**/api-proxy/api/arrangorflate/tilsagn**", async (route) => {
    const url = new URL(route.request().url());
    if (url.pathname === "/api-proxy/api/arrangorflate/tilsagn") {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        json: {
          pagination: { totalCount: tilsagnRader.length, pageSize: 25, totalPages: 1 },
          data: tilsagnRader,
        },
      });
      return;
    }

    const id = url.pathname.split("/").pop();
    const kostnadssted = tilsagnRader.find((rad) => rad.id === id)?.kostnadssted;
    if (!kostnadssted) {
      await route.continue();
      return;
    }

    const response = await route.fetch();
    const tilsagn = (await response.json()) as { kostnadssted: ArrangorflateNavEnhetDto };
    tilsagn.kostnadssted = kostnadssted;
    await route.fulfill({ response, json: tilsagn });
  });

  await page.setViewportSize({ width: 1280, height: 900 });
  await page.goto("/?forside-tab=tilsagnsoversikt");

  const search = page.getByRole("searchbox", { name: "Søk i tilsagn" });
  await expect(
    page.getByText("Tiltaksnavn, arrangør, periode, tilsagn, kostnadssted"),
  ).toBeVisible();
  const searchRequest = page.waitForRequest((request) => {
    const url = new URL(request.url());
    return (
      url.pathname === "/api-proxy/api/arrangorflate/tilsagn" &&
      url.searchParams.get("search") === "Sagene"
    );
  });
  await search.fill("Sagene");
  await searchRequest;

  const costCenterHeader = page.getByRole("columnheader", { name: "Kostnadssted" });
  await expect(costCenterHeader).toBeVisible();
  await expect(costCenterHeader.getByRole("button")).toHaveCount(1);

  const headerTexts = (
    await page.getByRole("row").first().getByRole("columnheader").allTextContents()
  ).map((text) => text.trim());
  expect(headerTexts.indexOf("Tilsagn")).toBeGreaterThanOrEqual(0);
  expect(headerTexts.indexOf("Kostnadssted")).toBe(headerTexts.indexOf("Tilsagn") + 1);
  expect(headerTexts.indexOf("Status")).toBe(headerTexts.indexOf("Kostnadssted") + 1);

  const kostnadsstedSortAsc = page.waitForRequest((request) => {
    const url = new URL(request.url());
    return (
      url.pathname === "/api-proxy/api/arrangorflate/tilsagn" &&
      url.searchParams.get("orderBy") === "KOSTNADSSTED" &&
      url.searchParams.get("direction") === "ASC"
    );
  });
  await costCenterHeader.getByRole("button").click();
  await kostnadsstedSortAsc;

  const kostnadsstedSortDesc = page.waitForRequest((request) => {
    const url = new URL(request.url());
    return (
      url.pathname === "/api-proxy/api/arrangorflate/tilsagn" &&
      url.searchParams.get("orderBy") === "KOSTNADSSTED" &&
      url.searchParams.get("direction") === "DESC"
    );
  });
  await costCenterHeader.getByRole("button").click();
  await kostnadsstedSortDesc;

  for (const rad of tilsagnRader) {
    const row = page.getByRole("row").filter({ hasText: rad.bestillingsnummer });
    await expect(row).toContainText(rad.kostnadssted.navn);

    const detailsLink = row.getByRole("link", {
      name: `Se detaljer om ${rad.tilsagnType} (${rad.bestillingsnummer})`,
    });
    await detailsLink.focus();
    await page.keyboard.press("Enter");
    await expect(
      page.getByText(`${rad.kostnadssted.navn} (${rad.kostnadssted.enhetsnummer})`, {
        exact: true,
      }),
    ).toBeVisible();

    await page.getByRole("link", { name: "Tilbake til tilsagnsoversikt" }).click();
    await expect(costCenterHeader).toBeVisible();
  }
});

test("Utbetalingsdetaljer kobler kostnadssted til riktig tilsagn-ID", async ({ page }) => {
  const utbetalingId = "e48f9b35-855f-43aa-8b4d-a669013df34b";
  const tilsagnA = "11111111-1111-4111-8111-111111111111";
  const tilsagnB = "22222222-2222-4222-8222-222222222222";
  const manglendeTilsagn = "33333333-3333-4333-8333-333333333333";
  const baseUrl = `/api-proxy/api/arrangorflate/utbetaling/${utbetalingId}`;

  await page.route(`**${baseUrl}`, async (route) => {
    const response = await route.fetch();
    const utbetaling = (await response.json()) as {
      linjer: unknown[];
      detaljer: {
        tilsagn: Array<{ header: string; entries: Array<Record<string, unknown>> }>;
      };
    };
    const baseTilsagn = utbetaling.detaljer.tilsagn[0];
    const detaljerForTilsagn = (id: string, header: string) => ({
      header,
      entries: baseTilsagn.entries.map((entry) => {
        if (entry.label !== "Tilsagn") return entry;
        const value = entry.value as Record<string, unknown>;
        return {
          ...entry,
          value: {
            ...value,
            text: header,
            href: `/${organisasjonsnummer}/tilsagn/${id}`,
            digest: id,
          },
        };
      }),
    });

    utbetaling.linjer = [
      {
        id: "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa",
        tilsagn: {
          id: tilsagnA,
          bestillingsnummer: "A-TEST-LINJE-A",
          kostnadssted: { navn: "Nav Sagene", enhetsnummer: "0314" },
        },
        status: "UTBETALT",
        statusSistOppdatert: "2025-05-15T11:03:22.772767",
        pris: { belop: 100, valuta: "NOK" },
      },
      {
        id: "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb",
        tilsagn: {
          id: tilsagnB,
          bestillingsnummer: "A-TEST-LINJE-B",
          kostnadssted: { navn: "Nav Ullern", enhetsnummer: "0335" },
        },
        status: "UTBETALT",
        statusSistOppdatert: "2025-05-15T11:03:22.772767",
        pris: { belop: 200, valuta: "NOK" },
      },
    ];
    utbetaling.detaljer.tilsagn = [
      detaljerForTilsagn(tilsagnB, "Tilsagn TEST-B"),
      detaljerForTilsagn(tilsagnA, "Tilsagn TEST-A"),
      detaljerForTilsagn(manglendeTilsagn, "Tilsagn uten linje"),
    ];

    await route.fulfill({ response, json: utbetaling });
  });

  await page.setViewportSize({ width: 390, height: 844 });
  await page.goto(`/${organisasjonsnummer}/utbetaling/${utbetalingId}/detaljer`);

  const tilsagnBHeader = page.getByRole("button", { name: "Tilsagn TEST-B", exact: true });
  const tilsagnBContentId = await tilsagnBHeader.getAttribute("aria-controls");
  expect(tilsagnBContentId).not.toBeNull();
  await tilsagnBHeader.focus();
  await page.keyboard.press("Enter");
  await expect(page.locator(`[id="${tilsagnBContentId}"]`)).toContainText("Nav Ullern (0335)");

  const tilsagnAHeader = page.getByRole("button", { name: "Tilsagn TEST-A", exact: true });
  const tilsagnAContentId = await tilsagnAHeader.getAttribute("aria-controls");
  expect(tilsagnAContentId).not.toBeNull();
  await tilsagnAHeader.focus();
  await page.keyboard.press("Enter");
  await expect(page.locator(`[id="${tilsagnAContentId}"]`)).toContainText("Nav Sagene (0314)");

  const unmatchedHeader = page.getByRole("button", { name: "Tilsagn uten linje", exact: true });
  const unmatchedContentId = await unmatchedHeader.getAttribute("aria-controls");
  expect(unmatchedContentId).not.toBeNull();
  await unmatchedHeader.focus();
  await page.keyboard.press("Enter");
  const unmatchedContent = page.locator(`[id="${unmatchedContentId}"]`);
  await expect(unmatchedContent).toBeVisible();
  await expect(unmatchedContent).not.toContainText("Nav Sagene (0314)");
  await expect(unmatchedContent).not.toContainText("Nav Ullern (0335)");
  await expect(unmatchedContent).not.toContainText("Nav Alna (0326)");
});
