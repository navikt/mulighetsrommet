import { BodyShort, HStack, VStack } from "@navikt/ds-react";
import { graderingVisning as getGraderingVisning } from "../personalia/graderingVisning";
import { DataElementPersonalia as DataElementPersonaliaType } from "./types";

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
