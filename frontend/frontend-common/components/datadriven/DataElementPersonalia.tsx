import { EarthIcon, EyeSlashIcon, ShieldLockIcon } from "@navikt/aksel-icons";
import { BodyShort, HStack, VStack } from "@navikt/ds-react";
import {
  DataElementPersonalia as DataElementPersonaliaType,
  DataElementPersonaliaGradering,
} from "./types";

export function DataElementPersonalia({ data }: { data: DataElementPersonaliaType }) {
  function graderingVisning() {
    const visning = getGraderingVisning(data.gradering);
    if (!visning) {
      return null;
    }
    const { Ikon, label } = visning;
    return (
      <HStack align="center" gap="space-4" wrap={false}>
        <Ikon aria-hidden="true" color="var(--ax-text-warning-decoration)" fontSize="1.25rem" />
        <BodyShort>{label}</BodyShort>
      </HStack>
    );
  }

  return (
    <VStack>
      <HStack align="center" gap="space-8" wrap={false}>
        <BodyShort weight="semibold">{data.navn}</BodyShort>
        {graderingVisning()}
      </HStack>
      {data.norskIdent && <BodyShort>{data.norskIdent}</BodyShort>}
    </VStack>
  );
}

function getGraderingVisning(gradering: DataElementPersonaliaGradering | null) {
  switch (gradering) {
    case DataElementPersonaliaGradering.STRENGT_FORTROLIG_ADRESSE:
      return { Ikon: ShieldLockIcon, label: "Strengt fortrolig adresse" };
    case DataElementPersonaliaGradering.STRENGT_FORTROLIG_UTLAND:
      return { Ikon: ShieldLockIcon, label: "Strengt fortrolig utland" };
    case DataElementPersonaliaGradering.FORTROLIG_ADRESSE:
      return { Ikon: ShieldLockIcon, label: "Fortrolig adresse" };
    case DataElementPersonaliaGradering.SKJERMING:
      return { Ikon: EyeSlashIcon, label: "Skjermet" };
    case DataElementPersonaliaGradering.GEOGRAFISK:
      return { Ikon: EarthIcon, label: "Du har ikke tilgang til brukerens geografiske område" };
    case null:
      return null;
  }
}
