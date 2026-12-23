import { InfoCard, Select } from "@navikt/ds-react";
import { avtaletekster } from "@/components/ledetekster/avtaleLedetekster";
import { FormComboboxMulti } from "@/components/skjema/FormComboboxMulti";
import { AvtaleDto } from "@tiltaksadministrasjon/api-client";
import { kreverUtdanningslop } from "@/utils/tiltakstype";
import { GjennomforingFormValues } from "@/pages/gjennomforing/form/validation";
import { ExclamationmarkTriangleIcon } from "@navikt/aksel-icons";

interface Props {
  avtale: AvtaleDto;
}

export function GjennomforingUtdanningslopForm({ avtale }: Props) {
  if (!kreverUtdanningslop(avtale.tiltakstype.tiltakskode)) {
    return null;
  }

  if (!avtale.opplaring?.utdanningslop) {
    return (
      <InfoCard data-color="warning">
        <InfoCard.Message icon={<ExclamationmarkTriangleIcon aria-hidden />}>
          {avtaletekster.utdanning.utdanningsprogramManglerForAvtale}
        </InfoCard.Message>
      </InfoCard>
    );
  }

  const utdanningslop = avtale.opplaring.utdanningslop;

  return (
    <>
      <Select size="small" readOnly label={avtaletekster.utdanning.utdanningsprogram.label}>
        <option>{utdanningslop.utdanningsprogram.navn}</option>
      </Select>
      <FormComboboxMulti<GjennomforingFormValues>
        label={avtaletekster.utdanning.laerefag.label}
        placeholder={avtaletekster.utdanning.laerefag.velg}
        name="opplaring.utdanningslop.utdanninger"
        options={utdanningslop.utdanninger.map((utdanning) => ({
          value: utdanning.id,
          label: utdanning.navn,
        }))}
      />
    </>
  );
}
