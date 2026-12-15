import { FilterAccordion } from "@mr/frontend-common";
import { tilsagnFilterAccordionAtom } from "../../pages/gjennomforing/tilsagn/filter";
import { useAtom } from "jotai";
import { addOrRemove } from "@mr/frontend-common/utils/utils";
import { Accordion } from "@navikt/ds-react";
import { TilsagnFilterType } from "@/pages/gjennomforing/tilsagn/filter";
import { KostnadsstedFilter } from "./KostnadsstedFilter";
import { CheckboxList } from "./CheckboxList";
import { TILSAGN_STATUS_OPTIONS } from "@/utils/filterUtils";
import { type FilterKilde } from "@/sporing/useUmami";
import { useFilterTracking } from "@/sporing/useFilterTracking";
import { useTilsagnKostnadssteder } from "@/pages/gjennomforing/tilsagn/detaljer/tilsagnDetaljerLoader";

interface Props {
  gjennomforingId: string;
  filter: TilsagnFilterType;
  updateFilter: (values: Partial<TilsagnFilterType>, kilde?: FilterKilde) => void;
}

export function TilsagnFilter({ filter, updateFilter, gjennomforingId }: Props) {
  const { data: kostnadssteder = [] } = useTilsagnKostnadssteder(gjennomforingId, filter);
  const [accordionsOpen, setAccordionsOpen] = useAtom(tilsagnFilterAccordionAtom);
  const { logAccordionEndret } = useFilterTracking("tilsagn");

  const toggleAccordion = (key: string, tittel: string) => {
    const opening = !accordionsOpen.includes(key);
    setAccordionsOpen([...addOrRemove(accordionsOpen, key)]);
    logAccordionEndret(tittel, opening);
  };

  const handleStatusChange = (status: (typeof TILSAGN_STATUS_OPTIONS)[number]["value"]) => {
    updateFilter({
      statuser: addOrRemove(filter.statuser, status),
      page: 1,
    });
  };

  const handleSelectAllStatuses = (checked: boolean) => {
    const statuser = checked ? TILSAGN_STATUS_OPTIONS.map((s) => s.value) : [];
    updateFilter({ statuser, page: 1 }, checked ? "velg_alle" : "fjern_alle");
  };

  const handleKostnadsstederChange = (kostnadssteder: string[]) => {
    updateFilter({ kostnadssteder, page: 1 });
  };

  return (
    <Accordion size="small">
      <FilterAccordion
        tittel="Status"
        antallValgteFilter={filter.statuser.length}
        open={accordionsOpen.includes("status")}
        onClick={() => toggleAccordion("status", "Status")}
      >
        <CheckboxList
          onSelectAll={handleSelectAllStatuses}
          items={TILSAGN_STATUS_OPTIONS}
          isChecked={(status) => filter.statuser.includes(status)}
          onChange={handleStatusChange}
        />
      </FilterAccordion>
      <FilterAccordion
        tittel="Kostnadssted"
        open={accordionsOpen.includes("kostnadssted")}
        onClick={() => toggleAccordion("kostnadssted", "Kostnadssted")}
      >
        <KostnadsstedFilter
          value={filter.kostnadssteder}
          tilgjengeligeKostnadssteder={kostnadssteder}
          onChange={handleKostnadsstederChange}
          sporingskontekst="tilsagn"
        />
      </FilterAccordion>
    </Accordion>
  );
}
