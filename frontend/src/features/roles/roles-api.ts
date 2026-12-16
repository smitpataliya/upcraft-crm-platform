import { z } from 'zod';
import { apiClient, unwrapJsonResponse } from '@/lib/api/client';
import type { components } from '@/lib/api/schema.generated';

/**
 * Generated DTO type for a role in the list (the OpenAPI snapshot is the source of truth).
 */
export type RoleSummaryResponseDTO = components['schemas']['RoleSummaryResponseDTO'];

const roleSummarySchema = z.object({
  id: z.string().uuid(),
  name: z.string(),
  description: z.string().nullable(),
  system: z.boolean(),
  memberCount: z.number(),
  version: z.number(),
});

/**
 * Lists the business's roles (GET /api/v1/roles).
 */
export async function fetchRoles(): Promise<RoleSummaryResponseDTO[]> {
  const result = await apiClient.GET('/api/v1/roles');
  return z.array(roleSummarySchema).parse(unwrapJsonResponse(result));
}
