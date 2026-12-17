import { useNavigate, useSearch } from '@tanstack/react-router';
import type { PaginationState } from '@tanstack/react-table';
import { CalendarCheck } from 'lucide-react';
import { useEffect, useMemo, useRef, useState, type KeyboardEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { createDataTableColumnHelper } from '@/components/kit/data-table-utils';
import { DataTable } from '@/components/kit/DataTable';
import { EmptyState } from '@/components/kit/EmptyState';
import { PageHeader } from '@/components/kit/PageHeader';
import { ProblemAlert } from '@/components/kit/ProblemAlert';
import { Button } from '@/components/ui/button';
import { NativeSelect } from '@/components/ui/native-select';
import { Skeleton } from '@/components/ui/skeleton';
import { useAccess, useMyAccessQuery } from '@/features/access/useAccess';
import { useAuth } from '@/features/auth/useAuth';
import {
  DEFAULT_FOLLOW_UP_PAGE_SIZE,
  FOLLOW_UP_BUCKETS,
  normalizeFollowUpBucket,
  toApiFollowUpBucket,
  type FollowUpBucketFilter,
} from '@/features/follow-ups/follow-up-constants';
import type { FollowUpItem } from '@/features/follow-ups/follow-ups-api';
import {
  FollowUpContactsCell,
  FollowUpModeBadge,
  FollowUpParentTypeCell,
  FollowUpScheduleCell,
  FollowUpStatusCell,
  FollowUpSubjectCell,
} from '@/features/follow-ups/FollowUpItemParts';
import {
  useFollowUpAssigneeMembersQuery,
  useFollowUpQueueQuery,
} from '@/features/follow-ups/useFollowUps';
import { cn } from '@/lib/utils';

const COMPACT_VIEWPORT_QUERY = '(max-width: 767px)';
const QUEUE_PANEL_ID = 'follow-up-queue-panel';
const SKELETON_CARD_COUNT = 3;
const followUpColumnHelper = createDataTableColumnHelper<FollowUpItem>();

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
 * Builds the localized empty-state title and description corresponding to the active bucket tab.
 */
function getEmptyStateCopy(
  bucket: FollowUpBucketFilter,
  translate: ReturnType<typeof useTranslation>['t'],
): { title: string; description: string } {
  switch (bucket) {
    case 'overdue':
      return {
        title: translate('followUps.emptyOverdueTitle'),
        description: translate('followUps.emptyOverdueDescription'),
      };
    case 'today':
      return {
        title: translate('followUps.emptyTodayTitle'),
        description: translate('followUps.emptyTodayDescription'),
      };
    case 'upcoming':
      return {
        title: translate('followUps.emptyUpcomingTitle'),
        description: translate('followUps.emptyUpcomingDescription'),
      };
    default:
      return {
        title: translate('followUps.emptyAllTitle'),
        description: translate('followUps.emptyAllDescription'),
      };
  }
}

/**
 * Read-only My follow-ups queue page displaying scheduled follow-ups across Overdue, Today, and Upcoming buckets.
 */
export function FollowUpsPage() {
  const { t: translate } = useTranslation();
  const navigate = useNavigate({ from: '/follow-ups' });
  const searchParams = useSearch({ from: '/protected-shell/follow-ups' });
  const { tenant } = useAuth();
  const myAccessQuery = useMyAccessQuery();
  const usersAccess = useAccess('USERS');
  const isCompactViewport = useIsCompactViewport();

  const activeBucket = normalizeFollowUpBucket(searchParams.bucket);
  const rawAssigneeId = searchParams.assigneeId?.trim() || undefined;
  const effectiveAssigneeId = usersAccess.canRead ? rawAssigneeId : undefined;

  const [pagination, setPagination] = useState<PaginationState>({
    pageIndex: 0,
    pageSize: DEFAULT_FOLLOW_UP_PAGE_SIZE,
  });

  const previousTenantIdRef = useRef<string | null>(tenant?.id ?? null);
  useEffect(() => {
    const nextTenantId = tenant?.id ?? null;
    if (previousTenantIdRef.current !== null && nextTenantId !== previousTenantIdRef.current) {
      setPagination((previous) => ({ ...previous, pageIndex: 0 }));
      if (searchParams.assigneeId) {
        void navigate({
          search: (previousSearch) => ({
            bucket: previousSearch.bucket,
          }),
          replace: true,
        });
      }
    }
    previousTenantIdRef.current = nextTenantId;
  }, [tenant?.id, navigate, searchParams.assigneeId]);

  const assigneeMembersQuery = useFollowUpAssigneeMembersQuery(usersAccess.canRead);
  const shouldWaitForAccessCheck = Boolean(rawAssigneeId) && myAccessQuery.isLoading;

  const queueQuery = useFollowUpQueueQuery({
    bucket: toApiFollowUpBucket(activeBucket),
    assigneeId: shouldWaitForAccessCheck ? undefined : effectiveAssigneeId,
    page: pagination.pageIndex,
    size: pagination.pageSize,
  });

  const pageData = queueQuery.data;
  const queueItems = pageData?.content ?? [];
  const totalPages = Math.max(1, pageData?.totalPages ?? 1);
  const totalElements = pageData?.totalElements ?? 0;

  const selectedAssigneeMember = effectiveAssigneeId
    ? (assigneeMembersQuery.data ?? []).find((member) => member.id === effectiveAssigneeId)
    : undefined;
  const selectedAssigneeDisplayName = selectedAssigneeMember
    ? selectedAssigneeMember.fullName?.trim() || translate('followUps.unknownMember')
    : translate('followUps.unknownMember');

  const pageHeading = effectiveAssigneeId
    ? translate('followUps.assigneeHeading', { name: selectedAssigneeDisplayName })
    : translate('followUps.title');

  const emptyStateCopy = getEmptyStateCopy(activeBucket, translate);
  const activeBucketLabel = translate(`followUps.buckets.${activeBucket}`);

  /**
   * Updates the active bucket tab in URL search params and resets server pagination to page 0.
   */
  function handleBucketChange(nextBucket: FollowUpBucketFilter): void {
    setPagination((previous) => ({ ...previous, pageIndex: 0 }));
    void navigate({
      search: (previousSearch) => ({
        bucket: nextBucket === 'all' ? undefined : nextBucket,
        assigneeId: usersAccess.canRead ? previousSearch.assigneeId : undefined,
      }),
    });
  }

  /**
   * Updates the assignee filter in URL search params and resets server pagination to page 0.
   */
  function handleAssigneeChange(nextAssigneeId: string): void {
    setPagination((previous) => ({ ...previous, pageIndex: 0 }));
    void navigate({
      search: (previousSearch) => ({
        bucket: previousSearch.bucket,
        assigneeId: nextAssigneeId || undefined,
      }),
    });
  }

  /**
   * Supports Left/Right/Home/End keyboard navigation between follow-up bucket tabs.
   */
  function handleTabKeyDown(event: KeyboardEvent<HTMLButtonElement>, currentIndex: number): void {
    let nextIndex: number | null = null;
    if (event.key === 'ArrowRight') {
      nextIndex = (currentIndex + 1) % FOLLOW_UP_BUCKETS.length;
    } else if (event.key === 'ArrowLeft') {
      nextIndex = (currentIndex - 1 + FOLLOW_UP_BUCKETS.length) % FOLLOW_UP_BUCKETS.length;
    } else if (event.key === 'Home') {
      nextIndex = 0;
    } else if (event.key === 'End') {
      nextIndex = FOLLOW_UP_BUCKETS.length - 1;
    }

    if (nextIndex === null) {
      return;
    }
    event.preventDefault();
    const targetBucket = FOLLOW_UP_BUCKETS[nextIndex];
    if (!targetBucket) {
      return;
    }
    handleBucketChange(targetBucket);
    const nextButton = document.getElementById(`follow-up-bucket-tab-${targetBucket}`);
    nextButton?.focus();
  }

  // Memoized because react-table renders each `cell` function as a component type: a new function
  // identity on every render remounts the cell nodes (for example when the assignee list resolves).
  const columns = useMemo(
    () =>
      followUpColumnHelper.columns([
        followUpColumnHelper.accessor('subject', {
          enableSorting: false,
          header: translate('followUps.columns.subject'),
          cell: ({ row }) => <FollowUpSubjectCell item={row.original} />,
        }),
        followUpColumnHelper.accessor((row) => row.mode.label, {
          id: 'mode',
          enableSorting: false,
          header: translate('followUps.columns.mode'),
          cell: ({ row }) => <FollowUpModeBadge mode={row.original.mode} />,
        }),
        followUpColumnHelper.accessor('scheduledAt', {
          enableSorting: false,
          header: translate('followUps.columns.dueAt'),
          cell: ({ row }) => <FollowUpScheduleCell scheduledAt={row.original.scheduledAt} />,
        }),
        followUpColumnHelper.accessor('followUpStatus', {
          enableSorting: false,
          header: translate('followUps.columns.status'),
          cell: ({ row }) => <FollowUpStatusCell item={row.original} />,
        }),
        followUpColumnHelper.accessor(
          (row) => row.contacts.map((contact) => contact.fullName).join(', '),
          {
            id: 'contacts',
            enableSorting: false,
            header: translate('followUps.columns.contacts'),
            cell: ({ row }) => <FollowUpContactsCell contacts={row.original.contacts} />,
          },
        ),
        followUpColumnHelper.accessor('parentType', {
          enableSorting: false,
          header: translate('followUps.columns.recordType'),
          cell: ({ row }) => <FollowUpParentTypeCell parentType={row.original.parentType} />,
        }),
      ]),
    [translate],
  );

  const isLoading = shouldWaitForAccessCheck || queueQuery.isLoading;

  return (
    <div className="space-y-6">
      <PageHeader title={pageHeading} subtitle={translate('followUps.subtitle')} />

      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div
          role="tablist"
          aria-label={translate('followUps.bucketFilterLabel')}
          className="inline-flex flex-wrap gap-1.5"
        >
          {FOLLOW_UP_BUCKETS.map((bucketOption, index) => {
            const isSelected = activeBucket === bucketOption;
            return (
              <button
                key={bucketOption}
                id={`follow-up-bucket-tab-${bucketOption}`}
                type="button"
                role="tab"
                aria-selected={isSelected}
                aria-controls={QUEUE_PANEL_ID}
                onClick={() => handleBucketChange(bucketOption)}
                onKeyDown={(event) => handleTabKeyDown(event, index)}
                className={cn(
                  'cursor-pointer rounded-full border px-3.5 py-1.5 text-sm font-medium transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring',
                  isSelected
                    ? 'border-primary bg-primary-subtle text-primary-subtle-foreground'
                    : 'border-border bg-surface text-muted-foreground hover:bg-surface-subtle hover:text-foreground',
                )}
              >
                {translate(`followUps.buckets.${bucketOption}`)}
              </button>
            );
          })}
        </div>

        {usersAccess.canRead ? (
          <div className="flex items-center gap-2">
            <label
              htmlFor="follow-up-assignee-filter"
              className="text-sm font-medium whitespace-nowrap text-foreground"
            >
              {translate('followUps.assigneeFilterLabel')}
            </label>
            <NativeSelect
              id="follow-up-assignee-filter"
              value={effectiveAssigneeId ?? ''}
              onChange={(event) => handleAssigneeChange(event.target.value)}
              className="w-56"
            >
              <option value="">{translate('followUps.myFollowUpsOption')}</option>
              {(assigneeMembersQuery.data ?? []).map((member) => (
                <option key={member.id} value={member.id}>
                  {member.fullName?.trim() || translate('followUps.unknownMember')}
                </option>
              ))}
            </NativeSelect>
          </div>
        ) : null}
      </div>

      <div
        id={QUEUE_PANEL_ID}
        role="tabpanel"
        aria-labelledby={`follow-up-bucket-tab-${activeBucket}`}
        className="space-y-4"
      >
        <p className="sr-only" aria-live="polite" aria-atomic="true">
          {!isLoading && !queueQuery.isError
            ? translate('followUps.liveStatus', {
                bucket: activeBucketLabel,
                count: totalElements,
                current: pagination.pageIndex + 1,
                total: totalPages,
              })
            : ''}
        </p>

        {isCompactViewport ? (
          <div className="space-y-3">
            {queueQuery.error ? (
              <div className="space-y-3">
                <ProblemAlert error={queueQuery.error} />
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={() => void queueQuery.refetch()}
                >
                  {translate('common.retry')}
                </Button>
              </div>
            ) : null}

            {!queueQuery.error && isLoading ? (
              <div aria-busy="true" aria-label={translate('common.loading')} className="space-y-3">
                {Array.from({ length: SKELETON_CARD_COUNT }).map((_, cardIndex) => (
                  <div
                    key={cardIndex}
                    className="space-y-2 rounded-lg border border-border bg-surface p-4"
                  >
                    <Skeleton className="h-4 w-2/3" />
                    <Skeleton className="h-3 w-1/2" />
                    <Skeleton className="h-4 w-1/3" />
                  </div>
                ))}
              </div>
            ) : null}

            {!queueQuery.error && !isLoading && queueItems.length === 0 ? (
              <EmptyState
                icon={CalendarCheck}
                title={emptyStateCopy.title}
                description={emptyStateCopy.description}
              />
            ) : null}

            {!queueQuery.error && !isLoading && queueItems.length > 0 ? (
              <>
                <ul className="space-y-3" aria-label={pageHeading}>
                  {queueItems.map((followUpItem) => (
                    <li
                      key={followUpItem.id}
                      className="space-y-3 rounded-lg border border-border bg-surface p-4 shadow-xs"
                    >
                      <div className="flex flex-wrap items-start justify-between gap-2">
                        <FollowUpSubjectCell item={followUpItem} />
                        <FollowUpStatusCell item={followUpItem} />
                      </div>
                      <div className="flex flex-wrap items-center justify-between gap-2 text-xs">
                        <FollowUpModeBadge mode={followUpItem.mode} />
                        <FollowUpParentTypeCell parentType={followUpItem.parentType} />
                      </div>
                      <FollowUpScheduleCell scheduledAt={followUpItem.scheduledAt} />
                      <FollowUpContactsCell contacts={followUpItem.contacts} />
                    </li>
                  ))}
                </ul>

                <div className="flex flex-col gap-2 text-xs text-muted-foreground sm:flex-row sm:items-center sm:justify-between">
                  <span>{translate('common.rowsCount', { count: totalElements })}</span>
                  <div className="flex items-center gap-2">
                    <span>
                      {translate('common.pageOf', {
                        current: pagination.pageIndex + 1,
                        total: totalPages,
                      })}
                    </span>
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      disabled={pagination.pageIndex === 0}
                      onClick={() =>
                        setPagination((previous) => ({
                          ...previous,
                          pageIndex: Math.max(0, previous.pageIndex - 1),
                        }))
                      }
                    >
                      {translate('common.previous')}
                    </Button>
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      disabled={pagination.pageIndex + 1 >= totalPages}
                      onClick={() =>
                        setPagination((previous) => ({
                          ...previous,
                          pageIndex: previous.pageIndex + 1,
                        }))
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
            data={queueItems}
            getRowId={(row) => row.id}
            isLoading={isLoading}
            error={queueQuery.error}
            onRetry={() => void queueQuery.refetch()}
            enableSearch={false}
            enableColumnVisibility={false}
            manualPagination
            pageCount={totalPages}
            totalCount={totalElements}
            pagination={pagination}
            onPaginationChange={setPagination}
            emptyIcon={CalendarCheck}
            emptyTitle={emptyStateCopy.title}
            emptyDescription={emptyStateCopy.description}
            ariaLabel={pageHeading}
          />
        )}
      </div>
    </div>
  );
}
