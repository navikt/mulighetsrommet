import { test, expect, Page } from "@playwright/test";
import AxeBuilder from "@axe-core/playwright";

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

test("Bevarer søk ved bytte av fane", async ({ page }) => {
  await page.goto("/");

  const search = page.getByRole("searchbox", { name: "Søk i utbetalinger" });
  await search.fill("tiltakstekst");
  await page.getByRole("tab", { name: "Historiske" }).click();
  await page.getByRole("tab", { name: "Aktive" }).click();

  await expect(search).toHaveValue("tiltakstekst");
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
  await page.getByRole("button", { name: "Bekreft og send inn" }).click();
  const mottattHeading = page.locator("#innsending-table-header");
  await expect(mottattHeading).toHaveText("Innsendingen er mottatt");
  await expect(mottattHeading).toBeVisible();

  await sjekkUU(page);
});

test("Tilsagnsoversikten viser kostnadssted og detaljene for valgt tilsagn", async ({ page }) => {
  await page.setViewportSize({ width: 1280, height: 900 });
  await page.goto("/?forside-tab=tilsagnsoversikt");

  const alnaRow = page.getByRole("row").filter({ hasText: "A-2025/11073-1" });
  await expect(alnaRow.getByText("Nav Alna", { exact: true })).toBeVisible();
  const sageneRow = page.getByRole("row").filter({ hasText: "A-2025/11073-2" });
  await expect(sageneRow.getByText("Nav Sagene", { exact: true })).toBeVisible();
  const ullernRow = page.getByRole("row").filter({ hasText: "A-2025/11147-2" });
  await expect(ullernRow.getByText("Nav Ullern", { exact: true })).toBeVisible();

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

  const detailsLink = alnaRow.getByRole("link", {
    name: "Se detaljer om Tilsagn (A-2025/11073-1)",
  });
  await detailsLink.focus();
  await page.keyboard.press("Enter");
  await expect(page).toHaveURL("/123456789/tilsagn/ad77762c-eebb-4623-be6d-0c64da79f2dd");
  await expect(page.getByRole("heading", { name: "Detaljer for tilsagn" })).toBeVisible();
  await expect(page.getByText("Nav Alna", { exact: true })).toBeVisible();
});

test("Utbetalingsdetaljer viser kostnadssted per tilsagn", async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 });
  await page.goto("/123456789/utbetaling/e48f9b35-855f-43aa-8b4d-a669013df34b/detaljer");

  const tilsagnKnapp = page.getByRole("button", { name: "Tilsagn A-2025/11073-1", exact: true });
  await tilsagnKnapp.focus();
  await page.keyboard.press("Enter");
  await expect(tilsagnKnapp).toHaveAttribute("aria-expanded", "true");
  const kostnadssted = page.getByText("Nav Sagene", { exact: true });
  await expect(kostnadssted).toBeVisible();

  await page.keyboard.press("Enter");
  await expect(tilsagnKnapp).toHaveAttribute("aria-expanded", "false");
  await expect(kostnadssted).not.toBeVisible();
});
