import { describe, expect, it } from 'vitest';
import {
  countActiveAdmins,
  getMemberActions,
  hasMemberJoined,
} from '@/features/users/member-rules';
import type { MemberResponseDTO } from '@/features/users/users-api';

const ADMIN_ROLE = 'admin-role';
const USER_ROLE = 'user-role';

function member(overrides: Partial<MemberResponseDTO>): MemberResponseDTO {
  return {
    id: 'm-1',
    email: 'someone@acme.test',
    fullName: 'Someone',
    roleId: USER_ROLE,
    roleName: 'User',
    status: 'ACTIVE',
    invitationExpiresAt: null,
    lastLoginAt: null,
    version: 1,
    ...overrides,
  };
}

const twoAdmins = { adminRoleId: ADMIN_ROLE, activeAdminCount: 2 };
const oneAdmin = { adminRoleId: ADMIN_ROLE, activeAdminCount: 1 };

describe('getMemberActions (doc 10, section 7.1)', () => {
  it('lets an active member change role and be disabled, nothing else', () => {
    expect(getMemberActions(member({}), twoAdmins)).toEqual({
      canChangeRole: true,
      canDisable: true,
      canEnable: false,
      canResend: false,
      canRevoke: false,
      isLastActiveAdmin: false,
    });
  });

  it('locks the only active Admin: no role change, no disable', () => {
    const actions = getMemberActions(member({ roleId: ADMIN_ROLE }), oneAdmin);

    expect(actions.isLastActiveAdmin).toBe(true);
    expect(actions.canChangeRole).toBe(false);
    expect(actions.canDisable).toBe(false);
  });

  it('does not lock an Admin while another active Admin exists', () => {
    const actions = getMemberActions(member({ roleId: ADMIN_ROLE }), twoAdmins);

    expect(actions.isLastActiveAdmin).toBe(false);
    expect(actions.canDisable).toBe(true);
  });

  it('offers resend and revoke, and a role change, to an invited member', () => {
    const actions = getMemberActions(
      member({ status: 'INVITED', fullName: null, invitationExpiresAt: '2026-12-19T00:00:00Z' }),
      twoAdmins,
    );

    expect(actions).toMatchObject({
      canResend: true,
      canRevoke: true,
      canChangeRole: true,
      canDisable: false,
      canEnable: false,
    });
  });

  it('offers only enable to a disabled member who had joined', () => {
    const actions = getMemberActions(member({ status: 'DISABLED' }), twoAdmins);

    expect(actions).toMatchObject({ canEnable: true, canResend: false, canChangeRole: false });
  });

  it('offers only resend to a disabled member who never joined (revoked invitation)', () => {
    const actions = getMemberActions(member({ status: 'DISABLED', fullName: null }), twoAdmins);

    expect(actions).toMatchObject({ canResend: true, canEnable: false });
  });

  it('does not guess a last-Admin lock while the roles are not loaded; the server still refuses', () => {
    const actions = getMemberActions(member({ roleId: ADMIN_ROLE }), {
      adminRoleId: null,
      activeAdminCount: 0,
    });

    expect(actions.isLastActiveAdmin).toBe(false);
  });
});

describe('hasMemberJoined and countActiveAdmins', () => {
  it('treats a missing name as "never joined" unless the member is active', () => {
    expect(hasMemberJoined(member({ status: 'INVITED', fullName: null }))).toBe(false);
    expect(hasMemberJoined(member({ status: 'DISABLED', fullName: 'Ravi' }))).toBe(true);
    expect(hasMemberJoined(member({ status: 'ACTIVE', fullName: null }))).toBe(true);
  });

  it('counts only ACTIVE members holding the Admin role', () => {
    const members = [
      member({ id: '1', roleId: ADMIN_ROLE }),
      member({ id: '2', roleId: ADMIN_ROLE, status: 'DISABLED' }),
      member({ id: '3', roleId: ADMIN_ROLE, status: 'INVITED', fullName: null }),
      member({ id: '4', roleId: USER_ROLE }),
    ];

    expect(countActiveAdmins(members, ADMIN_ROLE)).toBe(1);
    expect(countActiveAdmins(members, null)).toBe(0);
  });
});
