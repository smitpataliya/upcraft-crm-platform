import { z } from 'zod';
import { apiClient, unwrapJsonResponse } from '@/lib/api/client';
import type { components } from '@/lib/api/schema.generated';

/**
 * Generated DTO types for current user, access matrix, and page registry.
 */
export type MeResponseDTO = components['schemas']['MeResponseDTO'];
export type MyAccessResponseDTO = components['schemas']['MyAccessResponseDTO'];
export type AccessPageResponseDTO = components['schemas']['AccessPageResponseDTO'];

const meResponseSchema = z.object({
  userId: z.string().uuid(),
  email: z.string(),
  fullName: z.string(),
  tenant: z
    .object({
      id: z.string().uuid(),
      name: z.string(),
    })
    .nullable()
    .optional(),
});

const myAccessResponseSchema = z.object({
  role: z.object({
    id: z.string().uuid(),
    name: z.string(),
    system: z.boolean(),
  }),
  pages: z.record(
    z.string(),
    z.object({
      read: z.boolean(),
      write: z.boolean(),
    }),
  ),
});

const accessPageSchema = z.object({
  code: z.string(),
  group: z.string(),
  name: z.string(),
  description: z.string(),
  adminOnly: z.boolean(),
});

const accessPageListSchema = z.array(accessPageSchema);

/**
 * Fetches the authenticated user's profile and active tenant summary from GET /api/v1/me.
 */
export async function fetchCurrentUser(): Promise<MeResponseDTO> {
  const result = await apiClient.GET('/api/v1/me');
  return meResponseSchema.parse(unwrapJsonResponse(result));
}

/**
 * Fetches the authenticated user's effective per-page permissions from GET /api/v1/me/access.
 */
export async function fetchMyAccess(): Promise<MyAccessResponseDTO> {
  const result = await apiClient.GET('/api/v1/me/access');
  return myAccessResponseSchema.parse(unwrapJsonResponse(result));
}

/**
 * Fetches the global 27-page registry from GET /api/v1/pages.
 */
export async function fetchAccessPages(): Promise<AccessPageResponseDTO[]> {
  const result = await apiClient.GET('/api/v1/pages');
  return accessPageListSchema.parse(unwrapJsonResponse(result));
}
