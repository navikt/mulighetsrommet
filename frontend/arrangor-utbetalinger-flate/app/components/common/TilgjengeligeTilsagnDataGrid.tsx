import { VStack, BodyShort, HGrid, Link } from "@navikt/ds-react";
import { DataGrid } from "@navikt/ds-react/PREVIEW";
import { Link as ReactRouterLink } from "react-router";
import { ArrangorflateTilsagnDto } from "@arrangor-utbetalinger/api-client";
import { tekster } from "../../tekster";
import { formaterPeriode } from "@mr/frontend-common/utils/date";
import { formaterValuta, formaterValutaBelop } from "@mr/frontend-common/utils/utils";
import { SortComparators, useDataGridSort } from "~/hooks/useDataGridSort";
import { pathTo } from "~/utils/navigation";

const collator = new Intl.Collator("nb", {
  numeric: true,
});

const sortComparators: SortComparators<ArrangorflateTilsagnDto> = {
  type: (a, b) => {
    const typeComparison = collator.compare(
      tekster.bokmal.tilsagn.tilsagntype(a.type),
      tekster.bokmal.tilsagn.tilsagntype(b.type),
    );

    return typeComparison || collator.compare(a.bestillingsnummer, b.bestillingsnummer);
  },

  periode: (a, b) =>
    a.periode.start.localeCompare(b.periode.start) ||
    a.periode.slutt.localeCompare(b.periode.slutt),

  kostnadssted: (a, b) => collator.compare(a.kostnadssted.navn, b.kostnadssted.navn),

  totalbelop: (a, b) => {
    const aTotal = a.gjenstaendeBelop.belop + a.bruktBelop.belop;
    const bTotal = b.gjenstaendeBelop.belop + b.bruktBelop.belop;

    return aTotal - bTotal;
  },

  gjenstaendeBelop: (a, b) => a.gjenstaendeBelop.belop - b.gjenstaendeBelop.belop,

  deltakere: (a, b) => {
    const commonLength = Math.min(a.deltakere.length, b.deltakere.length);

    for (let index = 0; index < commonLength; index++) {
      const aDeltaker = a.deltakere[index];
      const bDeltaker = b.deltakere[index];

      const comparison =
        collator.compare(aDeltaker.navn ?? "", bDeltaker.navn ?? "") ||
        collator.compare(aDeltaker.norskIdent ?? "", bDeltaker.norskIdent ?? "");

      if (comparison !== 0) {
        return comparison;
      }
    }

    return a.deltakere.length - b.deltakere.length;
  },
};

const columns: DataGrid.Columns<ArrangorflateTilsagnDto> = [
  {
    id: "deltakere",
    header: "Deltakere",
    bodyCell: ({ deltakere }) => (
      <>
        {deltakere.length === 1 && (
          <VStack gap="space-2">
            <BodyShort>{deltakere[0].navn}</BodyShort>
            <BodyShort size="small">{deltakere[0].norskIdent ?? "-"}</BodyShort>
          </VStack>
        )}
        {deltakere.length > 1 && <BodyShort>{deltakere.length} deltakere</BodyShort>}
      </>
    ),
    width: { autoResizeOnce: true },
    isSortable: true,
  },
  {
    id: "type",
    isRowHeader: true,
    header: "Type",
    bodyCell: ({ type, bestillingsnummer, id, arrangor }) => (
      <Link
        as={ReactRouterLink}
        to={pathTo.tilsagn(arrangor.organisasjonsnummer, id)}
        target="_blank"
        rel="noopener noreferrer"
      >
        <VStack>
          <BodyShort>{tekster.bokmal.tilsagn.tilsagntype(type)}</BodyShort>
          <BodyShort size="small">{bestillingsnummer}</BodyShort>
        </VStack>
      </Link>
    ),
    width: { autoResizeOnce: true },
    isSortable: true,
  },
  {
    id: "kostnadssted",
    header: "Enhet",
    bodyCell: ({ kostnadssted }) => `${kostnadssted.navn}`,
    width: { autoResizeOnce: true },
    isSortable: true,
  },
  {
    id: "periode",
    header: "Periode",
    bodyCell: ({ periode }) => formaterPeriode(periode),
    width: { autoResizeOnce: true },
    isSortable: true,
  },
  {
    id: "totalbelop",
    header: "Totalbeløp",
    bodyCell: ({ bruktBelop, gjenstaendeBelop }) =>
      formaterValuta(gjenstaendeBelop.belop + bruktBelop.belop, bruktBelop.valuta),
    width: { autoResizeOnce: true },
    isSortable: true,
    align: "right",
  },
  {
    id: "gjenstaendeBelop",
    header: "Gjenstaende beløp",
    bodyCell: ({ gjenstaendeBelop }) => formaterValutaBelop(gjenstaendeBelop),
    width: { autoResizeOnce: true },
    isSortable: true,
    align: "right",
  },
];

interface TilgjengeligeTilsagnDataGridProps {
  tilsagn: ArrangorflateTilsagnDto[];
  selectionMode: DataGrid.Selection["mode"];
  onValgtTilsagnChange?: (ids: string[]) => void;
  valgteTilsagn?: string[];
}

export function TilgjengeligeTilsagnDataGrid({
  tilsagn,
  selectionMode,
  onValgtTilsagnChange,
  valgteTilsagn = [],
}: TilgjengeligeTilsagnDataGridProps) {
  const harDeltakere = tilsagn.some((row) => row.deltakere.length > 0);
  const synligeKolonner = columns.filter((column) => column.id !== "deltakere" || harDeltakere);

  const { sortedData, sortState, handleSortOrderChange } = useDataGridSort<ArrangorflateTilsagnDto>(
    tilsagn,
    sortComparators,
    [
      {
        columnId: "deltakere",
        direction: "asc",
      },
    ],
  );
  return (
    <DataGrid
      columns={synligeKolonner}
      data={sortedData}
      getRowId={(row) => row.id}
      selection={{
        mode: selectionMode,
        onSelectedRowIdsChange: onValgtTilsagnChange,
        selectedRowIds: valgteTilsagn,
      }}
    >
      <DataGrid.Table<ArrangorflateTilsagnDto>
        layout="auto"
        detailsPanel={{
          isRowExpandable: (row) => row.deltakere.length > 1 || Boolean(row.beskrivelse?.trim()),
          getContent: (row) => (
            <VStack gap="space-16" padding="space-16">
              {row.deltakere.length > 1 && (
                <VStack gap="space-4">
                  <BodyShort weight="semibold">Deltakere</BodyShort>
                  <HGrid
                    as="ul"
                    columns={{ xs: 1, sm: 2, lg: 3 }}
                    gap="space-16"
                    margin="space-0"
                    style={{ listStyle: "none" }}
                  >
                    {row.deltakere
                      .toSorted((a, b) => collator.compare(a.navn ?? "", b.navn ?? ""))
                      .map((deltaker, index) => (
                        <li key={index}>
                          <VStack gap="space-2">
                            <BodyShort>{deltaker.navn}</BodyShort>
                            <BodyShort size="small">{deltaker.norskIdent ?? "-"}</BodyShort>
                          </VStack>
                        </li>
                      ))}
                  </HGrid>
                </VStack>
              )}
              {row.beskrivelse?.trim() && (
                <VStack gap="space-4">
                  <BodyShort weight="semibold">Beskrivelse</BodyShort>
                  <BodyShort style={{ whiteSpace: "pre-wrap", overflowWrap: "anywhere" }}>
                    {row.beskrivelse}
                  </BodyShort>
                </VStack>
              )}
            </VStack>
          ),
        }}
        sorting={{
          allowMultiSort: true,
          sortOrder: harDeltakere
            ? sortState
            : sortState.filter((sort) => sort.columnId !== "deltakere"),
          onSortOrderChange: handleSortOrderChange,
        }}
      />
    </DataGrid>
  );
}
