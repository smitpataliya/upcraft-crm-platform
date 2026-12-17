import {
  ArrowDown,
  ArrowUp,
  CheckCircle2,
  ListChecks,
  PauseCircle,
  Pencil,
  Plus,
  Trash2,
} from 'lucide-react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { ConfirmDialog } from '@/components/kit/ConfirmDialog';
import {
  createDataTableColumnHelper,
  type DataTableColumnDef,
} from '@/components/kit/data-table-utils';
import { DataTable } from '@/components/kit/DataTable';
import { ProblemAlert } from '@/components/kit/ProblemAlert';
import { StatusBadge } from '@/components/kit/StatusBadge';
import { showToast } from '@/components/kit/toast-store';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import type { MasterItemResponseDTO, MasterTypeResponseDTO } from '@/features/master/master-api';
import { MasterColorSwatch } from '@/features/master/MasterColorSwatch';
import { MasterItemFormDialog } from '@/features/master/MasterItemFormDialog';
import { useMasterItemsQuery, useMasterMutations } from '@/features/master/useMaster';
import { cn } from '@/lib/utils';

type MasterActiveFilter = 'ALL' | 'ACTIVE';

const MASTER_TABLE_PAGE_SIZE = 200;
const masterItemColumnHelper = createDataTableColumnHelper<MasterItemResponseDTO>();

/**
 * Props for MasterListSection.
 */
export interface MasterListSectionProps {
  masterType: MasterTypeResponseDTO;
  canWrite: boolean;
}

/**
 * Renders one master list table with active/all filter, keyboard-accessible up/down reordering,
 * write-gated create/edit/deactivate/reactivate/delete actions, and server error announcements.
 */
export function MasterListSection({ masterType, canWrite }: MasterListSectionProps) {
  const { t: translate } = useTranslation();
  const [activeFilter, setActiveFilter] = useState<MasterActiveFilter>('ALL');
  const [createOpen, setCreateOpen] = useState(false);
  const [editingItemId, setEditingItemId] = useState<string | null>(null);
  const [itemToDelete, setItemToDelete] = useState<MasterItemResponseDTO | null>(null);
  const [actionError, setActionError] = useState<unknown>(null);

  const itemsQuery = useMasterItemsQuery(
    masterType.code,
    activeFilter === 'ACTIVE' ? true : undefined,
  );
  const { deactivate, reactivate, reorder, remove } = useMasterMutations(masterType.code);

  const items = itemsQuery.data ?? [];
  const editingItem = items.find((item) => item.id === editingItemId) ?? null;
  const showCategoryColumn =
    masterType.categoryRequired ||
    masterType.categories.length > 0 ||
    items.some((item) => Boolean(item.category));

  /**
   * Moves an item one slot up or down, loading the full unfiltered list so all IDs are sent.
   */
  async function handleMoveItem(itemId: string, direction: 'up' | 'down'): Promise<void> {
    setActionError(null);
    try {
      await reorder.mutateAsync({
        itemId,
        direction,
        visibleItems: items,
      });
      showToast({ title: translate('master.reorderedToast'), variant: 'success' });
    } catch (error) {
      setActionError(error);
    }
  }

  /**
   * Deactivates a master item after clearing prior inline errors.
   */
  async function handleDeactivate(item: MasterItemResponseDTO): Promise<void> {
    setActionError(null);
    try {
      await deactivate.mutateAsync(item.id);
      showToast({ title: translate('master.deactivatedToast'), variant: 'success' });
    } catch (error) {
      setActionError(error);
    }
  }

  /**
   * Reactivates an inactive master item.
   */
  async function handleReactivate(item: MasterItemResponseDTO): Promise<void> {
    setActionError(null);
    try {
      await reactivate.mutateAsync(item.id);
      showToast({ title: translate('master.reactivatedToast'), variant: 'success' });
    } catch (error) {
      setActionError(error);
    }
  }

  /**
   * Soft-deletes a confirmed non-system master item.
   */
  async function handleConfirmDelete(): Promise<void> {
    if (!itemToDelete) {
      return;
    }
    setActionError(null);
    try {
      await remove.mutateAsync(itemToDelete.id);
      showToast({ title: translate('master.deletedToast'), variant: 'success' });
      setItemToDelete(null);
    } catch (error) {
      setActionError(error);
      setItemToDelete(null);
    }
  }

  const columns: DataTableColumnDef<MasterItemResponseDTO>[] = [
    masterItemColumnHelper.accessor('label', {
      enableSorting: false,
      header: translate('master.columns.label'),
      cell: ({ row }) => {
        const masterItem = row.original;
        return (
          <div className="flex flex-wrap items-center gap-2">
            <span className="font-medium text-foreground">{masterItem.label}</span>
            {masterItem.system ? (
              <Badge variant="secondary">{translate('master.defaultBadge')}</Badge>
            ) : null}
          </div>
        );
      },
    }),
    masterItemColumnHelper.accessor('code', {
      enableSorting: false,
      header: translate('master.columns.code'),
      cell: (info) => <code className="font-mono text-xs text-foreground">{info.getValue()}</code>,
    }),
  ];

  if (showCategoryColumn) {
    columns.push(
      masterItemColumnHelper.accessor((row) => row.category ?? '', {
        id: 'category',
        enableSorting: false,
        header: translate('master.columns.category'),
        cell: ({ row }) =>
          row.original.category ? (
            <span>{row.original.category}</span>
          ) : (
            <span className="text-muted-foreground">—</span>
          ),
      }),
    );
  }

  if (masterType.supportsColor) {
    columns.push(
      masterItemColumnHelper.accessor((row) => row.color ?? '', {
        id: 'color',
        enableSorting: false,
        header: translate('master.columns.color'),
        cell: ({ row }) => <MasterColorSwatch color={row.original.color} showHex />,
      }),
    );
  }

  columns.push(
    masterItemColumnHelper.accessor('active', {
      enableSorting: false,
      header: translate('master.columns.status'),
      cell: ({ row }) => (
        <StatusBadge
          tone={row.original.active ? 'success' : 'neutral'}
          label={translate(row.original.active ? 'master.statusActive' : 'master.statusInactive')}
        />
      ),
    }),
  );

  if (canWrite) {
    columns.push(
      masterItemColumnHelper.display({
        id: 'actions',
        header: translate('common.actions'),
        cell: ({ row }) => {
          const masterItem = row.original;
          const isFirst = row.index === 0;
          const isLast = row.index === items.length - 1;
          return (
            <div className="flex flex-wrap items-center gap-1.5">
              <Button
                type="button"
                variant="outline"
                size="sm"
                disabled={isFirst || reorder.isPending}
                aria-label={`${translate('master.moveUpButton')}: ${masterItem.label}`}
                onClick={() => void handleMoveItem(masterItem.id, 'up')}
              >
                <ArrowUp className="h-3.5 w-3.5" aria-hidden="true" />
              </Button>
              <Button
                type="button"
                variant="outline"
                size="sm"
                disabled={isLast || reorder.isPending}
                aria-label={`${translate('master.moveDownButton')}: ${masterItem.label}`}
                onClick={() => void handleMoveItem(masterItem.id, 'down')}
              >
                <ArrowDown className="h-3.5 w-3.5" aria-hidden="true" />
              </Button>
              <Button
                type="button"
                variant="outline"
                size="sm"
                aria-label={`${translate('master.editButton')}: ${masterItem.label}`}
                onClick={() => setEditingItemId(masterItem.id)}
              >
                <Pencil className="h-3.5 w-3.5" aria-hidden="true" />
                <span>{translate('master.editButton')}</span>
              </Button>
              {masterItem.active ? (
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  disabled={deactivate.isPending}
                  aria-label={`${translate('master.deactivateButton')}: ${masterItem.label}`}
                  onClick={() => void handleDeactivate(masterItem)}
                >
                  <PauseCircle className="h-3.5 w-3.5" aria-hidden="true" />
                  <span>{translate('master.deactivateButton')}</span>
                </Button>
              ) : (
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  disabled={reactivate.isPending}
                  aria-label={`${translate('master.reactivateButton')}: ${masterItem.label}`}
                  onClick={() => void handleReactivate(masterItem)}
                >
                  <CheckCircle2 className="h-3.5 w-3.5" aria-hidden="true" />
                  <span>{translate('master.reactivateButton')}</span>
                </Button>
              )}
              {!masterItem.system ? (
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  aria-label={`${translate('master.deleteButton')}: ${masterItem.label}`}
                  onClick={() => setItemToDelete(masterItem)}
                >
                  <Trash2 className="h-3.5 w-3.5" aria-hidden="true" />
                  <span>{translate('master.deleteButton')}</span>
                </Button>
              ) : null}
            </div>
          );
        },
      }),
    );
  }

  const filterOptions: { value: MasterActiveFilter; label: string }[] = [
    { value: 'ALL', label: translate('master.filterAll') },
    { value: 'ACTIVE', label: translate('master.filterActiveOnly') },
  ];

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-base font-semibold text-foreground">{masterType.name}</h2>
          <p className="text-xs text-muted-foreground">{translate('master.reorderHint')}</p>
        </div>
        {canWrite ? (
          <Button type="button" size="sm" onClick={() => setCreateOpen(true)}>
            <Plus className="h-4 w-4" aria-hidden="true" />
            <span>{translate('master.addButton')}</span>
          </Button>
        ) : null}
      </div>

      {actionError ? <ProblemAlert error={actionError} /> : null}

      <DataTable
        columns={columns}
        data={items}
        getRowId={(row) => row.id}
        isLoading={itemsQuery.isLoading}
        error={itemsQuery.error}
        onRetry={() => void itemsQuery.refetch()}
        defaultPageSize={MASTER_TABLE_PAGE_SIZE}
        searchPlaceholder={translate('master.searchPlaceholder')}
        emptyIcon={ListChecks}
        emptyTitle={translate('master.emptyTitle')}
        emptyDescription={translate('master.emptyDescription')}
        ariaLabel={masterType.name}
        toolbarContent={
          <div
            role="group"
            aria-label={translate('master.statusFilterLabel')}
            className="flex flex-wrap gap-1.5"
          >
            {filterOptions.map((option) => {
              const isSelected = activeFilter === option.value;
              return (
                <button
                  key={option.value}
                  type="button"
                  aria-pressed={isSelected}
                  onClick={() => setActiveFilter(option.value)}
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

      <MasterItemFormDialog
        open={createOpen}
        onOpenChange={setCreateOpen}
        masterType={masterType}
      />

      <MasterItemFormDialog
        open={Boolean(editingItem)}
        onOpenChange={(nextOpen) => {
          if (!nextOpen) {
            setEditingItemId(null);
          }
        }}
        masterType={masterType}
        existingItem={editingItem}
      />

      <ConfirmDialog
        open={Boolean(itemToDelete)}
        onOpenChange={(nextOpen) => {
          if (!nextOpen) {
            setItemToDelete(null);
          }
        }}
        title={translate('master.deleteConfirmTitle', { label: itemToDelete?.label ?? '' })}
        description={translate('master.deleteConfirmDescription')}
        confirmLabel={translate('master.deleteConfirmButton')}
        variant="destructive"
        isPending={remove.isPending}
        onConfirm={handleConfirmDelete}
      />
    </div>
  );
}
