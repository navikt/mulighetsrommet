import { UtbetalingService } from "@tiltaksadministrasjon/api-client";
import { QueryKeys } from "@/api/QueryKeys";
import { useApiSuspenseQuery } from "@mr/frontend-common";
import type { UtbetalingFilterType } from "@/components/utbetaling/filter";

export function useUtbetalingerByGjennomforing(
  gjennomforingId: string,
  filter: Partial<
    Pick<
      UtbetalingFilterType,
      "statuser" | "type" | "kostnadssteder" | "sortering" | "page" | "pageSize"
    >
  >,
) {
  const request = {
    query: {
      gjennomforingId,
      statuser: filter.statuser ?? [],
      typer: filter.type ?? [],
      kostnadssteder: filter.kostnadssteder ?? [],
      sort: filter.sortering?.sortString || undefined,
      page: filter.page ?? 1,
      size: filter.pageSize,
    },
  };

  return useApiSuspenseQuery({
    queryKey: QueryKeys.utbetalingerByGjennomforing(gjennomforingId, request),
    queryFn: async () => UtbetalingService.getUtbetalinger(request),
  });
}
