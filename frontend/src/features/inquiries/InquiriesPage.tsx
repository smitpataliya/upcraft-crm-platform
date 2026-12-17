import { Link, useNavigate, useSearch } from '@tanstack/react-router';
import type { PaginationState, SortingState } from '@tanstack/react-table';
import { Inbox, Plus, Search, X } from 'lucide-react';
import { useEffect, useMemo, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { createDataTableColumnHelper } from '@/components/kit/data-table-utils';
import { DataTable } from '@/components/kit/DataTable';
import { EmptyState } from '@/components/kit/EmptyState';
import { PageHeader } from '@/components/kit/PageHeader';
import { ProblemAlert } from '@/components/kit/ProblemAlert';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { NativeSelect } from '@/components/ui/native-select';
import { Skeleton } from '@/components/ui/skeleton';
import { useAccess, useMyAccessQuery } from '@/features/access/useAccess';
import { useAuth } from '@/features/auth/useAuth';
import { InquiryCreateDialog } from '@/features/inquiries/InquiryCreateDialog';
import type { InquiryResponseDTO } from '@/features/inquiries/inquiries-api';
import {
  DEFAULT_INQUIRY_SORT_BY,
  DEFAULT_INQUIRY_SORT_DIRECTION,
  INQUIRY_CATEGORIES,
  INQUIRY_SEARCH_DEBOUNCE_MS,
  normalizeDateInputParam,
  normalizeInquiryCategory,
  normalizeInquiryPageNumber,
  normalizeInquiryPageSize,
  normalizeInquirySortBy,
  normalizeInquirySortDirection,
  normalizeUuidSearchParam,
  type InquiryCategory,
} from '@/features/inquiries/inquiry-constants';
import { InquiryStatusBadge } from '@/features/inquiries/InquiryStatusBadge';
import {
  useInquiriesListQuery,
  useInquiryAssigneeMembersQuery,
  useInquirySummaryQuery,
} from '@/features/inquiries/useInquiries';
import { describeExpiry, formatDateTime } from '@/lib/format-date';
import { cn } from '@/lib/utils';

const COMPACT_VIEWPORT_QUERY = '(max-width: 767px)';
const SKELETON_CARD_COUNT = 3;
const inquiryColumnHelper = createDataTableColumnHelper<InquiryResponseDTO>();

/**
 * Tracks whether the current viewport is narrower than md so mobile cards replace the wide table cleanly.
 */
function useIsCompactViewport(): boolean {
  const [isCompactViewport, setIsCompactViewport] = useState<boolean>(() => {
    if (typeof window === 'undefined' || typeof window.matchMedia !== 'function') {
      return false;
    }
    return window.matchMedia(COMPACT_VIEWPORT_QUERY).matches;
  });

  useEffect(() => {
    if (typeof window === 'undefined' || typeof window.matchMedia !== 'function') {
      return;
    }
    const mediaQueryList = window.matchMedia(COMPACT_VIEWPORT_QUERY);
    setIsCompactViewport(mediaQueryList.matches);
    const handleViewportChange = (event: MediaQueryListEvent): void => {
      setIsCompactViewport(event.matches);
    };
    mediaQueryList.addEventListener('change', handleViewportChange);
    return () => mediaQueryList.removeEventListener('change', handleViewportChange);
  }, []);

  return isCompactViewport;
}

/**
 * Inquiries list screen with URL-synced filters, summary category tiles, status chips,
 * conditional assignee filter, and server-paged DataTable + compact mobile cards.
 */
export function InquiriesPage() {
  const { t: translate } = useTranslation();
  const navigate = useNavigate({ from: '/inquiries' });
  const searchParams = useSearch({ from: '/protected-shell/inquiries' });
  const { tenant } = useAuth();
  const myAccessQuery = useMyAccessQuery();
  const inquiriesAccess = useAccess('INQUIRIES');
  const usersAccess = useAccess('USERS');
  const isCompactViewport = useIsCompactViewport();

  const activeCategory = normalizeInquiryCategory(searchParams.category);
  const activeStatusId = normalizeUuidSearchParam(searchParams.status);
  const urlSearchText = searchParams.q ?? '';
  const rawAssigneeId = normalizeUuidSearchParam(searchParams.assigneeId);
  const effectiveAssigneeId = usersAccess.canRead ? rawAssigneeId : undefined;
  const fromDate = normalizeDateInputParam(searchParams.from);
  const toDate = normalizeDateInputParam(searchParams.to);
  const pageIndex = normalizeInquiryPageNumber(searchParams.page);
  const pageSize = normalizeInquiryPageSize(searchParams.size);
  const sortBy = normalizeInquirySortBy(searchParams.sortBy);
  const sortDirection = normalizeInquirySortDirection(searchParams.sortDirection);

  const [searchInput, setSearchInput] = useState<string>(urlSearchText);
  const [createDialogOpen, setCreateDialogOpen] = useState(false);

  useEffect(() => {
    setSearchInput(urlSearchText);
  }, [urlSearchText]);

  const previousTenantIdRef = useRef<string | null>(tenant?.id ?? null);
  useEffect(() => {
    const nextTenantId = tenant?.id ?? null;
    if (previousTenantIdRef.current !== null && nextTenantId !== previousTenantIdRef.current) {
      void navigate({ search: () => ({}), replace: true });
    }
    previousTenantIdRef.current = nextTenantId;
  }, [tenant?.id, navigate]);

  useEffect(() => {
    if (searchInput === urlSearchText) {
      return;
    }
    const timerHandle = setTimeout(() => {
      const normalizedNext = searchInput.length > 0 ? searchInput : undefined;
      void navigate({
        search: (previousSearch) => ({
          ...previousSearch,
          q: normalizedNext,
          page: undefined,
        }),
        replace: true,
      });
    }, INQUIRY_SEARCH_DEBOUNCE_MS);
    return () => clearTimeout(timerHandle);
  }, [searchInput, urlSearchText, navigate]);

  const shouldWaitForAccessCheck = Boolean(rawAssigneeId) && myAccessQuery.isLoading;
  const membersQuery = useInquiryAssigneeMembersQuery(usersAccess.canRead);
  const summaryQuery = useInquirySummaryQuery(true);
  const inquiriesQuery = useInquiriesListQuery(
    {
      status: activeStatusId,
      category: activeCategory,
      q: urlSearchText || undefined,
      assigneeId: shouldWaitForAccessCheck ? undefined : effectiveAssigneeId,
      from: fromDate,
      to: toDate,
      page: pageIndex,
      size: pageSize,
      sortBy,
      sortDirection,
    },
    !shouldWaitForAccessCheck,
  );

  const hasActiveFilters = Boolean(
    activeCategory || activeStatusId || urlSearchText || effectiveAssigneeId || fromDate || toDate,
  );

  function updateSearchFilters(
    updater: (previous: Record<string, string | undefined>) => Record<string, string | undefined>,
  ): void {
    void navigate({
      search: (previousSearch) => updater(previousSearch as Record<string, string | undefined>),
    });
  }

  function handleCategorySelect(nextCategory?: InquiryCategory): void {
    updateSearchFilters((previous) => ({
      ...previous,
      category: nextCategory,
      page: undefined,
    }));
  }

  function handleStatusChipClick(statusItemId: string): void {
    updateSearchFilters((previous) => ({
      ...previous,
      status: activeStatusId === statusItemId ? undefined : statusItemId,
      page: undefined,
    }));
  }

  function handleClearAllFilters(): void {
    setSearchInput('');
    void navigate({
      search: () => ({}),
    });
  }

  const columns = useMemo(
    () =>
      inquiryColumnHelper.columns([
        inquiryColumnHelper.accessor('number', {
          enableSorting: true,
          header: translate('inquiries.columns.number'),
          cell: ({ row }) => (
            <Link
              to="/inquiries/$inquiryId"
              params={{ inquiryId: row.original.id }}
              className="font-mono text-xs font-semibold text-primary hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring"
            >
              {row.original.number}
            </Link>
          ),
        }),
        inquiryColumnHelper.accessor('requesterName', {
          enableSorting: true,
          header: translate('inquiries.columns.requester'),
          cell: ({ row }) => (
            <span className="font-medium text-foreground">{row.original.requesterName}</span>
          ),
        }),
        inquiryColumnHelper.accessor('subject', {
          enableSorting: false,
          header: translate('inquiries.columns.subject'),
          cell: ({ row }) => (
            <span className="line-clamp-2 max-w-xs text-foreground">{row.original.subject}</span>
          ),
        }),
        inquiryColumnHelper.accessor((row) => row.queryType.label, {
          id: 'queryType',
          enableSorting: false,
          header: translate('inquiries.columns.queryType'),
          cell: ({ row }) => (
            <span className="text-muted-foreground">{row.original.queryType.label}</span>
          ),
        }),
        inquiryColumnHelper.accessor((row) => row.status.label, {
          id: 'status',
          enableSorting: false,
          header: translate('inquiries.columns.status'),
          cell: ({ row }) => <InquiryStatusBadge status={row.original.status} />,
        }),
        inquiryColumnHelper.accessor((row) => row.businessName ?? row.companyName ?? '', {
          id: 'company',
          enableSorting: false,
          header: translate('inquiries.columns.company'),
          cell: ({ row }) =>
            row.original.businessName ||
            row.original.companyName || <span className="text-muted-foreground">—</span>,
        }),
        inquiryColumnHelper.accessor('createdAt', {
          enableSorting: true,
          header: translate('inquiries.columns.createdAt'),
          cell: ({ row }) => {
            const formatted = formatDateTime(row.original.createdAt);
            const { relativeText } = describeExpiry(row.original.createdAt);
            return (
              <div className="space-y-0.5 whitespace-nowrap">
                <p className="text-sm text-foreground">{relativeText}</p>
                <p className="text-xs text-muted-foreground">{formatted}</p>
              </div>
            );
          },
        }),
      ]),
    [translate],
  );

  const summary = summaryQuery.data;
  const categoryCountMap = new Map<string, number>(
    (summary?.categoryCounts ?? []).map((entry) => [
      entry.category.toUpperCase(),
      entry.inquiryCount,
    ]),
  );

  const pageData = inquiriesQuery.data;
  const inquiries = pageData?.content ?? [];
  const totalPages = Math.max(1, pageData?.totalPages ?? 1);
  const totalElements = pageData?.totalElements ?? 0;

  const sortingState: SortingState = [{ id: sortBy, desc: sortDirection === 'DESC' }];
  const paginationState: PaginationState = {
    pageIndex,
    pageSize,
  };

  function handleSortingChange(
    updater: SortingState | ((previous: SortingState) => SortingState),
  ): void {
    const nextSorting = typeof updater === 'function' ? updater(sortingState) : updater;
    const primarySort = nextSorting[0];
    const nextSortBy = normalizeInquirySortBy(primarySort?.id);
    const nextDirection = primarySort
      ? primarySort.desc
        ? 'DESC'
        : 'ASC'
      : DEFAULT_INQUIRY_SORT_DIRECTION;
    const isDefault =
      nextSortBy === DEFAULT_INQUIRY_SORT_BY && nextDirection === DEFAULT_INQUIRY_SORT_DIRECTION;

    updateSearchFilters((previous) => ({
      ...previous,
      sortBy: isDefault ? undefined : nextSortBy,
      sortDirection: isDefault ? undefined : nextDirection,
      page: undefined,
    }));
  }

  function handlePaginationChange(
    updater: PaginationState | ((previous: PaginationState) => PaginationState),
  ): void {
    const nextPagination = typeof updater === 'function' ? updater(paginationState) : updater;
    updateSearchFilters((previous) => ({
      ...previous,
      page: nextPagination.pageIndex > 0 ? String(nextPagination.pageIndex) : undefined,
      size: nextPagination.pageSize !== 20 ? String(nextPagination.pageSize) : undefined,
    }));
  }

  function handleOpenDetail(inquiryId: string): void {
    void navigate({
      to: '/inquiries/$inquiryId',
      params: { inquiryId },
    });
  }

  const members = membersQuery.data ?? [];
  const emptyTitle = hasActiveFilters
    ? translate('inquiries.emptyFilteredTitle')
    : translate('inquiries.emptyTitle');
  const emptyDescription = hasActiveFilters
    ? translate('inquiries.emptyFilteredDescription')
    : translate('inquiries.emptyDescription');

  return (
    <div className="space-y-6">
      <PageHeader
        title={translate('inquiries.title')}
        subtitle={translate('inquiries.subtitle')}
        actions={
          inquiriesAccess.canWrite ? (
            <Button type="button" onClick={() => setCreateDialogOpen(true)}>
              <Plus className="h-4 w-4" aria-hidden="true" />
              <span>{translate('inquiries.newButton')}</span>
            </Button>
          ) : null
        }
      />

      {summaryQuery.error ? <ProblemAlert error={summaryQuery.error} /> : null}

      <section aria-label={translate('inquiries.summaryRegionLabel')} className="space-y-3">
        <div className="grid grid-cols-2 gap-2 sm:grid-cols-5">
          <button
            type="button"
            aria-pressed={!activeCategory}
            onClick={() => handleCategorySelect(undefined)}
            className={cn(
              'flex flex-col items-start rounded-lg border p-3 text-left transition-colors cursor-pointer focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring',
              !activeCategory
                ? 'border-primary bg-primary-subtle text-primary-subtle-foreground'
                : 'border-border bg-surface text-foreground hover:bg-surface-subtle',
            )}
          >
            <span className="text-xs font-medium text-muted-foreground">
              {translate('inquiries.categories.ALL')}
            </span>
            <span className="mt-1 text-xl font-semibold">{summary?.totalCount ?? 0}</span>
          </button>

          {INQUIRY_CATEGORIES.map((categoryCode) => {
            const isSelected = activeCategory === categoryCode;
            const categoryCount = categoryCountMap.get(categoryCode) ?? 0;
            return (
              <button
                key={categoryCode}
                type="button"
                aria-pressed={isSelected}
                onClick={() => handleCategorySelect(isSelected ? undefined : categoryCode)}
                className={cn(
                  'flex flex-col items-start rounded-lg border p-3 text-left transition-colors cursor-pointer focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring',
                  isSelected
                    ? 'border-primary bg-primary-subtle text-primary-subtle-foreground'
                    : 'border-border bg-surface text-foreground hover:bg-surface-subtle',
                )}
              >
                <span className="text-xs font-medium text-muted-foreground">
                  {translate(`inquiries.categories.${categoryCode}`)}
                </span>
                <span className="mt-1 text-xl font-semibold">{categoryCount}</span>
              </button>
            );
          })}
        </div>

        {summary && summary.statusCounts.length > 0 ? (
          <div
            role="group"
            aria-label={translate('inquiries.statusChipsLabel')}
            className="flex flex-wrap gap-2"
          >
            {summary.statusCounts.map((statusEntry) => {
              const isSelected = activeStatusId === statusEntry.statusItemId;
              return (
                <button
                  key={statusEntry.statusItemId}
                  type="button"
                  aria-pressed={isSelected}
                  onClick={() => handleStatusChipClick(statusEntry.statusItemId)}
                  className={cn(
                    'inline-flex items-center gap-1.5 rounded-full border px-3 py-1 text-xs font-medium transition-colors cursor-pointer focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring',
                    isSelected
                      ? 'border-primary bg-primary-subtle text-primary-subtle-foreground'
                      : 'border-border bg-surface text-muted-foreground hover:bg-surface-subtle hover:text-foreground',
                  )}
                >
                  <span>{statusEntry.label}</span>
                  <span className="rounded-full bg-surface-subtle px-1.5 py-0.5 text-[11px] font-semibold text-foreground">
                    {statusEntry.inquiryCount}
                  </span>
                </button>
              );
            })}
          </div>
        ) : null}
      </section>

      <section
        aria-label={translate('inquiries.filtersLabel')}
        className="grid gap-3 rounded-lg border border-border bg-surface p-3 sm:grid-cols-2 lg:grid-cols-4"
      >
        <div className="space-y-1">
          <Label htmlFor="inquiry-search-input">{translate('inquiries.filters.searchLabel')}</Label>
          <div className="relative">
            <Search
              className="pointer-events-none absolute top-1/2 left-2.5 h-4 w-4 -translate-y-1/2 text-muted-foreground"
              aria-hidden="true"
            />
            <Input
              id="inquiry-search-input"
              type="search"
              value={searchInput}
              onChange={(event) => setSearchInput(event.target.value)}
              placeholder={translate('inquiries.filters.searchPlaceholder')}
              className="pl-8"
            />
          </div>
        </div>

        <div className="space-y-1">
          <Label htmlFor="inquiry-from-date">{translate('inquiries.filters.fromLabel')}</Label>
          <Input
            id="inquiry-from-date"
            type="date"
            value={fromDate ?? ''}
            onChange={(event) => {
              const nextDate = normalizeDateInputParam(event.target.value);
              updateSearchFilters((previous) => ({
                ...previous,
                from: nextDate,
                page: undefined,
              }));
            }}
          />
        </div>

        <div className="space-y-1">
          <Label htmlFor="inquiry-to-date">{translate('inquiries.filters.toLabel')}</Label>
          <Input
            id="inquiry-to-date"
            type="date"
            value={toDate ?? ''}
            onChange={(event) => {
              const nextDate = normalizeDateInputParam(event.target.value);
              updateSearchFilters((previous) => ({
                ...previous,
                to: nextDate,
                page: undefined,
              }));
            }}
          />
        </div>

        {usersAccess.canRead ? (
          <div className="space-y-1">
            <Label htmlFor="inquiry-assignee-filter">
              {translate('inquiries.filters.assigneeLabel')}
            </Label>
            <NativeSelect
              id="inquiry-assignee-filter"
              value={effectiveAssigneeId ?? ''}
              onChange={(event) => {
                const nextAssignee = event.target.value.trim() || undefined;
                updateSearchFilters((previous) => ({
                  ...previous,
                  assigneeId: nextAssignee,
                  page: undefined,
                }));
              }}
            >
              <option value="">{translate('inquiries.filters.allAssignees')}</option>
              {members.map((member) => (
                <option key={member.id} value={member.id}>
                  {member.fullName?.trim() || translate('inquiries.unknownMember')}
                </option>
              ))}
            </NativeSelect>
          </div>
        ) : null}

        {hasActiveFilters ? (
          <div className="flex items-end sm:col-span-2 lg:col-span-4">
            <Button type="button" variant="ghost" size="sm" onClick={handleClearAllFilters}>
              <X className="h-3.5 w-3.5" aria-hidden="true" />
              <span>{translate('inquiries.clearFilters')}</span>
            </Button>
          </div>
        ) : null}
      </section>

      <p className="sr-only" aria-live="polite">
        {translate('inquiries.liveStatus', {
          count: totalElements,
          current: pageIndex + 1,
          total: totalPages,
        })}
      </p>

      {isCompactViewport ? (
        <div className="space-y-3">
          {inquiriesQuery.error ? (
            <div className="space-y-3">
              <ProblemAlert error={inquiriesQuery.error} />
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={() => void inquiriesQuery.refetch()}
              >
                {translate('common.retry')}
              </Button>
            </div>
          ) : null}

          {!inquiriesQuery.error && (inquiriesQuery.isLoading || shouldWaitForAccessCheck) ? (
            <div aria-busy="true" aria-label={translate('common.loading')} className="space-y-3">
              {Array.from({ length: SKELETON_CARD_COUNT }).map((_, index) => (
                <Skeleton key={index} className="h-28 w-full rounded-lg" />
              ))}
            </div>
          ) : null}

          {!inquiriesQuery.error &&
          !inquiriesQuery.isLoading &&
          !shouldWaitForAccessCheck &&
          inquiries.length === 0 ? (
            <EmptyState
              icon={Inbox}
              title={emptyTitle}
              description={emptyDescription}
              action={
                hasActiveFilters ? (
                  <Button type="button" variant="outline" onClick={handleClearAllFilters}>
                    {translate('inquiries.clearFilters')}
                  </Button>
                ) : inquiriesAccess.canWrite ? (
                  <Button type="button" onClick={() => setCreateDialogOpen(true)}>
                    <Plus className="h-4 w-4" aria-hidden="true" />
                    <span>{translate('inquiries.newButton')}</span>
                  </Button>
                ) : null
              }
            />
          ) : null}

          {!inquiriesQuery.error &&
          !inquiriesQuery.isLoading &&
          !shouldWaitForAccessCheck &&
          inquiries.length > 0 ? (
            <>
              <ul aria-label={translate('inquiries.title')} className="space-y-3">
                {inquiries.map((inquiry) => (
                  <li
                    key={inquiry.id}
                    className="space-y-2 rounded-lg border border-border bg-surface p-4 shadow-xs"
                  >
                    <div className="flex items-start justify-between gap-2">
                      <Link
                        to="/inquiries/$inquiryId"
                        params={{ inquiryId: inquiry.id }}
                        className="font-mono text-xs font-semibold text-primary hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring"
                      >
                        {inquiry.number}
                      </Link>
                      <InquiryStatusBadge status={inquiry.status} />
                    </div>
                    <p className="font-medium text-foreground">{inquiry.subject}</p>
                    <p className="text-sm text-muted-foreground">
                      {inquiry.requesterName}
                      {inquiry.businessName || inquiry.companyName
                        ? ` · ${inquiry.businessName ?? inquiry.companyName}`
                        : ''}
                    </p>
                    <div className="flex items-center justify-between text-xs text-muted-foreground">
                      <span>{inquiry.queryType.label}</span>
                      <span>{formatDateTime(inquiry.createdAt)}</span>
                    </div>
                  </li>
                ))}
              </ul>

              <div className="flex flex-col gap-2 text-xs text-muted-foreground sm:flex-row sm:items-center sm:justify-between">
                <span>{translate('common.rowsCount', { count: totalElements })}</span>
                <div className="flex items-center gap-2">
                  <span>
                    {translate('common.pageOf', {
                      current: pageIndex + 1,
                      total: totalPages,
                    })}
                  </span>
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    disabled={pageIndex === 0}
                    onClick={() =>
                      handlePaginationChange({
                        pageIndex: Math.max(0, pageIndex - 1),
                        pageSize,
                      })
                    }
                  >
                    {translate('common.previous')}
                  </Button>
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    disabled={pageIndex + 1 >= totalPages}
                    onClick={() =>
                      handlePaginationChange({
                        pageIndex: pageIndex + 1,
                        pageSize,
                      })
                    }
                  >
                    {translate('common.next')}
                  </Button>
                </div>
              </div>
            </>
          ) : null}
        </div>
      ) : (
        <DataTable
          columns={columns}
          data={inquiries}
          getRowId={(row) => row.id}
          isLoading={inquiriesQuery.isLoading || shouldWaitForAccessCheck}
          error={inquiriesQuery.error}
          onRetry={() => void inquiriesQuery.refetch()}
          enableSearch={false}
          manualSorting
          manualPagination
          pageCount={totalPages}
          totalCount={totalElements}
          sorting={sortingState}
          onSortingChange={handleSortingChange}
          pagination={paginationState}
          onPaginationChange={handlePaginationChange}
          onRowClick={(row) => handleOpenDetail(row.id)}
          emptyIcon={Inbox}
          emptyTitle={emptyTitle}
          emptyDescription={emptyDescription}
          emptyAction={
            hasActiveFilters ? (
              <Button type="button" variant="outline" onClick={handleClearAllFilters}>
                {translate('inquiries.clearFilters')}
              </Button>
            ) : inquiriesAccess.canWrite ? (
              <Button type="button" onClick={() => setCreateDialogOpen(true)}>
                <Plus className="h-4 w-4" aria-hidden="true" />
                <span>{translate('inquiries.newButton')}</span>
              </Button>
            ) : null
          }
          ariaLabel={translate('inquiries.title')}
        />
      )}

      <InquiryCreateDialog
        open={createDialogOpen}
        onOpenChange={setCreateDialogOpen}
        onCreated={async (createdInquiry) => {
          await navigate({
            to: '/inquiries/$inquiryId',
            params: { inquiryId: createdInquiry.id },
          });
        }}
      />
    </div>
  );
}
