import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { beforeEach, describe, expect, it } from 'vitest';
import type { MemberResponseDTO } from '@/features/users/users-api';
import {
  ADMIN_ROLE_ID,
  MANAGER_ROLE_ID,
  SAMPLE_ACCESS_ADMIN,
  SAMPLE_MEMBERS,
  SAMPLE_ROLES,
  SAMPLE_SESSION_SINGLE_TENANT,
  USER_ROLE_ID,
} from '@/mocks/fixtures';
import { problemResponse } from '@/mocks/handlers';
import { mockServer } from '@/mocks/server';
import { renderAppAtUrl } from '@/test/render-app';

const ADMIN_ID = '66666666-6666-4666-8666-666666666661';
const INVITED_ID = '66666666-6666-4666-8666-666666666662';
const DISABLED_JOINED_ID = '66666666-6666-4666-8666-666666666663';
const SECOND_ADMIN_ID = '66666666-6666-4666-8666-666666666664';

const DISABLED_JOINED: MemberResponseDTO = {
  id: DISABLED_JOINED_ID,
  email: 'former@acme.test',
  fullName: 'Former Member',
  roleId: USER_ROLE_ID,
  roleName: 'User',
  status: 'DISABLED',
  invitationExpiresAt: null,
  lastLoginAt: '2026-12-01T10:00:00Z',
  version: 3,
};

interface RecordedRequest {
  method: string;
  url: string;
  body: unknown;
}

let members: MemberResponseDTO[];
let requests: RecordedRequest[];

function signIn(pages?: Record<string, { read: boolean; write: boolean }>) {
  mockServer.use(
    http.post('/api/v1/auth/refresh', () => HttpResponse.json(SAMPLE_SESSION_SINGLE_TENANT)),
    http.get('/api/v1/me/access', () =>
      HttpResponse.json(
        pages
          ? { ...SAMPLE_ACCESS_ADMIN, pages: { ...SAMPLE_ACCESS_ADMIN.pages, ...pages } }
          : SAMPLE_ACCESS_ADMIN,
      ),
    ),
  );
}

function useStatefulMembers() {
  mockServer.use(
    http.get('/api/v1/members', () => HttpResponse.json(members)),
    http.get('/api/v1/roles', () => HttpResponse.json(SAMPLE_ROLES)),
    http.post('/api/v1/members', async ({ request }) => {
      const body = (await request.json()) as {
        email: string;
        fullName: string;
        roleId: string;
      };
      requests.push({ method: 'POST', url: new URL(request.url).pathname, body });
      const created: MemberResponseDTO = {
        id: '66666666-6666-4666-8666-666666666699',
        email: body.email,
        fullName: null,
        roleId: body.roleId,
        roleName: SAMPLE_ROLES.find((role) => role.id === body.roleId)?.name ?? 'User',
        status: 'INVITED',
        invitationExpiresAt: '2026-12-20T04:00:00Z',
        lastLoginAt: null,
        version: 0,
      };
      members = [...members, created];
      return HttpResponse.json({ member: created, invitationEmailSent: true }, { status: 201 });
    }),
    http.patch('/api/v1/members/:id', async ({ request, params }) => {
      const body = (await request.json()) as {
        roleId?: string;
        status?: MemberResponseDTO['status'];
        version: number;
      };
      requests.push({ method: 'PATCH', url: new URL(request.url).pathname, body });
      const index = members.findIndex((member) => member.id === params.id);
      const current = members[index]!;
      const updated: MemberResponseDTO = {
        ...current,
        roleId: body.roleId ?? current.roleId,
        roleName: body.roleId
          ? (SAMPLE_ROLES.find((role) => role.id === body.roleId)?.name ?? current.roleName)
          : current.roleName,
        status: body.status ?? current.status,
        version: current.version + 1,
      };
      members = members.map((member, position) => (position === index ? updated : member));
      return HttpResponse.json(updated);
    }),
    http.post('/api/v1/members/:id/resend-invite', ({ request }) => {
      requests.push({ method: 'POST', url: new URL(request.url).pathname, body: null });
      return HttpResponse.json({ member: members[1], invitationEmailSent: true });
    }),
    http.delete('/api/v1/members/:id/invitation', ({ request, params }) => {
      requests.push({ method: 'DELETE', url: new URL(request.url).pathname, body: null });
      // The real backend keeps the row: a revoked invitation turns the member DISABLED
      // (ADR-0013, U-10). Found by the first run against the real backend, 16-12-2026.
      members = members.map((member) =>
        member.id === params.id ? { ...member, status: 'DISABLED' as const } : member,
      );
      return new HttpResponse(null, { status: 204 });
    }),
  );
}

function rowFor(email: string): HTMLElement {
  const row = screen.getByText(email).closest('tr');
  if (row === null) {
    throw new Error(`No table row for ${email}`);
  }
  return row;
}

beforeEach(() => {
  members = [...SAMPLE_MEMBERS, DISABLED_JOINED];
  requests = [];
});

describe('Users screen (F-11)', () => {
  it('lists members with name, role, status, last sign-in and invitation expiry, and never a link', async () => {
    signIn();
    useStatefulMembers();
    renderAppAtUrl('/users');

    expect(await screen.findByText('admin@acme.test')).toBeInTheDocument();
    for (const header of ['Email', 'Name', 'Role', 'Status', 'Last sign-in', 'Invitation expiry']) {
      expect(screen.getByRole('columnheader', { name: header })).toBeInTheDocument();
    }
    expect(within(rowFor('admin@acme.test')).getByText('Priya Nair')).toBeInTheDocument();
    expect(within(rowFor('newcomer@acme.test')).getByText('Waiting to join')).toBeInTheDocument();
    expect(within(rowFor('newcomer@acme.test')).getByText('Never')).toBeInTheDocument();
    expect(document.body.textContent).not.toMatch(/token=|invitation link/i);
  });

  it('filters by status and by search text', async () => {
    signIn();
    useStatefulMembers();
    const user = userEvent.setup();
    renderAppAtUrl('/users');
    await screen.findByText('admin@acme.test');

    await user.click(screen.getByRole('button', { name: 'Invited' }));
    expect(screen.getByText('newcomer@acme.test')).toBeInTheDocument();
    expect(screen.queryByText('admin@acme.test')).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Invited' })).toHaveAttribute('aria-pressed', 'true');

    await user.click(screen.getByRole('button', { name: 'All' }));
    await user.type(screen.getByRole('searchbox'), 'former');
    expect(screen.getByText('former@acme.test')).toBeInTheDocument();
    expect(screen.queryByText('admin@acme.test')).not.toBeInTheDocument();
  });

  it('invites a person, sends name, email and role, shows success and refreshes the list', async () => {
    signIn();
    useStatefulMembers();
    const user = userEvent.setup();
    renderAppAtUrl('/users');
    await screen.findByText('admin@acme.test');

    await user.click(screen.getByRole('button', { name: 'Invite member' }));
    const dialog = await screen.findByRole('dialog');
    await user.type(within(dialog).getByLabelText(/Email address/), 'new.person@acme.test');
    await user.type(within(dialog).getByLabelText(/Full name/), 'New Person');
    await user.selectOptions(within(dialog).getByLabelText(/Role/), MANAGER_ROLE_ID);
    await user.click(within(dialog).getByRole('button', { name: 'Send invitation' }));

    expect(await screen.findByText('Invitation sent to new.person@acme.test.')).toBeInTheDocument();
    expect(requests).toEqual([
      {
        method: 'POST',
        url: '/api/v1/members',
        body: { email: 'new.person@acme.test', fullName: 'New Person', roleId: MANAGER_ROLE_ID },
      },
    ]);
    expect(await screen.findByText('new.person@acme.test')).toBeInTheDocument();
    expect(screen.queryByText(/email could not be sent/)).not.toBeInTheDocument();
  });

  it('validates the invite form before calling the server', async () => {
    signIn();
    useStatefulMembers();
    const user = userEvent.setup();
    renderAppAtUrl('/users');
    await screen.findByText('admin@acme.test');

    await user.click(screen.getByRole('button', { name: 'Invite member' }));
    const dialog = await screen.findByRole('dialog');
    await user.type(within(dialog).getByLabelText(/Email address/), 'not-an-email');
    await user.click(within(dialog).getByRole('button', { name: 'Send invitation' }));

    expect(await within(dialog).findByText('Enter a valid email address.')).toBeInTheDocument();
    expect(within(dialog).getByText("Enter the person's full name.")).toBeInTheDocument();
    expect(within(dialog).getByText('Choose a role.')).toBeInTheDocument();
    expect(requests).toEqual([]);
  });

  it('says the email was not sent, and keeps saying so until dismissed, when invitationEmailSent is false', async () => {
    signIn();
    useStatefulMembers();
    mockServer.use(
      http.post('/api/v1/members', async ({ request }) => {
        const body = (await request.json()) as { email: string; roleId: string };
        return HttpResponse.json(
          {
            member: { ...SAMPLE_MEMBERS[1], email: body.email, roleId: body.roleId },
            invitationEmailSent: false,
          },
          { status: 201 },
        );
      }),
    );
    const user = userEvent.setup();
    renderAppAtUrl('/users');
    await screen.findByText('admin@acme.test');

    await user.click(screen.getByRole('button', { name: 'Invite member' }));
    const dialog = await screen.findByRole('dialog');
    await user.type(within(dialog).getByLabelText(/Email address/), 'mailless@acme.test');
    await user.type(within(dialog).getByLabelText(/Full name/), 'Mail Less');
    await user.selectOptions(within(dialog).getByLabelText(/Role/), USER_ROLE_ID);
    await user.click(within(dialog).getByRole('button', { name: 'Send invitation' }));

    const notice = await screen.findByText(
      /The invitation was created, but the email could not be sent/,
    );
    expect(notice.closest('[role="status"]')).toHaveTextContent(
      'Invitation for mailless@acme.test was created.',
    );

    const noticeRegion = notice.closest<HTMLElement>('[role="status"]')!;
    await user.click(within(noticeRegion).getByRole('button', { name: 'Dismiss notification' }));
    expect(screen.queryByText(/email could not be sent/)).not.toBeInTheDocument();
  });

  it.each([
    ['MEMBER_ALREADY_EXISTS', 409, 'This email already belongs to a member of this business.'],
    ['MEMBER_LIMIT_REACHED', 409, 'This business has reached its maximum number of members.'],
    [
      'INVITATION_LIMIT_REACHED',
      429,
      'Daily invitation limit reached for this business. Try again later.',
    ],
  ])(
    'shows the %s message in the invite dialog and keeps it open',
    async (code, status, message) => {
      signIn();
      useStatefulMembers();
      mockServer.use(
        http.post('/api/v1/members', () => problemResponse(status, { code, title: 'Refused' })),
      );
      const user = userEvent.setup();
      renderAppAtUrl('/users');
      await screen.findByText('admin@acme.test');

      await user.click(screen.getByRole('button', { name: 'Invite member' }));
      const dialog = await screen.findByRole('dialog');
      await user.type(within(dialog).getByLabelText(/Email address/), 'dup@acme.test');
      await user.type(within(dialog).getByLabelText(/Full name/), 'Dup Licate');
      await user.selectOptions(within(dialog).getByLabelText(/Role/), USER_ROLE_ID);
      await user.click(within(dialog).getByRole('button', { name: 'Send invitation' }));

      expect(await within(dialog).findByText(message)).toBeInTheDocument();
      expect(screen.getByRole('dialog')).toBeInTheDocument();
    },
  );

  it('changes a role with the member version and refreshes', async () => {
    signIn();
    useStatefulMembers();
    const user = userEvent.setup();
    renderAppAtUrl('/users');
    await screen.findByText('newcomer@acme.test');

    await user.selectOptions(
      screen.getByRole('combobox', { name: 'Role for newcomer@acme.test' }),
      MANAGER_ROLE_ID,
    );

    expect(await screen.findByText('Member role updated.')).toBeInTheDocument();
    expect(requests).toEqual([
      {
        method: 'PATCH',
        url: `/api/v1/members/${INVITED_ID}`,
        body: { roleId: MANAGER_ROLE_ID, version: 0 },
      },
    ]);
    await waitFor(() =>
      expect(
        screen.getByRole<HTMLSelectElement>('combobox', { name: 'Role for newcomer@acme.test' })
          .value,
      ).toBe(MANAGER_ROLE_ID),
    );
  });

  it('asks before disabling, then disables, and offers Enable for a member who had joined', async () => {
    members = [...SAMPLE_MEMBERS, { ...DISABLED_JOINED, status: 'ACTIVE' as const }];
    signIn();
    useStatefulMembers();
    const user = userEvent.setup();
    renderAppAtUrl('/users');
    await screen.findByText('former@acme.test');

    await user.click(screen.getByRole('button', { name: 'Disable member: former@acme.test' }));
    const confirm = await screen.findByRole('alertdialog');
    expect(within(confirm).getByText('Disable former@acme.test?')).toBeInTheDocument();
    expect(requests).toEqual([]);
    await user.click(within(confirm).getByRole('button', { name: 'Disable member' }));

    expect(await screen.findByText('Member disabled.')).toBeInTheDocument();
    expect(requests[0]).toEqual({
      method: 'PATCH',
      url: `/api/v1/members/${DISABLED_JOINED_ID}`,
      body: { status: 'DISABLED', version: 3 },
    });

    await user.click(
      await screen.findByRole('button', { name: 'Enable member: former@acme.test' }),
    );
    expect(await screen.findByText('Member enabled.')).toBeInTheDocument();
    expect(requests[1]?.body).toEqual({ status: 'ACTIVE', version: 4 });
  });

  it('offers Enable, not Resend, for a disabled member who had joined', async () => {
    signIn();
    useStatefulMembers();
    renderAppAtUrl('/users');
    await screen.findByText('former@acme.test');

    const row = rowFor('former@acme.test');
    expect(within(row).getByRole('button', { name: /Enable member/ })).toBeInTheDocument();
    expect(
      within(row).queryByRole('button', { name: /Resend invitation/ }),
    ).not.toBeInTheDocument();
  });

  it('resends an invitation and shows the wait time when it is too soon', async () => {
    signIn();
    useStatefulMembers();
    const user = userEvent.setup();
    renderAppAtUrl('/users');
    await screen.findByText('newcomer@acme.test');

    await user.click(screen.getByRole('button', { name: 'Resend invitation: newcomer@acme.test' }));
    expect(await screen.findByText('Invitation resent.')).toBeInTheDocument();
    expect(requests[0]).toMatchObject({
      method: 'POST',
      url: `/api/v1/members/${INVITED_ID}/resend-invite`,
    });

    mockServer.use(
      http.post('/api/v1/members/:id/resend-invite', () =>
        problemResponse(
          429,
          { code: 'RESEND_TOO_SOON', title: 'Too soon' },
          { 'Retry-After': '120' },
        ),
      ),
    );
    await user.click(screen.getByRole('button', { name: 'Resend invitation: newcomer@acme.test' }));
    expect(await screen.findByText(/Wait 2 minutes before resending/)).toBeInTheDocument();
  });

  it('asks before revoking an invitation, then shows the member as Disabled with Resend offered and no Enable', async () => {
    signIn();
    useStatefulMembers();
    const user = userEvent.setup();
    renderAppAtUrl('/users');
    await screen.findByText('newcomer@acme.test');

    await user.click(screen.getByRole('button', { name: 'Revoke invitation: newcomer@acme.test' }));
    const confirm = await screen.findByRole('alertdialog');
    expect(requests).toEqual([]);
    await user.click(within(confirm).getByRole('button', { name: 'Revoke invitation' }));

    expect(await screen.findByText('Invitation revoked.')).toBeInTheDocument();
    expect(requests[0]).toMatchObject({
      method: 'DELETE',
      url: `/api/v1/members/${INVITED_ID}/invitation`,
    });
    await waitFor(() => expect(rowFor('newcomer@acme.test')).toHaveTextContent('Disabled'));
    const row = rowFor('newcomer@acme.test');
    expect(
      within(row).getByRole('button', { name: 'Resend invitation: newcomer@acme.test' }),
    ).toBeInTheDocument();
    expect(
      within(row).queryByRole('button', { name: 'Enable member: newcomer@acme.test' }),
    ).not.toBeInTheDocument();
    expect(
      within(row).queryByRole('button', { name: 'Revoke invitation: newcomer@acme.test' }),
    ).not.toBeInTheDocument();
  });

  it('locks the only active Admin, and unlocks it when a second active Admin exists', async () => {
    signIn();
    useStatefulMembers();
    const { queryClient } = renderAppAtUrl('/users');
    await screen.findByText('admin@acme.test');

    const row = rowFor('admin@acme.test');
    expect(within(row).queryByRole('combobox')).not.toBeInTheDocument();
    expect(within(row).queryByRole('button', { name: /Disable member/ })).not.toBeInTheDocument();
    expect(within(row).getByText(/Make someone else an Admin first/)).toBeInTheDocument();

    members = [
      ...members,
      {
        ...SAMPLE_MEMBERS[0]!,
        id: SECOND_ADMIN_ID,
        email: 'second.admin@acme.test',
        fullName: 'Second Admin',
      },
    ];
    await queryClient.invalidateQueries();

    await waitFor(() =>
      expect(
        within(rowFor('admin@acme.test')).getByRole('button', { name: /Disable member/ }),
      ).toBeInTheDocument(),
    );
    expect(
      within(rowFor('admin@acme.test')).getByRole('combobox', { name: /Role for admin@acme.test/ }),
    ).toBeInTheDocument();
    expect(ADMIN_ID).toBeTruthy();
  });

  it('shows the server message when it refuses a last-Admin change and the list is refreshed on a version conflict', async () => {
    signIn();
    useStatefulMembers();
    let listRequests = 0;
    mockServer.use(
      http.get('/api/v1/members', () => {
        listRequests += 1;
        return HttpResponse.json(members);
      }),
      http.patch('/api/v1/members/:id', () =>
        problemResponse(409, { code: 'MEMBER_VERSION_CONFLICT', title: 'Conflict' }),
      ),
    );
    const user = userEvent.setup();
    renderAppAtUrl('/users');
    await screen.findByText('newcomer@acme.test');
    const before = listRequests;

    await user.selectOptions(
      screen.getByRole('combobox', { name: 'Role for newcomer@acme.test' }),
      MANAGER_ROLE_ID,
    );

    expect(
      await screen.findByText(
        'This person was changed by someone else. The list has been refreshed.',
      ),
    ).toBeInTheDocument();
    await waitFor(() => expect(listRequests).toBeGreaterThan(before));
  });

  it.each([
    ['LAST_ADMIN_REQUIRED', 'A business must keep at least one active Admin.'],
    ['INVALID_MEMBER_STATE', "This action is not allowed in the member's current state."],
  ])('shows the %s message when the server refuses a role change', async (code, message) => {
    signIn();
    useStatefulMembers();
    mockServer.use(
      http.patch('/api/v1/members/:id', () => problemResponse(409, { code, title: 'Refused' })),
    );
    const user = userEvent.setup();
    renderAppAtUrl('/users');
    await screen.findByText('newcomer@acme.test');

    await user.selectOptions(
      screen.getByRole('combobox', { name: 'Role for newcomer@acme.test' }),
      MANAGER_ROLE_ID,
    );

    expect(await screen.findByText(message)).toBeInTheDocument();
  });

  it('shows people who joined meanwhile when the Admin comes back to the screen', async () => {
    signIn();
    useStatefulMembers();
    const user = userEvent.setup();
    renderAppAtUrl('/users');
    await screen.findByText('newcomer@acme.test');
    expect(
      within(rowFor('newcomer@acme.test')).getByText('Invited', { selector: 'span' }),
    ).toBeInTheDocument();

    // Someone accepts their invitation in another browser while the Admin is on another screen.
    members = members.map((member) =>
      member.id === INVITED_ID
        ? { ...member, status: 'ACTIVE' as const, fullName: 'New Comer', invitationExpiresAt: null }
        : member,
    );
    const navigation = screen.getByRole('navigation', { name: 'Primary navigation' });
    await user.click(within(navigation).getByRole('link', { name: 'Roles and access' }));
    await screen.findByRole('heading', { name: 'Roles and access' });
    await user.click(within(navigation).getByRole('link', { name: 'Users' }));

    expect(await screen.findByText('New Comer')).toBeInTheDocument();
  });

  it('hides every write control when the role has Read only on Users', async () => {
    signIn({ USERS: { read: true, write: false } });
    useStatefulMembers();
    renderAppAtUrl('/users');
    await screen.findByText('newcomer@acme.test');

    expect(screen.queryByRole('button', { name: 'Invite member' })).not.toBeInTheDocument();
    expect(screen.queryByRole('combobox')).not.toBeInTheDocument();
    expect(screen.queryByRole('columnheader', { name: 'Actions' })).not.toBeInTheDocument();
    expect(
      screen.queryByRole('button', {
        name: /^(Resend|Revoke|Disable|Enable) (member|invitation):/,
      }),
    ).not.toBeInTheDocument();
    expect(screen.getByText('Waiting to join')).toBeInTheDocument();
  });

  it('keeps inviting unavailable and says why when the roles cannot be loaded', async () => {
    signIn();
    useStatefulMembers();
    mockServer.use(
      http.get('/api/v1/roles', () =>
        problemResponse(500, { code: 'INTERNAL_ERROR', title: 'Boom' }),
      ),
    );
    renderAppAtUrl('/users');
    await screen.findByText('admin@acme.test');

    expect(await screen.findByText(/Roles could not be loaded/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Invite member' })).toBeDisabled();
    expect(screen.queryByRole('combobox')).not.toBeInTheDocument();
  });

  it('shows an error with a retry when the member list cannot be loaded', async () => {
    signIn();
    useStatefulMembers();
    let failOnce = true;
    mockServer.use(
      http.get('/api/v1/members', () => {
        if (failOnce) {
          failOnce = false;
          return problemResponse(500, { code: 'INTERNAL_ERROR', title: 'Boom' });
        }
        return HttpResponse.json(members);
      }),
    );
    const user = userEvent.setup();
    renderAppAtUrl('/users');

    await user.click(await screen.findByRole('button', { name: 'Retry' }));
    expect(await screen.findByText('admin@acme.test')).toBeInTheDocument();
    expect(MANAGER_ROLE_ID).toBeTruthy();
    expect(ADMIN_ROLE_ID).toBeTruthy();
  });
});
