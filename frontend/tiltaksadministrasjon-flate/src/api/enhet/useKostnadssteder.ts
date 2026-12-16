import { QueryKeys } from "@/api/QueryKeys";
import { KodeverkService } from "@tiltaksadministrasjon/api-client";
import { useApiSuspenseQuery } from "@mr/frontend-common";

export type { RegionKostnadssteder } from "@tiltaksadministrasjon/api-client";

export function useKostnadssteder() {
  return useApiSuspenseQuery({
    queryKey: QueryKeys.kostnadssted(),
    queryFn: () => KodeverkService.getKostnadssteder(),
  });
}
