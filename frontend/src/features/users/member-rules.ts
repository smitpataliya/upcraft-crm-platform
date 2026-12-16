import type { MemberResponseDTO } from '@/features/users/users-api';

/**
 * What the screen needs to know besides the member itself.
 */
export interface MemberRuleContext {
  /** Id of the system Admin role, or null while the roles are not loaded. */
  adminRoleId: string | null;
  /** How many members are ACTIVE and hold the Admin role right now. */
  activeAdminCount: number;
}

/**
 * Which actions the row offers. The server is the authority and refuses anything not allowed;
 * this only keeps the screen from offering what it knows will be refused.
 */
export interface MemberActions {
  canChangeRole: boolean;
  canDisable: boolean;
  canEnable: boolean;
  canResend: boolean;
  canRevoke: boolean;
  isLastActiveAdmin: boolean;
}

/**
 * The server returns no name until the person has joined (before that it is only what the inviting
 * Admin typed), so a missing name means "never joined".
 */
export function hasMemberJoined(member: MemberResponseDTO): boolean {
  return member.status === 'ACTIVE' || member.fullName !== null;
}

/**
 * Counts ACTIVE members who hold the Admin role.
 */
export function countActiveAdmins(
  members: readonly MemberResponseDTO[],
  adminRoleId: string | null,
): number {
  if (adminRoleId === null) {
    return 0;
  }
  return members.filter((member) => member.status === 'ACTIVE' && member.roleId === adminRoleId)
    .length;
}

/**
 * Decides the row actions from the member's state (doc 10, section 7.1).
 */
export function getMemberActions(
  member: MemberResponseDTO,
  context: MemberRuleContext,
): MemberActions {
  const isLastActiveAdmin =
    context.adminRoleId !== null &&
    member.status === 'ACTIVE' &&
    member.roleId === context.adminRoleId &&
    context.activeAdminCount <= 1;

  switch (member.status) {
    case 'ACTIVE':
      return {
        canChangeRole: !isLastActiveAdmin,
        canDisable: !isLastActiveAdmin,
        canEnable: false,
        canResend: false,
        canRevoke: false,
        isLastActiveAdmin,
      };
    case 'INVITED':
      return {
        canChangeRole: true,
        canDisable: false,
        canEnable: false,
        canResend: true,
        canRevoke: true,
        isLastActiveAdmin: false,
      };
    case 'DISABLED': {
      const joined = hasMemberJoined(member);
      return {
        canChangeRole: false,
        canDisable: false,
        canEnable: joined,
        canResend: !joined,
        canRevoke: false,
        isLastActiveAdmin: false,
      };
    }
  }
}
