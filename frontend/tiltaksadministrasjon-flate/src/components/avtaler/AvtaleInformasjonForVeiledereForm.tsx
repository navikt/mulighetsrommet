import { Button, Heading, HStack, InfoCard, Modal, Search } from "@navikt/ds-react";
import { useFormContext } from "react-hook-form";
import { useState } from "react";
import { AvtaleFormValues } from "@/pages/avtaler/form/validation";
import { AvtaleListe } from "./AvtaleListe";
import { useTiltakstyper } from "@/api/tiltakstyper/useTiltakstyper";
import { InformasjonForVeiledereForm } from "../redaksjoneltInnhold/InformasjonForVeiledereForm";
import { AvtaleDto, NavEnhetEgenskap } from "@tiltaksadministrasjon/api-client";
import { useKontorstruktur } from "@/api/enhet/useKontorstruktur";
import {
  getAndreUnderenheterAsSelectOptions,
  getLokaleUnderenheterAsSelectOptions,
} from "@/api/enhet/helpers";
import { InformationSquareIcon } from "@navikt/aksel-icons";

export function AvtaleInformasjonForVeiledereForm() {
  const [key, setKey] = useState(0);
  const tiltakstyper = useTiltakstyper();

  const [modalOpen, setModalOpen] = useState<boolean>(false);
  const [search, setSearch] = useState("");
  const { data: regioner } = useKontorstruktur();

  const { setValue, watch } = useFormContext<AvtaleFormValues>();
  const tiltakskode = watch("detaljer.tiltakskode");

  const tiltakId = tiltakstyper.find((type) => type.tiltakskode === tiltakskode)?.id;

  function kopierRedaksjoneltInnhold({ beskrivelse, faneinnhold }: AvtaleDto) {
    setValue("veilederinformasjon.beskrivelse", beskrivelse ?? null);
    setValue("veilederinformasjon.faneinnhold", faneinnhold ?? null);
  }

  const regionerOptions = regioner
    .filter(({ region }) => region.egenskaper.includes(NavEnhetEgenskap.TILGJENGELIG_I_MODIA))
    .map(({ region }) => ({
      value: region.enhetsnummer,
      label: region.navn,
    }));

  const valgteRegioner = watch("veilederinformasjon.navRegioner");
  const kontorEnheterOptions = getLokaleUnderenheterAsSelectOptions(valgteRegioner, regioner);
  const andreEnheterOptions = getAndreUnderenheterAsSelectOptions(valgteRegioner, regioner);

  if (!tiltakId) {
    return (
      <InfoCard data-color="info">
        <InfoCard.Message icon={<InformationSquareIcon aria-hidden />}>
          Tiltakstype må velges før redaksjonelt innhold kan redigeres.
        </InfoCard.Message>
      </InfoCard>
    );
  }

  return (
    <>
      <HStack>
        <Button
          size="small"
          variant="tertiary"
          type="button"
          title="Kopier redaksjonelt innhold fra en annen avtale under samme tiltakstype"
          onClick={() => setModalOpen(true)}
        >
          Kopier redaksjonelt innhold fra avtale
        </Button>
      </HStack>
      <InformasjonForVeiledereForm
        key={`redaksjonelt-innhold-${key}`}
        tiltakId={tiltakId}
        regionerOptions={regionerOptions}
        kontorerOptions={kontorEnheterOptions}
        andreEnheterOptions={andreEnheterOptions}
        kontaktpersonForm={false}
      />
      <Modal open={modalOpen} onClose={() => setModalOpen(false)} aria-label="modal">
        <Modal.Header closeButton>
          <Heading size="medium">Kopier redaksjonelt innhold fra avtale</Heading>
        </Modal.Header>
        <Modal.Body style={{ display: "flex", flexDirection: "column", gap: "2rem" }}>
          <Search
            label="Søk på navn eller avtalenummer"
            variant="simple"
            hideLabel={false}
            autoFocus
            onChange={(search) => setSearch(search)}
            value={search}
          />

          <AvtaleListe
            filter={{ sok: search, tiltakstyper: [tiltakskode] }}
            action={(avtale) => (
              <Button
                size="small"
                variant="tertiary"
                type="button"
                onClick={() => {
                  kopierRedaksjoneltInnhold(avtale);

                  // Ved å endre `key` så tvinger vi en update av den underliggende Portable Text komponenten slik at
                  // innhold i komponenten blir resatt til å reflektere den nye tilstanden i skjemaet
                  setKey(key + 1);

                  setModalOpen(false);
                }}
              >
                Kopier innhold
              </Button>
            )}
          />
        </Modal.Body>
      </Modal>
    </>
  );
}
