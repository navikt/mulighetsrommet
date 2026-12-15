import { BodyShort, Button, Heading, InfoCard, VStack } from "@navikt/ds-react";
import { ExclamationmarkTriangleIcon, XMarkOctagonIcon } from "@navikt/aksel-icons";
import { GjennomforingHandling } from "@tiltaksadministrasjon/api-client";
import {
  useEnkeltplassHandlinger,
  useFinnArenaEnkeltplass,
} from "@/api/gjennomforing/useMigrerEnkeltplass";
import { ArenaEnkeltplassKort } from "./ArenaEnkeltplassKort";
import { useEffect } from "react";
import { QueryErrorResetBoundary } from "@tanstack/react-query";
import { ErrorBoundary, FallbackProps } from "react-error-boundary";
import { isProblemDetail } from "@mr/frontend-common/components/error-handling/errors";

export interface ArenaEnkeltplassSokResultat {
  search: string;
  harEnkeltplasser: boolean;
}

interface Props {
  search: string;
  onResultsChange: (resultat: ArenaEnkeltplassSokResultat) => void;
}

export function ArenaEnkeltplassSok({ search, onResultsChange }: Props) {
  const { data: handlinger } = useEnkeltplassHandlinger();
  const kanMigrere = handlinger.includes(GjennomforingHandling.MIGRER_ENKELTPLASS);

  if (!kanMigrere) {
    return null;
  }

  return (
    <QueryErrorResetBoundary>
      {({ reset }) => (
        <ErrorBoundary onReset={reset} FallbackComponent={ArenaEnkeltplassSokFeil}>
          <ArenaEnkeltplassSokTreff search={search} onResultsChange={onResultsChange} />
        </ErrorBoundary>
      )}
    </QueryErrorResetBoundary>
  );
}

function ArenaEnkeltplassSokFeil({ error, resetErrorBoundary }: FallbackProps) {
  const manglerTilgang = isProblemDetail(error) && error.status === 403;

  return (
    <InfoCard data-color={manglerTilgang ? "warning" : "danger"} role="alert" className="mb-4">
      <InfoCard.Header
        icon={
          manglerTilgang ? (
            <ExclamationmarkTriangleIcon aria-hidden />
          ) : (
            <XMarkOctagonIcon aria-hidden />
          )
        }
      >
        <InfoCard.Title> Feil i søk på Arena enkeltplass </InfoCard.Title>
      </InfoCard.Header>
      <InfoCard.Content>
        <BodyShort spacing>
          {manglerTilgang
            ? error.detail
            : "Kunne ikke søke etter enkeltplasser i Arena. Prøv igjen."}
        </BodyShort>
        {!manglerTilgang && (
          <Button size="small" variant="secondary" onClick={resetErrorBoundary}>
            Prøv igjen
          </Button>
        )}
      </InfoCard.Content>
    </InfoCard>
  );
}

function ArenaEnkeltplassSokTreff({ search, onResultsChange }: Props) {
  const { data, error, isFetching } = useFinnArenaEnkeltplass(search);
  const harEnkeltplasser = data.length > 0;

  useEffect(() => {
    onResultsChange({ search, harEnkeltplasser });
    return () => onResultsChange({ search, harEnkeltplasser: false });
  }, [search, harEnkeltplasser, onResultsChange]);

  if (error && !isFetching) {
    throw error;
  }

  if (!harEnkeltplasser) {
    return null;
  }

  return (
    <VStack gap="space-24" className="my-6 px-4">
      <Heading level="2" size="small">
        Fant {data.length} {data.length === 1 ? "gjennomføring" : "gjennomføringer"} i Arena
      </Heading>
      <VStack gap="space-16">
        {data.map((kandidat) => (
          <ArenaEnkeltplassKort key={kandidat.id} kandidat={kandidat} />
        ))}
      </VStack>
    </VStack>
  );
}
