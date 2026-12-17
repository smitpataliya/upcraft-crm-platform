import { ListChecks } from 'lucide-react';
import { useId, useRef, useState, type KeyboardEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { EmptyState } from '@/components/kit/EmptyState';
import { PageHeader } from '@/components/kit/PageHeader';
import { ProblemAlert } from '@/components/kit/ProblemAlert';
import { Button } from '@/components/ui/button';
import { Skeleton } from '@/components/ui/skeleton';
import { useAccess } from '@/features/access/useAccess';
import { MasterListSection } from '@/features/master/MasterListSection';
import { useMasterTypesQuery } from '@/features/master/useMaster';
import type { BuiltPageCode } from '@/lib/permissions';
import { cn } from '@/lib/utils';

/**
 * Props for MasterListsScreen.
 */
export interface MasterListsScreenProps {
  pageCode: BuiltPageCode;
  title: string;
  subtitle: string;
}

/**
 * Shared master data admin screen for one page code.
 * Dynamically groups lists returned by GET /api/v1/master-types matching pageCode and renders
 * WAI-ARIA keyboard-navigable tabs for each list.
 */
export function MasterListsScreen({ pageCode, title, subtitle }: MasterListsScreenProps) {
  const { t: translate } = useTranslation();
  const { canWrite } = useAccess(pageCode);
  const masterTypesQuery = useMasterTypesQuery();
  const [selectedTypeCode, setSelectedTypeCode] = useState<string | null>(null);
  const tabBaseId = useId();
  const tabButtonRefs = useRef<Record<string, HTMLButtonElement | null>>({});

  const pageMasterTypes = (masterTypesQuery.data ?? [])
    .filter((masterType) => masterType.pageCode === pageCode)
    .sort((firstType, secondType) => firstType.sortOrder - secondType.sortOrder);

  const activeType =
    pageMasterTypes.find((masterType) => masterType.code === selectedTypeCode) ??
    pageMasterTypes[0] ??
    null;

  /**
   * Implements WAI-ARIA Left/Right/Home/End keyboard navigation across master list tabs.
   */
  function handleTabKeyDown(event: KeyboardEvent<HTMLButtonElement>): void {
    if (pageMasterTypes.length <= 1 || !activeType) {
      return;
    }
    const currentIndex = pageMasterTypes.findIndex(
      (masterType) => masterType.code === activeType.code,
    );
    let nextIndex = -1;

    if (event.key === 'ArrowRight') {
      nextIndex = (currentIndex + 1) % pageMasterTypes.length;
    } else if (event.key === 'ArrowLeft') {
      nextIndex = (currentIndex - 1 + pageMasterTypes.length) % pageMasterTypes.length;
    } else if (event.key === 'Home') {
      nextIndex = 0;
    } else if (event.key === 'End') {
      nextIndex = pageMasterTypes.length - 1;
    }

    const nextMasterType = nextIndex >= 0 ? pageMasterTypes[nextIndex] : undefined;
    if (!nextMasterType) {
      return;
    }
    event.preventDefault();
    setSelectedTypeCode(nextMasterType.code);
    tabButtonRefs.current[nextMasterType.code]?.focus();
  }

  return (
    <div className="space-y-6">
      <PageHeader title={title} subtitle={subtitle} />

      {masterTypesQuery.isLoading ? (
        <div aria-busy="true" aria-label={translate('common.loading')} className="space-y-4">
          <Skeleton className="h-10 w-80" />
          <Skeleton className="h-64 w-full" />
        </div>
      ) : masterTypesQuery.error ? (
        <div className="space-y-3">
          <ProblemAlert error={masterTypesQuery.error} />
          <Button
            type="button"
            variant="outline"
            size="sm"
            onClick={() => void masterTypesQuery.refetch()}
          >
            {translate('common.retry')}
          </Button>
        </div>
      ) : pageMasterTypes.length === 0 || !activeType ? (
        <EmptyState
          icon={ListChecks}
          title={translate('master.noTypesTitle')}
          description={translate('master.noTypesDescription')}
        />
      ) : (
        <div className="space-y-4">
          <div
            role="tablist"
            aria-label={title}
            className="flex flex-wrap gap-2 border-b border-border"
          >
            {pageMasterTypes.map((masterType) => {
              const isSelected = masterType.code === activeType.code;
              const tabId = `${tabBaseId}-tab-${masterType.code}`;
              const panelId = `${tabBaseId}-panel-${masterType.code}`;
              return (
                <button
                  key={masterType.code}
                  ref={(buttonElement) => {
                    tabButtonRefs.current[masterType.code] = buttonElement;
                  }}
                  id={tabId}
                  type="button"
                  role="tab"
                  aria-selected={isSelected}
                  aria-controls={panelId}
                  tabIndex={isSelected ? 0 : -1}
                  onClick={() => setSelectedTypeCode(masterType.code)}
                  onKeyDown={handleTabKeyDown}
                  className={cn(
                    'border-b-2 px-3 py-2 text-sm font-medium transition-colors cursor-pointer focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring',
                    isSelected
                      ? 'border-primary text-foreground'
                      : 'border-transparent text-muted-foreground hover:text-foreground',
                  )}
                >
                  {masterType.name}
                </button>
              );
            })}
          </div>

          <div
            role="tabpanel"
            id={`${tabBaseId}-panel-${activeType.code}`}
            aria-labelledby={`${tabBaseId}-tab-${activeType.code}`}
          >
            <MasterListSection key={activeType.code} masterType={activeType} canWrite={canWrite} />
          </div>
        </div>
      )}
    </div>
  );
}
