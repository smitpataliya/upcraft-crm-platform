import { useQuery } from '@tanstack/react-query';
import { useAuth } from '@/features/auth/useAuth';
import { FOLLOW_UP_QUEUE_STALE_TIME_MS } from '@/features/follow-ups/follow-up-constants';
import {
  fetchFollowUpQueue,
  type FollowUpQueueFilters,
  type FollowUpQueuePageResponse,
} from '@/features/follow-ups/follow-ups-api';
import { fetchMembers, type MemberResponseDTO } from '@/features/users/users-api';
import { queryKeys } from '@/lib/query-keys';

/**
 * Queries the tenant-scoped follow-up queue (GET /api/v1/follow-ups) with focus refresh and
 * explicit 15s stale time so scheduled items stay current across tabs.
 */
export function useFollowUpQueueQuery(filters: FollowUpQueueFilters) {
  const { tenant } = useAuth();
  const tenantId = tenant?.id ?? 'none';

  return useQuery<FollowUpQueuePageResponse>({
    queryKey: queryKeys.followUpsQueue(tenantId, filters),
    queryFn: () => fetchFollowUpQueue(filters),
    enabled: Boolean(tenant?.id),
    staleTime: FOLLOW_UP_QUEUE_STALE_TIME_MS,
    refetchOnWindowFocus: true,
  });
}

/**
 * Conditionally loads team members for the assignee selector only when the caller holds USERS read access.
 */
export function useFollowUpAssigneeMembersQuery(canReadUsers: boolean) {
  return useQuery<MemberResponseDTO[]>({
    queryKey: queryKeys.members(),
    queryFn: fetchMembers,
    enabled: canReadUsers,
    staleTime: FOLLOW_UP_QUEUE_STALE_TIME_MS,
  });
}
