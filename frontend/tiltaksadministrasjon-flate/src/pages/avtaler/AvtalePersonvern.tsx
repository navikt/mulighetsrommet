import { useAvtale } from "@/api/avtaler/useAvtale";
import { usePersonopplysninger } from "@/api/avtaler/usePersonopplysninger";
import { useGetAvtaleIdFromUrlOrThrow } from "@/hooks/useGetAvtaleIdFromUrl";
import {
  AvtaleDto,
  Personopplysning,
  PersonopplysningType,
} from "@tiltaksadministrasjon/api-client";
import { BodyShort, Box, HelpText, HStack, InfoCard, List, VStack } from "@navikt/ds-react";
import { AvtalePageLayout } from "@/pages/avtaler/AvtalePageLayout";
import { InformationSquareIcon } from "@navikt/aksel-icons";

export function AvtalePersonvern() {
  const avtaleId = useGetAvtaleIdFromUrlOrThrow();
  const { data: avtale } = useAvtale(avtaleId);
  const { data: personopplysninger = [] } = usePersonopplysninger();

  return (
    <AvtalePageLayout avtale={avtale}>
      <AvtalePersonvernDetaljer avtale={avtale} personopplysninger={personopplysninger} />
    </AvtalePageLayout>
  );
}

interface Props {
  avtale: AvtaleDto;
  personopplysninger: Personopplysning[];
}

function AvtalePersonvernDetaljer({ avtale, personopplysninger }: Props) {
  if (!avtale.personvernBekreftet)
    return (
      <Box marginBlock="space-8">
        <InfoCard data-color="info">
          <InfoCard.Message icon={<InformationSquareIcon aria-hidden />}>
            Hvilke personopplysninger som kan behandles er ikke bekreftet
          </InfoCard.Message>
        </InfoCard>
      </Box>
    );

  if (avtale.personopplysninger.length === 0) {
    return (
      <Box marginBlock="space-8">
        <InfoCard data-color="info">
          <InfoCard.Message icon={<InformationSquareIcon aria-hidden />}>
            Ingen personopplysninger kan behandles i denne avtalen
          </InfoCard.Message>
        </InfoCard>
      </Box>
    );
  }

  const checkedPersonopplysninger = personopplysninger.filter((p) =>
    avtale.personopplysninger.map((ap) => ap.type).includes(p.type),
  );

  return (
    <>
      <BodyShort spacing>
        Følgende personopplysninger om deltaker kan behandles i denne avtalen
      </BodyShort>
      <List size="small" as="ul">
        {checkedPersonopplysninger.map((p: Personopplysning) => {
          const beskrivelse =
            p.type === PersonopplysningType.ANNET
              ? avtale.personopplysninger.find((ap) => ap.type === PersonopplysningType.ANNET)
                  ?.beskrivelse
              : null;
          return (
            <ListWithHelpText helpText={p.helpText} key={p.type}>
              <VStack>
                {p.title}
                {beskrivelse && (
                  <BodyShort className="italic mt-1" size="small">
                    {beskrivelse}
                  </BodyShort>
                )}
              </VStack>
            </ListWithHelpText>
          );
        })}
      </List>
    </>
  );
}

function ListWithHelpText({
  helpText,
  children,
}: {
  helpText: string | null;
  children: React.ReactNode;
}) {
  return (
    <List.Item>
      <HStack align="center" gap="space-4">
        {children}
        {helpText && <HelpText>{helpText}</HelpText>}
      </HStack>
    </List.Item>
  );
}
