import { Accordion, Heading, VStack } from "@navikt/ds-react";
import {
  ArrangorflateUtbetalingDto,
  UtbetalingsdetaljerDto,
} from "@arrangor-utbetalinger/api-client";
import { DataDetails } from "@mr/frontend-common";
import { MetadataHGrid } from "@mr/frontend-common/components/datadriven/Metadata";
import { UtbetalingsdetaljerSection } from "./Utbetalingsdetaljer";

interface Props {
  detaljer: UtbetalingsdetaljerDto;
  linjer: ArrangorflateUtbetalingDto["linjer"];
}

export default function UtbetalingStatusList({ detaljer, linjer }: Props) {
  return (
    <VStack gap="space-16">
      <UtbetalingsdetaljerSection detaljer={detaljer.status} />
      {detaljer.avbrytelse && <UtbetalingsdetaljerSection detaljer={detaljer.avbrytelse} />}
      {detaljer.tilsagn.length > 0 && (
        <>
          <Heading size="small" level="4">
            {detaljer.tilsagnHeader}
          </Heading>
          <Accordion>
            {detaljer.tilsagn.map((detaljerTilsagn, index) => {
              const tilsagnId = getTilsagnId(detaljerTilsagn);
              const tilsagnLinje = linjer.find((linje) => linje.tilsagn.id === tilsagnId);
              const kostnadssted = tilsagnLinje?.tilsagn.kostnadssted;

              return (
                <Accordion.Item key={index}>
                  <Accordion.Header>{detaljerTilsagn.header}</Accordion.Header>
                  <Accordion.Content>
                    <DataDetails entries={detaljerTilsagn.entries} />
                    {kostnadssted && (
                      <MetadataHGrid
                        label="Kostnadssted"
                        value={`${kostnadssted.navn} (${kostnadssted.enhetsnummer})`}
                      />
                    )}
                  </Accordion.Content>
                </Accordion.Item>
              );
            })}
          </Accordion>
        </>
      )}
    </VStack>
  );
}

function getTilsagnId(detaljer: UtbetalingsdetaljerDto["tilsagn"][number]): string | undefined {
  for (const entry of detaljer.entries) {
    if (entry.label !== "Tilsagn" || entry.value?.type !== "DATA_ELEMENT_LINK") {
      continue;
    }

    const match = entry.value.href.match(
      /^\/[^/]+\/tilsagn\/([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})$/,
    );
    if (match) {
      return match[1];
    }
  }

  return undefined;
}
