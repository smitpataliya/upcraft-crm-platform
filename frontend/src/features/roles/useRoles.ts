import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  cloneRole,
  createRole,
  deleteRole,
  fetchRoleDetail,
  fetchRoles,
  updateRole,
  updateRoleAccess,
  type CreateRoleRequestDTO,
  type RoleDetailResponseDTO,
  type RoleSummaryResponseDTO,
  type UpdateRoleAccessRequestDTO,
  type UpdateRoleRequestDTO,
} from '@/features/roles/roles-api';
import { ApiProblemError } from '@/lib/problem';
import { queryKeys } from '@/lib/query-keys';

/**
 * Queries the business's roles (GET /api/v1/roles). Roles change rarely, so a short staleTime is enough.
 */
export function useRolesQuery() {
  return useQuery<RoleSummaryResponseDTO[]>({
    queryKey: queryKeys.roles(),
    queryFn: fetchRoles,
    staleTime: 15_000,
  });
}

/**
 * Queries one role with its matrix (GET /api/v1/roles/{id}).
 */
export function useRoleDetailQuery(roleId: string) {
  return useQuery<RoleDetailResponseDTO>({
    queryKey: queryKeys.roleDetail(roleId),
    queryFn: () => fetchRoleDetail(roleId),
    staleTime: 15_000,
  });
}

/**
 * Role write actions. After any of them the role list reloads; members reload too when a name
 * changes or a role goes away. A version conflict reloads the role and the list so the person
 * sees the latest data.
 */
export function useRoleMutations() {
  const queryClient = useQueryClient();

  async function reload(roleId?: string): Promise<void> {
    const reloads = [
      queryClient.invalidateQueries({ queryKey: queryKeys.roles() }),
      queryClient.invalidateQueries({ queryKey: queryKeys.members() }),
    ];
    if (roleId) {
      reloads.push(queryClient.invalidateQueries({ queryKey: queryKeys.roleDetail(roleId) }));
    }
    await Promise.all(reloads);
  }

  async function reloadOnConflict(error: unknown, roleId: string): Promise<void> {
    if (error instanceof ApiProblemError && error.code === 'ROLE_VERSION_CONFLICT') {
      await reload(roleId);
    }
  }

  const create = useMutation({
    mutationFn: (request: CreateRoleRequestDTO) => createRole(request),
    onSuccess: () => reload(),
  });

  const clone = useMutation({
    mutationFn: (input: { sourceRoleId: string; request: CreateRoleRequestDTO }) =>
      cloneRole(input.sourceRoleId, input.request),
    onSuccess: () => reload(),
  });

  const rename = useMutation({
    mutationFn: (input: { roleId: string; request: UpdateRoleRequestDTO }) =>
      updateRole(input.roleId, input.request),
    onSuccess: (_result, input) => reload(input.roleId),
    onError: (error, input) => reloadOnConflict(error, input.roleId),
  });

  const saveAccess = useMutation({
    mutationFn: (input: { roleId: string; request: UpdateRoleAccessRequestDTO }) =>
      updateRoleAccess(input.roleId, input.request),
    onSuccess: (detail, input) => {
      queryClient.setQueryData(queryKeys.roleDetail(input.roleId), detail);
      return reload();
    },
    onError: (error, input) => reloadOnConflict(error, input.roleId),
  });

  const remove = useMutation({
    mutationFn: (roleId: string) => deleteRole(roleId),
    onSuccess: async (_result, roleId) => {
      queryClient.removeQueries({ queryKey: queryKeys.roleDetail(roleId) });
      await reload();
    },
  });

  return { create, clone, rename, saveAccess, remove };
}
