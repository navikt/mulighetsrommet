import { EnkeltplassTag } from "@/components/statuselementer/EnkeltplassTag";
import {
  type Oppgave,
  OppgaveEnhet,
  OppgaveTag,
  OppgaveType,
} from "@tiltaksadministrasjon/api-client";
import { formaterDato } from "@mr/frontend-common/utils/date";
import {
  BankNoteIcon,
  GavelSoundBlockIcon,
  HandshakeIcon,
  PiggybankIcon,
} from "@navikt/aksel-icons";
import {
  BodyShort,
  Box,
  Link,
  LinkCard,
  Spacer,
  Tag,
  TagProps,
  Tooltip,
  VStack,
} from "@navikt/ds-react";
import { type ComponentType, type ComponentPropsWithRef, ReactNode } from "react";
import { Link as ReactRouterLink } from "react-router";

const oppgaveTagComponents: Record<OppgaveTag, ComponentType> = {
  [OppgaveTag.ENKELTPLASS]: EnkeltplassTag,
};

interface OppgaveProps {
  oppgave: Oppgave;
}

export function Oppgave({ oppgave }: OppgaveProps) {
  const { title, navn, type, description, link, createdAt, arrangor, tags = [] } = oppgave;
  return (
    <LinkCard>
      <Box asChild borderRadius="12" padding="space-8" background="neutral-moderate">
        <LinkCard.Icon>
          <OppgaveIcon type={type} fontSize="2rem" />
        </LinkCard.Icon>
      </Box>
      <LinkCard.Title>
        <LinkCard.Anchor asChild>
          <Link as={ReactRouterLink} to={link.link}>
            {title}
          </Link>
        </LinkCard.Anchor>
      </LinkCard.Title>
      <LinkCard.Description>
        <VStack>
          {arrangor && (
            <BodyShort textColor="subtle">
              {arrangor.navn} ({arrangor.organisasjonsnummer})
            </BodyShort>
          )}
          {description}
        </VStack>
      </LinkCard.Description>
      <LinkCard.Footer>
        <OppgaveStatus
          variant={getOppgaveVariant(type)}
          label={navn}
          icon={<OppgaveIcon type={type} />}
        />
        <OppgaveEnheter enheter={oppgave.enheter} />
        {tags.map((tag) => {
          const TagComponent = oppgaveTagComponents[tag];
          return <TagComponent key={tag} />;
        })}
        <Spacer />
        <BodyShort textColor="subtle" size="small">
          Opprettet {formaterDato(createdAt)}
        </BodyShort>
      </LinkCard.Footer>
    </LinkCard>
  );
}

function OppgaveIcon({ type, fontSize }: { type: OppgaveType; fontSize?: string }) {
  switch (type) {
    case OppgaveType.AVTALE_MANGLER_ADMINISTRATOR:
    case OppgaveType.GJENNOMFORING_MANGLER_ADMINISTRATOR:
      return <HandshakeIcon fontSize={fontSize} />;
    case OppgaveType.UTBETALING_RETURNERT:
    case OppgaveType.UTBETALING_TIL_BEHANDLING:
    case OppgaveType.UTBETALING_TIL_GODKJENNING:
    case OppgaveType.UTBETALING_TIL_AVBRYTELSE:
    case OppgaveType.UTBETALING_MANGLER_TILSAGN:
      return <BankNoteIcon fontSize={fontSize} />;
    case OppgaveType.TILSAGN_TIL_OPPGJOR:
    case OppgaveType.TILSAGN_TIL_ANNULLERING:
    case OppgaveType.TILSAGN_RETURNERT:
    case OppgaveType.TILSAGN_TIL_GODKJENNING:
    case OppgaveType.DELTAKER_MANGLER_TILSAGN:
      return <PiggybankIcon fontSize={fontSize} />;
    case OppgaveType.ENKELTPLASS_TIL_GODKJENNING:
    case OppgaveType.ENKELTPLASS_SATT_PA_VENT:
    case OppgaveType.TILSKUDDBEHANDLING_TIL_GODKJENNING:
    case OppgaveType.TILSKUDDBEHANDLING_RETURNERT:
      return <GavelSoundBlockIcon fontSize={fontSize} />;
  }
}

function getOppgaveVariant(type: OppgaveType) {
  switch (type) {
    case OppgaveType.TILSAGN_TIL_OPPGJOR:
    case OppgaveType.AVTALE_MANGLER_ADMINISTRATOR:
    case OppgaveType.GJENNOMFORING_MANGLER_ADMINISTRATOR:
    case OppgaveType.ENKELTPLASS_SATT_PA_VENT:
    case OppgaveType.UTBETALING_TIL_AVBRYTELSE:
    case OppgaveType.UTBETALING_MANGLER_TILSAGN:
    case OppgaveType.DELTAKER_MANGLER_TILSAGN:
      return "warning";
    case OppgaveType.TILSAGN_TIL_ANNULLERING:
    case OppgaveType.TILSAGN_RETURNERT:
    case OppgaveType.UTBETALING_RETURNERT:
    case OppgaveType.TILSKUDDBEHANDLING_RETURNERT:
      return "error";
    case OppgaveType.TILSAGN_TIL_GODKJENNING:
    case OppgaveType.UTBETALING_TIL_GODKJENNING:
    case OppgaveType.ENKELTPLASS_TIL_GODKJENNING:
    case OppgaveType.TILSKUDDBEHANDLING_TIL_GODKJENNING:
      return "info";
    case OppgaveType.UTBETALING_TIL_BEHANDLING:
      return "success";
  }
}

interface OppgaveStatusProps {
  variant: TagProps["variant"];
  label: string;
  icon: ReactNode;
}

function OppgaveStatus({ variant, label, icon }: OppgaveStatusProps) {
  return (
    <Tag size="small" variant={variant} icon={icon}>
      {label}
    </Tag>
  );
}

function OppgaveEnheter({ enheter }: { enheter: OppgaveEnhet[] }) {
  switch (enheter.length) {
    case 0:
      return null;
    case 1:
      return <OppgaveEnhetTag enhet={enheter[0]} />;
    default:
      return <OppgaveEnheterTag enheter={enheter} />;
  }
}

type OppgaveEnhetTagProps = Omit<ComponentPropsWithRef<typeof Tag>, "children"> & {
  enhet: OppgaveEnhet;
  antallAndreEnheter?: number;
};

function OppgaveEnhetTag({ enhet, antallAndreEnheter = 0, ...tagProps }: OppgaveEnhetTagProps) {
  return (
    <Tag data-color="neutral" size="small" variant="moderate" {...tagProps}>
      {enhet.navn}
      {antallAndreEnheter > 0 ? ` + ${antallAndreEnheter}` : ""}
    </Tag>
  );
}

function OppgaveEnheterTag({ enheter }: { enheter: OppgaveEnhet[] }) {
  const andreEnheter = enheter.slice(1);
  const andreEnheterNavn = andreEnheter.map((e) => e.navn).join(", ");
  return (
    <Tooltip content={andreEnheterNavn} describesChild>
      <OppgaveEnhetTag enhet={enheter[0]} antallAndreEnheter={andreEnheter.length} />
    </Tooltip>
  );
}
