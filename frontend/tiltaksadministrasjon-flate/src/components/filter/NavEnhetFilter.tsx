import { CheckboxDropdownGroup } from "@mr/frontend-common";
import { useKontorstruktur } from "@/api/enhet/useKontorstruktur";
import { navEnhetFilterGrupper } from "./navEnhetFilterGrupper";

interface Props {
  value: string[];
  onChange: (value: string[]) => void;
}

export function NavEnhetFilter({ value, onChange }: Props) {
  const { data: regioner } = useKontorstruktur();
  return (
    <CheckboxDropdownGroup
      legend="Nav-enheter"
      value={value}
      onChange={onChange}
      items={navEnhetFilterGrupper(regioner)}
    />
  );
}
