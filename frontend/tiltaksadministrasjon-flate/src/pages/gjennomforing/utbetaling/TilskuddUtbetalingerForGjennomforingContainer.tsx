import { BodyShort, Box, HStack, InfoCard, VStack } from "@navikt/ds-react";
import { useRequiredParams } from "@/hooks/useRequiredParams";
import { useTilskuddUtbetalingerByGjennomforing } from "@/api/utbetaling/useTilskuddUtbetalingerByGjennomforing";
import { TilskuddUtbetalingTable } from "@/components/utbetaling/TilskuddUtbetalingTable";
import { formaterValutaBelop } from "@mr/frontend-common/utils/utils";
import { Valuta } from "@tiltaksadministrasjon/api-client";
import { InformationSquareIcon } from "@navikt/aksel-icons";

export function TilskuddUtbetalingerForGjennomforingContainer() {
  const { gjennomforingId } = useRequiredParams(["gjennomforingId"]);
  const { data: utbetalinger } = useTilskuddUtbetalingerByGjennomforing(gjennomforingId);

  return (
    <Box marginBlock="space-8">
      {utbetalinger.length > 0 ? (
        <VStack gap="space-8">
          <TilskuddUtbetalingTable gjennomforingId={gjennomforingId} utbetalinger={utbetalinger} />
          <HStack gap="space-8">
            <BodyShort weight="semibold">Totalt beløp:</BodyShort>
            <BodyShort weight="semibold">
              {formaterValutaBelop({
                belop: utbetalinger.reduce((acc, t) => (t.belopUtbetalt?.belop ?? 0) + acc, 0),
                valuta: Valuta.NOK,
              })}
            </BodyShort>
          </HStack>
        </VStack>
      ) : (
        <InfoCard data-color="info">
          <InfoCard.Message icon={<InformationSquareIcon aria-hidden />}>
            Det finnes ingen utbetalinger for dette tiltaket
          </InfoCard.Message>
        </InfoCard>
      )}
    </Box>
  );
}
