import { KafkaConsumerRecord, ScheduledTask, KafkaTopicConsumer } from "../domain";
import toast from "react-hot-toast";
import { ErrorToast } from "../components/Toast";

export class ApiError extends Error {
  constructor(
    public status: number,
    public statusText: string,
    message: string,
  ) {
    super(message);
  }
}

export enum ApiBase {
  ARENA_ADAPTER = "/mulighetsrommet-arena-adapter",
  MR_API = "/mulighetsrommet-api/api/intern/maam",
  TILTAKSHISTORIKK = "/tiltakshistorikk/maam",
  TILTAKSOKONOMI = "/tiltaksokonomi/maam",
}

export const getKafkaConsumers = (base: ApiBase) =>
  fetch(`${base}/kafka/consumers`, {
    method: "GET",
    headers: getDefaultHeaders(),
  })
    .then(parseJson)
    .catch((error) => toastError("Klarte ikke laste Kafka-consumere", error));

export const getFailedKafkaConsumerRecords = async (
  base: ApiBase,
): Promise<KafkaConsumerRecord[]> =>
  fetch(`${base}/kafka/failed-records`, {
    method: "GET",
    headers: getDefaultHeaders(),
  })
    .then(parseJson)
    .catch((error) => toastError("Klarte ikke laste failed kafka consumer records", error));

export interface RetryFailedKafkaRecord {
  id: number;
  topic: string;
  executionTime: Date;
}

export const deleteFailedKafkaRecord = (
  base: ApiBase,
  record: Pick<KafkaConsumerRecord, "id" | "topic">,
) =>
  fetch(`${base}/kafka/failed-records`, {
    method: "DELETE",
    headers: {
      ...getDefaultHeaders(),
      "content-type": "application/json",
    },
    body: JSON.stringify({ id: record.id, topic: record.topic }),
  })
    .then(checkOk)
    .then(() => {
      toast.success("Kafka record deleted");
      return true;
    })
    .catch((error) => {
      toastError("Failed to delete Kafka record", error);
      return false;
    });

export const putRetryFailedKafkaRecord = (base: ApiBase, payload: RetryFailedKafkaRecord) =>
  fetch(`${base}/kafka/failed-records`, {
    method: "PUT",
    headers: {
      ...getDefaultHeaders(),
      "content-type": "application/json",
    },
    body: JSON.stringify({
      ...payload,
      executionTime: payload.executionTime.toISOString().substring(0, 19),
    }),
  })
    .then(checkOk)
    .then(() => toast.success("Topics oppdatert"))
    .catch((error) => toastError("Klarte ikke oppdatere topics", error));

export const getArenaTables = () =>
  fetch(`${ApiBase.ARENA_ADAPTER}/arena-tables`, {
    method: "GET",
    headers: getDefaultHeaders(),
  })
    .then(parseJson)
    .catch((error) => toastError("Klarte ikke laste ArenaTables", error));

export const putKafkaConsumerRunningState = (base: ApiBase, consumers: KafkaTopicConsumer[]) =>
  fetch(`${base}/kafka/consumers`, {
    method: "PUT",
    headers: {
      ...getDefaultHeaders(),
      "content-type": "application/json",
    },
    body: JSON.stringify(consumers),
  })
    .then(checkOk)
    .then(() => toast.success("Kafka-consumere oppdatert"))
    .catch((error) => toastError("Klarte ikke oppdatere Kafka-consumere", error));

export const getFailedScheduledTasks = async (base: ApiBase): Promise<ScheduledTask[]> =>
  fetch(`${base}/tasks/scheduled/failed`, {
    method: "GET",
    headers: getDefaultHeaders(),
  })
    .then(parseJson)
    .catch((error) => toastError("Klarte ikke laste failed shceduled tasks", error));

export interface RetryScheduledTask {
  taskName: string;
  taskInstance: string;
  executionTime: Date;
}

export const deleteFailedScheduledTask = (
  base: ApiBase,
  task: Pick<ScheduledTask, "taskName" | "taskInstance">,
) =>
  fetch(`${base}/tasks/scheduled`, {
    method: "DELETE",
    headers: {
      ...getDefaultHeaders(),
      "content-type": "application/json",
    },
    body: JSON.stringify({ taskName: task.taskName, taskInstance: task.taskInstance }),
  })
    .then(checkOk)
    .then(() => {
      toast.success("Scheduled task deleted");
      return true;
    })
    .catch((error) => {
      toastError("Failed to delete scheduled task", error);
      return false;
    });

export const postRetryScheduledTask = (base: ApiBase, payload: RetryScheduledTask) =>
  fetch(`${base}/tasks/scheduled/retry`, {
    method: "POST",
    headers: {
      ...getDefaultHeaders(),
      "content-type": "application/json",
    },
    body: JSON.stringify({
      ...payload,
      executionTime: payload.executionTime.toISOString().substring(0, 19),
    }),
  })
    .then(checkOk)
    .then(() => toast.success("Den e' go' 🎉"))
    .catch((error) => toastError("Klarte ikke oppdatere skedulert tid", error));

export const replayEvents = (arenaTable: string | null, status: string | null) =>
  fetch(`${ApiBase.ARENA_ADAPTER}/events/replay`, {
    method: "PUT",
    headers: {
      ...getDefaultHeaders(),
      "content-type": "application/json",
    },
    body: JSON.stringify({
      table: arenaTable,
      status,
    }),
  })
    .then(checkOk)
    .then(() => toast.success("Gjenspilling startet"))
    .catch((error) => toastError("Klarte ikke starte gjenspilling av events", error));

export const replayEvent = (arenaTable: string, arenaId: string) =>
  fetch(`${ApiBase.ARENA_ADAPTER}/event/replay`, {
    method: "PUT",
    headers: {
      ...getDefaultHeaders(),
      "content-type": "application/json",
    },
    body: JSON.stringify({
      table: arenaTable,
      arenaId: arenaId,
    }),
  })
    .then(checkOk)
    .then(() => toast.success("Event gjenspilt"))
    .catch((error) => {
      toastError(
        `Klarte ikke starte gjenspille event med table=${arenaTable} id=${arenaId}`,
        error,
      );
    });

export const deleteEvents = async (arenaTable: string, arenaIds: string) => {
  const arenaIdsAsList = arenaIds
    .split(/[,\s]/)
    .map((id) => id.trim())
    .filter((id) => id.length);

  return fetch(`${ApiBase.ARENA_ADAPTER}/events`, {
    method: "DELETE",
    headers: {
      ...getDefaultHeaders(),
      "content-type": "application/json",
    },
    body: JSON.stringify({
      table: arenaTable,
      arenaIds: arenaIdsAsList,
    }),
  })
    .then(checkOk)
    .then(() => toast.success("Events slettet"))
    .catch((error) => toastError("Klarte ikke slette events", error));
};

export type MrApiTask =
  | "initial-load-tiltakstyper"
  | "initial-load-gjennomforinger"
  | "republish-opprett-bestilling"
  | "republish-opprett-faktura"
  | "sync-navansatte"
  | "sync-utdanning"
  | "generate-utbetaling"
  | "regenerer-utbetaling"
  | "beregn-utbetaling"
  | "sync-arrangorer"
  | "backfill-arrangor"
  | "sync-gjennomforing-avtale-fts"
  | "hel-ved-utbetaling"
  | "generer-utbetalingskrav-november-2026";

export const runTask = (base: ApiBase, task: MrApiTask, input?: object) =>
  fetch(`${base}/tasks/${task}`, {
    method: "POST",
    headers: {
      ...getDefaultHeaders(),
      "content-type": "application/json",
    },
    body: input ? JSON.stringify(input) : undefined,
  })
    .then(parseJson)
    .then((response) => {
      if ("id" in response) {
        return toast.success(`Scheduled task '${task}': ${response.id}`);
      }

      const message = "message" in response ? response.message : "OK";
      return toast.success(`Executed task '${task}': ${message}`);
    })
    .catch((error) => {
      toastError(`Failed to execute task '${task}'`, error);
    });

function getDefaultHeaders(): Record<string, string> {
  return {
    Accept: "application/json",
    "Nav-Consumer-Id": "MAAM",
  };
}

function toastError(message: string, error: ApiError | Error) {
  toast.error(() => <ErrorToast title={message} error={error} />);
}

async function checkOk(response: Response) {
  if (!response.ok) {
    throw new ApiError(response.status, response.statusText, await response.text());
  }
}

async function parseJson(response: Response) {
  if (!response.ok) {
    throw new ApiError(response.status, response.statusText, await response.text());
  }

  return response.json();
}
