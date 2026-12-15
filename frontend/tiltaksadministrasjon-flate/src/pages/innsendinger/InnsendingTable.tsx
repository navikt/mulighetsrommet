import { TabellWrapper } from "@/components/tabell/TabellWrapper";
import { BodyShort, SortState, Table, VStack, Link, InfoCard } from "@navikt/ds-react";
import { formaterPeriode } from "@mr/frontend-common/utils/date";
import { useGetInnsendinger } from "@/api/utbetaling/useFiltrerteInnsendinger";
import { InnsendingFilterType } from "./filter";
import { Link as ReactRouterLink } from "react-router";
import { UtbetalingStatusTag } from "@/components/utbetaling/UtbetalingStatusTag";
import { useInnsendingerSavedFilterState } from "@/filter/useSavedFiltersState";
import { formaterValutaBelop } from "@mr/frontend-common/utils/utils";
import { useMemo, useState } from "react";
import { InnsendingKompaktDto } from "@tiltaksadministrasjon/api-client";
import { InformationSquareIcon } from "@navikt/aksel-icons";

function sortByStatus(
  a: InnsendingKompaktDto,
  b: InnsendingKompaktDto,
  direction: "ascending" | "descending" | "none",
): number {
  const cmp = a.status.type.localeCompare(b.status.type);
  return direction === "descending" ? -cmp : cmp;
}

interface Props {
  skjulKolonner?: Partial<Record<Kolonne, boolean>>;
  updateFilter: (values: Partial<InnsendingFilterType>) => void;
}

export function InnsendingTable({ skjulKolonner, updateFilter }: Props) {
  const { filter } = useInnsendingerSavedFilterState();
  const { data: innsendinger } = useGetInnsendinger(filter.values);

  const backendSort = filter.values.sortering.tableSort;
  const [clientSort, setClientSort] = useState<SortState | undefined>(undefined);

  const sort = clientSort ?? backendSort;

  const sortedInnsendinger = useMemo(() => {
    if (clientSort?.orderBy === "status") {
      const dir = clientSort.direction;
      return [...innsendinger].sort((a, b) => sortByStatus(a, b, dir));
    }
    return innsendinger;
  }, [innsendinger, clientSort]);

  const handleSort = (sortKey: string) => {
    const direction =
      sort.orderBy === sortKey
        ? sort.direction === "descending"
          ? "ascending"
          : "descending"
        : "ascending";

    if (sortKey === "status") {
      setClientSort({ orderBy: sortKey, direction });
      return;
    } else {
      setClientSort(undefined);

      updateFilter({
        sortering: {
          sortString: `${sortKey}-${direction}`,
          tableSort: { orderBy: sortKey, direction },
        },
      });
    }
  };

  return (
    <VStack gap="space-24" paddingInline="space-8">
      <InfoCard data-color="info">
        <InfoCard.Message icon={<InformationSquareIcon aria-hidden />}>
          Under ser du en oversikt over manglende innsendinger for tiltak med fast sats, avtalt
          månedspris eller avtalt ukespris. Tiltak med avtalt timespris eller annen avtalt pris
          mangler foreløpig i oversikten
        </InfoCard.Message>
      </InfoCard>
      <TabellWrapper>
        {innsendinger.length === 0 ? (
          <InfoCard data-color="info">
            <InfoCard.Message icon={<InformationSquareIcon aria-hidden />}>
              Fant ingen innsendinger
            </InfoCard.Message>
          </InfoCard>
        ) : (
          <Table
            data-testid="innsending-tabell"
            sort={sort}
            onSortChange={(sortKey) => handleSort(sortKey)}
          >
            <Table.Header>
              <Table.Row>
                {headers
                  .filter((header) => {
                    return skjulKolonner ? !skjulKolonner[header.sortKey] : true;
                  })
                  .map((header) => (
                    <Table.ColumnHeader
                      key={header.sortKey}
                      sortKey={header.sortKey}
                      sortable={header.sortable}
                      style={{
                        width: header.width,
                      }}
                    >
                      {header.tittel}
                    </Table.ColumnHeader>
                  ))}
              </Table.Row>
            </Table.Header>
            <Table.Body>
              {sortedInnsendinger.map((innsending, index) => (
                <Table.Row key={index}>
                  <Table.HeaderCell
                    aria-label={`Virksomhetsnavn: ${innsending.arrangor}`}
                    scope="row"
                  >
                    <BodyShort size="small">{innsending.arrangor}</BodyShort>
                  </Table.HeaderCell>
                  <Table.DataCell aria-label={`Tiltakstype: ${innsending.tiltakstype}`}>
                    {innsending.tiltakstype.navn}
                  </Table.DataCell>
                  <Table.DataCell
                    aria-label={`Kostnadssteder: ${innsending.kostnadssteder.map((sted) => sted.navn).join(", ")}`}
                  >
                    <BodyShort size="small">
                      {innsending.kostnadssteder.length > 0
                        ? innsending.kostnadssteder.map((k) => k.navn).join(", ")
                        : "-"}
                    </BodyShort>
                  </Table.DataCell>
                  <Table.DataCell
                    title={`periode ${formaterPeriode(innsending.periode)}`}
                    aria-label={`periode: ${formaterPeriode(innsending.periode)}`}
                  >
                    <BodyShort>{formaterPeriode(innsending.periode)} </BodyShort>
                  </Table.DataCell>
                  <Table.DataCell aria-label={`Beløp: ${innsending.pris?.belop}`}>
                    {innsending.pris ? formaterValutaBelop(innsending.pris) : "-"}
                  </Table.DataCell>
                  <Table.DataCell aria-label={`Status: ${innsending.status}`}>
                    <UtbetalingStatusTag status={innsending.status} />
                  </Table.DataCell>
                  <Table.DataCell aria-label={`Beløp: ${innsending.pris?.belop}`}>
                    <Link
                      as={ReactRouterLink}
                      to={`/gjennomforinger/${innsending.gjennomforingId}/utbetalinger/${innsending.id}`}
                    >
                      Detaljer
                    </Link>
                  </Table.DataCell>
                </Table.Row>
              ))}
            </Table.Body>
          </Table>
        )}
      </TabellWrapper>
    </VStack>
  );
}

interface ColumnHeader {
  sortKey: Kolonne;
  tittel: string;
  sortable: boolean;
  width: string;
}

const headers: ColumnHeader[] = [
  {
    sortKey: "arrangor",
    tittel: "Arrangør",
    sortable: true,
    width: "3fr",
  },
  {
    sortKey: "tiltakstype",
    tittel: "Tiltakstype",
    sortable: true,
    width: "2fr",
  },
  {
    sortKey: "kostnadssted",
    tittel: "Kostnadssted",
    sortable: false,
    width: "1fr",
  },
  {
    sortKey: "periode",
    tittel: "Periode",
    sortable: true,
    width: "3fr",
  },
  {
    sortKey: "belop",
    tittel: "Beløp",
    sortable: false,
    width: "1fr",
  },
  {
    sortKey: "status",
    tittel: "Status",
    sortable: true,
    width: "2fr",
  },
  {
    sortKey: "lenke",
    tittel: "",
    sortable: false,
    width: "1fr",
  },
];

type Kolonne =
  "belop" | "kostnadssted" | "tiltakstype" | "arrangor" | "periode" | "status" | "lenke";
