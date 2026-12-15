import { AmoKategoriseringDetaljer } from "@/components/amoKategorisering/AmoKategoriseringDetaljer";
import { RegistrerteOpsjoner } from "@/components/avtaler/opsjoner/RegistrerteOpsjoner";
import { hentOpsjonsmodell } from "@/components/avtaler/opsjoner/opsjonsmodeller";
import { avtaletekster } from "@/components/ledetekster/avtaleLedetekster";
import { UtdanningslopDetaljer } from "@/components/utdanning/UtdanningslopDetaljer";
import { TwoColumnGrid } from "@/layouts/TwoColumGrid";
import { ArrangorKontaktpersonDetaljer } from "@/pages/arrangor/ArrangorKontaktpersonDetaljer";
import { avtaletypeTilTekst, kursOgTiltakErStudiespesialisering } from "@/utils/Utils";
import { Avtaletype } from "@tiltaksadministrasjon/api-client";
import { Lenke } from "@mr/frontend-common/components/lenke/Lenke";
import {
  Definisjonsliste,
  Definition,
} from "@mr/frontend-common/components/definisjonsliste/Definisjonsliste";
import { NOM_ANSATT_SIDE } from "@mr/frontend-common/constants";
import { InfoCard, Link } from "@navikt/ds-react";
import { formaterDato } from "@mr/frontend-common/utils/date";
import { Link as ReactRouterLink } from "react-router";
import { useAvtale } from "@/api/avtaler/useAvtale";
import { useGetAvtaleIdFromUrlOrThrow } from "@/hooks/useGetAvtaleIdFromUrl";
import { useAvtaleRammedetaljer } from "@/api/avtaler/useAvtaleRammedetaljer";
import { AvtaleRammedetaljer } from "@/components/avtaler/AvtaleRammedetaljer";
import { DetaljerLayout } from "@/components/detaljside/DetaljerLayout";
import { AvtalePageLayout } from "@/pages/avtaler/AvtalePageLayout";
import { AvtalePrismodellDetaljer } from "@/components/avtaler/AvtalePrismodellDetaljer";
import { ExclamationmarkTriangleIcon } from "@navikt/aksel-icons";

export function AvtaleDetaljer() {
  const avtaleId = useGetAvtaleIdFromUrlOrThrow();
  const { data: avtale } = useAvtale(avtaleId);
  const { data: rammedetaljer } = useAvtaleRammedetaljer(avtaleId);
  const {
    navn,
    avtalenummer,
    tiltakstype,
    avtaletype,
    startDato,
    sluttDato,
    administratorer,
    sakarkivNummer,
    arrangor,
    opplaring,
    opsjonsmodell,
  } = avtale;

  const avtaleMeta: Definition[] = [
    { key: avtaletekster.avtalenavnLabel, value: navn },
    { key: avtaletekster.avtalenummerLabel, value: avtalenummer },
    { key: avtaletekster.sakarkivNummerLabel, value: sakarkivNummer ?? "-" },
  ];

  const tiltakMeta: Definition[] = [
    {
      key: avtaletekster.tiltakstypeLabel,
      value: (
        <Link as={ReactRouterLink} to={`/tiltakstyper/${tiltakstype.id}`}>
          {tiltakstype.navn}
        </Link>
      ),
    },
    { key: avtaletekster.avtaletypeLabel, value: avtaletypeTilTekst(avtaletype) },
  ];

  const varighet: Definition[] = [
    { key: avtaletekster.startdatoLabel, value: formaterDato(startDato) },
    {
      key: avtaletekster.sluttdatoLabel(avtaletype, avtale.opsjonerRegistrert.length > 0),
      value: sluttDato ? formaterDato(sluttDato) : "-",
    },
    ...(avtale.avtaletype !== Avtaletype.FORHANDSGODKJENT
      ? [
          {
            key: avtaletekster.avtaltForlengelseLabel,
            value:
              opsjonsmodell.customOpsjonsmodellNavn ?? hentOpsjonsmodell(opsjonsmodell.type)?.label,
          },
        ]
      : []),
    ...(opsjonsmodell.opsjonMaksVarighet
      ? [
          {
            key: avtaletekster.maksVarighetLabel,
            value: formaterDato(opsjonsmodell.opsjonMaksVarighet),
          },
        ]
      : []),
  ];

  const administratorMeta: Definition[] = [
    {
      key: avtaletekster.administratorerForAvtalenLabel,
      value: administratorer.length ? (
        <ul>
          {administratorer.map((admin) => {
            return (
              <li key={admin.navIdent}>
                <Lenke to={`${NOM_ANSATT_SIDE}${admin.navIdent}`} isExternal>
                  {`${admin.navn} - ${admin.navIdent}`}{" "}
                </Lenke>
              </li>
            );
          })}
        </ul>
      ) : (
        avtaletekster.ingenAdministratorerSattLabel
      ),
    },
  ];

  const arrangorMeta: Definition[] = [
    {
      key: avtaletekster.tiltaksarrangorHovedenhetLabel,
      value: (
        <Link as={ReactRouterLink} to={`/arrangorer/${arrangor?.id}`}>
          {arrangor?.navn} - {arrangor?.organisasjonsnummer}
        </Link>
      ),
    },
    {
      key: avtaletekster.tiltaksarrangorUnderenheterLabel,
      value: (
        <ul>
          {arrangor?.underenheter.map((enhet) => (
            <li key={enhet.organisasjonsnummer}>
              {`${enhet.navn} - ${enhet.organisasjonsnummer}`}
            </li>
          ))}
        </ul>
      ),
    },
    {
      key: avtaletekster.kontaktpersonerHosTiltaksarrangorLabel,
      value:
        arrangor && arrangor.kontaktpersoner.length > 0
          ? arrangor.kontaktpersoner.map((kontaktperson) => (
              <ArrangorKontaktpersonDetaljer key={kontaktperson.id} kontaktperson={kontaktperson} />
            ))
          : "-",
    },
  ];

  return (
    <AvtalePageLayout avtale={avtale}>
      <TwoColumnGrid separator>
        <DetaljerLayout>
          <Definisjonsliste title="Avtaleinformasjon" definitions={avtaleMeta} />
          <Definisjonsliste title="Tiltak" definitions={tiltakMeta} />
          {opplaring?.utdanningslop && (
            <UtdanningslopDetaljer utdanningslop={opplaring.utdanningslop} />
          )}
          {opplaring?.kurstype &&
            !kursOgTiltakErStudiespesialisering(
              opplaring.kurstype.kode,
              tiltakstype.tiltakskode,
            ) && <AmoKategoriseringDetaljer opplaring={opplaring} />}
          {avtale.opsjonerRegistrert.length > 0 && <RegistrerteOpsjoner readOnly />}
          <Definisjonsliste title="Avtalens varighet" definitions={varighet} />
          <AvtaleRammedetaljer rammedetaljer={rammedetaljer} />
        </DetaljerLayout>
        <DetaljerLayout>
          <Definisjonsliste title="Administratorer" definitions={administratorMeta} />
          {arrangor ? (
            <Definisjonsliste title="Arrangør" definitions={arrangorMeta} columns={1} />
          ) : (
            <InfoCard data-color="warning">
              <InfoCard.Message icon={<ExclamationmarkTriangleIcon aria-hidden />}>
                {avtaletekster.arrangorManglerVarsel}
              </InfoCard.Message>
            </InfoCard>
          )}
          <AvtalePrismodellDetaljer prismodeller={avtale.prismodeller} />
        </DetaljerLayout>
      </TwoColumnGrid>
    </AvtalePageLayout>
  );
}
