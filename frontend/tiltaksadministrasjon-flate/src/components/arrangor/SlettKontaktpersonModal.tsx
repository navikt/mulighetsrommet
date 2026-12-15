import { useDeleteArrangorKontaktperson } from "@/api/arrangor/useDeleteArrangorKontaktperson";
import { useKoblingerTilDokumenterForKontaktpersonHosArrangor } from "@/api/arrangor/useKoblingerTilDokumenterForKontaktpersonHosArrangor";
import { useFrikobleArrangorKontaktpersonFraAvtale } from "@/api/avtaler/useFrikobleArrangorKontaktpersonFraAvtale";
import { useFrikobleArrangorKontaktpersonFraGjennomforing } from "@/api/gjennomforing/useFrikobleArrangorKontaktpersonFraGjennomforing";
import {
  ArrangorKontaktperson,
  DokumentKoblingForKontaktperson,
  ProblemDetail,
} from "@tiltaksadministrasjon/api-client";
import { Lenke } from "@mr/frontend-common/components/lenke/Lenke";
import { VarselModal } from "@mr/frontend-common/components/varsel/VarselModal";
import { BodyShort, Button, Heading, InfoCard, Table, VStack } from "@navikt/ds-react";
import { ApiMutationResult } from "@/hooks/useApiMutation";
import { RefObject } from "react";
import { Laster } from "../laster/Laster";
import { ExclamationmarkTriangleIcon, InformationSquareIcon } from "@navikt/aksel-icons";

interface Props {
  onClose: () => void;
  kontaktperson: ArrangorKontaktperson;
  modalRef: RefObject<HTMLDialogElement | null>;
}

export function SlettKontaktpersonModal({ onClose, kontaktperson, modalRef }: Props) {
  const { data } = useKoblingerTilDokumenterForKontaktpersonHosArrangor(kontaktperson.id);
  const deleteArrangorKontaktpersonMutation = useDeleteArrangorKontaktperson(
    kontaktperson.arrangorId,
  );

  const { avtaler, gjennomforinger } = data || { avtaler: [], gjennomforinger: [] };
  const erKobletTilDokumenter = avtaler.length + gjennomforinger.length > 0;

  function slettKontaktperson() {
    deleteArrangorKontaktpersonMutation.mutate(
      {
        kontaktpersonId: kontaktperson.id,
      },
      {
        onSuccess: onClose,
      },
    );
  }

  return (
    <VarselModal
      modalRef={modalRef}
      open={!!kontaktperson}
      handleClose={onClose}
      headingText="Slett kontaktperson"
      headingIconType="error"
      body={
        !data ? (
          <Laster tekst="Henter koblinger til dokumenter..." />
        ) : (
          <>
            {deleteArrangorKontaktpersonMutation.error ? (
              <InfoCard data-color="warning">
                <InfoCard.Message icon={<ExclamationmarkTriangleIcon aria-hidden />}>
                  Klarte ikke slette kontaktperson
                </InfoCard.Message>
              </InfoCard>
            ) : erKobletTilDokumenter ? (
              <Koblingsoversikt
                kontaktperson={kontaktperson}
                avtaler={avtaler}
                gjennomforinger={gjennomforinger}
              />
            ) : null}
            <BodyShort>Er du sikker på at du vil slette kontaktpersonen?</BodyShort>
          </>
        )
      }
      secondaryButton
      primaryButton={
        <Button
          data-color="danger"
          title={
            erKobletTilDokumenter
              ? "Du må fjerne kontaktpersonen fra avtaler og/eller gjennomføringer før du kan slette hen"
              : ""
          }
          disabled={erKobletTilDokumenter}
          variant="primary"
          onClick={slettKontaktperson}
        >
          Ja, jeg vil slette kontaktpersonen
        </Button>
      }
    />
  );
}

interface KoblingsoversiktProps {
  avtaler: DokumentKoblingForKontaktperson[];
  gjennomforinger: DokumentKoblingForKontaktperson[];
  kontaktperson: ArrangorKontaktperson;
}

function Koblingsoversikt({ avtaler, gjennomforinger, kontaktperson }: KoblingsoversiktProps) {
  const frikobleFraAvtaleMutation = useFrikobleArrangorKontaktpersonFraAvtale();
  const frikobleFraGjennomforingMutation = useFrikobleArrangorKontaktpersonFraGjennomforing();
  return (
    <div>
      <p>{kontaktperson.navn} er koblet til følgende og må fjernes før hen kan slettes.</p>
      <VStack gap="space-20">
        <DokumentKoblinger
          baseUrl="avtaler"
          dokumenter={avtaler}
          kontaktperson={kontaktperson}
          frikobleMutation={frikobleFraAvtaleMutation}
        />
        <DokumentKoblinger
          baseUrl="gjennomforinger"
          dokumenter={gjennomforinger}
          kontaktperson={kontaktperson}
          frikobleMutation={frikobleFraGjennomforingMutation}
        />
      </VStack>
    </div>
  );
}

interface DokumentKoblingerProps {
  dokumenter: DokumentKoblingForKontaktperson[];
  kontaktperson: ArrangorKontaktperson;
  baseUrl: "gjennomforinger" | "avtaler";
  frikobleMutation: ApiMutationResult<
    unknown,
    ProblemDetail,
    {
      kontaktpersonId: string;
      dokumentId: string;
    },
    unknown
  >;
}

function DokumentKoblinger({
  dokumenter,
  kontaktperson,
  baseUrl,
  frikobleMutation,
}: DokumentKoblingerProps) {
  return (
    <>
      <Heading level="2" size="small">
        {baseUrl === "avtaler"
          ? `Avtaler (${dokumenter.length})`
          : `Gjennomføringer (${dokumenter.length})`}
      </Heading>
      {frikobleMutation.error ? (
        <InfoCard data-color="warning">
          <InfoCard.Message icon={<ExclamationmarkTriangleIcon aria-hidden />}>
            Klarte ikke fjerne kontaktperson
          </InfoCard.Message>
        </InfoCard>
      ) : null}
      {dokumenter.length === 0 ? (
        <InfoCard data-color="info">
          <InfoCard.Message icon={<InformationSquareIcon aria-hidden />}>
            {kontaktperson.navn} er ikke kontaktperson for noen{" "}
            {baseUrl === "avtaler" ? "avtaler" : "gjennomføringer"}
          </InfoCard.Message>
        </InfoCard>
      ) : (
        <Table zebraStripes>
          <Table.Header>
            <Table.Row>
              <Table.HeaderCell>Navn</Table.HeaderCell>
              <Table.HeaderCell></Table.HeaderCell>
            </Table.Row>
          </Table.Header>
          <Table.Body className="h-2.5 overflow-auto">
            {dokumenter.map((dokument) => (
              <Table.Row key={dokument.id}>
                <Table.DataCell className="w-full">
                  <Lenke to={`/${baseUrl}/${dokument.id}/skjema`} isExternal>
                    {dokument.navn}
                  </Lenke>
                </Table.DataCell>
                <Table.DataCell>
                  <Button
                    data-color="danger"
                    size="small"
                    variant="primary"
                    onClick={() =>
                      frikobleMutation.mutate({
                        kontaktpersonId: kontaktperson.id,
                        dokumentId: dokument.id,
                      })
                    }
                  >
                    Fjern
                  </Button>
                </Table.DataCell>
              </Table.Row>
            ))}
          </Table.Body>
        </Table>
      )}
    </>
  );
}
