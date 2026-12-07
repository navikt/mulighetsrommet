import {
  OpprettUtbetalingLinjerRequest,
  UtbetalingDto,
  UtbetalingHandling,
  UtbetalingLinjeDto,
  ValidationError,
} from "@tiltaksadministrasjon/api-client";
import {
  Accordion,
  BodyLong,
  BodyShort,
  Button,
  Heading,
  HGrid,
  HStack,
  InfoCard,
  InlineMessage,
  Spacer,
  Textarea,
  TextField,
  VStack,
} from "@navikt/ds-react";
import { useState } from "react";
import { UtbetalingLinjeTable } from "./UtbetalingLinjeTable";
import { UtbetalingLinjeRow } from "./UtbetalingLinjeRow";
import { FormProvider, UseFormReturn, useWatch } from "react-hook-form";
import { GjorOppTilsagnCheckbox, GjorOppTilsagnFormCheckbox } from "./GjorOppTilsagnCheckbox";
import { utbetalingTekster } from "./UtbetalingTekster";
import { useOpprettUtbetalingLinjer } from "@/api/utbetaling/mutations";
import { ValideringsfeilOppsummering } from "../skjema/ValideringsfeilOppsummering";
import { extractValidationErrors } from "@/utils/Utils";
import { applyValidationErrors } from "@/components/skjema/helpers";
import { VarselModal } from "@mr/frontend-common/components/varsel/VarselModal";
import { formaterValutaBelop } from "@mr/frontend-common/utils/utils";
import { InformationSquareIcon } from "@navikt/aksel-icons";

export interface Props {
  utbetaling: UtbetalingDto;
  handlinger: UtbetalingHandling[];
  utbetalingLinjer: UtbetalingLinjeDto[];
  form: UseFormReturn<OpprettUtbetalingLinjerRequest>;
}

export function RedigerUtbetalingLinjeView({
  utbetaling,
  handlinger,
  utbetalingLinjer,
  form,
}: Props) {
  const [kommentarModalOpen, setKommentarModalOpen] = useState<boolean>(false);

  const opprettMutation = useOpprettUtbetalingLinjer(utbetaling.id);

  const {
    handleSubmit,
    register,
    clearErrors,
    getValues,
    control,
    setValue,
    setError,
    setFocus,
    formState: { errors },
  } = form;

  const utbetalingLinjerWatch = useWatch({
    control,
    name: "utbetalingLinjer",
  });

  const utbetalingLinjeBelop = useWatch({
    control,
    name: utbetalingLinjerWatch.map((_, index) => `utbetalingLinjer.${index}.pris.belop` as const),
  });

  const { beregning } = utbetaling;

  const utbetalesTotalt = {
    valuta: beregning.valuta,
    belop: utbetalingLinjeBelop.reduce((acc: number, belop) => acc + (belop ?? 0), 0),
  };

  const arrangorvalgteTilsagn = finnArrangorvalgteTilsagn(utbetalingLinjer, utbetalingLinjerWatch);
  const utelattArrangorvalgtTilsagn = arrangorvalgteTilsagn.brukte < arrangorvalgteTilsagn.valgte;
  const mindreBelop = utbetalesTotalt.belop < beregning.belop;
  const kreverKommentar = mindreBelop || utelattArrangorvalgtTilsagn;

  function sendTilGodkjenning(payload: OpprettUtbetalingLinjerRequest) {
    clearErrors();

    opprettMutation.mutate(payload, {
      onSuccess: () => setKommentarModalOpen(false),
      onValidationError: (error: ValidationError) => applyValidationErrors(form, error),
    });
  }

  function submitHandler(data: OpprettUtbetalingLinjerRequest) {
    if (opprettMutation.isPending) return;

    if (kreverKommentar) {
      setKommentarModalOpen(true);
    } else {
      sendTilGodkjenning(data);
    }
  }

  function bekreftModal() {
    if (opprettMutation.isPending) return;

    const formData = getValues();
    if (!formData.kommentarAvvik?.trim()) {
      setError("kommentarAvvik", {
        type: "required",
        message: "Skriv en kommentar som forklarer avviket",
      });
      setFocus("kommentarAvvik");
      return;
    }

    sendTilGodkjenning(formData);
  }

  const aktiveLinjer = utbetalingLinjer.filter((linje) =>
    utbetalingLinjerWatch.some((d) => linje.id === d.id),
  );

  const kanSaksbehandle = handlinger.includes(UtbetalingHandling.SEND_TIL_GODKJENNING);
  const visHentAlleTilsagnHint =
    handlinger.includes(UtbetalingHandling.HENT_GODKJENTE_TILSAGN) &&
    aktiveLinjer.length > 0 &&
    aktiveLinjer.every((linje) => linje.valgtAvArrangor) &&
    utbetalingLinjer.some((linje) => !linje.valgtAvArrangor);

  return (
    <FormProvider {...form}>
      <form
        onSubmit={(e) => {
          clearErrors();
          handleSubmit(submitHandler)(e);
        }}
      >
        <VStack gap="space-8">
          {!utbetalingLinjer.length && (
            <InfoCard data-color="info">
              <InfoCard.Message icon={<InformationSquareIcon aria-hidden />}>
                {utbetalingTekster.linje.alert.ingenTilsagn}
              </InfoCard.Message>
            </InfoCard>
          )}
          <HStack align="end">
            <Heading spacing size="medium" level="2">
              {utbetalingTekster.linje.header}
            </Heading>
            <Spacer />
          </HStack>
          {visHentAlleTilsagnHint && (
            <InlineMessage status="info" size="small">
              {utbetalingTekster.linje.alert.kunArrangorvalgteTilsagn}
            </InlineMessage>
          )}

          <UtbetalingLinjeTable
            utbetaling={utbetaling}
            linjer={aktiveLinjer}
            utbetalesTotal={utbetalesTotalt.belop}
            renderRow={(linje: UtbetalingLinjeDto, index: number, visValgtAv: boolean) => (
              <UtbetalingLinjeRow
                key={`${linje.id}-${linje.status?.type}`}
                gjennomforingId={utbetaling.gjennomforingId}
                linje={linje}
                visValgtAv={visValgtAv}
                belopInput={
                  <TextField
                    size="small"
                    style={{ maxWidth: "6rem" }}
                    hideLabel
                    type="text"
                    readOnly={!kanSaksbehandle}
                    error={errors.utbetalingLinjer?.[index]?.pris?.belop?.message}
                    label={utbetalingTekster.linje.belop.label}
                    {...register(`utbetalingLinjer.${index}.pris.belop`, {
                      setValueAs: (v: string) => (v === "" ? null : Number(v)),
                      validate: (value: number | null) => {
                        if (!Number.isInteger(value)) return "Beløp må være et heltall";
                        return true;
                      },
                    })}
                  />
                }
                errors={extractValidationErrors(errors)}
                checkboxInput={
                  kanSaksbehandle ? (
                    <GjorOppTilsagnFormCheckbox index={index} />
                  ) : (
                    <GjorOppTilsagnCheckbox linje={linje} />
                  )
                }
                knappeColumn={
                  kanSaksbehandle && (
                    <FjernUtbetalingLinje
                      onRemove={() => {
                        const current = getValues("utbetalingLinjer");
                        setValue(
                          "utbetalingLinjer",
                          current.filter((_, i) => i !== index),
                        );
                      }}
                    />
                  )
                }
              />
            )}
          />
          {utbetalingLinjerWatch.length > 0 && (
            <HStack gap="space-8" justify="end">
              <ValideringsfeilOppsummering />
              {kanSaksbehandle && (
                <Button size="small" type="submit" loading={opprettMutation.isPending}>
                  {utbetalingTekster.linje.handlinger.sendTilGodkjenning}
                </Button>
              )}
            </HStack>
          )}
        </VStack>

        <VarselModal
          open={kommentarModalOpen}
          handleClose={() => {
            if (opprettMutation.isPending) return;
            setKommentarModalOpen(false);
          }}
          primaryButton={
            <Button
              variant="primary"
              type="button"
              loading={opprettMutation.isPending}
              onClick={bekreftModal}
            >
              Ja, send til godkjenning
            </Button>
          }
          headingText="Bekreft sending til godkjenning"
          headingIconType="warning"
          body={
            <VStack gap="space-16">
              <BodyShort>Du må ta stilling til følgende:</BodyShort>
              <Accordion>
                {mindreBelop && (
                  <Accordion.Item>
                    <Accordion.Header>
                      Beløpet til godkjenning er mindre enn innsendt beløp
                    </Accordion.Header>
                    <Accordion.Content>
                      <VStack gap="space-8">
                        <HGrid columns="max-content max-content" gap="space-8 space-16">
                          <BodyShort weight="semibold">Beløp til godkjenning:</BodyShort>
                          <BodyShort weight="semibold" align="end">
                            {formaterValutaBelop(utbetalesTotalt)}
                          </BodyShort>

                          <BodyShort weight="semibold">Innsendt beløp:</BodyShort>
                          <BodyShort weight="semibold" align="end">
                            {formaterValutaBelop(beregning)}
                          </BodyShort>
                        </HGrid>
                        <BodyLong color="contrast">
                          Husk at for tiltakene Oppfølging, Avklaring, ARR og Digitalt jobbsøkerkurs
                          skal arrangør alltid få utbetalt for gjennomført aktivitet. Det gjelder
                          også for eventuelle andre tiltak hvor avtalt pris er basert på gjennomført
                          aktivitet.
                        </BodyLong>
                      </VStack>
                    </Accordion.Content>
                  </Accordion.Item>
                )}
                {utelattArrangorvalgtTilsagn && (
                  <Accordion.Item>
                    <Accordion.Header>
                      Du bruker ikke alle tilsagnene som arrangøren har valgt
                    </Accordion.Header>
                    <Accordion.Content>
                      Du bruker {arrangorvalgteTilsagn.brukte} av {arrangorvalgteTilsagn.valgte}{" "}
                      tilsagn som arrangøren har valgt.
                    </Accordion.Content>
                  </Accordion.Item>
                )}
              </Accordion>
              <Textarea
                label="Kommentar"
                error={errors.kommentarAvvik?.message}
                description="Ikke skriv personopplysninger som navn, fødselsnummer eller helseopplysninger. Dette blir synlig for arrangør."
                {...register("kommentarAvvik")}
              />
            </VStack>
          }
          secondaryButton
        />
      </form>
    </FormProvider>
  );
}

function finnArrangorvalgteTilsagn(
  opprinneligeLinjer: UtbetalingLinjeDto[],
  formLinjer: OpprettUtbetalingLinjerRequest["utbetalingLinjer"],
): { valgte: number; brukte: number } {
  const valgteTilsagnIder = new Set(
    opprinneligeLinjer.filter((linje) => linje.valgtAvArrangor).map((linje) => linje.tilsagn.id),
  );
  const brukteTilsagnIder = new Set(formLinjer.map((linje) => linje.tilsagnId));
  const brukte = [...valgteTilsagnIder].filter((id) => brukteTilsagnIder.has(id)).length;
  return { valgte: valgteTilsagnIder.size, brukte };
}

function FjernUtbetalingLinje({ onRemove }: { onRemove: () => void }) {
  return (
    <Button data-color="neutral" size="small" variant="secondary" type="button" onClick={onRemove}>
      {utbetalingTekster.linje.handlinger.fjern}
    </Button>
  );
}
