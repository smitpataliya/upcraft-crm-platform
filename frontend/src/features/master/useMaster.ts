import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useAuth } from '@/features/auth/useAuth';
import {
  createMasterItem,
  deactivateMasterItem,
  deleteMasterItem,
  fetchMasterItems,
  fetchMasterTypes,
  reactivateMasterItem,
  reorderMasterItems,
  updateMasterItem,
  type CreateMasterItemRequestDTO,
  type MasterItemResponseDTO,
  type MasterTypeResponseDTO,
  type UpdateMasterItemRequestDTO,
} from '@/features/master/master-api';
import { ApiProblemError } from '@/lib/problem';
import { queryKeys } from '@/lib/query-keys';

const MASTER_TYPES_STALE_TIME_MS = 60_000;
const MASTER_ITEMS_STALE_TIME_MS = 15_000;

/**
 * Input describing a single keyboard/button move of a master item within its visible list.
 */
export interface ReorderMasterItemMoveInput {
  itemId: string;
  direction: 'up' | 'down';
  visibleItems: readonly MasterItemResponseDTO[];
}

/**
 * Computes a reordered list of all item IDs by swapping the moved item with its visible neighbor
 * inside the full unfiltered list so inactive items are never omitted.
 */
function buildSwappedOrderedIds(
  unfilteredItems: readonly MasterItemResponseDTO[],
  itemId: string,
  neighborItemId: string,
): string[] {
  const orderedItemIds = unfilteredItems.map((masterItem) => masterItem.id);
  const currentPosition = orderedItemIds.indexOf(itemId);
  const neighborPosition = orderedItemIds.indexOf(neighborItemId);
  if (currentPosition === -1 || neighborPosition === -1) {
    return orderedItemIds;
  }
  const swappedIds = [...orderedItemIds];
  swappedIds[currentPosition] = neighborItemId;
  swappedIds[neighborPosition] = itemId;
  return swappedIds;
}

/**
 * Queries master list type metadata from GET /api/v1/master-types for the authenticated session.
 */
export function useMasterTypesQuery() {
  const { status, tenant } = useAuth();
  const isReady = status === 'authenticated' && tenant !== null;

  return useQuery<MasterTypeResponseDTO[]>({
    queryKey: queryKeys.masterTypes(),
    queryFn: fetchMasterTypes,
    enabled: isReady,
    staleTime: MASTER_TYPES_STALE_TIME_MS,
  });
}

/**
 * Queries items of one master list scoped to the active tenant (GET /api/v1/masters/{typeCode}/items).
 */
export function useMasterItemsQuery(typeCode: string, active?: boolean, enabled = true) {
  const { status, tenant } = useAuth();
  const tenantId = tenant?.id ?? '';
  const isReady = status === 'authenticated' && tenant !== null && Boolean(typeCode) && enabled;

  return useQuery<MasterItemResponseDTO[]>({
    queryKey: queryKeys.masterItems(tenantId, typeCode, active),
    queryFn: () => fetchMasterItems(typeCode, active),
    enabled: isReady,
    staleTime: MASTER_ITEMS_STALE_TIME_MS,
  });
}

/**
 * Mutations for creating, updating, activating/deactivating, reordering, and deleting master items.
 * Invalidates all cached item views for the type after every change and reloads on version conflict.
 */
export function useMasterMutations(typeCode: string) {
  const queryClient = useQueryClient();
  const { tenant } = useAuth();
  const tenantId = tenant?.id ?? '';

  /**
   * Invalidates active and unfiltered cached item queries for the current tenant and master type.
   */
  async function invalidateMasterList(): Promise<void> {
    if (!tenantId || !typeCode) {
      return;
    }
    await queryClient.invalidateQueries({
      queryKey: queryKeys.masterItemsTypeScope(tenantId, typeCode),
    });
  }

  const create = useMutation({
    mutationFn: (payload: CreateMasterItemRequestDTO) => createMasterItem(typeCode, payload),
    onSuccess: invalidateMasterList,
  });

  const update = useMutation({
    mutationFn: (input: { itemId: string; payload: UpdateMasterItemRequestDTO }) =>
      updateMasterItem(typeCode, input.itemId, input.payload),
    onSuccess: invalidateMasterList,
    onError: async (error) => {
      if (error instanceof ApiProblemError && error.code === 'MASTER_ITEM_VERSION_CONFLICT') {
        await invalidateMasterList();
      }
    },
  });

  const deactivate = useMutation({
    mutationFn: (itemId: string) => deactivateMasterItem(typeCode, itemId),
    onSuccess: invalidateMasterList,
  });

  const reactivate = useMutation({
    mutationFn: (itemId: string) => reactivateMasterItem(typeCode, itemId),
    onSuccess: invalidateMasterList,
  });

  const reorder = useMutation({
    mutationFn: async (moveInput: ReorderMasterItemMoveInput): Promise<MasterItemResponseDTO[]> => {
      const visibleIndex = moveInput.visibleItems.findIndex(
        (visibleItem) => visibleItem.id === moveInput.itemId,
      );
      const targetVisibleIndex = moveInput.direction === 'up' ? visibleIndex - 1 : visibleIndex + 1;
      const neighborItem = moveInput.visibleItems[targetVisibleIndex];
      if (visibleIndex === -1 || !neighborItem) {
        return [];
      }

      const unfilteredItems = await queryClient.fetchQuery({
        queryKey: queryKeys.masterItems(tenantId, typeCode, undefined),
        queryFn: () => fetchMasterItems(typeCode),
        staleTime: 0,
      });

      const orderedItemIds = buildSwappedOrderedIds(
        unfilteredItems,
        moveInput.itemId,
        neighborItem.id,
      );
      return reorderMasterItems(typeCode, { orderedItemIds });
    },
    onSuccess: invalidateMasterList,
  });

  const remove = useMutation({
    mutationFn: (itemId: string) => deleteMasterItem(typeCode, itemId),
    onSuccess: invalidateMasterList,
  });

  return { create, update, deactivate, reactivate, reorder, remove };
}
