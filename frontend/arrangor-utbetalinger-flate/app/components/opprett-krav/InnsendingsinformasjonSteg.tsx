import {
  ArrangorflateTilsagnDto,
  DatoVelger,
  FieldError,
  GuidePanelType,
  OpprettKravInnsendingSteg,
  Periode,
  PeriodeType,
} from "@arrangor-utbetalinger/api-client";
import {
  BodyShort,
  DatePicker,
  GuidePanel,
  Heading,
  HStack,
  Label,
  Link,
  Select,
  useDatepicker,
  VStack,
  Box,
  InfoCard,
  InlineMessage,
} from "@navikt/ds-react";
import { SyntheticEvent, useCallback, useEffect, useMemo, useState } from "react";
import { OpprettKravFormState } from "~/routes/$orgnr.opprett-krav.$gjennomforingid";
import { filtrerOverlappendePerioder } from "~/utils/periode-filtrering";
import { LabeledDataElementList } from "../common/Definisjonsliste";
import { Link as ReactRouterLink } from "react-router";
import { errorAt } from "~/utils/validering";
import {
  addDuration,
  formaterDato,
  formaterPeriode,
  isLaterOrSameDay,
  parseDate,
  subDuration,
  yyyyMMddFormatting,
} from "@mr/frontend-common/utils/date";
import { pathTo } from "~/utils/navigation";
import { TilgjengeligeTilsagnDataGrid } from "../common/TilgjengeligeTilsagnDataGrid";

interface InnsendingsinformasjonStepProps {
  data: OpprettKravInnsendingSteg;
  formState: OpprettKravFormState;
  updateFormState: (updates: Partial<OpprettKravFormState>) => void;
  errors: FieldError[];
}

interface DatoVelgerPeriodeChange {
  periodeStart?: string;
  periodeSlutt?: string;
  periodeType: PeriodeType;
}

export default function InnsendingsinformasjonSteg({
  data,
  formState,
  updateFormState,
  errors,
}: InnsendingsinformasjonStepProps) {
  const [fieldErrors, setFieldErrors] = useState(errors);
  const [valgtPeriode, setValgtPeriode] = useState<Periode | undefined>(() => {
    if (formState.periodeStart && formState.periodeSlutt) {
      return { start: formState.periodeStart, slutt: formState.periodeSlutt };
    }
    return undefined;
  });

  const relevanteTilsagn = useMemo(() => {
    if (!valgtPeriode) return [];
    return filtrerOverlappendePerioder<ArrangorflateTilsagnDto>(valgtPeriode, data.tilsagn);
  }, [data.tilsagn, valgtPeriode]);

  const handlePeriodeSelected = useCallback(
    ({ periodeStart, periodeSlutt, periodeType }: DatoVelgerPeriodeChange) => {
      setFieldErrors([]);
      const state: Partial<OpprettKravFormState> = {
        periodeType,
        periodeStart,
        periodeSlutt,
        valgteTilsagn: [],
      };
      updateFormState(state);

      if (periodeStart && periodeSlutt) {
        const errors = validateDatoVelger(state, data.datoVelger);
        if (errors.length > 0) {
          setFieldErrors(errors);
        } else {
          setValgtPeriode({
            start: yyyyMMddFormatting(periodeStart)!,
            slutt: yyyyMMddFormatting(
              periodeType === PeriodeType.INKLUSIV
                ? addDuration(periodeSlutt, { days: 1 })!
                : periodeSlutt,
            )!,
          });
        }
      }
    },
    [updateFormState, setFieldErrors, data.datoVelger],
  );

  function handleValgtTilsagn(tilsagnIds: string[]) {
    updateFormState({ valgteTilsagn: tilsagnIds });
  }

  useEffect(() => {
    if (relevanteTilsagn.length > 0) {
      updateFormState({ tilsagnId: relevanteTilsagn[0].id });
    }
  }, [relevanteTilsagn, updateFormState]);

  return (
    <>
      <Heading level="3" size="large" spacing>
        Innsendingsinformasjon
      </Heading>
      <VStack gap="space-16">
        <GuidePanelInformation type={data.guidePanel} />
        <LabeledDataElementList entries={data.definisjonsListe} />
        <Box>
          <Label size="small" spacing>
            Periode
          </Label>
          <BodyShort textColor="subtle" size="small" spacing>
            Hvilken periode gjelder kravet for?
          </BodyShort>
          <PeriodeVelgerVarianter
            onChange={handlePeriodeSelected}
            type={data.datoVelger}
            sessionPeriodeStart={formState.periodeStart}
            sessionPeriodeSlutt={formState.periodeSlutt}
            errors={fieldErrors}
            updateFormState={updateFormState}
          />
        </Box>
        {valgtPeriode && relevanteTilsagn.length > 0 && (
          <Box>
            <Heading level="3" size="medium" spacing>
              Tilgjengelige tilsagn
            </Heading>
            <VStack gap="space-16">
              <InlineMessage status="info">
                Under vises informasjon om antatt forbruk. Hva som blir utbetalt avhenger imidlertid
                av faktisk forbruk i perioden.
              </InlineMessage>
              <TilgjengeligeTilsagnDataGrid
                tilsagn={relevanteTilsagn}
                selectionMode={data.velgTilsagnEnabled ? "multiple" : "none"}
                onValgtTilsagnChange={handleValgtTilsagn}
                valgteTilsagn={formState.valgteTilsagn}
              />
            </VStack>
          </Box>
        )}
        {valgtPeriode && relevanteTilsagn.length === 0 && (
          <InfoCard data-color="warning">
            <InfoCard.Header>
              <InfoCard.Title>Tilsagn mangler</InfoCard.Title>
            </InfoCard.Header>
            <InfoCard.Content>
              Det finnes ingen godkjente tilsagn for dette kravet. Dere kan ikke sende inn kravet
              før Nav har godkjent et tilsagn for utbetalingsperioden.
            </InfoCard.Content>
          </InfoCard>
        )}
      </VStack>
    </>
  );
}

interface GuidePanelInformationProps {
  type: GuidePanelType | null;
}

function GuidePanelInformation({ type }: GuidePanelInformationProps) {
  switch (type) {
    case GuidePanelType.INVESTERING_VTA_AFT:
      return (
        <GuidePanel>
          I dette skjemaet kan du sende inn krav som gjelder tilsagn for investeringer. Andre krav
          om utbetaling skal sendes inn via utbetalingene i{" "}
          <Link as={ReactRouterLink} to={pathTo.utbetalinger}>
            Utbetalingsoversikten.
          </Link>
        </GuidePanel>
      );
    case GuidePanelType.TIMESPRIS:
      return (
        <GuidePanel>
          I dette skjemaet kan du sende inn fakturakrav for tiltak med avtalt timespris
        </GuidePanel>
      );
    case GuidePanelType.AVTALT_PRIS:
      return (
        <GuidePanel>
          I dette skjemaet kan du sende inn fakturakrav i henhold til avtalt pris med Nav
        </GuidePanel>
      );
    case null:
      return null;
  }
}

interface PeriodeVelgerVarianterProps {
  onChange: (data: DatoVelgerPeriodeChange) => void;
  type: DatoVelger;
  sessionPeriodeStart?: string;
  sessionPeriodeSlutt?: string;
  errors?: FieldError[];
  updateFormState: (updates: Partial<OpprettKravFormState>) => void;
}

function PeriodeVelgerVarianter({
  onChange,
  type,
  sessionPeriodeStart,
  sessionPeriodeSlutt,
  errors,
}: PeriodeVelgerVarianterProps) {
  switch (type.type) {
    case "DatoVelgerSelect":
      return (
        <PeriodeSelect
          periodeForslag={type.periodeForslag}
          onChange={onChange}
          sessionPeriodeStart={sessionPeriodeStart}
          sessionPeriodeSlutt={sessionPeriodeSlutt}
        />
      );
    case "DatoVelgerRange":
      return (
        <PeriodeVelger
          maksSluttdato={type.maksSluttdato}
          onChange={onChange}
          sessionPeriodeStart={sessionPeriodeStart}
          sessionPeriodeSlutt={sessionPeriodeSlutt}
          errors={errors}
        />
      );
  }
}

interface PeriodeSelectProps {
  onChange: (data: DatoVelgerPeriodeChange) => void;
  periodeForslag: Array<Periode>;
  sessionPeriodeStart?: string;
  sessionPeriodeSlutt?: string;
}

function PeriodeSelect({
  onChange: onPeriodeSelected,
  periodeForslag,
  sessionPeriodeStart,
  sessionPeriodeSlutt,
}: PeriodeSelectProps) {
  function onChange(e: SyntheticEvent<HTMLSelectElement, Event>) {
    const selectedValue = (e.target as HTMLSelectElement).value;
    if (!selectedValue) {
      onPeriodeSelected({ periodeType: PeriodeType.EKSKLUSIV });
      return;
    }
    const selectedPeriode = periodeForslag[Number(selectedValue)];
    onPeriodeSelected({
      periodeType: PeriodeType.EKSKLUSIV,
      periodeStart: selectedPeriode.start,
      periodeSlutt: selectedPeriode.slutt,
    });
  }

  return (
    <HStack gap="space-4">
      <Select
        hideLabel
        label="Hvilken periode gjelder kravet for?"
        size="small"
        name="periode"
        defaultValue={periodeForslag.findIndex(
          (periode) =>
            periode.start === sessionPeriodeStart && periode.slutt === sessionPeriodeSlutt,
        )}
        onChange={onChange}
      >
        <option value="">Velg periode</option>
        {periodeForslag.map((periode, index) => (
          <option key={periode.start} value={index}>
            {formaterPeriode(periode)}
          </option>
        ))}
      </Select>
    </HStack>
  );
}

interface PeriodeVelgerProps {
  maksSluttdato: string;
  onChange: (data: DatoVelgerPeriodeChange) => void;
  sessionPeriodeStart?: string;
  sessionPeriodeSlutt?: string;
  errors?: FieldError[];
}

function PeriodeVelger({
  maksSluttdato,
  onChange: onPeriodeSelected,
  sessionPeriodeStart,
  sessionPeriodeSlutt,
  errors,
}: PeriodeVelgerProps) {
  // Datepickeren returnerer bare gyldig Date objekter, og bare hhvis før `toDate`
  // Lagrer tilstanden seperat for å kunne gi valideringsmeldiner
  const [selectedStartDato, setSelectedStartDato] = useState(sessionPeriodeStart);
  const [selectedSluttDato, setSelectedSluttDato] = useState(sessionPeriodeSlutt);

  const sisteDato = subDuration(maksSluttdato, { days: 1 });
  const { datepickerProps: periodeStartPickerProps, inputProps: periodeStartInputProps } =
    useDatepicker({
      defaultSelected: parseDate(sessionPeriodeStart),
      toDate: sisteDato,
      onDateChange: (date) => setSelectedStartDato(yyyyMMddFormatting(date)),
    });
  const { datepickerProps: periodeSluttPickerProps, inputProps: periodeSluttInputProps } =
    useDatepicker({
      defaultSelected: parseDate(sessionPeriodeSlutt),
      toDate: sisteDato,
      onDateChange: (date) => setSelectedSluttDato(yyyyMMddFormatting(date)),
    });

  useEffect(() => {
    onPeriodeSelected({
      periodeType: PeriodeType.INKLUSIV,
      periodeStart: selectedStartDato,
      periodeSlutt: selectedSluttDato,
    });
  }, [selectedStartDato, selectedSluttDato, onPeriodeSelected, maksSluttdato]);

  return (
    <HStack wrap gap="space-8">
      <DatePicker
        {...periodeStartPickerProps}
        showWeekNumber
        dropdownCaption
        id="periodeStartDatepicker"
      >
        <DatePicker.Input
          {...periodeStartInputProps}
          label="Fra dato"
          size="small"
          error={errorAt("/periodeStart", errors)}
          name="periodeStart"
          id="periodeStart"
          onBlur={(e) => {
            periodeStartInputProps.onBlur?.(e);
            const formatert = yyyyMMddFormatting(e.target.value);
            if (formatert) {
              setSelectedStartDato(formatert);
            }
          }}
        />
      </DatePicker>
      <DatePicker
        {...periodeSluttPickerProps}
        showWeekNumber
        dropdownCaption
        id="periodeSluttDatepicker"
      >
        <DatePicker.Input
          {...periodeSluttInputProps}
          label="Til dato"
          size="small"
          error={errorAt("/periodeSlutt", errors)}
          name="periodeSlutt"
          id="periodeSlutt"
          onBlur={(e) => {
            periodeSluttInputProps.onBlur?.(e);
            const formatert = yyyyMMddFormatting(e.target.value);
            if (formatert) {
              setSelectedSluttDato(formatert);
            }
          }}
        />
      </DatePicker>
    </HStack>
  );
}

interface InnsendingsinformasjonValidationContext {
  data: OpprettKravInnsendingSteg;
  formState: Partial<OpprettKravFormState>;
}
export const validateInnsendingsinformasjon = ({
  formState,
  data,
}: InnsendingsinformasjonValidationContext): FieldError[] => {
  const newErrors: FieldError[] = validateDatoVelger(formState, data.datoVelger);

  if (newErrors.length === 0 && !formState.tilsagnId) {
    newErrors.push({
      pointer: "/tilsagnId",
      detail: "Kan ikke opprette utbetalingskrav uten gyldig tilsagn",
    });
  }

  return newErrors;
};

function validateDatoVelger(
  formState: Partial<OpprettKravFormState>,
  datoVelger: DatoVelger,
): FieldError[] {
  const newErrors: FieldError[] = [];

  switch (datoVelger.type) {
    case "DatoVelgerRange": {
      newErrors.push(...validatePeriodeVelger(formState, datoVelger.maksSluttdato));
      break;
    }
    case "DatoVelgerSelect": {
      if (!formState.periodeStart) {
        newErrors.push({ pointer: "/periodeStart", detail: "Du må velge en periode" });
      }
      break;
    }
  }
  return newErrors;
}

function validatePeriodeVelger(
  formState: Partial<OpprettKravFormState>,
  maksSluttdato: string,
): FieldError[] {
  const newErrors: FieldError[] = [];
  if (!formState.periodeStart) {
    newErrors.push({ pointer: "/periodeStart", detail: "Du må fylle ut fra dato" });
  }
  if (!formState.periodeSlutt) {
    newErrors.push({ pointer: "/periodeSlutt", detail: "Du må fylle ut til dato" });
  }
  if (isLaterOrSameDay(parseDate(formState.periodeStart), parseDate(formState.periodeSlutt))) {
    newErrors.push({
      pointer: "/periodeSlutt",
      detail: "Periodeslutt må være etter periodestart",
    });
  }
  if (isLaterOrSameDay(formState.periodeSlutt, maksSluttdato)) {
    newErrors.push({
      pointer: "/periodeSlutt",
      detail: `Periodeslutt må være før ${formaterDato(maksSluttdato)}`,
    });
  }
  return newErrors;
}
