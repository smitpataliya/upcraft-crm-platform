import { Link } from '@tanstack/react-router';
import type { PaginationState, SortingState } from '@tanstack/react-table';
import { Building2, CheckCircle2, PauseCircle, Pencil, Plus, Trash2 } from 'lucide-react';
import { useCallback, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { ConfirmDialog } from '@/components/kit/ConfirmDialog';
import { createDataTableColumnHelper } from '@/components/kit/data-table-utils';
import { DataTable } from '@/components/kit/DataTable';
import { PageHeader } from '@/components/kit/PageHeader';
import { ProblemAlert } from '@/components/kit/ProblemAlert';
import { StatusBadge } from '@/components/kit/StatusBadge';
import { showToast } from '@/components/kit/toast-store';
import { Button } from '@/components/ui/button';
import { useAccess } from '@/features/access/useAccess';
import type { BusinessResponseDTO } from '@/features/businesses/businesses-api';
import { BusinessFormDialog } from '@/features/businesses/BusinessFormDialog';
import { useBusinessesQuery, useBusinessMutations } from '@/features/businesses/useBusinesses';
import { formatDateTime } from '@/lib/format-date';
import { getProblemMessage, getProblemTraceId } from '@/lib/problem';
import { cn } from '@/lib/utils';

type BusinessStatusFilter = 'ALL' | 'ACTIVE' | 'INACTIVE';

const DEFAULT_PAGE_SIZE = 20;
const SORT_FIELDS = new Set(['name', 'city', 'createdAt']);
const businessColumnHelper = createDataTableColumnHelper<BusinessResponseDTO>();

/**
 * CRM Businesses list screen with server-side search, active/inactive filtering, sorting,
 * pagination, and write-gated create/edit/deactivate/activate/delete actions.
 */
export function BusinessesPage() {
  const { t: translate } = useTranslation();
  const { canWrite } = useAccess('BUSINESSES');
  const { deactivate, activate, remove } = useBusinessMutations();

  const [searchText, setSearchText] = useState('');
  const [statusFilter, setStatusFilter] = useState<BusinessStatusFilter>('ALL');
  const [sorting, setSorting] = useState<SortingState>([{ id: 'name', desc: false }]);
  const [pagination, setPagination] = useState<PaginationState>({
    pageIndex: 0,
    pageSize: DEFAULT_PAGE_SIZE,
  });

  const [createOpen, setCreateOpen] = useState(false);
  const [editingBusinessId, setEditingBusinessId] = useState<string | null>(null);
  const [businessToDeactivate, setBusinessToDeactivate] = useState<BusinessResponseDTO | null>(
    null,
  );
  const [businessToDelete, setBusinessToDelete] = useState<BusinessResponseDTO | null>(null);
  const [actionError, setActionError] = useState<unknown>(null);

  const primarySort = sorting[0];
  const sortBy = primarySort && SORT_FIELDS.has(primarySort.id) ? primarySort.id : 'name';
  const sortDirection = primarySort?.desc ? 'desc' : 'asc';
  const activeParam = statusFilter === 'ALL' ? undefined : statusFilter === 'ACTIVE' ? true : false;

  const businessesQuery = useBusinessesQuery({
    searchText: searchText || undefined,
    active: activeParam,
    page: pagination.pageIndex,
    size: pagination.pageSize,
    sortBy,
    sortDirection,
  });

  const handleSearchChange = useCallback((nextSearch: string) => {
    setSearchText(nextSearch);
    setPagination((previous) => ({ ...previous, pageIndex: 0 }));
  }, []);

  async function handleActivate(business: BusinessResponseDTO): Promise<void> {
    setActionError(null);
    try {
      await activate.mutateAsync(business.id);
      showToast({ title: translate('businesses.activatedToast'), variant: 'success' });
    } catch (error) {
      setActionError(error);
      showToast({
        title: getProblemMessage(error, translate),
        variant: 'destructive',
        traceId: getProblemTraceId(error),
      });
    }
  }

  async function handleConfirmDeactivate(): Promise<void> {
    if (!businessToDeactivate) {
      return;
    }
    setActionError(null);
    try {
      await deactivate.mutateAsync(businessToDeactivate.id);
      showToast({ title: translate('businesses.deactivatedToast'), variant: 'success' });
      setBusinessToDeactivate(null);
    } catch (error) {
      setActionError(error);
      setBusinessToDeactivate(null);
    }
  }

  async function handleConfirmDelete(): Promise<void> {
    if (!businessToDelete) {
      return;
    }
    setActionError(null);
    try {
      await remove.mutateAsync(businessToDelete.id);
      showToast({ title: translate('businesses.deletedToast'), variant: 'success' });
      setBusinessToDelete(null);
    } catch (error) {
      setActionError(error);
      setBusinessToDelete(null);
    }
  }

  const columns = businessColumnHelper.columns([
    businessColumnHelper.accessor('name', {
      header: translate('businesses.columns.name'),
      cell: ({ row }) => (
        <Link
          to="/businesses/$businessId"
          params={{ businessId: row.original.id }}
          className="font-medium text-primary hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring"
        >
          {row.original.name}
        </Link>
      ),
    }),
    businessColumnHelper.accessor((row) => row.city ?? '', {
      id: 'city',
      header: translate('businesses.columns.city'),
      cell: ({ row }) => row.original.city || <span className="text-muted-foreground">—</span>,
    }),
    businessColumnHelper.accessor((row) => row.industry ?? '', {
      id: 'industry',
      enableSorting: false,
      header: translate('businesses.columns.industry'),
      cell: ({ row }) => row.original.industry || <span className="text-muted-foreground">—</span>,
    }),
    businessColumnHelper.accessor((row) => row.phonePrimary ?? '', {
      id: 'phonePrimary',
      enableSorting: false,
      header: translate('businesses.columns.phone'),
      cell: ({ row }) =>
        row.original.phonePrimary || <span className="text-muted-foreground">—</span>,
    }),
    businessColumnHelper.accessor('active', {
      enableSorting: false,
      header: translate('businesses.columns.status'),
      cell: ({ row }) => (
        <StatusBadge
          tone={row.original.active ? 'success' : 'neutral'}
          label={translate(
            row.original.active ? 'businesses.statusActive' : 'businesses.statusInactive',
          )}
        />
      ),
    }),
    businessColumnHelper.accessor('createdAt', {
      header: translate('businesses.columns.createdAt'),
      cell: (info) => <span className="whitespace-nowrap">{formatDateTime(info.getValue())}</span>,
    }),
    businessColumnHelper.display({
      id: 'actions',
      header: translate('common.actions'),
      cell: ({ row }) => {
        const business = row.original;
        if (!canWrite) {
          return null;
        }
        return (
          <div className="flex flex-wrap items-center gap-1.5">
            <Button
              type="button"
              variant="outline"
              size="sm"
              aria-label={`${translate('businesses.editButton')}: ${business.name}`}
              onClick={() => setEditingBusinessId(business.id)}
            >
              <Pencil className="h-3.5 w-3.5" aria-hidden="true" />
              <span>{translate('businesses.editRowButton')}</span>
            </Button>
            {business.active ? (
              <Button
                type="button"
                variant="outline"
                size="sm"
                aria-label={`${translate('businesses.deactivateButton')}: ${business.name}`}
                onClick={() => setBusinessToDeactivate(business)}
              >
                <PauseCircle className="h-3.5 w-3.5" aria-hidden="true" />
                <span>{translate('businesses.deactivateButton')}</span>
              </Button>
            ) : (
              <Button
                type="button"
                variant="outline"
                size="sm"
                disabled={activate.isPending}
                aria-label={`${translate('businesses.activateButton')}: ${business.name}`}
                onClick={() => void handleActivate(business)}
              >
                <CheckCircle2 className="h-3.5 w-3.5" aria-hidden="true" />
                <span>{translate('businesses.activateButton')}</span>
              </Button>
            )}
            <Button
              type="button"
              variant="outline"
              size="sm"
              aria-label={`${translate('businesses.deleteButton')}: ${business.name}`}
              onClick={() => setBusinessToDelete(business)}
            >
              <Trash2 className="h-3.5 w-3.5" aria-hidden="true" />
              <span>{translate('businesses.deleteButton')}</span>
            </Button>
          </div>
        );
      },
    }),
  ]);

  const statusOptions: { value: BusinessStatusFilter; label: string }[] = [
    { value: 'ALL', label: translate('businesses.filterAll') },
    { value: 'ACTIVE', label: translate('businesses.filterActive') },
    { value: 'INACTIVE', label: translate('businesses.filterInactive') },
  ];

  const pageData = businessesQuery.data;
  // The edit dialog reads the live row, not the row captured on click, so after a version
  // conflict refetch it holds the current `version` and the next save can succeed.
  const editingBusiness =
    pageData?.content.find((businessRow) => businessRow.id === editingBusinessId) ?? null;

  return (
    <div className="space-y-6">
      <PageHeader
        title={translate('businesses.title')}
        subtitle={translate('businesses.subtitle')}
        actions={
          canWrite ? (
            <Button type="button" onClick={() => setCreateOpen(true)}>
              <Plus className="h-4 w-4" aria-hidden="true" />
              <span>{translate('businesses.addButton')}</span>
            </Button>
          ) : null
        }
      />

      {actionError ? <ProblemAlert error={actionError} /> : null}

      <DataTable
        columns={columns}
        data={pageData?.content ?? []}
        getRowId={(row) => row.id}
        isLoading={businessesQuery.isLoading}
        error={businessesQuery.error}
        onRetry={() => void businessesQuery.refetch()}
        searchPlaceholder={translate('businesses.searchPlaceholder')}
        searchValue={searchText}
        onSearchChange={handleSearchChange}
        manualSorting
        manualPagination
        pageCount={pageData?.totalPages ?? 1}
        totalCount={pageData?.totalElements ?? 0}
        sorting={sorting}
        onSortingChange={setSorting}
        pagination={pagination}
        onPaginationChange={setPagination}
        emptyIcon={Building2}
        emptyTitle={translate('businesses.emptyTitle')}
        emptyDescription={translate('businesses.emptyDescription')}
        ariaLabel={translate('businesses.title')}
        toolbarContent={
          <div
            role="group"
            aria-label={translate('businesses.statusFilterLabel')}
            className="flex flex-wrap gap-1.5"
          >
            {statusOptions.map((option) => {
              const isSelected = statusFilter === option.value;
              return (
                <button
                  key={option.value}
                  type="button"
                  aria-pressed={isSelected}
                  onClick={() => {
                    setStatusFilter(option.value);
                    setPagination((previous) => ({ ...previous, pageIndex: 0 }));
                  }}
                  className={cn(
                    'rounded-full border px-3 py-1 text-xs font-medium transition-colors cursor-pointer focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring',
                    isSelected
                      ? 'border-primary bg-primary-subtle text-primary-subtle-foreground'
                      : 'border-border bg-surface text-muted-foreground hover:bg-surface-subtle hover:text-foreground',
                  )}
                >
                  {option.label}
                </button>
              );
            })}
          </div>
        }
      />

      <BusinessFormDialog open={createOpen} onOpenChange={setCreateOpen} />

      <BusinessFormDialog
        open={Boolean(editingBusiness)}
        onOpenChange={(nextOpen) => {
          if (!nextOpen) {
            setEditingBusinessId(null);
          }
        }}
        existingBusiness={editingBusiness}
      />

      <ConfirmDialog
        open={Boolean(businessToDeactivate)}
        onOpenChange={(nextOpen) => {
          if (!nextOpen) {
            setBusinessToDeactivate(null);
          }
        }}
        title={translate('businesses.deactivateConfirmTitle', {
          name: businessToDeactivate?.name ?? '',
        })}
        description={translate('businesses.deactivateConfirmDescription')}
        confirmLabel={translate('businesses.deactivateConfirmButton')}
        isPending={deactivate.isPending}
        onConfirm={handleConfirmDeactivate}
      />

      <ConfirmDialog
        open={Boolean(businessToDelete)}
        onOpenChange={(nextOpen) => {
          if (!nextOpen) {
            setBusinessToDelete(null);
          }
        }}
        title={translate('businesses.deleteConfirmTitle', {
          name: businessToDelete?.name ?? '',
        })}
        description={translate('businesses.deleteConfirmDescription')}
        confirmLabel={translate('businesses.deleteConfirmButton')}
        variant="destructive"
        isPending={remove.isPending}
        onConfirm={handleConfirmDelete}
      />
    </div>
  );
}
