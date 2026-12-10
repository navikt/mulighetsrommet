import { CopyButton, Fieldset, Heading, HStack, InfoCard, Modal, VStack } from "@navikt/ds-react";
import {
  ArenaEnkeltplassDto,
  PrismodellType,
  Tiltakskode,
} from "@tiltaksadministrasjon/api-client";
import { Separator } from "@mr/frontend-common/components/datadriven/Metadata";
import { Definisjonsliste } from "@mr/frontend-common/components/definisjonsliste/Definisjonsliste";
import { formaterDato } from "@mr/frontend-common/utils/date";
import { useMigrerEnkeltplass } from "@/api/gjennomforing/useMigrerEnkeltplass";
import {
  EnkeltplassPrisinformasjonFelter,
  EnkeltplassPrisinformasjonValues,
} from "./EnkeltplassPrisinformasjonFelter";
import { FormProvider, SubmitHandler, useForm } from "react-hook-form";
import { FormButtons } from "@/components/skjema/FormButtons";
import { applyValidationErrors } from "@/components/skjema/helpers";
import { useId } from "react";
import { InformationSquareIcon } from "@navikt/aksel-icons";
import { FormTextarea } from "@/components/skjema/FormTextarea";
import { TwoColumnGrid } from "@/layouts/TwoColumGrid";
import { DetaljerLayout } from "@/components/detaljside/DetaljerLayout";

interface MigrerEnkeltplassValues extends EnkeltplassPrisinformasjonValues {
  begrunnelse: string;
}

export function MigrerEnkeltplassModal({
  kandidat,
  onClose,
}: {
  kandidat: ArenaEnkeltplassDto;
  onClose: () => void;
}) {
  const formId = useId();
  const form = useForm<MigrerEnkeltplassValues>({
    defaultValues: {
      type:
        kandidat.tiltakstype.tiltakskode === Tiltakskode.HOYERE_UTDANNING
          ? PrismodellType.TILSKUDD_TIL_OPPLAERING
          : "",
      totalbelop: "",
      prisbetingelser: "",
      tilskuddstyper: [],
      tilskudd: {},
      begrunnelse: "",
    },
    shouldUnregister: true,
  });
  const migration = useMigrerEnkeltplass();
  const pending = migration.isPending;

  const onSubmit: SubmitHandler<MigrerEnkeltplassValues> = (values) => {
    if (!values.type || pending) {
      return;
    }
    form.clearErrors();
    migration.mutate(
      {
        id: kandidat.id,
        body: {
          type: values.type,
          begrunnelse: values.begrunnelse.trim(),
          totalbelop:
            values.type === PrismodellType.ANSKAFFET_ENKELTPLASS ? Number(values.totalbelop) : null,
          prisbetingelser: values.prisbetingelser || null,
          tilskudd:
            values.type === PrismodellType.TILSKUDD_TIL_OPPLAERING
              ? Object.fromEntries(
                  (values.tilskuddstyper ?? []).map((type) => [
                    type,
                    Number(values.tilskudd?.[type]),
                  ]),
                )
              : {},
        },
      },
      {
        onValidationError: (validation) => applyValidationErrors(form, validation),
      },
    );
  };

  return (
    <Modal
      open
      onClose={() => !pending && onClose()}
      header={{ heading: "Overfør enkeltplass" }}
      width={1600}
    >
      <FormProvider {...form}>
        <Modal.Body>
          <form id={formId} onSubmit={form.handleSubmit(onSubmit)}>
            <TwoColumnGrid separator>
              <DetaljerLayout>
                <Definisjonsliste
                  title="Gjennomføring fra Arena"
                  columns={{ xs: 1, md: 2 }}
                  definitions={[
                    { key: "Tiltakstype", value: kandidat.tiltakstype.navn },
                    { key: "Ansvarlig Nav-enhet", value: kandidat.ansvarligEnhet },
                    { key: "Tiltaksnummer", value: kandidat.tiltaksnummer },
                    {
                      key: "Arrangør",
                      value: `${kandidat.arrangor.navn} (${kandidat.arrangor.organisasjonsnummer})`,
                    },
                  ]}
                />
                <Definisjonsliste
                  title="Varighet"
                  columns={{ xs: 1, md: 2 }}
                  definitions={[
                    {
                      key: "Startdato",
                      value: formaterDato(kandidat.startDato) || "Ikke registrert",
                    },
                    {
                      key: "Sluttdato",
                      value: formaterDato(kandidat.sluttDato) || "Ikke registrert",
                    },
                    {
                      key: "Antall dager i uken",
                      value:
                        kandidat.deltaker.dagerPerUke !== null
                          ? `${kandidat.deltaker.dagerPerUke} dager`
                          : "Ikke registrert",
                    },
                  ]}
                />
                <Definisjonsliste
                  title="Deltaker"
                  columns={{ xs: 1, md: 2 }}
                  definitions={[
                    { key: "Navn", value: kandidat.deltaker.navn },
                    {
                      key: "Fødselsnummer",
                      value: kandidat.deltaker.norskIdent && (
                        <HStack gap="space-4" align="center" wrap={false}>
                          {kandidat.deltaker.norskIdent}
                          <CopyButton size="xsmall" copyText={kandidat.deltaker.norskIdent} />
                        </HStack>
                      ),
                    },
                    { key: "Enhet", value: kandidat.deltaker.oppfolgingEnhet?.navn },
                    { key: "Veileder", value: kandidat.deltaker.navVeilederNavn },
                  ].filter(({ value }) => value)}
                />
              </DetaljerLayout>
              <VStack gap="space-16">
                <Heading level="3" size="small">
                  Pris og betalingsinformasjon
                </Heading>
                <Fieldset legend="Velg prisinformasjon" hideLegend disabled={migration.isPending}>
                  <VStack gap="space-16">
                    <EnkeltplassPrisinformasjonFelter
                      tiltakskode={kandidat.tiltakstype.tiltakskode}
                    />
                  </VStack>
                </Fieldset>
                <Separator />
                <FormTextarea<MigrerEnkeltplassValues>
                  name="begrunnelse"
                  label="Navs begrunnelse"
                  disabled={pending}
                  rules={{
                    required: "Oppgi begrunnelse",
                    validate: (value) =>
                      (typeof value === "string" && !!value.trim()) || "Oppgi begrunnelse",
                  }}
                />
                <InfoCard data-color="info">
                  <InfoCard.Message icon={<InformationSquareIcon aria-hidden />}>
                    Når du overfører enkeltplassen, fatter du samtidig et endringsvedtak. Brukeren
                    får beskjed, og navnet ditt vises som den som har gjort endringen.
                  </InfoCard.Message>
                </InfoCard>
              </VStack>
            </TwoColumnGrid>
          </form>
        </Modal.Body>
        <Modal.Footer>
          <FormButtons
            form={formId}
            submitLabel="Overfør enkeltplass"
            isPending={pending}
            onCancel={onClose}
          />
        </Modal.Footer>
      </FormProvider>
    </Modal>
  );
}
