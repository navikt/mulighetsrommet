import { DefaultBodyType, http, HttpResponse, PathParams } from "msw";
import {
  ArrangorflateUtbetalingDto,
  ArrangorflateUtbetalingKvittering,
  ArrangorflateUtbetalingRadDto,
  ArrangorflateUtbetalingStatus,
} from "@arrangor-utbetalinger/api-client";
import {
  utbetalingTabellOversiktAktive,
  utbetalingTabellOversiktHistoriske,
} from "./utbetalingOversiktMocks";
import {
  arrFlateUtbetaling,
  klarForGodkjenningIds,
  medUtbetalingsdetaljer,
} from "./utbetalingDetaljerMocks";
import { arrangorflateTilsagn, tilsagnTabellOversikt } from "./tilsagnMocks";
import { handlers as opprettKravHandlers } from "./opprettKrav/handlers";
import { arrangorMock } from "./opprettKrav/gjennomforingMocks";

export const handlers = [
  http.post<PathParams, DefaultBodyType>("*/api-proxy/api/arrangorflate/vedlegg/scan", () =>
    HttpResponse.json(true),
  ),
  http.get<PathParams, ArrangorflateUtbetalingRadDto[]>(
    "*/api-proxy/api/arrangorflate/utbetaling",
    ({ request }) => {
      const type = new URL(request.url).searchParams.get("type");
      if (type === "AKTIVE") {
        return HttpResponse.json(utbetalingTabellOversiktAktive);
      }
      return HttpResponse.json(utbetalingTabellOversiktHistoriske);
    },
  ),
  http.get<PathParams, ArrangorflateUtbetalingDto[]>(
    "*/api-proxy/api/arrangorflate/utbetaling/:id",
    ({ params }) => {
      const { id } = params;
      const utbetaling = arrFlateUtbetaling.find((k) => k.id === id);
      if (utbetaling?.id && klarForGodkjenningIds.includes(utbetaling.id)) {
        return HttpResponse.json({
          ...medUtbetalingsdetaljer({
            ...utbetaling,
            status: ArrangorflateUtbetalingStatus.BEHANDLES_AV_NAV,
          }),
          godkjentAvArrangorTidspunkt: new Date().toISOString(),
        });
      }
      return HttpResponse.json(utbetaling && medUtbetalingsdetaljer(utbetaling));
    },
  ),
  http.get<PathParams, string>(
    "*/api-proxy/api/arrangorflate/utbetaling/:id/sync-kontonummer",
    () => {
      const kontoNr = "12345678901";
      const expires = new Date(new Date().getTime() + 5 * 60000).toISOString(); // 5 min, NS_BINDING_ABORTED fix
      return HttpResponse.text(kontoNr, {
        headers: { Expires: expires },
      });
    },
  ),
  http.post<PathParams, ArrangorflateUtbetalingDto[]>(
    "*/api-proxy/api/arrangorflate/utbetaling/:id/godkjenn",
    () => HttpResponse.json({}),
  ),
  http.get<PathParams, ArrangorflateUtbetalingKvittering>(
    "*/api-proxy/api/arrangorflate/utbetaling/:id/kvittering",
    ({ params }) => {
      const utbetaling = arrFlateUtbetaling.find((k) => k.id === params.id);
      if (!utbetaling) {
        return new HttpResponse(null, { status: 404 });
      }

      return HttpResponse.json<ArrangorflateUtbetalingKvittering>({
        id: utbetaling.id,
        mottattDato: utbetaling.innsendtAvArrangorDato ?? utbetaling.updatedAt.slice(0, 10),
        utbetalesTidligstDato: utbetaling.utbetalesTidligstDato,
        kontonummer: utbetaling.betalingsinformasjon?.kontonummer ?? null,
      });
    },
  ),
  http.get<PathParams, ArrangorflateUtbetalingDto[]>(
    "*/api-proxy/api/arrangorflate/utbetaling/:id/tilsagn",
    ({ params }) => {
      const { id } = params;
      const utbetaling = arrFlateUtbetaling.find((u) => u.id === id);
      return HttpResponse.json(
        arrangorflateTilsagn.filter((it) => it.gjennomforing.id === utbetaling?.gjennomforing.id),
      );
    },
  ),
  http.get<PathParams, ArrangorflateUtbetalingDto[]>(
    "*/api-proxy/api/arrangorflate/utbetaling/:id/utbetalingsdetaljer",
    () =>
      HttpResponse.json(
        { type: "method-not-allowed", title: "PDF er ikke tilgjengelig i Demo", status: "405" },
        { status: 405 },
      ),
  ),
  http.get<PathParams, boolean>(
    "*/api-proxy/api/arrangorflate/arrangor/:orgnr/features",
    ({ request }) => {
      const query = new URL(request.url).searchParams;
      const toggleEnabled = !query
        .getAll("feature")
        .includes("ARRANGORFLATE_OPPRETT_UTBETALING_ANNEN_AVTALT_PPRIS");
      return HttpResponse.json(toggleEnabled);
    },
  ),
  http.get("*/api-proxy/api/arrangorflate/tilsagn", () => HttpResponse.json(tilsagnTabellOversikt)),
  http.get<PathParams, ArrangorflateUtbetalingDto[]>(
    "*/api-proxy/api/arrangorflate/tilsagn/:id",
    ({ params }) => {
      const { id } = params;
      return HttpResponse.json(arrangorflateTilsagn.find((k) => k.id === id));
    },
  ),
  http.get<PathParams, string[]>("*/api-proxy/api/arrangorflate/orgnr-tilganger", () =>
    HttpResponse.json([arrangorMock.organisasjonsnummer]),
  ),
  ...opprettKravHandlers,
];
