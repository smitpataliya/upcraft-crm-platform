import { z } from 'zod';
import { apiClient, unwrapJsonResponse, unwrapVoidResponse } from '@/lib/api/client';
import type { components } from '@/lib/api/schema.generated';

/**
 * Generated DTO type for a role in the list (the OpenAPI snapshot is the source of truth).
 */
export type RoleSummaryResponseDTO = components['schemas']['RoleSummaryResponseDTO'];
export type RoleDetailResponseDTO = components['schemas']['RoleDetailResponseDTO'];
export type PageAccessResponseDTO = components['schemas']['PageAccessResponseDTO'];
export type CreateRoleRequestDTO = components['schemas']['CreateRoleRequestDTO'];
export type UpdateRoleRequestDTO = components['schemas']['UpdateRoleRequestDTO'];
export type UpdateRoleAccessRequestDTO = components['schemas']['UpdateRoleAccessRequestDTO'];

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

const roleDetailSchema = roleSummarySchema.extend({
  pages: z.array(z.object({ pageCode: z.string(), read: z.boolean(), write: z.boolean() })),
});

/**
 * Gets one role with its page-access matrix (GET /api/v1/roles/{id}).
 */
export async function fetchRoleDetail(roleId: string): Promise<RoleDetailResponseDTO> {
  const result = await apiClient.GET('/api/v1/roles/{roleId}', { params: { path: { roleId } } });
  return roleDetailSchema.parse(unwrapJsonResponse(result));
}

/**
 * Creates a role with an empty matrix (POST /api/v1/roles, answers 201).
 */
export async function createRole(request: CreateRoleRequestDTO): Promise<RoleDetailResponseDTO> {
  const result = await apiClient.POST('/api/v1/roles', { body: request });
  return roleDetailSchema.parse(unwrapJsonResponse(result));
}

/**
 * Clones a role and its matrix under a new name (POST /api/v1/roles/{id}/clone, answers 201).
 */
export async function cloneRole(
  sourceRoleId: string,
  request: CreateRoleRequestDTO,
): Promise<RoleDetailResponseDTO> {
  const result = await apiClient.POST('/api/v1/roles/{roleId}/clone', {
    params: { path: { roleId: sourceRoleId } },
    body: request,
  });
  return roleDetailSchema.parse(unwrapJsonResponse(result));
}

/**
 * Renames a role or changes its description (PATCH /api/v1/roles/{id}); `version` is required.
 */
export async function updateRole(
  roleId: string,
  request: UpdateRoleRequestDTO,
): Promise<RoleDetailResponseDTO> {
  const result = await apiClient.PATCH('/api/v1/roles/{roleId}', {
    params: { path: { roleId } },
    body: request,
  });
  return roleDetailSchema.parse(unwrapJsonResponse(result));
}

/**
 * Replaces the whole page-access matrix of a role (PUT /api/v1/roles/{id}/access); `version` is required.
 */
export async function updateRoleAccess(
  roleId: string,
  request: UpdateRoleAccessRequestDTO,
): Promise<RoleDetailResponseDTO> {
  const result = await apiClient.PUT('/api/v1/roles/{roleId}/access', {
    params: { path: { roleId } },
    body: request,
  });
  return roleDetailSchema.parse(unwrapJsonResponse(result));
}

/**
 * Deletes a role nobody holds (DELETE /api/v1/roles/{id}, answers 204).
 */
export async function deleteRole(roleId: string): Promise<void> {
  const result = await apiClient.DELETE('/api/v1/roles/{roleId}', {
    params: { path: { roleId } },
  });
  unwrapVoidResponse(result);
}
