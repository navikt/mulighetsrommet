import { TilsagnService, TilsagnStatus } from "@tiltaksadministrasjon/api-client";
import { QueryKeys } from "@/api/QueryKeys";
import { useApiQuery, useApiSuspenseQuery } from "@mr/frontend-common";
import { keepPreviousData } from "@tanstack/react-query";

export function useTilsagn(id: string) {
  return useApiSuspenseQuery({
    queryKey: QueryKeys.getTilsagn(id),
    queryFn: async () => {
      return TilsagnService.getTilsagn({ path: { id } });
    },
  });
}

export function useTilsagnRequest(id: string) {
  return useApiSuspenseQuery({
    queryKey: QueryKeys.tilsagnRequest(id),
    queryFn: async () => {
      return TilsagnService.getTilsagnRequest({ path: { id } });
    },
  });
}

interface TilsagnTableFilter {
  page?: number;
  pageSize?: number;
  statuser?: TilsagnStatus[];
  kostnadssteder?: string[];
  sortering?: { sortString: string };
}

function tilsagnTableQuery(gjennomforingId: string, filter: TilsagnTableFilter) {
  const request = {
    query: {
      gjennomforingId,
      statuser: filter.statuser ?? [],
      kostnadssteder: filter.kostnadssteder ?? [],
      sort: filter.sortering?.sortString || undefined,
      page: filter.page ?? 1,
      size: filter.pageSize,
    },
  };
  return {
    queryKey: QueryKeys.getAllTilsagn(request),
    queryFn: async () => TilsagnService.getTilsagnTableData(request),
  };
}

export function useTilsagnTableData(gjennomforingId: string, filter: TilsagnTableFilter) {
  return useApiSuspenseQuery(tilsagnTableQuery(gjennomforingId, filter));
}

export function useTilsagnKostnadssteder(gjennomforingId: string, filter: TilsagnTableFilter) {
  return useApiQuery({
    ...tilsagnTableQuery(gjennomforingId, filter),
    placeholderData: keepPreviousData,
    select: (data) => data.kostnadssteder,
  });
}

export function useAktiveTilsagnTableData(gjennomforingId: string) {
  const statuser = [TilsagnStatus.GODKJENT, TilsagnStatus.TIL_GODKJENNING, TilsagnStatus.RETURNERT];
  return useApiSuspenseQuery({
    queryKey: QueryKeys.getAllTilsagn({ query: { gjennomforingId, statuser } }),
    queryFn: async () =>
      TilsagnService.getTilsagnTableData({ query: { gjennomforingId, statuser } }),
  });
}
