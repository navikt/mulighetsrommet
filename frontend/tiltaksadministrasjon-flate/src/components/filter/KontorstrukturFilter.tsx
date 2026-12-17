import { useKontorstruktur } from "@/api/enhet/useKontorstruktur";
import { KontorstrukturNavEnhetFilter } from "@/components/filter/KontorstrukturNavEnhetFilter";

interface Props {
  value: string[];
  onChange: (value: string[]) => void;
}

export function KontorstrukturFilter({ value, onChange }: Props) {
  const { data: regioner } = useKontorstruktur();
  return <KontorstrukturNavEnhetFilter value={value} onChange={onChange} regioner={regioner} />;
}
