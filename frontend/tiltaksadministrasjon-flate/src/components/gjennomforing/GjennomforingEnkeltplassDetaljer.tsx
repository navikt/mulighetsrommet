import { useGjennomforingHandlinger } from "@/api/gjennomforing/useGjennomforing";
import { EnkeltplassGodkjennOkonomiModal } from "@/components/gjennomforing/EnkeltplassGodkjennOkonomiModal";
import { EnkeltplassGodkjennPrisendringModal } from "@/components/gjennomforing/EnkeltplassGodkjennPrisendringModal";
import { EnkeltplassSettOkonomiPaVentModal } from "@/components/gjennomforing/EnkeltplassSettOkonomiPaVentModal";
import { gjennomforingTekster } from "@/components/ledetekster/gjennomforingLedetekster";
import { TwoColumnGrid } from "@/layouts/TwoColumGrid";
import { BodyShort, Button, Heading, HelpText, HStack, InfoCard, VStack } from "@navikt/ds-react";
import {
  Definisjonsliste,
  Definition,
} from "@mr/frontend-common/components/definisjonsliste/Definisjonsliste";
import {
  MetadataFritekstfelt,
  Separator,
} from "@mr/frontend-common/components/datadriven/Metadata";
import { DetaljerLayout } from "@/components/detaljside/DetaljerLayout";
import {
  DeltakerDto,
  GjennomforingEnkeltplassDetaljerDtoPrisendring,
  GjennomforingEnkeltplassDto,
  GjennomforingHandling,
  OpplaringKategoriseringDetaljer,
  PrismodellDto,
  TiltakstypeDto,
  TotrinnskontrollDto,
  TotrinnskontrollDtoBesluttet,
  TotrinnskontrollDtoTilBeslutning,
} from "@tiltaksadministrasjon/api-client";
import {
  erReturnert,
  erSattPaVent,
  erTilBeslutning,
  utledBehandletAvNavn,
  utledBesluttetAvNavn,
} from "@/utils/totrinnskontroll";
import { formaterDato } from "@mr/frontend-common/utils/date";
import { useState } from "react";
import { GjennomforingPageLayout } from "@/pages/gjennomforing/GjennomforingPageLayout";
import { UtdanningslopDetaljer } from "@/components/utdanning/UtdanningslopDetaljer";
import { kursOgTiltakErStudiespesialisering } from "@/utils/Utils";
import { AmoKategoriseringDetaljer } from "@/components/amoKategorisering/AmoKategoriseringDetaljer";
import { PrisOgBetalingsbetingelser } from "@/components/prismodell/PrisOgBetalingsbetingelser";
import { GjennomforingEnkeltplassVarighet } from "@/pages/gjennomforing/GjennomforingEnkeltplassVarighet";
import { formaterNavEnhet } from "@/utils/nav-enhet";
import { EnkeltplassSettPrisendringPaVentModal } from "@/components/gjennomforing/EnkeltplassSettPrisendringPaVentModal";

interface Props {
  tiltakstype: TiltakstypeDto;
  gjennomforing: GjennomforingEnkeltplassDto;
  prismodell: PrismodellDto;
  okonomi: null | TotrinnskontrollDto;
  prisendring: null | GjennomforingEnkeltplassDetaljerDtoPrisendring;
  deltaker: null | DeltakerDto;
  opplaring: null | OpplaringKategoriseringDetaljer;
}

export function GjennomforingEnkeltplassDetaljer(props: Props) {
  const { tiltakstype, gjennomforing, prismodell, deltaker, okonomi, prisendring, opplaring } =
    props;
  const handlinger = useGjennomforingHandlinger(gjennomforing.id);
  const [godkjennOpen, setGodkjennOpen] = useState(false);
  const [settPaVentOpen, setSettPaVentOpen] = useState(false);
  const [godkjennPrisendringOpen, setGodkjennPrisendringOpen] = useState(false);
  const [settPrisendringPaVentOpen, setSettPrisendringPaVentOpen] = useState(false);

  const kanGodkjenne = handlinger.includes(GjennomforingHandling.GODKJENN_ENKELTPLASS_OKONOMI);
  const kanSettePaVent = handlinger.includes(
    GjennomforingHandling.SETT_PA_VENT_ENKELTPLASS_OKONOMI,
  );
  const kanGodkjennePrisendring = handlinger.includes(
    GjennomforingHandling.GODKJENN_ENKELTPLASS_PRISENDRING,
  );
  const kanSettePrisendringPaVent = handlinger.includes(
    GjennomforingHandling.SETT_PA_VENT_ENKELTPLASS_PRISENDRING,
  );

  const gjennomforingMeta: Definition[] = [
    {
      key: gjennomforingTekster.tiltakstypeLabel,
      value: tiltakstype.navn,
    },
    {
      key: gjennomforingTekster.lopenummerLabel,
      value: (
        <HStack gap="space-8">
          {gjennomforing.lopenummer}
          <HelpText title="Hva betyr feltet 'Løpenummer'?">
            <VStack gap="space-8">
              <Heading level="3" size="xsmall">
                Hva betyr feltet 'Løpenummer'?
              </Heading>
              <BodyShort>
                Hver tiltaksgjennomføring har et unikt løpenummer. Alle tilsagn og utbetalinger kan
                spores tilbake til gjennomføringen basert på løpenummeret. I tillegg vises det i
                utbetalingsløsningen for tiltaksarrangører.
              </BodyShort>
              <BodyShort>Løpenummeret vil på sikt erstatte "tiltaksnummeret" fra Arena.</BodyShort>
            </VStack>
          </HelpText>
        </HStack>
      ),
    },
    {
      key: gjennomforingTekster.ansvarligEnhet.label,
      value: formaterNavEnhet(gjennomforing.ansvarligEnhet),
    },
    {
      key: gjennomforingTekster.innholdAnnet.label,
      value: deltaker?.innholdAnnet,
      fritekst: true,
      spanColumns: true,
    },
  ];

  const { arrangor } = gjennomforing;
  const arrangorMeta: Definition[] = [
    {
      key: gjennomforingTekster.tiltaksarrangorUnderenhetLabel,
      value: `${arrangor.navn} - ${arrangor.organisasjonsnummer}`,
    },
  ];

  return (
    <VStack>
      <GjennomforingPageLayout>
        <TwoColumnGrid separator>
          <DetaljerLayout>
            <Definisjonsliste title="Gjennomføring" definitions={gjennomforingMeta} />
            {opplaring?.utdanningslop && (
              <UtdanningslopDetaljer utdanningslop={opplaring.utdanningslop} />
            )}
            {opplaring?.kurstype &&
              !kursOgTiltakErStudiespesialisering(
                opplaring.kurstype.kode,
                tiltakstype.tiltakskode,
              ) && <AmoKategoriseringDetaljer opplaring={opplaring} erEnkeltplass />}
            <GjennomforingEnkeltplassVarighet gjennomforing={gjennomforing} deltaker={deltaker} />
          </DetaljerLayout>
          <DetaljerLayout>
            <Definisjonsliste title="Arrangør" definitions={arrangorMeta} columns={1} />
            {deltaker && !erReturnert(okonomi) && (
              <PrisOgBetalingsbetingelser prismodell={prismodell} />
            )}
            {erSattPaVent(okonomi) && <OkonomiStatusSattPaVent okonomi={okonomi} />}
            {prisendring && erTilBeslutning(prisendring.totrinnskontroll) && (
              <PrisendringTilGodkjenning {...prisendring} />
            )}
            {prisendring && erSattPaVent(prisendring.totrinnskontroll) && (
              <PrisendringPaVent
                totrinnskontroll={prisendring.totrinnskontroll}
                prismodell={prisendring.prismodell}
              />
            )}
          </DetaljerLayout>
        </TwoColumnGrid>
        <Separator />
      </GjennomforingPageLayout>
      <HStack align="center" justify="end" gap="space-8">
        {kanSettePaVent && (
          <>
            <BodyShort>
              Hvis økonomien ikke skal godkjennes, må du gi Nav-veileder beskjed i andre kanaler.
            </BodyShort>

            <Button size="small" variant="secondary" onClick={() => setSettPaVentOpen(true)}>
              Sett på vent
            </Button>
          </>
        )}
        {kanGodkjenne && (
          <Button size="small" onClick={() => setGodkjennOpen(true)}>
            Godkjenn enkeltplass
          </Button>
        )}
        {kanSettePrisendringPaVent && (
          <Button
            size="small"
            variant="secondary"
            onClick={() => setSettPrisendringPaVentOpen(true)}
          >
            Sett prisendring på vent
          </Button>
        )}
        {kanGodkjennePrisendring && (
          <Button size="small" onClick={() => setGodkjennPrisendringOpen(true)}>
            Godkjenn prisendring
          </Button>
        )}
      </HStack>
      {okonomi && (
        <>
          <EnkeltplassGodkjennOkonomiModal
            open={godkjennOpen}
            setOpen={setGodkjennOpen}
            gjennomforingId={gjennomforing.id}
            totrinnskontrollId={okonomi.id}
            prismodell={prismodell}
          />

          <EnkeltplassSettOkonomiPaVentModal
            open={settPaVentOpen}
            setOpen={setSettPaVentOpen}
            gjennomforingId={gjennomforing.id}
            totrinnskontrollId={okonomi.id}
          />
        </>
      )}
      {prisendring && (
        <>
          <EnkeltplassGodkjennPrisendringModal
            open={godkjennPrisendringOpen}
            setOpen={setGodkjennPrisendringOpen}
            gjennomforingId={gjennomforing.id}
            totrinnskontrollId={prisendring.totrinnskontroll.id}
            prismodell={prisendring.prismodell}
          />
          <EnkeltplassSettPrisendringPaVentModal
            open={settPrisendringPaVentOpen}
            setOpen={setSettPrisendringPaVentOpen}
            gjennomforingId={gjennomforing.id}
            totrinnskontrollId={prisendring.totrinnskontroll.id}
          />
        </>
      )}
    </VStack>
  );
}

function OkonomiStatusSattPaVent({ okonomi }: { okonomi: TotrinnskontrollDtoBesluttet }) {
  return (
    <InfoCard data-color="warning">
      <InfoCard.Header>
        <InfoCard.Title>Enkeltplass satt på vent</InfoCard.Title>
      </InfoCard.Header>
      <InfoCard.Content>
        <BodyShort spacing>
          {utledBesluttetAvNavn(okonomi)} satte godkjenning av enkeltplass på vent den{" "}
          {formaterDato(okonomi.beslutning.tidspunkt)}.
        </BodyShort>
        {okonomi.beslutning.begrunnelse && (
          <MetadataFritekstfelt
            label="Intern kommentar (valgfritt)"
            value={okonomi.beslutning.begrunnelse}
          />
        )}
      </InfoCard.Content>
    </InfoCard>
  );
}

interface PrisendringTilGodkjenningProps {
  totrinnskontroll: TotrinnskontrollDtoTilBeslutning;
  prismodell: PrismodellDto;
}

function PrisendringTilGodkjenning({
  totrinnskontroll,
  prismodell,
}: PrisendringTilGodkjenningProps) {
  return (
    <InfoCard data-color="info">
      <InfoCard.Header>
        <InfoCard.Title>Prisendring til godkjenning</InfoCard.Title>
      </InfoCard.Header>
      <InfoCard.Content>
        <VStack gap="space-8">
          <BodyShort>
            {utledBehandletAvNavn(totrinnskontroll)} sendte en prisendring til godkjenning den{" "}
            {formaterDato(totrinnskontroll.behandling.tidspunkt)}.
          </BodyShort>
          <PrisOgBetalingsbetingelser prismodell={prismodell} />
          {totrinnskontroll.behandling.begrunnelse && (
            <MetadataFritekstfelt
              label="Begrunnelse fra veileder"
              value={totrinnskontroll.behandling.begrunnelse}
            />
          )}
        </VStack>
      </InfoCard.Content>
    </InfoCard>
  );
}

interface PrisendringPaVentProps {
  totrinnskontroll: TotrinnskontrollDtoBesluttet;
  prismodell: PrismodellDto;
}

function PrisendringPaVent({ totrinnskontroll, prismodell }: PrisendringPaVentProps) {
  return (
    <InfoCard data-color="warning">
      <InfoCard.Header>
        <InfoCard.Title>Prisendring satt på vent</InfoCard.Title>
      </InfoCard.Header>
      <InfoCard.Content>
        <VStack gap="space-8">
          <BodyShort>
            {utledBesluttetAvNavn(totrinnskontroll)} satte godkjenning av prisendring på vent den{" "}
            {formaterDato(totrinnskontroll.beslutning.tidspunkt)}.
          </BodyShort>
          {totrinnskontroll.behandling.begrunnelse && (
            <MetadataFritekstfelt
              label="Begrunnelse fra veileder"
              value={totrinnskontroll.behandling.begrunnelse}
            />
          )}
          {totrinnskontroll.beslutning.begrunnelse && (
            <MetadataFritekstfelt
              label="Intern kommentar (valgfritt)"
              value={totrinnskontroll.beslutning.begrunnelse}
            />
          )}
          <PrisOgBetalingsbetingelser prismodell={prismodell} />
        </VStack>
      </InfoCard.Content>
    </InfoCard>
  );
}
