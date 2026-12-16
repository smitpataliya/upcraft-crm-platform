import { apiClient, unwrapJsonResponse, unwrapVoidResponse } from '@/lib/api/client';
import type { components } from '@/lib/api/schema.generated';
import { authSessionResponseSchema } from '@/features/auth/auth-schemas';
import type { AuthSessionDTO } from '@/features/auth/auth-session';

type LoginRequestDTO = components['schemas']['LoginRequestDTO'];
type SelectTenantRequestDTO = components['schemas']['SelectTenantRequestDTO'];
type AcceptInvitationRequestDTO = components['schemas']['AcceptInvitationRequestDTO'];
type AcceptSignedInInvitationRequestDTO =
  components['schemas']['AcceptSignedInInvitationRequestDTO'];

/**
 * Authenticates a user with email and password and validates the returned session DTO.
 */
export async function loginWithCredentials(loginRequest: LoginRequestDTO): Promise<AuthSessionDTO> {
  const result = await apiClient.POST('/api/v1/auth/login', {
    body: loginRequest,
  });
  const sessionData = unwrapJsonResponse(result);
  return authSessionResponseSchema.parse(sessionData);
}

/**
 * Selects or switches the active business tenant for the current session.
 */
export async function selectBusinessTenant(
  selectTenantRequest: SelectTenantRequestDTO,
): Promise<AuthSessionDTO> {
  const result = await apiClient.POST('/api/v1/auth/select-tenant', {
    body: selectTenantRequest,
  });
  const sessionData = unwrapJsonResponse(result);
  return authSessionResponseSchema.parse(sessionData);
}

/**
 * Ends the active session on the backend and revokes the HttpOnly refresh cookie.
 */
export async function logoutCurrentSession(): Promise<void> {
  const result = await apiClient.POST('/api/v1/auth/logout');
  unwrapVoidResponse(result);
}

/**
 * Completes account activation by setting a first password using an invitation token.
 */
export async function acceptNewUserInvitation(
  acceptInvitationRequest: AcceptInvitationRequestDTO,
): Promise<void> {
  const result = await apiClient.POST('/api/v1/auth/accept-invitation', {
    body: acceptInvitationRequest,
  });
  unwrapVoidResponse(result);
}

/**
 * Accepts an invitation into an additional business for an already signed-in user.
 */
export async function acceptSignedInUserInvitation(
  acceptSignedInInvitationRequest: AcceptSignedInInvitationRequestDTO,
): Promise<void> {
  const result = await apiClient.POST('/api/v1/auth/accept-invitation/signed-in', {
    body: acceptSignedInInvitationRequest,
  });
  unwrapVoidResponse(result);
}
