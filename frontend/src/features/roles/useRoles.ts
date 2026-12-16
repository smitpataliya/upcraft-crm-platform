import { useQuery } from '@tanstack/react-query';
import { fetchRoles, type RoleSummaryResponseDTO } from '@/features/roles/roles-api';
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
