import { GjennomforingHandling } from "@tiltaksadministrasjon/api-client";
import { useGjennomforingHandlinger } from "@/api/gjennomforing/useGjennomforing";
import { UtbetalingTable } from "@/components/utbetaling/UtbetalingTable";
import { useRequiredParams } from "@/hooks/useRequiredParams";
import { Handlinger } from "@/components/handlinger/Handlinger";
import { ListSkeleton } from "@mr/frontend-common/components/skeleton/ListSkeleton";
import { Suspense, useState } from "react";
import { ContentBox } from "@/layouts/ContentBox";
import { FilterAndTableLayout } from "@mr/frontend-common/components/filterAndTableLayout/FilterAndTableLayout";
import { NullstillFilterKnapp } from "@mr/frontend-common/components/nullstillFilterKnapp/NullstillFilterKnapp";
import { ReloadAppErrorBoundary } from "@/ErrorBoundary";
import { UtbetalingFilterStateAtomFamily } from "@/components/utbetaling/filter";
import { useFilterState } from "@/filter/useFilterState";
import { UtbetalingFilter } from "@/components/filter/UtbetalingFilter";
import { UtbetalingFilterTags } from "@/components/filter/UtbetalingFilterTags";

export function UtbetalingerForGjennomforingContainer() {
  const { gjennomforingId } = useRequiredParams(["gjennomforingId"]);
  const { filter, updateFilter, hasChanged, resetToDefault } = useFilterState(
    UtbetalingFilterStateAtomFamily(gjennomforingId),
  );
  const handlinger = useGjennomforingHandlinger(gjennomforingId);

  const [filterOpen, setFilterOpen] = useState(false);

  return (
    <ContentBox>
      <FilterAndTableLayout
        hasChanged={hasChanged}
        lagreFilterButton={null}
        filter={
          <UtbetalingFilter
            gjennomforingId={gjennomforingId}
            filter={filter.values}
            updateFilter={updateFilter}
          />
        }
        nullstillFilterButton={<NullstillFilterKnapp onClick={resetToDefault} />}
        tags={
          <UtbetalingFilterTags
            filter={filter.values}
            updateFilter={updateFilter}
            filterOpen={filterOpen}
          />
        }
        buttons={
          <Handlinger
            handlinger={handlinger}
            grupper={[
              {
                items: [
                  {
                    label: "Opprett utbetaling for anskaffelse",
                    href: "opprett-utbetaling",
                    handling: GjennomforingHandling.OPPRETT_UTBETALING,
                  },
                ],
              },
            ]}
          />
        }
        table={
          <ReloadAppErrorBoundary>
            <Suspense fallback={<ListSkeleton />}>
              <UtbetalingTable gjennomforingId={gjennomforingId} />
            </Suspense>
          </ReloadAppErrorBoundary>
        }
        filterOpen={filterOpen}
        setFilterOpen={setFilterOpen}
      />
    </ContentBox>
  );
}
