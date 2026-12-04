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
  Spacer,
  Textarea,
  TextField,
  VStack,
} from "@navikt/ds-react";
import { useRef, useState } from "react";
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
  const requestSendt = useRef(false);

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

  const fjernetArrangorvalgtLinje = harFjernetArrangorvalgteLinjer(
    utbetalingLinjer,
    utbetalingLinjerWatch,
  );
  const mindreBelop = utbetalesTotalt.belop < beregning.belop;

  function sendTilGodkjenning(payload: OpprettUtbetalingLinjerRequest) {
    clearErrors();

    opprettMutation.mutate(payload, {
      onSuccess: () => {
        setKommentarModalOpen(false);
        requestSendt.current = false;
      },
      onValidationError: (error: ValidationError) => {
        requestSendt.current = false;
        applyValidationErrors(form, error);
      },
    });
  }

  function submitHandler(data: OpprettUtbetalingLinjerRequest) {
    if (opprettMutation.isPending || requestSendt.current) return;
    requestSendt.current = false;

    if (fjernetArrangorvalgtLinje || mindreBelop) {
      setKommentarModalOpen(true);
    } else {
      requestSendt.current = true;
      sendTilGodkjenning(data);
    }
  }

  function harFjernetArrangorvalgteLinjer(
    opprinneligeLinjer: UtbetalingLinjeDto[],
    formLinjer: OpprettUtbetalingLinjerRequest["utbetalingLinjer"],
  ): boolean {
    const ids = formLinjer.map((linje) => linje.id);
    return opprinneligeLinjer.some((linje) => linje.valgtAvArrangor && !ids.includes(linje.id));
  }

  function bekreftModal() {
    if (opprettMutation.isPending || requestSendt.current) return;
    const formData = getValues();
    const harFjernetArrangorvalgtLinje = harFjernetArrangorvalgteLinjer(
      utbetalingLinjer,
      formData.utbetalingLinjer,
    );
    const gjeldendeTotal = formData.utbetalingLinjer.reduce(
      (total, linje) => total + (linje.pris?.belop ?? 0),
      0,
    );
    const kreverKommentar = harFjernetArrangorvalgtLinje || gjeldendeTotal < beregning.belop;
    if (kreverKommentar) clearErrors("kommentarTilArrangor");

    if (kreverKommentar && !formData.kommentarTilArrangor?.trim()) {
      setError("kommentarTilArrangor", {
        type: "required",
        message: "Skriv en kommentar til arrangøren",
      });
      setFocus("kommentarTilArrangor");
      return;
    }

    requestSendt.current = true;
    sendTilGodkjenning(formData);
  }

  const aktiveLinjer = utbetalingLinjer.filter((linje) =>
    utbetalingLinjerWatch.some((d) => linje.id === d.id),
  );

  const kanSaksbehandle = handlinger.includes(UtbetalingHandling.SEND_TIL_GODKJENNING);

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

          <UtbetalingLinjeTable
            utbetaling={utbetaling}
            linjer={aktiveLinjer}
            utbetalesTotal={utbetalesTotalt.belop}
            renderRow={(linje: UtbetalingLinjeDto, index: number) => (
              <UtbetalingLinjeRow
                key={`${linje.id}-${linje.status?.type}`}
                gjennomforingId={utbetaling.gjennomforingId}
                linje={linje}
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
            requestSendt.current = false;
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
                {fjernetArrangorvalgtLinje && (
                  <Accordion.Item>
                    <Accordion.Header>
                      Du bruker ikke alle tilsagnene som arrangøren har valgt
                    </Accordion.Header>
                    <Accordion.Content>
                      Du bruker X av Y antall tilsagn valgt av arrangør. Oppgi hvorfor :)
                    </Accordion.Content>
                  </Accordion.Item>
                )}
              </Accordion>
              <Textarea
                label="Kommentar til arrangør (påkrevd)"
                error={errors.kommentarTilArrangor?.message}
                description="Ikke skriv personopplysninger som navn, fødselsnummer eller helseopplysninger."
                {...register("kommentarTilArrangor")}
              />
            </VStack>
          }
          secondaryButton
        />
      </form>
    </FormProvider>
  );
}

function FjernUtbetalingLinje({ onRemove }: { onRemove: () => void }) {
  return (
    <Button data-color="neutral" size="small" variant="secondary" type="button" onClick={onRemove}>
      {utbetalingTekster.linje.handlinger.fjern}
    </Button>
  );
}
