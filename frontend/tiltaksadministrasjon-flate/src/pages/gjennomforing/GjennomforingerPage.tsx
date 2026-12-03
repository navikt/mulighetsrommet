import { GjennomforingFilter } from "@/components/filter/GjennomforingFilter";
import { GjennomforingFilterTags } from "@/components/filter/GjennomforingFilterTags";
import { GjennomforingTable } from "@/components/gjennomforing/GjennomforingTable";
import {
  ArenaEnkeltplassSok,
  ArenaEnkeltplassSokResultat,
} from "@/components/gjennomforing/ArenaEnkeltplassSok";
import { erArenaEnkeltplassSok } from "@/api/gjennomforing/useMigrerEnkeltplass";
import { GjennomforingAvtaleIkon } from "@/components/ikoner/GjennomforingAvtaleIkon";
import { ReloadAppErrorBoundary } from "@/ErrorBoundary";
import { ManglerTilgangTilPersonErrorBoundary } from "@/components/gjennomforing/ManglerTilgangTilPersonAlert";
import { ContentBox } from "@/layouts/ContentBox";
import { HeaderBanner } from "@/layouts/HeaderBanner";
import {
  LagredeFilterOversikt,
  LagreFilterButton,
  ListSkeleton,
  useOpenFilterWhenThreshold,
} from "@mr/frontend-common";
import { FilterAndTableLayout } from "@mr/frontend-common/components/filterAndTableLayout/FilterAndTableLayout";
import { TilToppenKnapp } from "@mr/frontend-common/components/tilToppenKnapp/TilToppenKnapp";
import { Suspense, useState } from "react";
import { NullstillFilterKnapp } from "@mr/frontend-common/components/nullstillFilterKnapp/NullstillFilterKnapp";
import { useGjennomforingerSavedFilterState } from "@/filter/useSavedFiltersState";

export function GjennomforingerPage() {
  const [filterOpen, setFilterOpen] = useOpenFilterWhenThreshold(1450);
  const [tagsHeight, setTagsHeight] = useState(0);

  const {
    filter,
    updateFilter,
    resetFilterToDefault,
    selectFilter,
    hasChanged,
    filters,
    saveFilter,
    deleteFilter,
    setDefaultFilter,
  } = useGjennomforingerSavedFilterState();

  const search = filter.values.search;
  const sokIArena = erArenaEnkeltplassSok(search);
  const [arenaResultat, setArenaResultat] = useState<ArenaEnkeltplassSokResultat>();
  const harArenaEnkeltplasser = arenaResultat?.search === search && arenaResultat.harEnkeltplasser;

  return (
    <>
      <title>Gjennomføringer</title>
      <HeaderBanner heading="Oversikt over gjennomføringer" ikon={<GjennomforingAvtaleIkon />} />
      <ContentBox>
        <FilterAndTableLayout
          hasChanged={hasChanged}
          filter={
            <GjennomforingFilter
              filter={filter.values}
              updateFilter={updateFilter}
              lagredeFilterOversikt={
                <LagredeFilterOversikt
                  filters={filters}
                  selectedFilterId={filter.id}
                  onSelectFilterId={selectFilter}
                  onDeleteFilter={deleteFilter}
                  onSetDefaultFilter={setDefaultFilter}
                />
              }
            />
          }
          nullstillFilterButton={<NullstillFilterKnapp onClick={resetFilterToDefault} />}
          lagreFilterButton={<LagreFilterButton filter={filter.values} onLagre={saveFilter} />}
          tags={
            <GjennomforingFilterTags
              filter={filter.values}
              updateFilter={updateFilter}
              filterOpen={filterOpen}
              setTagsHeight={setTagsHeight}
            />
          }
          buttons={null}
          table={
            <ReloadAppErrorBoundary>
              <ManglerTilgangTilPersonErrorBoundary resetKeys={[filter.values.search]}>
                <Suspense fallback={<ListSkeleton />}>
                  {sokIArena && (
                    <ArenaEnkeltplassSok
                      key={search}
                      search={search}
                      onResultsChange={setArenaResultat}
                    />
                  )}
                  <GjennomforingTable
                    filter={filter.values}
                    hideIfEmpty={harArenaEnkeltplasser}
                    updateFilter={updateFilter}
                    tagsHeight={tagsHeight}
                    filterOpen={filterOpen}
                  />
                </Suspense>
              </ManglerTilgangTilPersonErrorBoundary>
            </ReloadAppErrorBoundary>
          }
          filterOpen={filterOpen}
          setFilterOpen={setFilterOpen}
        />
      </ContentBox>
      <TilToppenKnapp />
    </>
  );
}
