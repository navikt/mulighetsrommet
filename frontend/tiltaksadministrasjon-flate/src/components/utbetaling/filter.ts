import { z } from "zod";
import { UtbetalingType, type UtbetalingStatusDtoType } from "@tiltaksadministrasjon/api-client";
import { createFilterStateAtom } from "@/filter/filter-state";
import { createFilterValidator } from "@mr/frontend-common/utils/filter-validator";
import { createSorteringProps } from "@/api/atoms";
import { atom } from "jotai/vanilla";
import { atomFamily } from "jotai-family";

export const UtbetalingFilterSchema = z.object({
  statuser: z.array(z.custom<UtbetalingStatusDtoType>()),
  kostnadssteder: z.array(z.string()),
  type: z.array(z.enum(UtbetalingType)),
  sortering: createSorteringProps(z.string()),
  page: z.number(),
  pageSize: z.number(),
});

export type UtbetalingFilterType = z.infer<typeof UtbetalingFilterSchema>;

const defaultUtbetalingFilter: UtbetalingFilterType = {
  statuser: [],
  kostnadssteder: [],
  type: [],
  sortering: {
    sortString: "",
    tableSort: {
      orderBy: "",
      direction: "none",
    },
  },
  page: 1,
  pageSize: 15,
};

export const UtbetalingFilterStateAtomFamily = atomFamily((gjennomforingId: string) =>
  createFilterStateAtom<UtbetalingFilterType>(
    `Utbetaling-filter-${gjennomforingId}`,
    defaultUtbetalingFilter,
    createFilterValidator(UtbetalingFilterSchema),
  ),
);

export const utbetalingFilterAccordionAtom = atom<string[]>(["statuser"]);
