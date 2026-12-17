import { CheckboxGroupItem } from "@mr/frontend-common";
import { Kontorstruktur, NavEnhetEgenskap } from "@tiltaksadministrasjon/api-client";

export function navEnhetFilterGrupper(regioner: Kontorstruktur[]): CheckboxGroupItem[] {
  return regioner
    .map(({ region, kontorer }) => ({
      id: region.enhetsnummer,
      navn: region.navn,
      items: [
        // Fylker som selv er kostnadssted må kunne velges, ellers kan man ikke filtrere på
        // oppgaver og tilsagn med kostnadssted på fylkesnivå.
        ...(region.egenskaper.includes(NavEnhetEgenskap.KOSTNADSSTED)
          ? [{ id: region.enhetsnummer, navn: region.navn, erStandardvalg: true }]
          : []),
        ...kontorer.map((kontor) => ({
          id: kontor.enhetsnummer,
          navn: kontor.navn,
          erStandardvalg: true,
        })),
      ],
    }))
    .filter((gruppe) => gruppe.items.length > 0)
    .sort((a, b) => a.navn.localeCompare(b.navn, "nb"));
}
