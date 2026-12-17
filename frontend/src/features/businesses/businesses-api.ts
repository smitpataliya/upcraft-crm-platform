import { z } from 'zod';
import { apiClient, unwrapJsonResponse, unwrapVoidResponse } from '@/lib/api/client';
import type { components, operations } from '@/lib/api/schema.generated';

/**
 * Generated DTO types for CRM businesses.
 */
export type BusinessResponseDTO = components['schemas']['BusinessResponseDTO'];
export type CreateBusinessRequestDTO = components['schemas']['CreateBusinessRequestDTO'];
export type UpdateBusinessRequestDTO = components['schemas']['UpdateBusinessRequestDTO'];
export type BusinessSummaryResponseDTO = components['schemas']['BusinessSummaryResponseDTO'];
export type PageResponseDTOBusinessResponseDTO =
  components['schemas']['PageResponseDTOBusinessResponseDTO'];
export type ListBusinessesQuery = NonNullable<operations['listBusinesses']['parameters']['query']>;

const businessResponseSchema = z.object({
  id: z.string().uuid(),
  name: z.string(),
  website: z.string().nullable().optional(),
  email: z.string().nullable().optional(),
  phonePrimary: z.string().nullable().optional(),
  phoneSecondary: z.string().nullable().optional(),
  addressLine: z.string().nullable().optional(),
  city: z.string().nullable().optional(),
  state: z.string().nullable().optional(),
  country: z.string().nullable().optional(),
  industry: z.string().nullable().optional(),
  services: z.string().nullable().optional(),
  code: z.string().nullable().optional(),
  externalRef: z.string().nullable().optional(),
  active: z.boolean(),
  createdAt: z.string(),
  updatedAt: z.string(),
  version: z.number(),
});

const businessPageSchema = z.object({
  content: z.array(businessResponseSchema),
  totalElements: z.number(),
  totalPages: z.number(),
  currentPage: z.number(),
  pageSize: z.number(),
});

const businessSummarySchema = z.object({
  contactCount: z.number(),
});

/**
 * Fetches one page of CRM businesses from GET /api/v1/businesses.
 */
export async function fetchBusinesses(
  query: ListBusinessesQuery,
): Promise<PageResponseDTOBusinessResponseDTO> {
  const result = await apiClient.GET('/api/v1/businesses', {
    params: { query },
  });
  return businessPageSchema.parse(unwrapJsonResponse(result));
}

/**
 * Fetches one CRM business by id from GET /api/v1/businesses/{businessId}.
 */
export async function fetchBusiness(businessId: string): Promise<BusinessResponseDTO> {
  const result = await apiClient.GET('/api/v1/businesses/{businessId}', {
    params: { path: { businessId } },
  });
  return businessResponseSchema.parse(unwrapJsonResponse(result));
}

/**
 * Fetches summary counts for one CRM business from GET /api/v1/businesses/{businessId}/summary.
 */
export async function fetchBusinessSummary(
  businessId: string,
): Promise<BusinessSummaryResponseDTO> {
  const result = await apiClient.GET('/api/v1/businesses/{businessId}/summary', {
    params: { path: { businessId } },
  });
  return businessSummarySchema.parse(unwrapJsonResponse(result));
}

/**
 * Creates a CRM business via POST /api/v1/businesses.
 */
export async function createBusiness(
  payload: CreateBusinessRequestDTO,
): Promise<BusinessResponseDTO> {
  const result = await apiClient.POST('/api/v1/businesses', { body: payload });
  return businessResponseSchema.parse(unwrapJsonResponse(result));
}

/**
 * Updates a CRM business via PATCH /api/v1/businesses/{businessId} with optimistic version check.
 */
export async function updateBusiness(
  businessId: string,
  payload: UpdateBusinessRequestDTO,
): Promise<BusinessResponseDTO> {
  const result = await apiClient.PATCH('/api/v1/businesses/{businessId}', {
    params: { path: { businessId } },
    body: payload,
  });
  return businessResponseSchema.parse(unwrapJsonResponse(result));
}

/**
 * Deactivates a CRM business via POST /api/v1/businesses/{businessId}/deactivate.
 */
export async function deactivateBusiness(businessId: string): Promise<BusinessResponseDTO> {
  const result = await apiClient.POST('/api/v1/businesses/{businessId}/deactivate', {
    params: { path: { businessId } },
  });
  return businessResponseSchema.parse(unwrapJsonResponse(result));
}

/**
 * Reactivates a CRM business via POST /api/v1/businesses/{businessId}/activate.
 */
export async function activateBusiness(businessId: string): Promise<BusinessResponseDTO> {
  const result = await apiClient.POST('/api/v1/businesses/{businessId}/activate', {
    params: { path: { businessId } },
  });
  return businessResponseSchema.parse(unwrapJsonResponse(result));
}

/**
 * Soft-deletes a CRM business with zero contacts via DELETE /api/v1/businesses/{businessId}.
 */
export async function deleteBusiness(businessId: string): Promise<void> {
  const result = await apiClient.DELETE('/api/v1/businesses/{businessId}', {
    params: { path: { businessId } },
  });
  unwrapVoidResponse(result);
}
