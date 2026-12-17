import { Heading, InlineMessage, Box, VStack } from "@navikt/ds-react";
import { ArrangorflateTilsagnDto } from "@arrangor-utbetalinger/api-client";
import { tekster } from "~/tekster";
import { TilgjengeligeTilsagnDataGrid } from "./TilgjengeligeTilsagnDataGrid";

interface TilgjengeligeTilsagnProps {
  relevanteTilsagn: ArrangorflateTilsagnDto[];
  velgTilsagnEnabled?: boolean;
  valgteTilsagnIds?: string[];
  onValgtTilsagnChange?: (tilsagnIds: string[]) => void;
}

export function TilgjengeligeTilsagn({
  relevanteTilsagn,
  velgTilsagnEnabled,
  valgteTilsagnIds,
  onValgtTilsagnChange,
}: TilgjengeligeTilsagnProps) {
  const statusText = [
    tekster.bokmal.tilsagn.innsending.tilgjengeligeTilsagn,
    velgTilsagnEnabled ? tekster.bokmal.tilsagn.innsending.velgTilgjengeligTilsagn : "",
  ].join(" ");
  return (
    <Box>
      <Heading level="3" size="medium" spacing>
        Tilgjengelige tilsagn
      </Heading>
      <VStack gap="space-16">
        <InlineMessage status="info">{statusText}</InlineMessage>
        <TilgjengeligeTilsagnDataGrid
          tilsagn={relevanteTilsagn}
          selectionMode={velgTilsagnEnabled ? "multiple" : "none"}
          onValgtTilsagnChange={onValgtTilsagnChange}
          valgteTilsagn={valgteTilsagnIds}
        />
      </VStack>
    </Box>
  );
}
