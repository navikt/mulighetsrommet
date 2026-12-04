import { CheckboxDropdownGroup, FilterAccordion } from "@mr/frontend-common";
import { useAtom } from "jotai";
import { addOrRemove } from "@mr/frontend-common/utils/utils";
import { Accordion } from "@navikt/ds-react";
import { UtbetalingStatusDtoType } from "@tiltaksadministrasjon/api-client";
import { KostnadsstedFilter } from "./KostnadsstedFilter";
import { CheckboxList } from "./CheckboxList";
import { UTBETALING_STATUS_OPTIONS, UTBETALING_TYPE_OPTIONS } from "@/utils/filterUtils";
import { type FilterKilde } from "@/sporing/useUmami";
import { useUtbetalingKostnadssteder } from "@/api/utbetaling/useUtbetalingKostnadssteder";
import {
  utbetalingFilterAccordionAtom,
  UtbetalingFilterType,
} from "@/components/utbetaling/filter";

interface Props {
  gjennomforingId: string;
  filter: UtbetalingFilterType;
  updateFilter: (values: Partial<UtbetalingFilterType>, kilde?: FilterKilde) => void;
}

const statusGrupper: {
  id: string;
  navn: string;
  statuser: UtbetalingStatusDtoType[];
}[] = [
  {
    id: "pa-vent",
    navn: "På vent",
    statuser: [
      UtbetalingStatusDtoType.VENTER_PA_ARRANGOR,
      UtbetalingStatusDtoType.BLOKKERT_FOR_INNSENDING,
    ],
  },
  {
    id: "under-behandling",
    navn: "Under behandling",
    statuser: [
      UtbetalingStatusDtoType.KLAR_TIL_BEHANDLING,
      UtbetalingStatusDtoType.TIL_GODKJENNING,
      UtbetalingStatusDtoType.RETURNERT,
      UtbetalingStatusDtoType.TIL_AVBRYTELSE,
    ],
  },
  {
    id: "utbetalt",
    navn: "Utbetalt",
    statuser: [
      UtbetalingStatusDtoType.OVERFORT_TIL_UTBETALING,
      UtbetalingStatusDtoType.DELVIS_UTBETALT,
      UtbetalingStatusDtoType.UTBETALT,
    ],
  },
  {
    id: "avbrutt",
    navn: "Avbrutt",
    statuser: [UtbetalingStatusDtoType.AVBRUTT_AV_ARRANGOR, UtbetalingStatusDtoType.AVBRUTT_AV_NAV],
  },
];

export function UtbetalingFilter({ filter, updateFilter, gjennomforingId }: Props) {
  const { data: kostnadssteder } = useUtbetalingKostnadssteder(gjennomforingId);
  const handleTypeChange = (type: (typeof UTBETALING_TYPE_OPTIONS)[number]["value"]) => {
    updateFilter({
      type: addOrRemove(filter.type, type),
      page: 1,
    });
  };
  const handleSelectAllTypes = (checked: boolean) => {
    const type = checked ? UTBETALING_TYPE_OPTIONS.map((t) => t.value) : [];
    updateFilter({ type, page: 1 }, checked ? "velg_alle" : "fjern_alle");
  };
  const [accordionsOpen, setAccordionsOpen] = useAtom(utbetalingFilterAccordionAtom);

  const toggleAccordion = (key: string) => {
    setAccordionsOpen([...addOrRemove(accordionsOpen, key)]);
  };

  const handleKostnadsstederChange = (kostnadssteder: string[]) => {
    updateFilter({ kostnadssteder, page: 1 });
  };

  return (
    <Accordion size="small">
      <FilterAccordion
        tittel="Status"
        antallValgteFilter={filter.statuser.length}
        open={accordionsOpen.includes("statuser")}
        onClick={() => toggleAccordion("statuser")}
      >
        <CheckboxDropdownGroup
          legend="Status"
          items={statusGrupper.map(({ id, navn, statuser }) => ({
            id,
            navn,
            items: UTBETALING_STATUS_OPTIONS.filter(({ value }) => statuser.includes(value))
              .sort((a, b) => a.label.localeCompare(b.label))
              .map(({ label, value }) => ({
                id: value,
                navn: label,
                erStandardvalg: true,
              })),
          }))}
          value={filter.statuser}
          onChange={(statuser, change) => {
            updateFilter(
              {
                statuser: UTBETALING_STATUS_OPTIONS.filter(({ value }) =>
                  statuser.includes(value),
                ).map(({ value }) => value),
                page: 1,
              },
              change?.type === "group"
                ? change.checked
                  ? "velg_alle"
                  : "fjern_alle"
                : "enkeltvalg",
            );
          }}
        />
      </FilterAccordion>
      <FilterAccordion
        tittel="Type"
        antallValgteFilter={filter.type.length}
        open={accordionsOpen.includes("type")}
        onClick={() => toggleAccordion("type")}
      >
        <CheckboxList
          onSelectAll={handleSelectAllTypes}
          items={UTBETALING_TYPE_OPTIONS}
          isChecked={(type) => filter.type.includes(type)}
          onChange={handleTypeChange}
        />
      </FilterAccordion>
      <FilterAccordion
        tittel="Kostnadssted"
        open={accordionsOpen.includes("kostnadssted")}
        onClick={() => toggleAccordion("kostnadssted")}
      >
        <KostnadsstedFilter
          value={filter.kostnadssteder}
          tilgjengeligeKostnadssteder={kostnadssteder}
          onChange={handleKostnadsstederChange}
        />
      </FilterAccordion>
    </Accordion>
  );
}
