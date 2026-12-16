import { useSuspenseQuery } from "@tanstack/react-query";
import {
  ArrangorflateService,
  ArrangorflateFilterDirection,
  ArrangorflateTilsagnFilterOrderBy,
  GetArrangorflateTilsagnRaderData,
} from "@arrangor-utbetalinger/api-client";
import { useCallback } from "react";
import { queryClient } from "~/api/client";
import { queryKeys } from "~/api/queryKeys";
import { useAtom } from "jotai";
import { sessionAtom } from "~/utils/session-atom";

const PAGE_SIZE = 25;

export type ArrangorflateTilsagnFilter = NonNullable<GetArrangorflateTilsagnRaderData["query"]>;

function defaultFilter(): ArrangorflateTilsagnFilter {
  return {
    page: 1,
    size: PAGE_SIZE,
    orderBy: ArrangorflateTilsagnFilterOrderBy.SLUTT_DATO,
    direction: ArrangorflateFilterDirection.DESC,
  };
}

const filterAtom = sessionAtom("arrangorflate-tilsagn-filter", defaultFilter());

export function useArrangorflateTilsagnRader() {
  const [filter, setFilter] = useAtom(filterAtom);

  const updateSearch = useCallback(
    (val: string) => {
      const trimmedValue = val.trim();
      if (filter.search !== trimmedValue)
        setFilter((old) => ({ ...old, search: trimmedValue || undefined }));
    },
    [filter.search, setFilter],
  );

  return {
    ...useSuspenseQuery({
      queryKey: queryKeys.tilsagnRader(filter),
      queryFn: async () => {
        const result = await ArrangorflateService.getArrangorflateTilsagnRader({
          query: filter,
          client: queryClient,
        });
        if (result.error) {
          throw result.error;
        }
        return result.data;
      },
    }),
    filter,
    setFilter,
    updateSearch,
  };
}
