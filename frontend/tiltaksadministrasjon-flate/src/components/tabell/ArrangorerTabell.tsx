import { InfoCard, Link, Pagination, Table } from "@navikt/ds-react";
import { ArrangorKobling } from "@tiltaksadministrasjon/api-client";
import { ToolbarContainer } from "@mr/frontend-common/components/toolbar/toolbarContainer/ToolbarContainer";
import { Link as ReactRouterLink } from "react-router";
import { useArrangorer } from "@/api/arrangor/useArrangorer";
import { Laster } from "../laster/Laster";
import { PagineringContainer } from "../paginering/PagineringContainer";
import { PagineringsOversikt } from "../paginering/PagineringOversikt";
import { TabellWrapper } from "./TabellWrapper";
import { ArrangorerFilterType } from "@/pages/arrangor/filter";
import { ExclamationmarkTriangleIcon } from "@navikt/aksel-icons";

interface Props {
  filter: ArrangorerFilterType;
  updateFilter: (values: Partial<ArrangorerFilterType>) => void;
  filterOpen: boolean;
}

export function ArrangorerTabell({ filter, updateFilter, filterOpen }: Props) {
  const sort = filter.sortering.tableSort;
  const { data } = useArrangorer(ArrangorKobling.AVTALE, filter);

  const handleSort = (sortKey: string) => {
    // Hvis man bytter sortKey starter vi med ascending
    const direction =
      sort.orderBy === sortKey
        ? sort.direction === "descending"
          ? "ascending"
          : "descending"
        : "ascending";

    updateFilter({
      sortering: {
        sortString: `${sortKey}-${direction}`,
        tableSort: { orderBy: sortKey, direction },
      },
      page: sort.orderBy !== sortKey || sort.direction !== direction ? 1 : filter.page,
    });
  };

  if (!data) {
    return <Laster size="xlarge" tekst="Laster arrangører..." />;
  }

  const { data: arrangorer, pagination } = data;

  return (
    <>
      <ToolbarContainer tagsHeight={0} filterOpen={filterOpen}>
        {arrangorer.length > 0 ? (
          <PagineringsOversikt
            page={filter.page}
            pageSize={filter.pageSize}
            antall={arrangorer.length}
            maksAntall={pagination.totalCount}
            type="arrangører"
            onChangePageSize={(value) => {
              updateFilter({
                page: 1,
                pageSize: value,
              });
            }}
          />
        ) : null}
      </ToolbarContainer>
      <TabellWrapper>
        {arrangorer.length === 0 ? (
          <InfoCard data-color="warning">
            <InfoCard.Message icon={<ExclamationmarkTriangleIcon aria-hidden />}>
              Ingen arrangører funnet
            </InfoCard.Message>
          </InfoCard>
        ) : (
          <Table sort={sort} onSortChange={(sortKey) => handleSort(sortKey)}>
            <Table.Header
              style={{
                top: `calc(0px + 7.4rem)`,
              }}
            >
              <Table.Row>
                {headers.map((header) => {
                  return (
                    <Table.ColumnHeader
                      key={header.sortKey}
                      sortKey={header.sortKey}
                      sortable={header.sortable}
                      style={{ width: header.width }}
                    >
                      {header.tittel}
                    </Table.ColumnHeader>
                  );
                })}
              </Table.Row>
            </Table.Header>
            <Table.Body>
              {arrangorer.map((arrangor) => {
                return (
                  <Table.Row key={arrangor.id}>
                    <Table.DataCell>
                      <Link as={ReactRouterLink} to={`${arrangor.id}`}>
                        {arrangor.navn}
                      </Link>
                    </Table.DataCell>
                    <Table.DataCell>{arrangor.organisasjonsnummer}</Table.DataCell>
                  </Table.Row>
                );
              })}
            </Table.Body>
          </Table>
        )}
        {arrangorer.length > 0 ? (
          <PagineringContainer>
            <PagineringsOversikt
              page={filter.page}
              pageSize={filter.pageSize}
              antall={arrangorer.length}
              maksAntall={pagination.totalCount}
              type="arrangører"
            />
            <Pagination
              size="small"
              page={filter.page}
              count={pagination.totalPages}
              onPageChange={(page) => updateFilter({ page })}
            />
          </PagineringContainer>
        ) : null}
      </TabellWrapper>
    </>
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
    sortKey: "navn",
    tittel: "Arrangørnavn",
    sortable: true,
    width: "3fr",
  },
  {
    sortKey: "organisasjonsnummer",
    tittel: "Organisasjonsnummer",
    sortable: false,
    width: "1fr",
  },
];

type Kolonne = "navn" | "organisasjonsnummer";
