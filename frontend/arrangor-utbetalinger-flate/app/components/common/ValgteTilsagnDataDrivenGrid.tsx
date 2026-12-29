import { getDataElement } from "@mr/frontend-common/components/datadriven/DataElement";
import { getComparableValue } from "@mr/frontend-common/components/datadriven/util";
import { parseDate } from "@mr/frontend-common/utils/date";
import { compare } from "@mr/frontend-common/utils/utils";
import { Heading } from "@navikt/ds-react";
import { DataGrid } from "@navikt/ds-react/PREVIEW";
import { DataDrivenTableDto, DataElement } from "@arrangor-utbetalinger/api-client";
import { useDataGridSort } from "~/hooks/useDataGridSort";

export function ValgteTilsagnDataDrivenGrid({ data }: { data: DataDrivenTableDto }) {
  type Rad = { id: string; cells: Partial<Record<string, DataElement | null>> };
  const rader: Rad[] = data.rows.map((rad, indeks) => ({ id: String(indeks), cells: rad.cells }));

  function sorteringsverdi(celle: DataElement | null | undefined) {
    if (!celle) return null;
    if (celle.type === "DATA_ELEMENT_MONEY_AMOUNT") {
      return celle.value == null ? null : Number(celle.value);
    }
    if (celle.type === "DATA_ELEMENT_PERIODE") {
      return parseDate(celle.start)?.getTime() ?? null;
    }
    return getComparableValue(celle);
  }

  const kolonner: DataGrid.Columns<Rad> = data.columns.map((kolonne) => ({
    id: kolonne.key,
    header: kolonne.label ?? kolonne.key,
    align: kolonne.align,
    isRowHeader: false,
    isSortable: kolonne.sortable,
    bodyCell: (rad) => {
      const celle = rad.cells[kolonne.key];
      return celle ? getDataElement(celle) : null;
    },
  }));
  const sortering = Object.fromEntries(
    data.columns.map(({ key }) => [
      key,
      (a: Rad, b: Rad) => compare(sorteringsverdi(a.cells[key]), sorteringsverdi(b.cells[key])),
    ]),
  );
  const { sortedData, sortState, handleSortOrderChange } = useDataGridSort(rader, sortering);

  return (
    <>
      <Heading id="valgte-tilsagn" level="3" size="medium" spacing>
        Valgte tilsagn
      </Heading>
      <DataGrid columns={kolonner} data={sortedData} getRowId={(rad) => rad.id}>
        <DataGrid.Table<Rad>
          aria-labelledby="valgte-tilsagn"
          layout="auto"
          sorting={{ sortOrder: sortState, onSortOrderChange: handleSortOrderChange }}
        />
      </DataGrid>
    </>
  );
}
