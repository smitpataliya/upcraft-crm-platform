import { z } from 'zod';
import { apiClient, unwrapJsonResponse, unwrapVoidResponse } from '@/lib/api/client';
import type { components } from '@/lib/api/schema.generated';

/**
 * Generated DTO types for members (the OpenAPI snapshot is the source of truth).
 */
export type MemberResponseDTO = components['schemas']['MemberResponseDTO'];
export type MemberInvitationResponseDTO = components['schemas']['MemberInvitationResponseDTO'];
export type InviteMemberRequestDTO = components['schemas']['InviteMemberRequestDTO'];
export type UpdateMemberRequestDTO = components['schemas']['UpdateMemberRequestDTO'];

const memberSchema = z.object({
  id: z.string().uuid(),
  email: z.string(),
  fullName: z.string().nullable(),
  roleId: z.string().uuid(),
  roleName: z.string(),
  status: z.enum(['INVITED', 'ACTIVE', 'DISABLED']),
  invitationExpiresAt: z.string().nullable(),
  lastLoginAt: z.string().nullable(),
  version: z.number(),
});

const memberListSchema = z.array(memberSchema);

const invitationResultSchema = z.object({
  member: memberSchema,
  invitationEmailSent: z.boolean(),
});

/**
 * Lists the business's members (GET /api/v1/members).
 */
export async function fetchMembers(): Promise<MemberResponseDTO[]> {
  const result = await apiClient.GET('/api/v1/members');
  return memberListSchema.parse(unwrapJsonResponse(result));
}

/**
 * Invites a person by email (POST /api/v1/members). The link is emailed, never returned.
 */
export async function inviteMember(
  inviteRequest: InviteMemberRequestDTO,
): Promise<MemberInvitationResponseDTO> {
  const result = await apiClient.POST('/api/v1/members', { body: inviteRequest });
  return invitationResultSchema.parse(unwrapJsonResponse(result));
}

/**
 * Changes a member's role and / or status (PATCH /api/v1/members/{id}); `version` is required.
 */
export async function updateMember(
  membershipId: string,
  updateRequest: UpdateMemberRequestDTO,
): Promise<MemberResponseDTO> {
  const result = await apiClient.PATCH('/api/v1/members/{membershipId}', {
    params: { path: { membershipId } },
    body: updateRequest,
  });
  return memberSchema.parse(unwrapJsonResponse(result));
}

/**
 * Sends a fresh invitation and invalidates older links (POST /api/v1/members/{id}/resend-invite).
 */
export async function resendInvitation(membershipId: string): Promise<MemberInvitationResponseDTO> {
  const result = await apiClient.POST('/api/v1/members/{membershipId}/resend-invite', {
    params: { path: { membershipId } },
  });
  return invitationResultSchema.parse(unwrapJsonResponse(result));
}

/**
 * Cancels a pending invitation (DELETE /api/v1/members/{id}/invitation, answers 204).
 */
export async function revokeInvitation(membershipId: string): Promise<void> {
  const result = await apiClient.DELETE('/api/v1/members/{membershipId}/invitation', {
    params: { path: { membershipId } },
  });
  unwrapVoidResponse(result);
}
