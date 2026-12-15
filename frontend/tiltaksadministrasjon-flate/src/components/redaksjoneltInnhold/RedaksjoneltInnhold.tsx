import { BodyLong, Box, Heading, HStack, InfoCard, List } from "@navikt/ds-react";
import { LokalInformasjonContainer, PortableText } from "@mr/frontend-common";
import { RedaksjoneltInnholdContainer } from "@/components/redaksjoneltInnhold/RedaksjoneltInnholdContainer";
import { RedaksjoneltInnholdTabs } from "@/components/redaksjoneltInnhold/RedaksjoneltInnholdTabs";
import { Faneinnhold, FaneinnholdLenke, TiltakstypeDto } from "@tiltaksadministrasjon/api-client";
import { Lenke as LenkeComponent } from "@mr/frontend-common/components/lenke/Lenke";
import { InformationSquareIcon } from "@navikt/aksel-icons";

interface Props {
  tiltakstype?: TiltakstypeDto | null;
  beskrivelse: string | null;
  faneinnhold: Faneinnhold | null;
}

export function RedaksjoneltInnhold({ tiltakstype, beskrivelse, faneinnhold }: Props) {
  const veilederinfo = tiltakstype?.veilederinfo ?? null;

  const lenker = [...(veilederinfo?.faneinnhold?.lenker ?? []), ...(faneinnhold?.lenker ?? [])];

  return (
    <RedaksjoneltInnholdContainer>
      {beskrivelse && (
        <BodyLong style={{ whiteSpace: "pre-wrap" }} textColor="subtle" size="medium">
          {beskrivelse}
        </BodyLong>
      )}
      {veilederinfo?.beskrivelse && (
        <>
          <Heading size="medium" level="2">
            Generell informasjon
          </Heading>
          <BodyLong size="large" style={{ whiteSpace: "pre-wrap" }}>
            {veilederinfo.beskrivelse}
          </BodyLong>
        </>
      )}
      <Heading size="medium" level="3">
        Faneinnhold
      </Heading>
      <RedaksjoneltInnholdTabs
        forHvem={
          <DetaljerFane
            tiltakstype={veilederinfo?.faneinnhold?.forHvem}
            tiltakstypeAlert={veilederinfo?.faneinnhold?.forHvemInfoboks}
            gjennomforing={faneinnhold?.forHvem}
            gjennomforingAlert={faneinnhold?.forHvemInfoboks}
          />
        }
        detaljerOgInnhold={
          <DetaljerFane
            tiltakstype={veilederinfo?.faneinnhold?.detaljerOgInnhold}
            tiltakstypeAlert={veilederinfo?.faneinnhold?.detaljerOgInnholdInfoboks}
            gjennomforing={faneinnhold?.detaljerOgInnhold}
            gjennomforingAlert={faneinnhold?.detaljerOgInnholdInfoboks}
          />
        }
        pameldingOgVarighet={
          <DetaljerFane
            tiltakstype={veilederinfo?.faneinnhold?.pameldingOgVarighet}
            tiltakstypeAlert={veilederinfo?.faneinnhold?.pameldingOgVarighetInfoboks}
            gjennomforing={faneinnhold?.pameldingOgVarighet}
            gjennomforingAlert={faneinnhold?.pameldingOgVarighetInfoboks}
          />
        }
        kontaktinfo={
          <DetaljerFane
            tiltakstype={veilederinfo?.faneinnhold?.kontaktinfo}
            tiltakstypeAlert={veilederinfo?.faneinnhold?.kontaktinfoInfoboks}
            gjennomforing={faneinnhold?.kontaktinfo}
            gjennomforingAlert={faneinnhold?.kontaktinfoInfoboks}
          />
        }
        lenker={lenker.length ? <RedaksjoneltInnholdLenker lenker={lenker} /> : null}
        delMedBruker={
          (faneinnhold?.delMedBruker ?? veilederinfo?.faneinnhold?.delMedBruker) ? (
            <BodyLong as="div" size="small" className="prose">
              {faneinnhold?.delMedBruker ?? veilederinfo?.faneinnhold?.delMedBruker}
            </BodyLong>
          ) : null
        }
      />
    </RedaksjoneltInnholdContainer>
  );
}

interface DetaljerFaneProps {
  gjennomforingAlert?: string | null;
  tiltakstypeAlert?: string | null;
  gjennomforing?: any;
  tiltakstype?: any;
}

function DetaljerFane({
  gjennomforingAlert,
  tiltakstypeAlert,
  gjennomforing,
  tiltakstype,
}: DetaljerFaneProps) {
  if (!gjennomforingAlert && !tiltakstypeAlert && !gjennomforing && !tiltakstype) {
    return null;
  }

  return (
    <Box paddingBlock="space-16">
      {tiltakstype && (
        <>
          {tiltakstypeAlert && (
            <InfoCard data-color="info">
              <InfoCard.Message icon={<InformationSquareIcon aria-hidden />}>
                {tiltakstypeAlert}
              </InfoCard.Message>
            </InfoCard>
          )}
          <PortableText value={tiltakstype} />
        </>
      )}
      {(gjennomforing || gjennomforingAlert) && (
        <LokalInformasjonContainer>
          <Heading level="2" size="small" spacing>
            Lokal Informasjon
          </Heading>
          {gjennomforingAlert && (
            <InfoCard data-color="info">
              <InfoCard.Message icon={<InformationSquareIcon aria-hidden />}>
                {gjennomforingAlert}
              </InfoCard.Message>
            </InfoCard>
          )}
          <PortableText value={gjennomforing} />
        </LokalInformasjonContainer>
      )}
    </Box>
  );
}

export function RedaksjoneltInnholdLenker({ lenker }: { lenker: FaneinnholdLenke[] }) {
  return (
    <Box marginBlock="space-16" asChild>
      <List as="ul">
        {lenker.map((lenke, index) => (
          <List.Item key={index} className="wrap-break-word">
            <HStack gap="space-16">
              <LenkeComponent
                to={lenke.lenke}
                target={lenke.apneINyFane ? "_blank" : "_self"}
                isExternal={lenke.apneINyFane}
              >
                {lenke.lenkenavn} ({lenke.lenke})
              </LenkeComponent>
              {lenke.visKunForVeileder ? <small>(Vises kun i Modia)</small> : null}
            </HStack>
          </List.Item>
        ))}
      </List>
    </Box>
  );
}
