import { useGodkjennTilsagn, useReturnerTilsagn } from "@/api/tilsagn/mutations";
import { AarsakerOgBegrunnelseModal } from "@/components/modal/AarsakerOgBegrunnelseModal";
import { aarsakTilTekst } from "@/utils/Utils";
import { InformationSquareIcon } from "@navikt/aksel-icons";
import { Button, HStack, InfoCard, VStack } from "@navikt/ds-react";
import {
  AarsakerOgBegrunnelseRequestTilsagnStatusAarsak,
  FieldError,
  TilsagnHandling,
  TilsagnStatusAarsak,
} from "@tiltaksadministrasjon/api-client";
import { useState } from "react";

type AvvisHandling =
  | typeof TilsagnHandling.RETURNER
  | typeof TilsagnHandling.AVSLA_ANNULLERING
  | typeof TilsagnHandling.AVSLA_OPPGJOR;

type AvvisDialog = { handling: AvvisHandling; errors: FieldError[] };

const avvisDialoger = [
  {
    handling: TilsagnHandling.RETURNER,
    label: "Send i retur",
    aarsaker: [
      TilsagnStatusAarsak.FEIL_ANTALL_PLASSER,
      TilsagnStatusAarsak.FEIL_KOSTNADSSTED,
      TilsagnStatusAarsak.FEIL_PERIODE,
      TilsagnStatusAarsak.FEIL_BELOP,
      TilsagnStatusAarsak.ANNET,
    ],
  },
  {
    handling: TilsagnHandling.AVSLA_ANNULLERING,
    label: "Avslå annullering",
    aarsaker: [TilsagnStatusAarsak.ANNET],
  },
  {
    handling: TilsagnHandling.AVSLA_OPPGJOR,
    label: "Avslå oppgjør",
    aarsaker: [TilsagnStatusAarsak.ANNET],
  },
] satisfies { handling: AvvisHandling; label: string; aarsaker: TilsagnStatusAarsak[] }[];

export function TilsagnBeslutningshandlinger({
  tilsagnId,
  handlinger,
}: {
  tilsagnId: string;
  handlinger: TilsagnHandling[];
}) {
  const godkjennTilsagnMutation = useGodkjennTilsagn();
  const returnerTilsagnMutation = useReturnerTilsagn();
  const [godkjenningsfeil, setGodkjenningsfeil] = useState<FieldError[]>([]);
  const [aktivDialog, setAktivDialog] = useState<AvvisDialog | null>(null);

  function godkjennTilsagn() {
    setGodkjenningsfeil([]);
    godkjennTilsagnMutation.mutate(
      { id: tilsagnId },
      { onValidationError: (error) => setGodkjenningsfeil(error.errors) },
    );
  }

  function returnerTilsagn(
    dialog: AvvisDialog,
    request: AarsakerOgBegrunnelseRequestTilsagnStatusAarsak,
  ) {
    const innsending: AvvisDialog = { handling: dialog.handling, errors: [] };
    setAktivDialog(innsending);
    returnerTilsagnMutation.mutate(
      { id: tilsagnId, request },
      {
        onValidationError: (error) =>
          setAktivDialog((aktiv) =>
            aktiv === innsending ? { ...innsending, errors: error.errors } : aktiv,
          ),
        onSuccess: () => setAktivDialog((aktiv) => (aktiv === innsending ? null : aktiv)),
      },
    );
  }

  return (
    <>
      <HStack gap="space-8" justify={"end"}>
        {handlinger.includes(TilsagnHandling.RETURNER) && (
          <Button
            variant="secondary"
            size="small"
            type="button"
            onClick={() => setAktivDialog({ handling: TilsagnHandling.RETURNER, errors: [] })}
          >
            Send i retur
          </Button>
        )}
        {handlinger.includes(TilsagnHandling.GODKJENN) && (
          <Button size="small" type="button" onClick={godkjennTilsagn}>
            Godkjenn tilsagn
          </Button>
        )}
        {handlinger.includes(TilsagnHandling.AVSLA_ANNULLERING) && (
          <Button
            variant="secondary"
            size="small"
            type="button"
            onClick={() =>
              setAktivDialog({ handling: TilsagnHandling.AVSLA_ANNULLERING, errors: [] })
            }
          >
            Avslå annullering
          </Button>
        )}
        {handlinger.includes(TilsagnHandling.GODKJENN_ANNULLERING) && (
          <Button
            data-color="danger"
            size="small"
            variant="primary"
            type="button"
            onClick={godkjennTilsagn}
          >
            Bekreft annullering
          </Button>
        )}
        {handlinger.includes(TilsagnHandling.AVSLA_OPPGJOR) && (
          <Button
            variant="secondary"
            size="small"
            type="button"
            onClick={() => setAktivDialog({ handling: TilsagnHandling.AVSLA_OPPGJOR, errors: [] })}
          >
            Avslå oppgjør
          </Button>
        )}
        {handlinger.includes(TilsagnHandling.GODKJENN_OPPGJOR) && (
          <Button
            data-color="danger"
            size="small"
            variant="primary"
            type="button"
            onClick={godkjennTilsagn}
          >
            Bekreft oppgjør
          </Button>
        )}
      </HStack>
      {godkjenningsfeil.length > 0 && aktivDialog === null && (
        <VStack gap="space-4">
          {godkjenningsfeil.map((error, index) => (
            <InfoCard data-color="info" key={index} className="self-end">
              <InfoCard.Message icon={<InformationSquareIcon aria-hidden />}>
                {error.detail}
              </InfoCard.Message>
            </InfoCard>
          ))}
        </VStack>
      )}
      {avvisDialoger.map(({ handling, label, aarsaker }) => {
        const dialog = aktivDialog?.handling === handling ? aktivDialog : null;
        return (
          <AarsakerOgBegrunnelseModal<TilsagnStatusAarsak>
            key={handling}
            aarsaker={aarsaker.map((value) => ({ value, label: aarsakTilTekst(value) }))}
            header={`${label} med begrunnelse`}
            buttonLabel={label}
            open={dialog !== null}
            onClose={() => setAktivDialog(null)}
            errors={dialog?.errors}
            onConfirm={(request) => {
              if (dialog) returnerTilsagn(dialog, request);
            }}
          />
        );
      })}
    </>
  );
}
