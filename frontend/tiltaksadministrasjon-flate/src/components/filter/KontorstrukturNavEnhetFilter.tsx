import { CheckboxDropdownGroup } from "@mr/frontend-common";
import { Kontorstruktur, KontorstrukturKontortype } from "@tiltaksadministrasjon/api-client";

interface Props {
  value: string[];
  onChange: (value: string[]) => void;
  regioner: Kontorstruktur[];
}

export function KontorstrukturNavEnhetFilter({ value, onChange, regioner }: Props) {
  const groups = toCheckboxGroups(regioner);
  return (
    <CheckboxDropdownGroup legend="Nav-enheter" value={value} onChange={onChange} items={groups} />
  );
}

function toCheckboxGroups(regioner: Kontorstruktur[]) {
  return regioner.map(({ region, kontorer }) => {
    return {
      id: region.enhetsnummer,
      navn: region.navn,
      items: [
        ...(region.egenskaper.includes(NavEnhetEgenskap.TILGJENGELIG_I_MODIA)
          ? [{ id: region.enhetsnummer, navn: region.navn, erStandardvalg: true }]
          : []),
        ...kontorer.map((enhet) => ({
          id: enhet.enhetsnummer,
          navn: enhet.navn,
          erStandardvalg:
            !region.egenskaper.includes(NavEnhetEgenskap.TILGJENGELIG_I_MODIA) ||
            enhet.type === KontorstrukturKontortype.LOKAL,
        })),
      ],
    };
  });
}
import { NavEnhetEgenskap } from "@tiltaksadministrasjon/api-client";
