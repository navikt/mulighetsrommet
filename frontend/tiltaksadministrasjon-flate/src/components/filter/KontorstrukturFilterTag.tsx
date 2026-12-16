import { Chips } from "@navikt/ds-react";
import { useKontorstruktur } from "@/api/enhet/useKontorstruktur";

interface Props {
  navEnheter: string[];
  onClick: () => void;
}

export function KontorstrukturFilterTag({ navEnheter, onClick }: Props) {
  const { data: regioner } = useKontorstruktur();
  const enheter = regioner.flatMap(({ region, kontorer }) => [region, ...kontorer]);
  const navn = new Map(enheter.map((enhet) => [enhet.enhetsnummer, enhet.navn]));
  const labels = navEnheter.map((id) => navn.get(id) ?? id);
  return <Chips.Removable onClick={onClick}>{tagLabel(labels)}</Chips.Removable>;
}

function tagLabel(labels: string[]) {
  const firstLabel = labels[0];
  if (labels.length > 1) {
    return `${firstLabel} +${labels.length - 1}`;
  }
  return firstLabel;
}
