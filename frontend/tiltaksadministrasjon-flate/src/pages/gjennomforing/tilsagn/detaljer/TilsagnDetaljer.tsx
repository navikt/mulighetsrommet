import {
  TilsagnDetaljerDto,
  TilsagnStatus,
  TilsagnStatusAarsak,
} from "@tiltaksadministrasjon/api-client";
import { Box, Heading, HGrid, HStack, Show, Spacer, VStack } from "@navikt/ds-react";
import { AarsakerOgBegrunnelse } from "@/components/totrinnskontroll/AarsakerOgBegrunnelse";
import { TotrinnskontrollReturnert } from "@/components/totrinnskontroll/TotrinnskontrollReturnert";
import { formaterDato, formaterPeriode } from "@mr/frontend-common/utils/date";
import { useTilsagn } from "./tilsagnDetaljerLoader";
import { useRequiredParams } from "@/hooks/useRequiredParams";
import {
  erReturnert,
  erTilBeslutning,
  utledBehandletAvNavn,
  utledBesluttetAvNavn,
} from "@/utils/totrinnskontroll";
import { TwoColumnGrid } from "@/layouts/TwoColumGrid";
import { TilsagnRegnestykke } from "@/components/tilsagn/beregning/TilsagnRegnestykke";
import { tilsagnTekster } from "@/components/tilsagn/TilsagnTekster";
import { TilsagnTag } from "@/components/tilsagn/TilsagnTag";
import { formaterValuta } from "@mr/frontend-common/utils/utils";
import {
  MetadataFritekstfelt,
  MetadataVStack,
  Separator,
} from "@mr/frontend-common/components/datadriven/Metadata";
import { getDataElement } from "@mr/frontend-common";
import { TilsagnHandlinger } from "./TilsagnHandlinger";
import { TilsagnBeslutningshandlinger } from "./TilsagnBeslutningshandlinger";
import { TilsagnDeltakerCompact } from "@/components/personalia/TilsagnDeltakerCompact";
import { aarsakTilTekst } from "@/utils/Utils";
import { TilsagnStengtePerioder } from "@/components/tilsagn/beregning/TilsagnStengtePerioder";
import { formaterNavEnhet } from "@/utils/nav-enhet";
import { TotrinnsBegrunnelse } from "@mr/frontend-common/components/TotrinnsBegrunnelse";
import { useGjennomforing } from "@/api/gjennomforing/useGjennomforing";
import { stotterBeskrivelseTilArrangor } from "@/api/gjennomforing/utils";

export function TilsagnDetaljer() {
  const { gjennomforingId, tilsagnId } = useRequiredParams(["gjennomforingId", "tilsagnId"]);

  const { data } = useTilsagn(tilsagnId);
  const { gjennomforing } = useGjennomforing(gjennomforingId);
  const { tilsagn, deltakere, beregning, annullering, tilOppgjor, opprettelse, handlinger } = data;

  const { bestillingsnummer, status, periode, type, kostnadssted, kommentar, beskrivelse } =
    tilsagn;

  return (
    <VStack gap="space-16">
      <TilsagnBeslutningsmeldinger
        opprettelse={opprettelse}
        annullering={annullering}
        tilOppgjor={tilOppgjor}
      />
      <Box>
        <HStack>
          <Spacer />
          <TilsagnHandlinger tilsagnId={tilsagn.id} handlinger={handlinger} />
        </HStack>
        <Separator />

        <Heading size="medium" level="3">
          Detaljer
        </Heading>
      </Box>
      <TwoColumnGrid separator>
        <HGrid columns={1} gap="space-8">
          <HGrid columns={{ xl: 2 }} gap="space-16">
            <VStack gap="space-16" className="flex-1">
              <MetadataVStack
                label={tilsagnTekster.bestillingsnummer.label}
                value={bestillingsnummer}
              />
              <MetadataVStack
                label={tilsagnTekster.kostnadssted.label}
                value={formaterNavEnhet(kostnadssted)}
              />
              <MetadataVStack
                label={tilsagnTekster.periode.label}
                value={formaterPeriode(periode)}
              />
            </VStack>
            <VStack gap="space-16" className="flex-1">
              <MetadataVStack
                label={tilsagnTekster.status.label}
                value={<TilsagnTag status={status} />}
              />
              <MetadataVStack
                label={tilsagnTekster.type.label}
                value={tilsagnTekster.type.beskrivelse(type)}
              />
            </VStack>
          </HGrid>
          {deltakere.length > 0 && (
            <MetadataVStack
              label={tilsagnTekster.deltakere.label}
              value={
                <ul>
                  {deltakere.map((deltaker) => (
                    <li key={deltaker.deltakerId}>
                      <TilsagnDeltakerCompact deltaker={deltaker} />
                    </li>
                  ))}
                </ul>
              }
            />
          )}
          <Separator />
          <VStack gap="space-16" className="flex-1">
            <MetadataFritekstfelt label={tilsagnTekster.kommentar.label} value={kommentar} />
            {stotterBeskrivelseTilArrangor(gjennomforing.type) && (
              <MetadataFritekstfelt label={tilsagnTekster.beskrivelse.label} value={beskrivelse} />
            )}
          </VStack>
          <Show below="lg">
            <Separator />
          </Show>
        </HGrid>
        <TilsagnBeregning
          tilsagn={tilsagn}
          beregning={beregning}
          annullering={annullering}
          tilOppgjor={tilOppgjor}
        />
      </TwoColumnGrid>
      <TilsagnBeslutningshandlinger
        key={tilsagn.id}
        tilsagnId={tilsagn.id}
        handlinger={handlinger}
      />
    </VStack>
  );
}

function TilsagnBeslutningsmeldinger({
  opprettelse,
  annullering,
  tilOppgjor,
}: Pick<TilsagnDetaljerDto, "opprettelse" | "annullering" | "tilOppgjor">) {
  return (
    <>
      <TotrinnskontrollReturnert heading="Tilsagnet ble returnert" opprettelse={opprettelse} />
      {erTilBeslutning(annullering) && (
        <AarsakerOgBegrunnelse
          heading="Tilsagnet annulleres"
          tekster={[
            `${utledBehandletAvNavn(annullering)} sendte tilsagnet til annullering den ${formaterDato(
              annullering.behandling.tidspunkt,
            )}.`,
          ]}
          aarsaker={formaterTilsagnsaarsaker(annullering.behandling.aarsaker)}
          begrunnelse={annullering.behandling.begrunnelse}
        />
      )}
      {erReturnert(annullering) && !tilOppgjor && (
        <AarsakerOgBegrunnelse
          heading="Annullering avvist"
          tekster={[
            `${utledBesluttetAvNavn(annullering)} avviste annullering den ${formaterDato(
              annullering.beslutning.tidspunkt,
            )}.`,
          ]}
          aarsaker={formaterTilsagnsaarsaker(annullering.beslutning.aarsaker)}
          begrunnelse={annullering.beslutning.begrunnelse}
        />
      )}
      {erTilBeslutning(tilOppgjor) && (
        <AarsakerOgBegrunnelse
          heading="Tilsagnet gjøres opp"
          ingress="Gjenstående beløp gjøres opp uten at det gjøres en utbetaling"
          tekster={[
            `${utledBehandletAvNavn(tilOppgjor)} sendte tilsagnet til oppgjør den ${formaterDato(
              tilOppgjor.behandling.tidspunkt,
            )}.`,
          ]}
          aarsaker={formaterTilsagnsaarsaker(tilOppgjor.behandling.aarsaker)}
          begrunnelse={tilOppgjor.behandling.begrunnelse}
        />
      )}
      {erReturnert(tilOppgjor) && (
        <AarsakerOgBegrunnelse
          heading="Oppgjør avvist"
          tekster={[
            `${utledBesluttetAvNavn(tilOppgjor)} avviste oppgjør den ${formaterDato(
              tilOppgjor.beslutning.tidspunkt,
            )}.`,
          ]}
          aarsaker={formaterTilsagnsaarsaker(tilOppgjor.beslutning.aarsaker)}
          begrunnelse={tilOppgjor.beslutning.begrunnelse}
        />
      )}
    </>
  );
}

function TilsagnBeregning({
  tilsagn: { status, belopBrukt, belopGjenstaende },
  beregning: { prismodell, pris, regnestykke, stengt },
  annullering,
  tilOppgjor,
}: Pick<TilsagnDetaljerDto, "tilsagn" | "beregning" | "annullering" | "tilOppgjor">) {
  return (
    <HGrid columns={1} gap="space-8" align="center">
      {prismodell.entries.map((entry) => (
        <MetadataVStack
          key={entry.label}
          label={entry.label}
          value={entry.value ? getDataElement(entry.value) : "-"}
        />
      ))}
      <Separator />
      <VStack gap="space-16">
        <MetadataVStack
          label={tilsagnTekster.beregning.belop.label}
          value={formaterValuta(pris.belop, pris.valuta)}
        />
        <MetadataVStack
          label={tilsagnTekster.belopBrukt.label}
          value={formaterValuta(belopBrukt.belop, belopBrukt.valuta)}
        />
        <MetadataVStack
          label={tilsagnTekster.belopGjenstaende.label}
          value={formaterValuta(belopGjenstaende.belop, belopGjenstaende.valuta)}
        />
      </VStack>
      {regnestykke && (
        <>
          <Separator />
          <Box>
            <Heading size="small" level="4" spacing>
              Beregning
            </Heading>
            <VStack gap="space-16">
              <TilsagnRegnestykke regnestykke={regnestykke} />
              <TilsagnStengtePerioder stengt={stengt} />
            </VStack>
          </Box>
        </>
      )}
      {status.type === TilsagnStatus.ANNULLERT && (
        <>
          <Separator />
          <TotrinnsBegrunnelse
            title="Begrunnelse for annullering"
            aarsaker={formaterTilsagnsaarsaker(annullering?.behandling.aarsaker ?? [])}
            begrunnelse={annullering?.behandling.begrunnelse}
          />
        </>
      )}
      {status.type === TilsagnStatus.OPPGJORT && (
        <>
          <Separator />
          <TotrinnsBegrunnelse
            title="Begrunnelse for oppgjør"
            aarsaker={formaterTilsagnsaarsaker(tilOppgjor?.behandling.aarsaker ?? [])}
            begrunnelse={tilOppgjor?.behandling.begrunnelse}
          />
        </>
      )}
    </HGrid>
  );
}

function formaterTilsagnsaarsaker(aarsaker: string[]) {
  return aarsaker.map((aarsak) => aarsakTilTekst(aarsak as TilsagnStatusAarsak));
}
