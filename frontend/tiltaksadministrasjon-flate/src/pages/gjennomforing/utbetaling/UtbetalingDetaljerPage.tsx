import { Endringshistorikk } from "@/components/endringshistorikk/Endringshistorikk";
import {
  EndringshistorikkType,
  TilsagnType,
  Tilskuddstype,
  UtbetalingDto,
  UtbetalingHandling,
  UtbetalingLinjeDto,
  UtbetalingStatusDtoType,
  OpprettUtbetalingLinjerRequest,
  FieldError,
  UtbetalingStatusAarsak,
} from "@tiltaksadministrasjon/api-client";
import { formaterValutaBelop } from "@mr/frontend-common/utils/utils";
import {
  BodyShort,
  Box,
  Button,
  CopyButton,
  Heading,
  HelpText,
  HGrid,
  HStack,
  Link,
  VStack,
  InlineMessage,
} from "@navikt/ds-react";
import { Link as ReactRouterLink, useNavigate } from "react-router";
import { UtbetalingStatusTag } from "@/components/utbetaling/UtbetalingStatusTag";
import { utbetalingTekster } from "@/components/utbetaling/UtbetalingTekster";
import UtbetalingBeregningView from "@/components/utbetaling/beregning/UtbetalingBeregningView";
import {
  formaterDato,
  formaterPeriode,
  subDuration,
  yyyyMMddFormatting,
} from "@mr/frontend-common/utils/date";
import {
  useUtbetaling,
  useUtbetalingBeregning,
  useUtbetalingsLinjer,
} from "./utbetalingPageLoader";
import { useRequiredParams } from "@/hooks/useRequiredParams";
import { BesluttUtbetalingLinjeView } from "@/components/utbetaling/BesluttUtbetalingLinjeView";
import { RedigerUtbetalingLinjeView } from "@/components/utbetaling/RedigerUtbetalingLinjeView";
import {
  MetadataFritekstfelt,
  MetadataVStack,
  Separator,
} from "@mr/frontend-common/components/datadriven/Metadata";
import { UtbetalingTypeTag } from "@mr/frontend-common/components/utbetaling/UtbetalingTypeTag";
import { TwoColumnGrid } from "@/layouts/TwoColumGrid";
import { BetalingsinformasjonDetaljer } from "@/components/utbetaling/BetalingsinformasjonDetaljer";
import { useState } from "react";
import {
  FileCheckmarkIcon,
  FilePdfIcon,
  PencilIcon,
  PiggybankIcon,
  PlusCircleIcon,
  TrashFillIcon,
  XMarkIcon,
} from "@navikt/aksel-icons";
import { Handlinger } from "@/components/handlinger/Handlinger";
import { OpprettKorreksjonModal } from "@/components/utbetaling/OpprettKorreksjonModal";
import { useUtbetalingLinjeForm } from "@/components/utbetaling/form/useUtbetalingLinjeForm";
import { UseFormReturn } from "react-hook-form";
import { SlettUtbetalingModal } from "@/components/utbetaling/SlettUtbetalingModal";
import { AvbrytUtbetalingModal } from "@/components/utbetaling/AvbrytUtbetalingModal";
import { AvslaAvbrytelseUtbetalingModal } from "@/components/utbetaling/AvslaAvbrytelseUtbetalingModal";
import { ErrorFieldSummary } from "@/components/skjema/ValideringsfeilOppsummering";
import { TotrinnskontrollUtbetalingAvbrytelse } from "@/components/totrinnskontroll/TotrinnskontrollUtbetalingAvbrytelse";
import { TotrinnsBegrunnelse } from "@mr/frontend-common/components/TotrinnsBegrunnelse";
import { aarsakTilTekst } from "@/utils/Utils";
import { BekreftAvbrytelseModal } from "@/components/utbetaling/BekreftAvbrytelseModal";
import { fetchVedleggPdfBlob, useVedleggForUtbetaling } from "@/api/utbetaling/useVedleggPdfBlob";
import { useOpenPdfInNewTab } from "@/hooks/useOpenPdfInNewTab";

function useUtbetalingDetaljerData() {
  const { utbetalingId } = useRequiredParams(["utbetalingId"]);
  const { utbetaling, handlinger } = useUtbetaling(utbetalingId);
  const { data: beregning } = useUtbetalingBeregning({ navEnheter: [] }, utbetalingId);
  return { utbetaling, handlinger, beregning };
}

export function UtbetalingDetaljerPage() {
  const navigate = useNavigate();
  const [errors, setErrors] = useState<FieldError[]>([]);
  const [modalVariant, setModalVariant] = useState<UtbetalingHandling | null>(null);
  const { open, feilmelding } = useOpenPdfInNewTab();

  const { utbetaling, handlinger, beregning } = useUtbetalingDetaljerData();
  const { data: utbetalingLinjer } = useUtbetalingsLinjer(utbetaling.id);
  const { data: vedlegg = [] } = useVedleggForUtbetaling(utbetaling.id);

  const { gjennomforingId, periode, tilskuddstype } = utbetaling;

  const tilsagnsTypeFraTilskudd = tilsagnType(tilskuddstype);

  function opprettEkstraTilsagn() {
    return navigate(
      `/gjennomforinger/${gjennomforingId}/tilsagn/opprett-tilsagn` +
        `?type=${tilsagnsTypeFraTilskudd}` +
        `&periodeStart=${periode.start}` +
        `&periodeSlutt=${yyyyMMddFormatting(subDuration(periode.slutt, { days: 1 }))}`,
    );
  }

  const { form, hentGodkjenteTilsagn } = useUtbetalingLinjeForm(utbetaling, utbetalingLinjer);

  return (
    <VStack>
      <HStack justify="end">
        <Endringshistorikk id={utbetaling.id} type={EndringshistorikkType.UTBETALING} />
        <Handlinger
          handlinger={handlinger}
          grupper={[
            {
              items: [
                {
                  label: "Opprett korreksjon",
                  onClick: () => setModalVariant(UtbetalingHandling.OPPRETT_KORREKSJON),
                  icon: <PlusCircleIcon />,
                  handling: UtbetalingHandling.OPPRETT_KORREKSJON,
                },
              ],
            },
            {
              items: [
                {
                  handling: UtbetalingHandling.REDIGER,
                  label: "Rediger utbetaling",
                  href: "rediger-utbetaling",
                  icon: <PencilIcon />,
                },
                {
                  handling: UtbetalingHandling.OPPRETT_TILSAGN,
                  label: utbetalingTekster.linje.handlinger.opprettTilsagn(tilsagnsTypeFraTilskudd),
                  onClick: opprettEkstraTilsagn,
                  icon: <PiggybankIcon />,
                },
                {
                  handling: UtbetalingHandling.HENT_GODKJENTE_TILSAGN,
                  label: utbetalingTekster.linje.handlinger.hentGodkjenteTilsagn,
                  onClick: hentGodkjenteTilsagn,
                  icon: <FileCheckmarkIcon />,
                },
              ],
            },
            {
              items: [
                {
                  handling: UtbetalingHandling.SEND_TIL_AVBRYTELSE,
                  label: utbetalingTekster.avbrutt.handling.sendTilAvbrytelse.label,
                  onClick: () => setModalVariant(UtbetalingHandling.SEND_TIL_AVBRYTELSE),
                  variant: "danger",
                  icon: <XMarkIcon />,
                },
                {
                  handling: UtbetalingHandling.SLETT,
                  label: "Slett utbetaling",
                  onClick: () => setModalVariant(UtbetalingHandling.SLETT),
                  icon: <TrashFillIcon />,
                },
              ],
            },
          ]}
        />
      </HStack>
      <Separator />
      <VStack gap="space-12">
        <TotrinnskontrollUtbetalingAvbrytelse utbetaling={utbetaling} />
        <TwoColumnGrid separator>
          <Box>
            <Heading size="medium" spacing level="3" data-testid="utbetaling-til-utbetaling">
              Detaljer
            </Heading>
            <VStack gap="space-16">
              <MetadataVStack
                label={utbetalingTekster.metadata.status}
                value={<UtbetalingStatusTag status={utbetaling.status} />}
              />
              {utbetaling.avbruttBegrunnelse && (
                <MetadataFritekstfelt
                  label={utbetalingTekster.metadata.avbruttBegrunnelse}
                  value={utbetaling.avbruttBegrunnelse}
                />
              )}
              <MetadataVStack
                label={utbetalingTekster.metadata.periode}
                value={formaterPeriode(utbetaling.periode)}
              />
              <MetadataVStack
                label={utbetalingTekster.beregning.belop.label}
                value={formaterValutaBelop(utbetaling.beregning)}
              />
              {utbetaling.type.tagName && (
                <HGrid columns="1fr 1fr" gap="space-24">
                  <MetadataVStack
                    label={utbetalingTekster.metadata.type}
                    value={
                      <HStack gap="space-4">
                        {utbetaling.type.displayName}
                        <UtbetalingTypeTag type={utbetaling.type.displayName} />
                      </HStack>
                    }
                  />
                  {utbetaling.korreksjon?.opprinneligUtbetaling && (
                    <MetadataVStack
                      label={utbetalingTekster.korreksjon.gjelderUtbetaling}
                      value={
                        <Link
                          as={ReactRouterLink}
                          to={`/gjennomforinger/${utbetaling.gjennomforingId}/utbetalinger/${utbetaling.korreksjon.opprinneligUtbetaling}`}
                        >
                          Opprinnelig utbetaling
                        </Link>
                      }
                    />
                  )}
                </HGrid>
              )}
              {utbetaling.korreksjon && (
                <MetadataFritekstfelt
                  label={utbetalingTekster.korreksjon.begrunnelse}
                  value={utbetaling.korreksjon.begrunnelse}
                />
              )}
              {utbetaling.utbetalesTidligstDato && (
                <MetadataVStack
                  label={
                    <HStack align="center" gap="space-4">
                      {utbetalingTekster.metadata.utbetalesTidligstDato}
                      <HelpText>
                        {utbetalingTekster.metadata.utbetalesTidligstDatoHelpText}
                      </HelpText>
                    </HStack>
                  }
                  value={formaterDato(utbetaling.utbetalesTidligstDato)}
                />
              )}
            </VStack>
          </Box>
          <Box>
            <Heading size="medium" level="3" spacing>
              Betalingsinformasjon
            </Heading>
            <VStack gap="space-16">
              {utbetaling.betalingsinformasjon && (
                <BetalingsinformasjonDetaljer
                  betalingsinformasjon={utbetaling.betalingsinformasjon}
                />
              )}
              {utbetaling.begrunnelseMindreBetalt && (
                <MetadataFritekstfelt
                  label={utbetalingTekster.metadata.begrunnelseMindreBetalt}
                  value={utbetaling.begrunnelseMindreBetalt}
                />
              )}
              {utbetaling.kommentarAvvik && (
                <MetadataFritekstfelt
                  label={utbetalingTekster.metadata.kommentarAvvik}
                  value={utbetaling.kommentarAvvik}
                />
              )}
              {utbetaling.kommentar && (
                <MetadataFritekstfelt
                  label={utbetalingTekster.metadata.kommentar}
                  value={utbetaling.kommentar}
                />
              )}
              {utbetaling.status.type === UtbetalingStatusDtoType.AVBRUTT_AV_NAV &&
                utbetaling.avbrytelse && (
                  <>
                    <Separator />
                    <TotrinnsBegrunnelse
                      title="Begrunnelse for avbrytelse"
                      aarsaker={utbetaling.avbrytelse.behandling.aarsaker.map((arsak) =>
                        aarsakTilTekst(arsak as UtbetalingStatusAarsak),
                      )}
                      begrunnelse={utbetaling.avbrytelse.behandling.begrunnelse}
                    />
                  </>
                )}

              <Box>
                <Heading size="medium" level="3" spacing>
                  Journalpost i Gosys
                </Heading>
                <HGrid gap="space-16" columns={2}>
                  <MetadataVStack
                    label="Dokumenter"
                    value={
                      vedlegg.length > 0 ? (
                        <VStack gap="space-4">
                          {vedlegg.map((vedlegg) => (
                            <Button
                              key={vedlegg.dokumentInfoId}
                              type="button"
                              variant="tertiary"
                              size="small"
                              onClick={() =>
                                open(() =>
                                  fetchVedleggPdfBlob(utbetaling.id, vedlegg.dokumentInfoId),
                                )
                              }
                              className="self-start"
                              icon={<FilePdfIcon aria-hidden />}
                            >
                              {vedlegg.tittel || "Vedlegg"}
                            </Button>
                          ))}
                          {feilmelding && (
                            <InlineMessage status="error" size="small">
                              {feilmelding}
                            </InlineMessage>
                          )}
                        </VStack>
                      ) : (
                        <BodyShort>Fant ingen tilgjengelige dokumenter</BodyShort>
                      )
                    }
                  />
                  {utbetaling.journalpostId && (
                    <MetadataVStack
                      label="Journalpost-ID"
                      value={
                        <HStack align="center">
                          <CopyButton
                            size="small"
                            copyText={utbetaling.journalpostId}
                            title="Kopier journalpost-ID"
                          />
                          {utbetaling.journalpostId}
                        </HStack>
                      }
                    />
                  )}
                </HGrid>
              </Box>
            </VStack>
          </Box>
        </TwoColumnGrid>
        <UtbetalingBeregningView
          utbetalingId={utbetaling.id}
          beregning={beregning}
          blokkeringer={utbetaling.blokkeringer}
        />
        <UtbetalingLinjeView
          utbetaling={utbetaling}
          utbetalingLinjer={utbetalingLinjer}
          handlinger={handlinger}
          form={form}
        />
        <HStack gap="space-8" justify={"end"}>
          <ErrorFieldSummary errors={errors} />
          {handlinger.includes(UtbetalingHandling.AVSLA_AVBRYTELSE) && (
            <Button
              variant="secondary"
              size="small"
              type="button"
              onClick={() => setModalVariant(UtbetalingHandling.AVSLA_AVBRYTELSE)}
            >
              {utbetalingTekster.avbrutt.handling.avsla.label}
            </Button>
          )}
          {handlinger.includes(UtbetalingHandling.GODKJENN_AVBRYTELSE) && (
            <Button
              size="small"
              variant="primary"
              type="button"
              onClick={() => setModalVariant(UtbetalingHandling.GODKJENN_AVBRYTELSE)}
            >
              {utbetalingTekster.avbrutt.handling.godkjenn.label}
            </Button>
          )}

          <AvbrytUtbetalingModal
            utbetalingId={utbetaling.id}
            open={modalVariant === UtbetalingHandling.SEND_TIL_AVBRYTELSE}
            onClose={() => setModalVariant(null)}
          />
          <BekreftAvbrytelseModal
            utbetalingId={utbetaling.id}
            setErrors={setErrors}
            open={modalVariant === UtbetalingHandling.GODKJENN_AVBRYTELSE}
            onClose={() => setModalVariant(null)}
          />
          <AvslaAvbrytelseUtbetalingModal
            utbetalingId={utbetaling.id}
            open={modalVariant === UtbetalingHandling.AVSLA_AVBRYTELSE}
            onClose={() => setModalVariant(null)}
          />
          <OpprettKorreksjonModal
            utbetaling={utbetaling}
            open={modalVariant === UtbetalingHandling.OPPRETT_KORREKSJON}
            close={() => setModalVariant(null)}
          />
          <SlettUtbetalingModal
            utbetalingId={utbetaling.id}
            open={modalVariant === UtbetalingHandling.SLETT}
            onClose={() => setModalVariant(null)}
          />
        </HStack>
      </VStack>
    </VStack>
  );
}

interface UtbetalingLinjeViewProps {
  utbetaling: UtbetalingDto;
  utbetalingLinjer: UtbetalingLinjeDto[];
  handlinger: UtbetalingHandling[];
  form: UseFormReturn<OpprettUtbetalingLinjerRequest>;
}

function UtbetalingLinjeView({
  utbetaling,
  utbetalingLinjer,
  handlinger,
  form,
}: UtbetalingLinjeViewProps) {
  switch (utbetaling.status.type) {
    case UtbetalingStatusDtoType.VENTER_PA_ARRANGOR:
    case UtbetalingStatusDtoType.BLOKKERT_FOR_INNSENDING:
    case UtbetalingStatusDtoType.AVBRUTT_AV_ARRANGOR:
    case UtbetalingStatusDtoType.AVBRUTT_AV_NAV:
    case UtbetalingStatusDtoType.TIL_AVBRYTELSE:
      return null;

    case UtbetalingStatusDtoType.RETURNERT:
    case UtbetalingStatusDtoType.KLAR_TIL_BEHANDLING:
      return (
        <RedigerUtbetalingLinjeView
          utbetaling={utbetaling}
          handlinger={handlinger}
          utbetalingLinjer={utbetalingLinjer}
          form={form}
        />
      );

    case UtbetalingStatusDtoType.TIL_GODKJENNING:
    case UtbetalingStatusDtoType.OVERFORT_TIL_UTBETALING:
    case UtbetalingStatusDtoType.DELVIS_UTBETALT:
    case UtbetalingStatusDtoType.UTBETALT:
      return <BesluttUtbetalingLinjeView utbetaling={utbetaling} />;
  }
}

function tilsagnType(tilskuddstype: Tilskuddstype): TilsagnType {
  switch (tilskuddstype) {
    case Tilskuddstype.TILTAK_DRIFTSTILSKUDD:
      return TilsagnType.EKSTRATILSAGN;
    case Tilskuddstype.TILTAK_OPPLAERING_TILSKUDD:
      return TilsagnType.TILSKUDD_TIL_OPPLAERING;
    case Tilskuddstype.TILTAK_INVESTERINGER:
      return TilsagnType.INVESTERING;
  }
}
