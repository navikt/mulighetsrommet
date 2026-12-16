import { Button, Heading, HStack, Modal } from "@navikt/ds-react";
import {
  AvtaleDto,
  GjennomforingService,
  GjennomforingVeilederinfoDto,
} from "@tiltaksadministrasjon/api-client";
import { useFormContext } from "react-hook-form";
import { useState } from "react";
import { GjennomforingList } from "./GjennomforingList";
import { splitNavEnheterByType } from "@/api/enhet/helpers";
import { InformasjonForVeiledereForm } from "@/components/redaksjoneltInnhold/InformasjonForVeiledereForm";
import { GjennomforingFormValues } from "@/pages/gjennomforing/form/validation";
import { DebouncedSearch } from "@/components/filter/DebouncedSearch";

interface Props {
  avtale: AvtaleDto;
  veilederinfo: GjennomforingVeilederinfoDto | null;
}

export function GjennomforingInformasjonForVeiledereForm({ avtale, veilederinfo }: Props) {
  const [key, setKey] = useState(0);
  const [modalOpen, setModalOpen] = useState<boolean>(false);
  const [search, setSearch] = useState("");

  const { setValue, watch } = useFormContext<GjennomforingFormValues>();

  function kopierRedaksjoneltInnhold({
    beskrivelse,
    faneinnhold,
  }: Partial<GjennomforingVeilederinfoDto> | Partial<AvtaleDto>) {
    setValue("veilederinformasjon.beskrivelse", beskrivelse ?? null);
    setValue("veilederinformasjon.faneinnhold", faneinnhold ?? null);
    // Ved å endre `key` så tvinger vi en update av den underliggende Portable text komponenten slik at
    // innhold i komponenten blir resatt til å reflektere den nye tilstanden i skjemaet
    setKey(key + 1);
  }

  async function kopierRedaksjoneltInnholdFraGjennomforing(id: string) {
    const { data: detaljer } = await GjennomforingService.getGjennomforing({ path: { id } });
    const veilederinfo = "veilederinfo" in detaljer ? detaljer.veilederinfo : {};
    kopierRedaksjoneltInnhold(veilederinfo);
  }

  const navRegioner = watch("veilederinformasjon.navRegioner");

  const regionerOptions = avtale.kontorstruktur
    .map((struk) => struk.region)
    .filter((region) => region.egenskaper.includes(NavEnhetEgenskap.TILGJENGELIG_I_MODIA))
    .map((kontor) => ({ value: kontor.enhetsnummer, label: kontor.navn }));

  const navEnheter = avtale.kontorstruktur
    .filter(
      ({ region }) =>
        navRegioner.includes(region.enhetsnummer) ||
        !region.egenskaper.includes(NavEnhetEgenskap.TILGJENGELIG_I_MODIA),
    )
    .flatMap(({ kontorer }) =>
      kontorer.filter((enhet) => enhet.egenskaper.includes(NavEnhetEgenskap.TILGJENGELIG_I_MODIA)),
    );

  const { navKontorEnheter, navAndreEnheter } = splitNavEnheterByType(navEnheter);
  const kontorEnheterOptions = navKontorEnheter.map((enhet) => ({
    label: enhet.navn,
    value: enhet.enhetsnummer,
  }));
  const andreEnheterOptions = navAndreEnheter.map((enhet) => ({
    label: enhet.navn,
    value: enhet.enhetsnummer,
  }));

  return (
    <>
      <HStack>
        <Button
          size="small"
          variant="tertiary"
          type="button"
          title="Gjenopprett til redaksjonelt innhold fra avtale"
          onClick={() => {
            kopierRedaksjoneltInnhold(avtale);
          }}
        >
          Gjenopprett til redaksjonelt innhold fra avtale
        </Button>
        <Button
          size="small"
          variant="tertiary"
          type="button"
          title="Kopier redaksjonelt innhold fra en annen gjennomføring under den samme avtalen"
          onClick={() => setModalOpen(true)}
        >
          Kopier redaksjonelt innhold fra gjennomføring
        </Button>
      </HStack>

      <InformasjonForVeiledereForm
        key={`redaksjonelt-innhold-${key}`}
        tiltakId={avtale.tiltakstype.id}
        regionerOptions={regionerOptions}
        kontorerOptions={kontorEnheterOptions}
        andreEnheterOptions={andreEnheterOptions}
        kontaktpersonForm
        lagredeKontaktpersoner={veilederinfo?.kontaktpersoner ?? []}
      />
      <Modal
        open={modalOpen}
        onClose={() => setModalOpen(false)}
        style={{ maxHeight: "70rem" }}
        aria-label="modal"
        width="50rem"
      >
        <Modal.Header closeButton>
          <Heading size="medium">Kopier redaksjonelt innhold fra gjennomføring</Heading>
        </Modal.Header>
        <Modal.Body style={{ display: "flex", flexDirection: "column", gap: "2rem" }}>
          <DebouncedSearch
            label="Søk på navn eller tiltaksnummer"
            variant="simple"
            hideLabel={false}
            autoFocus
            onChange={setSearch}
            value={search}
          />
          <GjennomforingList
            filter={{ search, avtale: avtale.id, pageSize: 1000 }}
            action={(gjennomforing) => (
              <Button
                size="small"
                variant="tertiary"
                type="button"
                onClick={async () => {
                  await kopierRedaksjoneltInnholdFraGjennomforing(gjennomforing.id);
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
import { NavEnhetEgenskap } from "@tiltaksadministrasjon/api-client";
