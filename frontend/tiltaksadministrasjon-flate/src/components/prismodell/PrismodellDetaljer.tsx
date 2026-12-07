import { BodyShort, Box, Heading, HStack, InfoCard, List, VStack } from "@navikt/ds-react";
import {
  MetadataFritekstfelt,
  MetadataVStack,
} from "@mr/frontend-common/components/datadriven/Metadata";
import { avtaletekster } from "@/components/ledetekster/avtaleLedetekster";
import { AvtaltSatsDto, PrismodellDto, PrismodellType } from "@tiltaksadministrasjon/api-client";
import { formaterDato } from "@mr/frontend-common/utils/date";
import { formaterValuta, formaterValutaBelop } from "@mr/frontend-common/utils/utils";
import { opplaeringTilskuddToString } from "@/utils/Utils";
import { Definisjonsliste } from "@mr/frontend-common/components/definisjonsliste/Definisjonsliste";
import { ExclamationmarkTriangleIcon } from "@navikt/aksel-icons";

interface PrismodellDetaljerProps {
  prismodell: PrismodellDto;
}

export function PrismodellDetaljer({ prismodell }: PrismodellDetaljerProps) {
  switch (prismodell.type) {
    case PrismodellType.FAST_SATS_PER_BENYTTET_PLASS_PER_MANED:
    case PrismodellType.FAST_SATS_PER_AVTALT_PLASS_PER_MANED:
      return <FastSats prismodell={prismodell} />;
    case PrismodellType.AVTALT_PRIS_PER_BENYTTET_PLASS_PER_MANED:
    case PrismodellType.AVTALT_PRIS_PER_BENYTTET_PLASS_PER_UKE:
    case PrismodellType.AVTALT_PRIS_PER_BENYTTET_PLASS_PER_HELE_UKE:
    case PrismodellType.AVTALT_PRIS_PER_TIME_OPPFOLGING_PER_DELTAKER:
      return <AvtaltPris prismodell={prismodell} />;
    case PrismodellType.ANNEN_AVTALT_PRIS:
      return <AnnenAvtaltPris prismodell={prismodell} />;
    case PrismodellType.TILSAGN_PER_DELTAKER:
      return <TilsagnPerDeltaker prismodell={prismodell} />;
    case PrismodellType.ANSKAFFET_ENKELTPLASS:
      return <PrisOgBetalingsbetingelserAnskaffelse prismodell={prismodell} />;
    case PrismodellType.TILSKUDD_TIL_OPPLAERING:
      return <PrisOgBetalingsbetingelserTilskudd prismodell={prismodell} />;
    case PrismodellType.INGEN_KOSTNADER:
      return <PrisOgBetalingsbetingelserIngenKostnader prismodell={prismodell} />;
  }
}

function FastSats({ prismodell }: PrismodellDetaljerProps) {
  return (
    <VStack key={prismodell.navn} gap="space-16">
      <PrismodellNavn type={prismodell.navn} />
      <PrismodellSatser satser={prismodell.satser} />
    </VStack>
  );
}

function AvtaltPris({ prismodell }: PrismodellDetaljerProps) {
  return (
    <VStack key={prismodell.navn} gap="space-16">
      <PrismodellNavn type={prismodell.navn} />
      <PrismodellSatser satser={prismodell.satser} />
      {prismodell.prisbetingelser && (
        <PrismodellPrisbetingelser prisbetingelser={prismodell.prisbetingelser} />
      )}
    </VStack>
  );
}

function AnnenAvtaltPris({ prismodell }: PrismodellDetaljerProps) {
  return (
    <VStack key={prismodell.navn} gap="space-16">
      <PrismodellNavn type={prismodell.navn} />
      <PrismodellPrisbetingelser prisbetingelser={prismodell.prisbetingelser} />
    </VStack>
  );
}

function TilsagnPerDeltaker({ prismodell }: PrismodellDetaljerProps) {
  return (
    <VStack key={prismodell.navn} gap="space-16">
      <PrismodellNavn type={prismodell.navn} />
      <PrismodellPrisbetingelser prisbetingelser={prismodell.prisbetingelser} />
    </VStack>
  );
}

function PrisOgBetalingsbetingelserAnskaffelse({ prismodell }: PrismodellDetaljerProps) {
  return (
    <VStack gap="space-8">
      <Heading level="4" size="xsmall">
        Anskaffelse
      </Heading>
      <BodyShort textColor="subtle">Nav har avtalt å betale leverandøren direkte</BodyShort>
      <Heading level="4" size="xsmall">
        Totalbeløp for anskaffelsen
      </Heading>
      <BodyShort textColor="subtle">
        {prismodell.totalbelop ? formaterValutaBelop(prismodell.totalbelop) : "-"}
      </BodyShort>
    </VStack>
  );
}

function PrisOgBetalingsbetingelserTilskudd({ prismodell }: PrismodellDetaljerProps) {
  const totalt = {
    belop: prismodell.tilskudd.reduce((acc, t) => t.belop.belop + acc, 0),
    valuta: prismodell.valuta,
  };
  return (
    <VStack gap="space-16">
      <Definisjonsliste
        columns={1}
        definitions={[
          {
            key: "Tilskudd til en tilgjengelig studie- eller skoleplass",
            value: "Utbetales basert på dokumenterte utgifter",
          },
          ...(prismodell.prisbetingelser
            ? [
                {
                  key: "Tilleggsopplysninger om kostnader",
                  value: prismodell.prisbetingelser,
                },
              ]
            : []),
          {
            key: "Aktuelle tilskuddstyper",
            value: "Ved flere semester er den estimerte totalsummen oppgitt",
          },
        ]}
      />
      <List size="small" as="ul">
        {prismodell.tilskudd.map((t) => (
          <List.Item key={t.type}>
            <HStack justify="space-between">
              <BodyShort size="small">{opplaeringTilskuddToString(t.type)}</BodyShort>
              <BodyShort size="small">{formaterValutaBelop(t.belop)}</BodyShort>
            </HStack>
          </List.Item>
        ))}
      </List>
      <BodyShort size="small" weight="semibold" className="ml-auto">
        {prismodell.tilskudd.length > 0
          ? `Estimert totalsum: ${formaterValutaBelop(totalt)}`
          : "Estimerte kostnader er ikke registrert."}
      </BodyShort>
      <InfoCard data-color="warning">
        <InfoCard.Message icon={<ExclamationmarkTriangleIcon aria-hidden />}>
          For å få oversikt over tidligere utbetalte tilskudd må du slå opp i Arena
        </InfoCard.Message>
      </InfoCard>
    </VStack>
  );
}

function PrisOgBetalingsbetingelserIngenKostnader({ prismodell }: PrismodellDetaljerProps) {
  return (
    <VStack gap="space-8">
      <Heading level="4" size="xsmall">
        Ingen kostnader
      </Heading>
      <BodyShort>Nav skal ikke betale for opplæringen</BodyShort>
      {prismodell.prisbetingelser && (
        <>
          <Heading level="4" size="xsmall">
            Tilleggsopplysninger
          </Heading>
          <BodyShort>{prismodell.prisbetingelser}</BodyShort>
        </>
      )}
    </VStack>
  );
}

function PrismodellNavn({ type }: { type: string }) {
  return <MetadataVStack label={avtaletekster.prismodell.label} value={type} />;
}

function PrismodellSatser({ satser }: { satser: AvtaltSatsDto[] | null }) {
  return (satser ?? []).map((sats) => (
    <Box
      key={sats.gjelderFra}
      borderColor="neutral-subtle"
      background="default"
      padding="space-8"
      borderWidth="1"
      borderRadius="4"
    >
      <HStack gap="space-16" key={sats.gjelderFra}>
        <MetadataVStack label={avtaletekster.prismodell.valuta.label} value={sats.pris.valuta} />
        <MetadataVStack
          label={avtaletekster.prismodell.sats.label}
          value={formaterValuta(sats.pris.belop, sats.pris.valuta)}
        />
        <MetadataVStack
          label={avtaletekster.prismodell.periodeStart.label}
          value={formaterDato(sats.gjelderFra)}
        />
        {sats.gjelderTil && (
          <MetadataVStack
            label={avtaletekster.prismodell.periodeSlutt.label}
            value={formaterDato(sats.gjelderTil)}
          />
        )}
      </HStack>
    </Box>
  ));
}

function PrismodellPrisbetingelser({ prisbetingelser }: { prisbetingelser: string | null }) {
  return (
    <MetadataFritekstfelt
      label={avtaletekster.prisOgBetalingsbetingelserLabel}
      value={prisbetingelser}
    />
  );
}
