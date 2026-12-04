import { expect, test, type Page } from "@playwright/test";
import { sjekkUU } from "./utils";

const kommentarUtbetalingId = "123e4567-e89b-12d3-a456-426614174000";
const kommentarGjennomforingId = "a7d63fb0-4366-412c-84b7-7c15518ee361";

async function openUtbetalingForKommentar(page: Page) {
  await page.goto(
    `/gjennomforinger/${kommentarGjennomforingId}/utbetalinger/${kommentarUtbetalingId}`,
  );
  await expect(page.getByTestId("linje-table")).toBeVisible();
  await expect(page.getByRole("textbox", { name: "Utbetales", exact: true })).toHaveCount(2);
  await expect(
    page.getByRole("button", { name: "Send til godkjenning", exact: true }),
  ).toBeVisible();
}

async function interceptInnsending(page: Page): Promise<unknown[]> {
  const requests: unknown[] = [];
  page.on("request", (request) => {
    if (
      request.method() === "PUT" &&
      new URL(request.url()).pathname === "/api/tiltaksadministrasjon/utbetalingslinjer"
    ) {
      requests.push(request.postDataJSON());
    }
  });
  return requests;
}

async function expectInnsendtKommentar(requests: unknown[], kommentar: string | null) {
  await expect.poll(() => requests.length).toBe(1);
  expect(requests[0]).toMatchObject({ kommentarTilArrangor: kommentar });
  expect(requests[0]).not.toHaveProperty("begrunnelseMindreBetalt");
}

test.describe("Utbetalinger detaljer", () => {
  test.beforeEach(async ({ page }) => {
    // Navigate to the gjennomforinger page
    await page.goto("/gjennomforinger");
    // Wait for the gjennomforinger table to load
    await page.waitForSelector("table");

    // Click on the first gjennomføring's name (tiltaksnavn column)
    const firstGjennomforing = page.locator("tr").nth(1).locator("td").nth(0); // Assuming name is in the second column
    await firstGjennomforing.click();

    // Wait for the gjennomføring details page to load
    await page.waitForSelector("h2");

    // Click on the "Utbetalinger" tab
    await page.locator("button", { hasText: "Utbetalinger" }).click();
  });
  test("should navigate to utbetalinger and select a TIL_GODKJENNING utbetaling", async ({
    page,
  }) => {
    // Wait for the utbetalinger table to load
    await expect(page.getByTestId("utbetaling-table")).toBeVisible();

    // Find the row with status Til godkjenning
    const returnertUtbetalingRow = page
      .getByTestId("utbetaling-table")
      .locator("tr")
      .filter({ hasText: "Til godkjenning" })
      .first();
    await expect(returnertUtbetalingRow).toBeVisible();

    // Click on the "Behandle" link within that row
    await returnertUtbetalingRow.locator("a", { hasText: "Behandle" }).click();

    // Verify we're on the utbetaling details page
    await expect(page.getByTestId("utbetaling-til-utbetaling")).toBeVisible();

    // Verify the utbetaling linjer are displayed
    await expect(page.locator("a:has-text('A-2025/123')")).toBeVisible();
    await expect(page.getByTestId("linje-table")).toBeVisible();

    // Verify that Godkjenn og Send i retur buttons are visible
    await expect(page.locator("tr button", { hasText: /^Godkjenn$/ })).toBeVisible();
    await expect(page.locator("tr button", { hasText: "Send i retur" })).toBeVisible();

    await sjekkUU(page, "utbetaling-til-utbetaling");
  });

  test("should navigate to utbetalinger and select a RETURNERT utbetaling", async ({ page }) => {
    // Wait for the utbetalinger table to load
    await expect(page.getByTestId("utbetaling-table")).toBeVisible();

    // Find the row with status RETURNERT
    const returnertUtbetalingRow = page
      .getByTestId("utbetaling-table")
      .locator("tr")
      .filter({ hasText: "RETURNERT" })
      .first();
    await expect(returnertUtbetalingRow).toBeVisible();

    // Click on the "Behandle" link within that row
    await returnertUtbetalingRow.locator("a", { hasText: "Behandle" }).click();

    // Verify we're on the utbetaling details page

    await expect(page.getByTestId("utbetaling-til-utbetaling")).toBeVisible();

    // Verify the status is displayed as RETURNERT
    //await expect(page.locator("span", { hasText: "Returnert" })).toBeVisible();

    // Verify the utbetaling linjer are displayed
    await expect(page.locator("a:has-text('A-2025/123')")).toBeVisible();
    await expect(page.getByTestId("linje-table")).toBeVisible();

    await sjekkUU(page, "utbetaling-til-utbetaling");
  });

  test("should navigate to utbetalinger and select a OVERFORT_TIL_UTBETALING utbetaling", async ({
    page,
  }) => {
    // Wait for the utbetalinger table to load
    await expect(page.getByTestId("utbetaling-table")).toBeVisible();

    // Find the row with status Overført til utbetaling
    const returnertUtbetalingRow = page
      .getByTestId("utbetaling-table")
      .locator("tr")
      .filter({ hasText: "Overført til utbetaling" })
      .first();
    await expect(returnertUtbetalingRow).toBeVisible();

    // Click on the "Detaljer" link within that row
    await returnertUtbetalingRow.locator("a", { hasText: "Detaljer" }).click();

    // Verify we're on the utbetaling details page

    await expect(page.getByTestId("utbetaling-til-utbetaling")).toBeVisible();

    // Verify the utbetaling linjer are displayed
    await expect(page.locator("a:has-text('A-2025/123')")).toBeVisible();
    await expect(page.getByTestId("linje-table")).toBeVisible();

    // Verify the status is displayed as Overført til utbetaling for the utbetalingslinje
    await expect(page.locator("td span", { hasText: "Overført til utbetaling" })).toBeVisible();

    // Verify that the user sees who has behandlet and godkjent the utbetaling
    await expect(page.locator("dt", { hasText: "Behandlet av" })).toBeVisible();
    await expect(page.locator("table dd", { hasText: "Bertil Bengtson" })).toBeVisible();
    await expect(page.locator("dt", { hasText: "Godkjent av" })).toBeVisible();
    await expect(page.locator("table dd", { hasText: "Per Haraldsen" })).toBeVisible();

    await sjekkUU(page, "utbetaling-til-utbetaling");
  });

  test.describe("kommentar ved avvik i utbetalingslinjer", () => {
    test("krever kommentar ved redusert beløp og sender bare arrangørkommentaren", async ({
      page,
    }) => {
      const requests = await interceptInnsending(page);
      await openUtbetalingForKommentar(page);

      await page.getByRole("button", { name: "Send til godkjenning", exact: true }).click();

      const modal = page.getByRole("dialog", { name: "Bekreft sending til godkjenning" });
      await expect(modal).toBeVisible();
      await expect(
        modal.getByText("Beløpet til godkjenning er mindre enn innsendt beløp"),
      ).toBeVisible();
      await expect(modal.getByRole("textbox")).toHaveCount(1);

      const kommentarFelt = modal.getByRole("textbox", {
        name: "Kommentar til arrangør (påkrevd)",
      });
      await kommentarFelt.fill("   ");
      await modal.getByRole("button", { name: "Ja, send til godkjenning" }).click();
      await expect(modal.getByText("Skriv en kommentar til arrangøren")).toBeVisible();
      await expect(kommentarFelt).toBeFocused();

      await kommentarFelt.fill("Avklart med arrangøren");
      await modal.getByRole("button", { name: "Ja, send til godkjenning" }).click();
      await expectInnsendtKommentar(requests, "Avklart med arrangøren");
    });

    test("krever kommentar når et arrangørvalgt tilsagn utelates uten redusert beløp", async ({
      page,
    }) => {
      const requests = await interceptInnsending(page);
      await openUtbetalingForKommentar(page);
      const belop = page.getByRole("textbox", { name: "Utbetales", exact: true });
      await belop.nth(1).fill("15000");
      await page.getByRole("button", { name: "Fjern", exact: true }).first().click();
      await page.getByRole("button", { name: "Send til godkjenning", exact: true }).click();

      const modal = page.getByRole("dialog", { name: "Bekreft sending til godkjenning" });
      await expect(modal).toBeVisible();
      await expect(
        modal.getByText("Beløpet til godkjenning er mindre enn innsendt beløp"),
      ).toHaveCount(0);
      await expect(
        modal.getByText("Du bruker ikke alle tilsagnene som arrangøren har valgt"),
      ).toBeVisible();
      await expect(modal.getByRole("textbox")).toHaveCount(1);

      await modal
        .getByRole("textbox", { name: "Kommentar til arrangør (påkrevd)" })
        .fill("Avtalt tilsagnsvalg");
      await modal.getByRole("button", { name: "Ja, send til godkjenning" }).click();
      await expectInnsendtKommentar(requests, "Avtalt tilsagnsvalg");
    });

    test("krever én kommentar når både beløpet reduseres og et valgt tilsagn utelates", async ({
      page,
    }) => {
      const requests = await interceptInnsending(page);
      await openUtbetalingForKommentar(page);
      await page.getByRole("button", { name: "Fjern", exact: true }).first().click();
      await page.getByRole("button", { name: "Send til godkjenning", exact: true }).click();

      const modal = page.getByRole("dialog", { name: "Bekreft sending til godkjenning" });
      await expect(modal).toBeVisible();
      await expect(
        modal.getByText("Beløpet til godkjenning er mindre enn innsendt beløp"),
      ).toBeVisible();
      await expect(
        modal.getByText("Du bruker ikke alle tilsagnene som arrangøren har valgt"),
      ).toBeVisible();
      await expect(modal.getByRole("textbox")).toHaveCount(1);

      await modal
        .getByRole("textbox", { name: "Kommentar til arrangør (påkrevd)" })
        .fill("Avvik avklart");
      await modal.getByRole("button", { name: "Ja, send til godkjenning" }).click();
      await expectInnsendtKommentar(requests, "Avvik avklart");
    });

    test("sender uten modal eller kommentar når beløpet og tilsagnene ikke avviker", async ({
      page,
    }) => {
      const requests = await interceptInnsending(page);
      await openUtbetalingForKommentar(page);
      const belop = page.getByRole("textbox", { name: "Utbetales", exact: true });
      await belop.nth(0).fill("7500");
      await belop.nth(1).fill("7500");

      await page.getByRole("button", { name: "Send til godkjenning", exact: true }).click();

      await expect(page.getByRole("dialog")).toBeHidden();
      await expectInnsendtKommentar(requests, null);
    });
  });
});
