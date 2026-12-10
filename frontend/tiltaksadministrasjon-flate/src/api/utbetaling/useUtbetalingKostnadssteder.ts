import { UtbetalingService } from "@tiltaksadministrasjon/api-client";
import { QueryKeys } from "@/api/QueryKeys";
import { useApiSuspenseQuery } from "@mr/frontend-common";

export function useUtbetalingKostnadssteder(gjennomforingId: string) {
  return useApiSuspenseQuery({
    queryKey: QueryKeys.utbetalingKostnadssteder(gjennomforingId),
    queryFn: async () =>
      UtbetalingService.getUtbetalingKostnadssteder({ query: { gjennomforingId } }),
  });
}
