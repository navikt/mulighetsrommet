import { RunTask } from "../sections/RunTask";
import KafkaConsumersOverview from "../sections/KafkaConsumersOverview.tsx";
import { ApiBase } from "../core/api.tsx";
import { BodyShort, Link } from "@navikt/ds-react";
import { TiltakstyperOrIdsForm } from "../components/forms/TiltakstyperOrIdsForm";
import { TextInputForm } from "../components/forms/TextInputForm";
import { DatePickerForm } from "../components/forms/DatePickerForm";
import FailedScheduledTasksOverview from "../sections/FailedScheduledTasksOverview.tsx";
import FailedKafkaConsumerRecordsOverview from "../sections/FailedKafkaConsumerRecordsOverview.tsx";

export function MrApi() {
  return (
    <>
      <KafkaConsumersOverview base={ApiBase.MR_API} />
      <FailedKafkaConsumerRecordsOverview base={ApiBase.MR_API} />
      <FailedScheduledTasksOverview base={ApiBase.MR_API} />

      <RunTask base={ApiBase.MR_API} task="initial-load-tiltakstyper">
        <BodyShort>Starter en initial load av alle relevante tiltakstyper.</BodyShort>
      </RunTask>

      <RunTask base={ApiBase.MR_API} task="sync-gjennomforing-avtale-fts">
        <BodyShort>Oppdater FTS for alle avtale gjennomføringer</BodyShort>
      </RunTask>

      <RunTask
        base={ApiBase.MR_API}
        task="initial-load-gjennomforinger"
        form={(props) => <TiltakstyperOrIdsForm {...props} />}
      />

      <RunTask
        base={ApiBase.MR_API}
        task="republish-opprett-bestilling"
        form={(props) => (
          <TextInputForm
            {...props}
            label="Bestillingsnummer til tilsagn"
            description="Flere bestillingsnummere kan separeres med et komma (,)"
            name="bestillingsnummer"
          />
        )}
      />

      <RunTask
        base={ApiBase.MR_API}
        task="republish-opprett-faktura"
        form={(props) => (
          <TextInputForm
            {...props}
            label="Fakturanummer til delutbetaling"
            description="Flere fakturanummer kan separeres med et komma (,)"
            name="fakturanummer"
          />
        )}
      />

      <RunTask base={ApiBase.MR_API} task={"sync-navansatte"}>
        <BodyShort>Synkroniserer Nav-ansatte fra relevante AD-grupper.</BodyShort>
      </RunTask>

      <RunTask base={ApiBase.MR_API} task={"sync-utdanning"}>
        <BodyShort>Synkroniserer data fra utdanning.no.</BodyShort>
      </RunTask>

      <RunTask
        base={ApiBase.MR_API}
        task={"sync-arrangorer"}
        form={(props) => (
          <TextInputForm
            {...props}
            label="Organisasjonsnummer til arrangør som skal synkroniseres med Brreg"
            description="Flere organisasjonsnummer kan separeres med et komma (,)"
            name="organisasjonsnummer"
          />
        )}
      />

      <RunTask base={ApiBase.MR_API} task="backfill-arrangor">
        <BodyShort>Starter batchvis synkronisering av alle norske arrangorer med Brreg.</BodyShort>
      </RunTask>

      <RunTask
        base={ApiBase.MR_API}
        task={"generate-utbetaling"}
        form={(props) => (
          <DatePickerForm
            {...props}
            label="Velg dato"
            description="Velg dato for måneden det skal genereres utbetaling for"
          />
        )}
      />

      <RunTask
        base={ApiBase.MR_API}
        task={"regenerer-utbetaling"}
        form={(props) => (
          <TextInputForm
            {...props}
            label="Utbetaling-id som skal regenereres"
            name="utbetalingId"
          />
        )}
      >
        <BodyShort>
          Regenererer en utbetaling på vegne av arrangør. Utbetalingen må være av en type som kan
          regenereres, og det kan ikke finnes en nyere ikke-avbrutt utbetaling for samme periode.
        </BodyShort>
      </RunTask>

      <RunTask
        base={ApiBase.MR_API}
        task={"beregn-utbetaling"}
        form={(props) => (
          <DatePickerForm
            {...props}
            label="Velg dato"
            description="Velg dato for måneden det skal beregnes utbetalinger for"
          />
        )}
      >
        <BodyShort>
          Beregner utbetalinger for gitt måned og genererer en rapport som inneholder forskjeller
          mellom utbetalinger i som allerede er behandlet i Tiltaksadministrasjon sammenlignet med
          ny beregning av utbetalingen.
        </BodyShort>
        <BodyShort>
          Rapporten blir tilgjengelig i en{" "}
          <Link href="https://console.cloud.google.com/storage/browser">GCP bucket</Link> når jobben
          har kjørt ferdig.
        </BodyShort>
      </RunTask>

      <RunTask base={ApiBase.MR_API} task={"hel-ved-utbetaling"}>
        <BodyShort>Produser fiktiv utbetaling record mot Hel Ved i Dev</BodyShort>
      </RunTask>

      <RunTask base={ApiBase.MR_API} task={"generer-utbetalingskrav-november-2026"}>
        <BodyShort>Generer utbetalingskrav ihht FAGSYSTEM-460369</BodyShort>
      </RunTask>
    </>
  );
}
