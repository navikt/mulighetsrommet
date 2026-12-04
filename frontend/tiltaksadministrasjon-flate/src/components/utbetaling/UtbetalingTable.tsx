import { formaterNavEnheter } from "@/utils/Utils";
import { UtbetalingStatusDtoType } from "@tiltaksadministrasjon/api-client";
import { formaterValutaBelop } from "@mr/frontend-common/utils/utils";
import {
  HelpText,
  HStack,
  Table,
  VStack,
  Link,
  BodyShort,
  Pagination,
  InfoCard,
} from "@navikt/ds-react";
import { TableColumnHeader } from "@navikt/ds-react/Table";
import { Link as ReactRouterLink } from "react-router";
import { UtbetalingStatusTag } from "./UtbetalingStatusTag";
import { utbetalingTekster } from "@/components/utbetaling/UtbetalingTekster";
import { UtbetalingTypeTag } from "@mr/frontend-common/components/utbetaling/UtbetalingTypeTag";
import { formaterPeriodeSlutt, formaterPeriodeStart } from "@mr/frontend-common/utils/date";
import { PagineringContainer } from "../paginering/PagineringContainer";
import { PagineringsOversikt } from "../paginering/PagineringOversikt";
import { UtbetalingFilterStateAtomFamily } from "@/components/utbetaling/filter";
import { useFilterState } from "@/filter/useFilterState";
import { InformationSquareIcon } from "@navikt/aksel-icons";
import { useUtbetalingerByGjennomforing } from "@/api/utbetaling/useUtbetalingerByGjennomforing";

interface Props {
  gjennomforingId: string;
}

export function UtbetalingTable({ gjennomforingId }: Props) {
  const { filter, updateFilter } = useFilterState(UtbetalingFilterStateAtomFamily(gjennomforingId));
  const { data: utbetalinger } = useUtbetalingerByGjennomforing(gjennomforingId, filter.values);
  const sort = filter.values.sortering.tableSort;

  const handleSort = (sortKey: string) => {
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
      page: 1,
    });
  };

  const harUtbetalingsTypeTag = utbetalinger.data.some((utbetaling) => utbetaling.type.tagName);

  return utbetalinger.data.length > 0 ? (
    <>
      <Table
        sort={sort}
        onSortChange={(sortKey) => handleSort(sortKey)}
        aria-label="Utbetalinger"
        data-testid="utbetaling-table"
      >
        <Table.Header>
          <Table.Row>
            <TableColumnHeader sortKey="periodeStart" sortable>
              {utbetalingTekster.periode.start.label}
            </TableColumnHeader>
            <TableColumnHeader sortKey="periodeSlutt" sortable>
              {utbetalingTekster.periode.slutt.label}
            </TableColumnHeader>
            <Table.ColumnHeader sortKey="kostnadssteder" sortable>
              Kostnadssted
            </Table.ColumnHeader>
            <TableColumnHeader sortKey="belopUtbetalt" sortable align="right">
              {utbetalingTekster.beregning.belop.label}
            </TableColumnHeader>
            {harUtbetalingsTypeTag && (
              <TableColumnHeader>
                <HStack gap="space-8" justify="center" wrap={false}>
                  Type
                  <HelpText title="Hva betyr forkortelsene?">
                    <VStack gap="space-4" className="text-left">
                      <BodyShort>
                        <b>KOR:</b> Korreksjon på utbetaling
                      </BodyShort>
                      <BodyShort>
                        <b>INV:</b> Utbetaling for investering
                      </BodyShort>
                    </VStack>
                  </HelpText>
                </HStack>
              </TableColumnHeader>
            )}
            <TableColumnHeader sortKey="statusType" sortable>
              Status
            </TableColumnHeader>
            <TableColumnHeader></TableColumnHeader>
          </Table.Row>
        </Table.Header>
        <Table.Body>
          {utbetalinger.data.map(({ belopUtbetalt, periode, id, status, kostnadssteder, type }) => {
            return (
              <Table.Row key={id}>
                <Table.DataCell>{formaterPeriodeStart(periode)}</Table.DataCell>
                <Table.DataCell>{formaterPeriodeSlutt(periode)}</Table.DataCell>
                <Table.DataCell
                  aria-label={`Kostnadssteder: ${kostnadssteder
                    .map((kostnadssted) => kostnadssted.navn)
                    .join(", ")}`}
                  title={`Kostnadssteder: ${kostnadssteder
                    .map((kostnadssted) => kostnadssted.navn)
                    .join(", ")}`}
                >
                  {formaterNavEnheter(
                    kostnadssteder.map((kostnadssted) => ({
                      navn: kostnadssted.navn,
                      enhetsnummer: kostnadssted.enhetsnummer,
                    })),
                  )}
                </Table.DataCell>
                <Table.DataCell align="right">
                  {belopUtbetalt ? formaterValutaBelop(belopUtbetalt) : ""}
                </Table.DataCell>
                {harUtbetalingsTypeTag && (
                  <Table.DataCell align="center">
                    <UtbetalingTypeTag type={type.displayName} />
                  </Table.DataCell>
                )}
                <Table.DataCell width="min-content">
                  <UtbetalingStatusTag status={status} />
                </Table.DataCell>
                <Table.DataCell>
                  <Link
                    as={ReactRouterLink}
                    to={`/gjennomforinger/${gjennomforingId}/utbetalinger/${id}`}
                  >
                    {utbetalingLenkeText(status.type)}
                  </Link>
                </Table.DataCell>
              </Table.Row>
            );
          })}
        </Table.Body>
        <tfoot>
          <Table.Row>
            <Table.HeaderCell scope="row">Sum for alle treff:</Table.HeaderCell>
            <Table.DataCell align="right">
              {utbetalinger.sumUtbetalt.map((sum) => (
                <BodyShort weight="semibold" key={sum.valuta}>
                  {formaterValutaBelop(sum)}
                </BodyShort>
              ))}
            </Table.DataCell>
            <Table.DataCell colSpan={harUtbetalingsTypeTag ? 5 : 4} />
          </Table.Row>
        </tfoot>
      </Table>
      <PagineringContainer>
        <PagineringsOversikt
          page={filter.values.page}
          pageSize={utbetalinger.pagination.pageSize}
          antall={utbetalinger.data.length}
          maksAntall={utbetalinger.pagination.totalCount}
          type="utbetalinger"
          onChangePageSize={(size) => {
            updateFilter({
              page: 1,
              pageSize: size,
            });
          }}
        />
        <Pagination
          size="small"
          page={filter.values.page}
          count={utbetalinger.pagination.totalPages}
          onPageChange={(page) => {
            updateFilter({ page });
          }}
          data-version="v1"
        />
      </PagineringContainer>
    </>
  ) : (
    <InfoCard data-color="info">
      <InfoCard.Message icon={<InformationSquareIcon aria-hidden />}>
        Fant ingen utbetalinger
      </InfoCard.Message>
    </InfoCard>
  );
}

function utbetalingLenkeText(status: UtbetalingStatusDtoType) {
  switch (status) {
    case UtbetalingStatusDtoType.TIL_GODKJENNING:
    case UtbetalingStatusDtoType.KLAR_TIL_BEHANDLING:
    case UtbetalingStatusDtoType.TIL_AVBRYTELSE:
    case UtbetalingStatusDtoType.RETURNERT:
      return "Behandle";
    case UtbetalingStatusDtoType.VENTER_PA_ARRANGOR:
    case UtbetalingStatusDtoType.BLOKKERT_FOR_INNSENDING:
    case UtbetalingStatusDtoType.OVERFORT_TIL_UTBETALING:
    case UtbetalingStatusDtoType.DELVIS_UTBETALT:
    case UtbetalingStatusDtoType.UTBETALT:
    case UtbetalingStatusDtoType.AVBRUTT_AV_ARRANGOR:
    case UtbetalingStatusDtoType.AVBRUTT_AV_NAV:
      return "Detaljer";
  }
}
