import {
  flexRender,
  useTable,
  type OnChangeFn,
  type PaginationState,
  type RowData,
  type SortingState,
  type ColumnVisibilityState,
} from '@tanstack/react-table';
import { ArrowDown, ArrowUp, ArrowUpDown, Columns3, Inbox, Search } from 'lucide-react';
import type { ComponentType, ReactNode } from 'react';
import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { dataTableFeatures, type DataTableColumnDef } from '@/components/kit/data-table-utils';
import { EmptyState } from '@/components/kit/EmptyState';
import { ProblemAlert } from '@/components/kit/ProblemAlert';
import { Button } from '@/components/ui/button';
import {
  DropdownMenu,
  DropdownMenuCheckboxItem,
  DropdownMenuContent,
  DropdownMenuLabel,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu';
import { Input } from '@/components/ui/input';
import { Skeleton } from '@/components/ui/skeleton';

const DEFAULT_PAGE_SIZE = 25;
const SKELETON_ROW_COUNT = 5;
const SERVER_SEARCH_DEBOUNCE_MS = 300;

/**
 * Props for the reusable DataTable kit component supporting client-side and server-side modes.
 */
export interface DataTableProps<TData extends RowData> {
  columns: DataTableColumnDef<TData>[];
  data: TData[];
  getRowId?: (row: TData, index: number) => string;
  isLoading?: boolean;
  error?: unknown;
  onRetry?: () => void;
  searchPlaceholder?: string;
  searchValue?: string;
  onSearchChange?: (nextSearch: string) => void;
  enableSearch?: boolean;
  enableColumnVisibility?: boolean;
  toolbarContent?: ReactNode;
  emptyTitle?: string;
  emptyDescription?: string;
  emptyAction?: ReactNode;
  emptyIcon?: ComponentType<{ className?: string; 'aria-hidden'?: boolean }>;
  defaultPageSize?: number;
  manualSorting?: boolean;
  manualPagination?: boolean;
  pageCount?: number;
  totalCount?: number;
  sorting?: SortingState;
  onSortingChange?: OnChangeFn<SortingState>;
  pagination?: PaginationState;
  onPaginationChange?: OnChangeFn<PaginationState>;
  onRowClick?: (row: TData) => void;
  ariaLabel?: string;
}

/**
 * Shared accessible data table built on TanStack Table v9.
 * Handles loading skeletons, error + retry banner, empty state, search, column visibility,
 * sorting, and pagination in client mode now while exposing manual server-mode props.
 */
export function DataTable<TData extends RowData>({
  columns,
  data,
  getRowId,
  isLoading = false,
  error,
  onRetry,
  searchPlaceholder,
  searchValue,
  onSearchChange,
  enableSearch = true,
  enableColumnVisibility = true,
  toolbarContent,
  emptyTitle,
  emptyDescription,
  emptyAction,
  emptyIcon = Inbox,
  defaultPageSize = DEFAULT_PAGE_SIZE,
  manualSorting = false,
  manualPagination = false,
  pageCount,
  totalCount,
  sorting: controlledSorting,
  onSortingChange,
  pagination: controlledPagination,
  onPaginationChange,
  onRowClick,
  ariaLabel,
}: DataTableProps<TData>) {
  const { t: translate } = useTranslation();
  const [internalSorting, setInternalSorting] = useState<SortingState>([]);
  const [internalPagination, setInternalPagination] = useState<PaginationState>({
    pageIndex: 0,
    pageSize: defaultPageSize,
  });
  const [columnVisibility, setColumnVisibility] = useState<ColumnVisibilityState>({});
  const [internalSearch, setInternalSearch] = useState<string>(searchValue ?? '');

  useEffect(() => {
    if (searchValue !== undefined) {
      setInternalSearch(searchValue);
    }
  }, [searchValue]);

  useEffect(() => {
    if (!onSearchChange || internalSearch === (searchValue ?? '')) {
      return;
    }
    const timerHandle = setTimeout(() => {
      onSearchChange(internalSearch);
    }, SERVER_SEARCH_DEBOUNCE_MS);
    return () => clearTimeout(timerHandle);
  }, [internalSearch, searchValue, onSearchChange]);

  const activeSorting = controlledSorting ?? internalSorting;
  const activePagination = controlledPagination ?? internalPagination;

  const table = useTable(
    {
      features: dataTableFeatures,
      data,
      columns,
      getRowId,
      state: {
        sorting: activeSorting,
        pagination: activePagination,
        columnVisibility,
        globalFilter: onSearchChange ? undefined : internalSearch,
      },
      manualSorting,
      manualPagination,
      pageCount: manualPagination ? pageCount : undefined,
      onSortingChange: onSortingChange ?? setInternalSorting,
      onPaginationChange: onPaginationChange ?? setInternalPagination,
      onColumnVisibilityChange: setColumnVisibility,
      onGlobalFilterChange: onSearchChange ? undefined : setInternalSearch,
    },
    (state) => state,
  );

  const rows = table.getRowModel().rows;
  const totalPages = Math.max(1, table.getPageCount());
  const currentPageIndex = table.state.pagination.pageIndex;

  // Client-side paging: when the data shrinks (a filter, a refetch) while the user
  // is on a later page, clamp back to the last page that still exists. Otherwise the
  // table shows an empty state with the pager hidden. Server-side paging owns its
  // own page index, so it is left alone.
  useEffect(() => {
    if (manualPagination) {
      return;
    }
    const lastPageIndex = totalPages - 1;
    if (currentPageIndex > lastPageIndex) {
      table.setPageIndex(lastPageIndex);
    }
  }, [manualPagination, totalPages, currentPageIndex, table]);

  return (
    <div className="space-y-3">
      {(enableSearch || toolbarContent || enableColumnVisibility) && (
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div className="flex flex-1 flex-wrap items-center gap-2">
            {enableSearch ? (
              <div className="relative w-full sm:max-w-xs">
                <Search
                  className="pointer-events-none absolute top-1/2 left-2.5 h-4 w-4 -translate-y-1/2 text-muted-foreground"
                  aria-hidden="true"
                />
                <Input
                  type="search"
                  value={internalSearch}
                  onChange={(event) => {
                    setInternalSearch(event.target.value);
                    if (!manualPagination) {
                      table.setPageIndex(0);
                    }
                  }}
                  placeholder={searchPlaceholder ?? translate('common.search')}
                  aria-label={searchPlaceholder ?? translate('common.search')}
                  className="pl-8"
                />
              </div>
            ) : null}
            {toolbarContent}
          </div>

          {enableColumnVisibility ? (
            <DropdownMenu>
              <DropdownMenuTrigger asChild>
                <Button variant="outline" size="sm">
                  <Columns3 className="h-4 w-4" aria-hidden="true" />
                  <span>{translate('common.columns')}</span>
                </Button>
              </DropdownMenuTrigger>
              <DropdownMenuContent align="end">
                <DropdownMenuLabel>{translate('common.columns')}</DropdownMenuLabel>
                <DropdownMenuSeparator />
                {table
                  .getAllColumns()
                  .filter((column) => column.getCanHide())
                  .map((column) => {
                    const headerLabel =
                      typeof column.columnDef.header === 'string'
                        ? column.columnDef.header
                        : column.id;
                    return (
                      <DropdownMenuCheckboxItem
                        key={column.id}
                        checked={column.getIsVisible()}
                        onCheckedChange={(checked) => column.toggleVisibility(Boolean(checked))}
                      >
                        {headerLabel}
                      </DropdownMenuCheckboxItem>
                    );
                  })}
              </DropdownMenuContent>
            </DropdownMenu>
          ) : null}
        </div>
      )}

      {error ? (
        <div className="space-y-3">
          <ProblemAlert error={error} />
          {onRetry ? (
            <Button variant="outline" size="sm" onClick={onRetry}>
              {translate('common.retry')}
            </Button>
          ) : null}
        </div>
      ) : null}

      {!error && isLoading ? (
        <div
          aria-busy="true"
          aria-label={translate('common.loading')}
          className="overflow-hidden rounded-lg border border-border bg-surface"
        >
          <div className="border-b border-border bg-surface-subtle px-4 py-3">
            <Skeleton className="h-4 w-1/3" />
          </div>
          <div className="divide-y divide-border">
            {Array.from({ length: SKELETON_ROW_COUNT }).map((_, rowIndex) => (
              <div key={rowIndex} className="flex items-center gap-4 px-4 py-3.5">
                <Skeleton className="h-4 flex-1" />
                <Skeleton className="h-4 w-32" />
                <Skeleton className="h-4 w-24" />
                <Skeleton className="h-4 w-20" />
              </div>
            ))}
          </div>
        </div>
      ) : null}

      {!error && !isLoading && rows.length === 0 ? (
        <EmptyState
          icon={emptyIcon}
          title={emptyTitle ?? translate('common.noResults')}
          description={emptyDescription ?? ''}
          action={emptyAction}
        />
      ) : null}

      {!error && !isLoading && rows.length > 0 ? (
        <div className="overflow-x-auto rounded-lg border border-border bg-surface shadow-xs">
          <table aria-label={ariaLabel} className="w-full border-collapse text-left text-sm">
            <thead className="border-b border-border bg-surface-subtle text-xs font-semibold text-muted-foreground">
              {table.getHeaderGroups().map((headerGroup) => (
                <tr key={headerGroup.id}>
                  {headerGroup.headers.map((header) => {
                    const canSort = header.column.getCanSort();
                    const sortDirection = header.column.getIsSorted();
                    const ariaSortValue = !canSort
                      ? undefined
                      : sortDirection === 'asc'
                        ? 'ascending'
                        : sortDirection === 'desc'
                          ? 'descending'
                          : 'none';

                    return (
                      <th
                        key={header.id}
                        scope="col"
                        aria-sort={ariaSortValue}
                        className="px-4 py-3 whitespace-nowrap"
                      >
                        {header.isPlaceholder ? null : canSort ? (
                          <button
                            type="button"
                            onClick={header.column.getToggleSortingHandler()}
                            className="inline-flex items-center gap-1.5 rounded-xs font-semibold text-muted-foreground hover:text-foreground focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring cursor-pointer"
                          >
                            {flexRender(header.column.columnDef.header, header.getContext())}
                            {sortDirection === 'asc' ? (
                              <ArrowUp className="h-3.5 w-3.5" aria-hidden="true" />
                            ) : sortDirection === 'desc' ? (
                              <ArrowDown className="h-3.5 w-3.5" aria-hidden="true" />
                            ) : (
                              <ArrowUpDown className="h-3.5 w-3.5 opacity-50" aria-hidden="true" />
                            )}
                          </button>
                        ) : (
                          flexRender(header.column.columnDef.header, header.getContext())
                        )}
                      </th>
                    );
                  })}
                </tr>
              ))}
            </thead>
            <tbody className="divide-y divide-border">
              {rows.map((row) => (
                <tr
                  key={row.id}
                  onClick={
                    onRowClick
                      ? (event) => {
                          const target = event.target as HTMLElement | null;
                          if (target?.closest('a, button, input, select, textarea')) {
                            return;
                          }
                          onRowClick(row.original);
                        }
                      : undefined
                  }
                  className={
                    onRowClick
                      ? 'cursor-pointer transition-colors hover:bg-surface-subtle/60'
                      : 'transition-colors hover:bg-surface-subtle/60'
                  }
                >
                  {row.getAllCells().map((cell) => {
                    if (!cell.column.getIsVisible()) {
                      return null;
                    }
                    return (
                      <td key={cell.id} className="px-4 py-3 align-middle text-foreground">
                        {flexRender(cell.column.columnDef.cell, cell.getContext())}
                      </td>
                    );
                  })}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : null}

      {!error && !isLoading && rows.length > 0 ? (
        <div className="flex flex-col gap-2 text-xs text-muted-foreground sm:flex-row sm:items-center sm:justify-between">
          <span>
            {translate('common.rowsCount', {
              count: manualPagination
                ? (totalCount ?? data.length)
                : table.getFilteredRowModel().rows.length,
            })}
          </span>
          <div className="flex items-center gap-2">
            <span>
              {translate('common.pageOf', {
                current: currentPageIndex + 1,
                total: totalPages,
              })}
            </span>
            <Button
              variant="outline"
              size="sm"
              disabled={!table.getCanPreviousPage()}
              onClick={() => table.previousPage()}
            >
              {translate('common.previous')}
            </Button>
            <Button
              variant="outline"
              size="sm"
              disabled={!table.getCanNextPage()}
              onClick={() => table.nextPage()}
            >
              {translate('common.next')}
            </Button>
          </div>
        </div>
      ) : null}
    </div>
  );
}
