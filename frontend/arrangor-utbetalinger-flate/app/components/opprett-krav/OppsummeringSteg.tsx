import {
  ArrangorflateTilsagnDto,
  FieldError,
  LabeledDataElement,
  PeriodeType,
} from "@arrangor-utbetalinger/api-client";
import { Separator } from "@mr/frontend-common/components/datadriven/Metadata";
import {
  Box,
  Button,
  Checkbox,
  CheckboxGroup,
  FileObject,
  FileUpload,
  Heading,
  HStack,
  VStack,
} from "@navikt/ds-react";
import { useState } from "react";
import { OpprettKravFormState } from "~/routes/$orgnr.opprett-krav.$gjennomforingid";
import { tekster } from "~/tekster";
import { errorAt } from "~/utils/validering";
import { Definisjonsliste, LabeledDataElementList } from "../common/Definisjonsliste";
import { addDuration, formaterDato, formaterPeriode } from "@mr/frontend-common/utils/date";
import { TilgjengeligeTilsagnDataGrid } from "../common/TilgjengeligeTilsagnDataGrid";

interface OppsummeringStepProps {
  innsendingsInformasjon: Array<LabeledDataElement>;
  tilsagn: Array<ArrangorflateTilsagnDto>;
  formState: OpprettKravFormState;
  errors: FieldError[];
  goToPreviousStep: () => void;
  onSubmit: (bekreftelse: boolean) => void;
  isSubmitting: boolean;
}

export default function OppsummeringStep({
  innsendingsInformasjon,
  tilsagn,
  formState,
  errors,
  goToPreviousStep,
  onSubmit,
  isSubmitting,
}: OppsummeringStepProps) {
  const acceptedFiles = formState.files.filter((f: FileObject) => !f.error);
  const [bekreftelse, setBekreftelse] = useState(false);

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    onSubmit(bekreftelse);
  };
  const valgteTilsagn = tilsagn.filter((t) => formState.valgteTilsagn.includes(t.id));
  return (
    <>
      <Heading level="2" size="large">
        Oppsummering
      </Heading>
      <Box>
        <LabeledDataElementList title="Innsendingsinformasjon" entries={innsendingsInformasjon} />
        <Separator />
        <Definisjonsliste
          title="Utbetaling"
          definitions={[
            {
              key: "Utbetalingsperiode",
              value: formaterPeriode({
                start: formState.periodeStart!,
                slutt: formaterDato(
                  formState.periodeType === PeriodeType.INKLUSIV
                    ? addDuration(formState.periodeSlutt!, { days: 1 })!
                    : formState.periodeSlutt!,
                )!,
              }),
            },
            { key: "Kontonummer", value: formState.kontonummer },
            { key: "KID-nummer", value: formState.kid },
            { key: "Beløp", value: formState.belop },
          ]}
        />
        {valgteTilsagn.length > 0 && (
          <>
            <Separator />
            <Heading level="3" size="medium" spacing>
              Valgt tilsagn
            </Heading>
            <TilgjengeligeTilsagnDataGrid tilsagn={valgteTilsagn} selectionMode="none" />
          </>
        )}
        <Separator />
        <form onSubmit={handleSubmit}>
          <Box marginBlock="space-0 space-32">
            <Heading level="3" size="medium" spacing>
              Vedlegg
            </Heading>
            <Heading level="4" size="xsmall">
              {`Vedlegg (${acceptedFiles.length})`}
            </Heading>
            {acceptedFiles.length > 0 && (
              <VStack gap="space-8" marginBlock="space-4" align="start">
                <VStack as="ul" gap="space-8">
                  {acceptedFiles.map((file, index) => (
                    <FileUpload.Item as="li" key={index} file={file.file} />
                  ))}
                </VStack>
              </VStack>
            )}
            <Separator />
            <CheckboxGroup error={errorAt("/bekreftelse", errors)} legend="Bekreftelse">
              <Checkbox
                name="bekreftelse"
                value="bekreftet"
                id="bekreftelse"
                checked={bekreftelse}
                onChange={(e) => setBekreftelse(e.target.checked)}
              >
                {tekster.bokmal.utbetaling.oppsummering.bekreftelse}
              </Checkbox>
            </CheckboxGroup>
          </Box>
          <HStack gap="space-8">
            <Button type="button" variant="tertiary" onClick={goToPreviousStep}>
              Tilbake
            </Button>
            <Button type="submit" loading={isSubmitting}>
              Bekreft og send inn
            </Button>
          </HStack>
        </form>
      </Box>
    </>
  );
}
