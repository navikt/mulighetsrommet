import { UtbetalingService } from "@tiltaksadministrasjon/api-client";
import { useApiSuspenseQuery } from "@mr/frontend-common";

export async function fetchVedleggPdfBlob(
  utbetalingId: string,
  dokumentInfoId: string,
): Promise<Blob> {
  const result = await UtbetalingService.getUtbetalingVedleggPdf({
    path: { id: utbetalingId, dokumentInfoId },
  });
  return result.data as Blob;
}

export function useVedleggForUtbetaling(utbetalingId: string) {
  return useApiSuspenseQuery({
    queryKey: ["utbetalingVedlegg", utbetalingId],
    queryFn: async () => UtbetalingService.getUtbetalingVedleggData({ path: { id: utbetalingId } }),
  });
}
