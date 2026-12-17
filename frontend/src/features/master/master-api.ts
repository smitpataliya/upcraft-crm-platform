import { z } from 'zod';
import { apiClient, unwrapJsonResponse, unwrapVoidResponse } from '@/lib/api/client';
import type { components } from '@/lib/api/schema.generated';

/**
 * Generated DTO types for master list definitions and items.
 */
export type MasterTypeResponseDTO = components['schemas']['MasterTypeResponseDTO'];
export type MasterItemResponseDTO = components['schemas']['MasterItemResponseDTO'];
export type CreateMasterItemRequestDTO = components['schemas']['CreateMasterItemRequestDTO'];
export type UpdateMasterItemRequestDTO = components['schemas']['UpdateMasterItemRequestDTO'];
export type ReorderMasterItemsRequestDTO = components['schemas']['ReorderMasterItemsRequestDTO'];

const masterTypeResponseSchema = z.object({
  code: z.string(),
  name: z.string(),
  categoryRequired: z.boolean(),
  categories: z.array(z.string()),
  supportsColor: z.boolean(),
  pageCode: z.string(),
  sortOrder: z.number(),
});

const masterTypeListSchema = z.array(masterTypeResponseSchema);

// Accept any string for category so new server categories render as raw text instead of breaking parse.
const masterItemResponseSchema = z.object({
  id: z.string().uuid(),
  typeCode: z.string(),
  code: z.string(),
  label: z.string(),
  category: z.string().nullable().optional(),
  color: z.string().nullable().optional(),
  sortOrder: z.number(),
  system: z.boolean(),
  active: z.boolean(),
  createdAt: z.string(),
  updatedAt: z.string(),
  version: z.number(),
});

const masterItemListSchema = z.array(masterItemResponseSchema);

/**
 * Fetches all master list type definitions from GET /api/v1/master-types.
 */
export async function fetchMasterTypes(): Promise<MasterTypeResponseDTO[]> {
  const responseResult = await apiClient.GET('/api/v1/master-types');
  return masterTypeListSchema.parse(unwrapJsonResponse(responseResult));
}

/**
 * Fetches items of a single master list from GET /api/v1/masters/{typeCode}/items.
 * Passes optional active filter when specified; omit active to retrieve the full list for reordering.
 */
export async function fetchMasterItems(
  typeCode: string,
  active?: boolean,
): Promise<MasterItemResponseDTO[]> {
  const responseResult = await apiClient.GET('/api/v1/masters/{typeCode}/items', {
    params: {
      path: { typeCode },
      query: active === undefined ? undefined : { active },
    },
  });
  return masterItemListSchema.parse(unwrapJsonResponse(responseResult));
}

/**
 * Creates an item in a master list via POST /api/v1/masters/{typeCode}/items.
 */
export async function createMasterItem(
  typeCode: string,
  payload: CreateMasterItemRequestDTO,
): Promise<MasterItemResponseDTO> {
  const responseResult = await apiClient.POST('/api/v1/masters/{typeCode}/items', {
    params: { path: { typeCode } },
    body: payload,
  });
  return masterItemResponseSchema.parse(unwrapJsonResponse(responseResult));
}

/**
 * Updates a master item via PATCH /api/v1/masters/{typeCode}/items/{itemId} with optimistic locking.
 */
export async function updateMasterItem(
  typeCode: string,
  itemId: string,
  payload: UpdateMasterItemRequestDTO,
): Promise<MasterItemResponseDTO> {
  const responseResult = await apiClient.PATCH('/api/v1/masters/{typeCode}/items/{itemId}', {
    params: { path: { typeCode, itemId } },
    body: payload,
  });
  return masterItemResponseSchema.parse(unwrapJsonResponse(responseResult));
}

/**
 * Deactivates a master item via POST /api/v1/masters/{typeCode}/items/{itemId}/deactivate.
 */
export async function deactivateMasterItem(
  typeCode: string,
  itemId: string,
): Promise<MasterItemResponseDTO> {
  const responseResult = await apiClient.POST(
    '/api/v1/masters/{typeCode}/items/{itemId}/deactivate',
    {
      params: { path: { typeCode, itemId } },
    },
  );
  return masterItemResponseSchema.parse(unwrapJsonResponse(responseResult));
}

/**
 * Reactivates a master item via POST /api/v1/masters/{typeCode}/items/{itemId}/reactivate.
 */
export async function reactivateMasterItem(
  typeCode: string,
  itemId: string,
): Promise<MasterItemResponseDTO> {
  const responseResult = await apiClient.POST(
    '/api/v1/masters/{typeCode}/items/{itemId}/reactivate',
    {
      params: { path: { typeCode, itemId } },
    },
  );
  return masterItemResponseSchema.parse(unwrapJsonResponse(responseResult));
}

/**
 * Reorders every item (active and inactive) of a master list via POST /api/v1/masters/{typeCode}/reorder.
 */
export async function reorderMasterItems(
  typeCode: string,
  payload: ReorderMasterItemsRequestDTO,
): Promise<MasterItemResponseDTO[]> {
  const responseResult = await apiClient.POST('/api/v1/masters/{typeCode}/reorder', {
    params: { path: { typeCode } },
    body: payload,
  });
  return masterItemListSchema.parse(unwrapJsonResponse(responseResult));
}

/**
 * Soft-deletes a non-system master item via DELETE /api/v1/masters/{typeCode}/items/{itemId}.
 */
export async function deleteMasterItem(typeCode: string, itemId: string): Promise<void> {
  const responseResult = await apiClient.DELETE('/api/v1/masters/{typeCode}/items/{itemId}', {
    params: { path: { typeCode, itemId } },
  });
  unwrapVoidResponse(responseResult);
}
