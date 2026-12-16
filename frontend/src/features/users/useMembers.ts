import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  fetchMembers,
  inviteMember,
  resendInvitation,
  revokeInvitation,
  updateMember,
  type InviteMemberRequestDTO,
  type MemberResponseDTO,
  type UpdateMemberRequestDTO,
} from '@/features/users/users-api';
import { ApiProblemError } from '@/lib/problem';
import { queryKeys } from '@/lib/query-keys';

/**
 * Queries the business's members (GET /api/v1/members).
 */
export function useMembersQuery() {
  return useQuery<MemberResponseDTO[]>({
    queryKey: queryKeys.members(),
    queryFn: fetchMembers,
    staleTime: 10_000,
    // Who has joined or been disabled changes outside this browser; opening the screen shows the
    // cached list at once and always checks again.
    refetchOnMount: 'always',
  });
}

/**
 * Member write actions. After any of them the member list and the role list (which shows member
 * counts) are reloaded, and a version conflict reloads them too so the person sees what changed.
 */
export function useMemberMutations() {
  const queryClient = useQueryClient();

  async function reload(): Promise<void> {
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: queryKeys.members() }),
      queryClient.invalidateQueries({ queryKey: queryKeys.roles() }),
    ]);
  }

  async function reloadOnConflict(error: unknown): Promise<void> {
    if (error instanceof ApiProblemError && error.code === 'MEMBER_VERSION_CONFLICT') {
      await reload();
    }
  }

  const invite = useMutation({
    mutationFn: (request: InviteMemberRequestDTO) => inviteMember(request),
    onSuccess: reload,
  });

  const update = useMutation({
    mutationFn: (input: { membershipId: string; body: UpdateMemberRequestDTO }) =>
      updateMember(input.membershipId, input.body),
    onSuccess: reload,
    onError: reloadOnConflict,
  });

  const resend = useMutation({
    mutationFn: (membershipId: string) => resendInvitation(membershipId),
    onSuccess: reload,
    onError: reloadOnConflict,
  });

  const revoke = useMutation({
    mutationFn: (membershipId: string) => revokeInvitation(membershipId),
    onSuccess: reload,
    onError: reloadOnConflict,
  });

  return { invite, update, resend, revoke };
}
