import { addOrRemove } from "@mr/frontend-common/utils/utils";
import { FilterTagsContainer } from "@mr/frontend-common";
import { Chips } from "@navikt/ds-react/Chips";
import { UTBETALING_STATUS_OPTIONS, UTBETALING_TYPE_OPTIONS } from "@/utils/filterUtils";
import { KostnadsstedFilterTag } from "./KostnadsstedFilterTag";
import type { FilterKilde } from "@/sporing/useUmami";
import type { UtbetalingStatusDtoType } from "@tiltaksadministrasjon/api-client";
import { UtbetalingFilterType } from "../utbetaling/filter";

interface Props {
  filter: UtbetalingFilterType;
  updateFilter: (values: Partial<UtbetalingFilterType>, kilde?: FilterKilde) => void;
  filterOpen: boolean;
}

export function UtbetalingFilterTags({ filter, updateFilter, filterOpen }: Props) {
  const removeStatus = (status: UtbetalingStatusDtoType) => {
    updateFilter({
      statuser: addOrRemove(filter.statuser, status),
      page: 1,
    });
  };

  return (
    <FilterTagsContainer filterOpen={filterOpen} setTagsHeight={() => {}}>
      <Chips>
        {filter.kostnadssteder.length > 0 && (
          <KostnadsstedFilterTag
            kostnadssteder={filter.kostnadssteder}
            onClose={() => updateFilter({ kostnadssteder: [], page: 1 })}
            sporingskontekst="Utbetaling"
          />
        )}
        {filter.statuser.map((status) => (
          <Chips.Removable key={status} onClick={() => removeStatus(status)}>
            {UTBETALING_STATUS_OPTIONS.find((o) => status === o.value)?.label || status}
          </Chips.Removable>
        ))}
        {filter.type.map((type) => (
          <Chips.Removable
            key={type}
            onClick={() => updateFilter({ type: addOrRemove(filter.type, type), page: 1 })}
          >
            {UTBETALING_TYPE_OPTIONS.find((o) => type === o.value)?.label || type}
          </Chips.Removable>
        ))}
      </Chips>
    </FilterTagsContainer>
  );
}
