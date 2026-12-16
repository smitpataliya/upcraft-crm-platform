import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { beforeEach, describe, expect, it } from 'vitest';
import type { RoleDetailResponseDTO, RoleSummaryResponseDTO } from '@/features/roles/roles-api';
import {
  ADMIN_ROLE_ID,
  MANAGER_ROLE_ID,
  SAMPLE_ACCESS_ADMIN,
  SAMPLE_MANAGER_ROLE_DETAIL,
  SAMPLE_PAGES,
  SAMPLE_ROLES,
  SAMPLE_SESSION_SINGLE_TENANT,
  USER_ROLE_ID,
} from '@/mocks/fixtures';
import { problemResponse } from '@/mocks/handlers';
import { mockServer } from '@/mocks/server';
import { renderAppAtUrl } from '@/test/render-app';

interface RecordedRequest {
  method: string;
  url: string;
  body: unknown;
}

const NEW_ROLE_ID = '77777777-7777-4777-8777-777777777777';

let roles: RoleSummaryResponseDTO[];
let managerDetail: RoleDetailResponseDTO;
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

function detailOf(role: RoleSummaryResponseDTO): RoleDetailResponseDTO {
  if (role.id === MANAGER_ROLE_ID) {
    return {
      ...managerDetail,
      name: role.name,
      description: role.description,
      version: role.version,
    };
  }
  const everything = role.system;
  return {
    ...role,
    pages: SAMPLE_PAGES.map((page) => ({
      pageCode: page.code,
      read: everything,
      write: everything,
    })),
  };
}

function useStatefulRoles() {
  mockServer.use(
    http.get('/api/v1/roles', () => HttpResponse.json(roles)),
    http.get('/api/v1/roles/:id', ({ params }) => {
      const role = roles.find((candidate) => candidate.id === params.id);
      return role
        ? HttpResponse.json(detailOf(role))
        : problemResponse(404, { code: 'RESOURCE_NOT_FOUND', title: 'Not found' });
    }),
    http.post('/api/v1/roles', async ({ request }) => {
      const body = (await request.json()) as { name: string; description?: string };
      requests.push({ method: 'POST', url: new URL(request.url).pathname, body });
      const created: RoleSummaryResponseDTO = {
        id: NEW_ROLE_ID,
        name: body.name,
        description: body.description || null,
        system: false,
        memberCount: 0,
        version: 0,
      };
      roles = [...roles, created];
      return HttpResponse.json(detailOf(created), { status: 201 });
    }),
    http.post('/api/v1/roles/:id/clone', async ({ request }) => {
      const body = (await request.json()) as { name: string; description?: string };
      requests.push({ method: 'POST', url: new URL(request.url).pathname, body });
      const created: RoleSummaryResponseDTO = {
        id: NEW_ROLE_ID,
        name: body.name,
        description: body.description || null,
        system: false,
        memberCount: 0,
        version: 0,
      };
      roles = [...roles, created];
      return HttpResponse.json(detailOf(created), { status: 201 });
    }),
    http.patch('/api/v1/roles/:id', async ({ request, params }) => {
      const body = (await request.json()) as {
        name: string;
        description?: string;
        version: number;
      };
      requests.push({ method: 'PATCH', url: new URL(request.url).pathname, body });
      roles = roles.map((role) =>
        role.id === params.id
          ? {
              ...role,
              name: body.name,
              description: body.description || null,
              version: role.version + 1,
            }
          : role,
      );
      return HttpResponse.json(detailOf(roles.find((role) => role.id === params.id)!));
    }),
    http.put('/api/v1/roles/:id/access', async ({ request, params }) => {
      const body = (await request.json()) as {
        version: number;
        pages: { pageCode: string; read: boolean; write: boolean }[];
      };
      requests.push({ method: 'PUT', url: new URL(request.url).pathname, body });
      managerDetail = { ...managerDetail, pages: body.pages, version: managerDetail.version + 1 };
      roles = roles.map((role) =>
        role.id === params.id ? { ...role, version: managerDetail.version } : role,
      );
      return HttpResponse.json(managerDetail);
    }),
    http.delete('/api/v1/roles/:id', ({ request, params }) => {
      requests.push({ method: 'DELETE', url: new URL(request.url).pathname, body: null });
      roles = roles.filter((role) => role.id !== params.id);
      return new HttpResponse(null, { status: 204 });
    }),
  );
}

function rowFor(name: string): HTMLElement {
  const row = screen.getByRole('link', { name }).closest('tr');
  if (row === null) {
    throw new Error(`No table row for ${name}`);
  }
  return row;
}

beforeEach(() => {
  roles = SAMPLE_ROLES.map((role) => ({ ...role }));
  managerDetail = { ...SAMPLE_MANAGER_ROLE_DETAIL };
  requests = [];
});

describe('Roles and access list (F-12)', () => {
  it('lists roles with member counts, marks the system role, and offers actions only where allowed', async () => {
    signIn();
    useStatefulRoles();
    renderAppAtUrl('/roles');

    expect(await screen.findByRole('link', { name: 'Manager' })).toBeInTheDocument();
    expect(within(rowFor('ADMIN')).getByText('System')).toBeInTheDocument();
    expect(within(rowFor('ADMIN')).getByText('1 member')).toBeInTheDocument();
    expect(within(rowFor('Manager')).getByText('0 members')).toBeInTheDocument();

    const adminRow = rowFor('ADMIN');
    expect(within(adminRow).queryByRole('button', { name: /Rename/ })).not.toBeInTheDocument();
    expect(within(adminRow).queryByRole('button', { name: /Delete role/ })).not.toBeInTheDocument();
    expect(within(adminRow).getByRole('link', { name: /View permissions/ })).toBeInTheDocument();
    expect(within(adminRow).getByRole('button', { name: /Clone role/ })).toBeInTheDocument();
  });

  it('creates a role', async () => {
    signIn();
    useStatefulRoles();
    const user = userEvent.setup();
    renderAppAtUrl('/roles');
    await screen.findByRole('link', { name: 'Manager' });

    await user.click(screen.getByRole('button', { name: 'New role' }));
    const dialog = await screen.findByRole('dialog');
    await user.click(within(dialog).getByRole('button', { name: 'Create role' }));
    expect(await within(dialog).findByText('Enter a role name.')).toBeInTheDocument();
    expect(requests).toEqual([]);

    await user.type(within(dialog).getByLabelText(/Role name/), 'Sales');
    await user.type(within(dialog).getByLabelText(/Description/), 'Sales team');
    await user.click(within(dialog).getByRole('button', { name: 'Create role' }));

    expect(await screen.findByText('Role created.')).toBeInTheDocument();
    expect(requests).toEqual([
      { method: 'POST', url: '/api/v1/roles', body: { name: 'Sales', description: 'Sales team' } },
    ]);
    expect(await screen.findByRole('link', { name: 'Sales' })).toBeInTheDocument();
  });

  it('keeps the dialog open and shows the message when the name is taken', async () => {
    signIn();
    useStatefulRoles();
    mockServer.use(
      http.post('/api/v1/roles', () =>
        problemResponse(409, { code: 'ROLE_NAME_TAKEN', title: 'Taken' }),
      ),
    );
    const user = userEvent.setup();
    renderAppAtUrl('/roles');
    await screen.findByRole('link', { name: 'Manager' });

    await user.click(screen.getByRole('button', { name: 'New role' }));
    const dialog = await screen.findByRole('dialog');
    await user.type(within(dialog).getByLabelText(/Role name/), 'Manager');
    await user.click(within(dialog).getByRole('button', { name: 'Create role' }));

    expect(
      await within(dialog).findByText('A role with this name already exists.'),
    ).toBeInTheDocument();
    expect(screen.getByRole('dialog')).toBeInTheDocument();
  });

  it('clones a role under a new name', async () => {
    signIn();
    useStatefulRoles();
    const user = userEvent.setup();
    renderAppAtUrl('/roles');
    await screen.findByRole('link', { name: 'Manager' });

    await user.click(screen.getByRole('button', { name: 'Clone role: Manager' }));
    const dialog = await screen.findByRole('dialog');
    expect(within(dialog).getByText('Clone role "Manager"')).toBeInTheDocument();
    await user.type(within(dialog).getByLabelText(/Role name/), 'Manager copy');
    await user.click(within(dialog).getByRole('button', { name: 'Clone role' }));

    expect(await screen.findByText('Role cloned.')).toBeInTheDocument();
    expect(requests[0]).toEqual({
      method: 'POST',
      url: `/api/v1/roles/${MANAGER_ROLE_ID}/clone`,
      body: { name: 'Manager copy', description: '' },
    });
    expect(await screen.findByRole('link', { name: 'Manager copy' })).toBeInTheDocument();
  });

  it('renames a role with its version', async () => {
    signIn();
    useStatefulRoles();
    const user = userEvent.setup();
    renderAppAtUrl('/roles');
    await screen.findByRole('link', { name: 'Manager' });

    await user.click(screen.getByRole('button', { name: 'Rename & describe: Manager' }));
    const dialog = await screen.findByRole('dialog');
    const nameField = within(dialog).getByLabelText(/Role name/);
    expect(nameField).toHaveValue('Manager');
    await user.clear(nameField);
    await user.type(nameField, 'Team lead');
    await user.click(within(dialog).getByRole('button', { name: 'Save details' }));

    expect(await screen.findByText('Role details updated.')).toBeInTheDocument();
    expect(requests[0]).toMatchObject({
      method: 'PATCH',
      url: `/api/v1/roles/${MANAGER_ROLE_ID}`,
      body: { name: 'Team lead', version: 2 },
    });
    expect(await screen.findByRole('link', { name: 'Team lead' })).toBeInTheDocument();
  });

  it('asks before deleting, deletes an unused role, and blocks deleting one that has members', async () => {
    signIn();
    useStatefulRoles();
    const user = userEvent.setup();
    renderAppAtUrl('/roles');
    await screen.findByRole('link', { name: 'Manager' });

    expect(screen.getByRole('button', { name: 'Delete role: User' })).toBeDisabled();

    await user.click(screen.getByRole('button', { name: 'Delete role: Manager' }));
    const confirm = await screen.findByRole('alertdialog');
    expect(within(confirm).getByText('Delete role "Manager"?')).toBeInTheDocument();
    expect(requests).toEqual([]);
    await user.click(within(confirm).getByRole('button', { name: 'Delete role' }));

    expect(await screen.findByText('Role deleted.')).toBeInTheDocument();
    expect(requests[0]).toMatchObject({
      method: 'DELETE',
      url: `/api/v1/roles/${MANAGER_ROLE_ID}`,
    });
    await waitFor(() =>
      expect(screen.queryByRole('link', { name: 'Manager' })).not.toBeInTheDocument(),
    );
  });

  it('shows the server message when a delete is refused because members were added meanwhile', async () => {
    signIn();
    useStatefulRoles();
    mockServer.use(
      http.delete('/api/v1/roles/:id', () =>
        problemResponse(409, { code: 'ROLE_IN_USE', title: 'In use' }),
      ),
    );
    const user = userEvent.setup();
    renderAppAtUrl('/roles');
    await screen.findByRole('link', { name: 'Manager' });

    await user.click(screen.getByRole('button', { name: 'Delete role: Manager' }));
    await user.click(
      within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Delete role' }),
    );

    expect(
      await screen.findByText(
        'This role cannot be deleted while members are still assigned to it.',
      ),
    ).toBeInTheDocument();
  });

  it('hides every write control when the role has Read only on Roles and access', async () => {
    signIn({ ROLES_AND_ACCESS: { read: true, write: false } });
    useStatefulRoles();
    renderAppAtUrl('/roles');
    await screen.findByRole('link', { name: 'Manager' });

    expect(screen.queryByRole('button', { name: 'New role' })).not.toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: /Clone role|Rename|Delete role/ }),
    ).not.toBeInTheDocument();
    expect(
      within(rowFor('Manager')).getByRole('link', { name: /View permissions/ }),
    ).toBeInTheDocument();
  });
});

describe('Role permission matrix (F-12)', () => {
  const read = (page: string) => screen.getByRole('switch', { name: `Read: ${page}` });
  const write = (page: string) => screen.getByRole('switch', { name: `Write: ${page}` });

  it('shows every page grouped, with the role current Read and Write', async () => {
    signIn();
    useStatefulRoles();
    renderAppAtUrl(`/roles/${MANAGER_ROLE_ID}`);

    expect(await screen.findByRole('heading', { name: 'Manager' })).toBeInTheDocument();
    for (const page of SAMPLE_PAGES) {
      expect(screen.getByRole('switch', { name: `Read: ${page.name}` })).toBeInTheDocument();
    }
    expect(read('Leads')).toBeChecked();
    expect(write('Leads')).toBeChecked();
    expect(read('Support tickets')).toBeChecked();
    expect(write('Support tickets')).not.toBeChecked();
    expect(read('Users')).not.toBeChecked();
    expect(
      screen.queryByRole('region', { name: 'Unsaved permission changes' }),
    ).not.toBeInTheDocument();
  });

  it('locks admin-only pages for an ordinary role', async () => {
    signIn();
    useStatefulRoles();
    renderAppAtUrl(`/roles/${MANAGER_ROLE_ID}`);
    await screen.findByRole('heading', { name: 'Manager' });

    expect(read('Users')).toBeDisabled();
    expect(write('Users')).toBeDisabled();
    expect(read('Roles and access')).toBeDisabled();
    expect(screen.getAllByText('Admin only').length).toBeGreaterThanOrEqual(2);
    expect(read('Leads')).toBeEnabled();
  });

  it('turns Read on with Write, and Write off with Read', async () => {
    signIn();
    useStatefulRoles();
    const user = userEvent.setup();
    renderAppAtUrl(`/roles/${MANAGER_ROLE_ID}`);
    await screen.findByRole('heading', { name: 'Manager' });

    await user.click(read('Business settings'));
    expect(read('Business settings')).not.toBeChecked();
    await user.click(write('Business settings'));
    expect(read('Business settings')).toBeChecked();
    expect(write('Business settings')).toBeChecked();

    await user.click(read('Leads'));
    expect(read('Leads')).not.toBeChecked();
    expect(write('Leads')).not.toBeChecked();
  });

  it('shows the unsaved bar, discards, and saves the whole matrix with the version', async () => {
    signIn();
    useStatefulRoles();
    const user = userEvent.setup();
    renderAppAtUrl(`/roles/${MANAGER_ROLE_ID}`);
    await screen.findByRole('heading', { name: 'Manager' });

    await user.click(write('Support tickets'));
    const bar = await screen.findByRole('region', { name: 'Unsaved permission changes' });
    expect(within(bar).getByText('You have unsaved permission changes.')).toBeInTheDocument();

    await user.click(within(bar).getByRole('button', { name: 'Discard changes' }));
    expect(
      screen.queryByRole('region', { name: 'Unsaved permission changes' }),
    ).not.toBeInTheDocument();
    expect(write('Support tickets')).not.toBeChecked();

    await user.click(write('Support tickets'));
    await user.click(
      within(await screen.findByRole('region', { name: 'Unsaved permission changes' })).getByRole(
        'button',
        { name: 'Save changes' },
      ),
    );

    expect(await screen.findByText('Access permissions saved.')).toBeInTheDocument();
    expect(requests).toHaveLength(1);
    const sent = requests[0]!;
    expect(sent.method).toBe('PUT');
    expect(sent.url).toBe(`/api/v1/roles/${MANAGER_ROLE_ID}/access`);
    const body = sent.body as {
      version: number;
      pages: { pageCode: string; read: boolean; write: boolean }[];
    };
    expect(body.version).toBe(2);
    expect(body.pages).toHaveLength(SAMPLE_PAGES.length);
    expect(body.pages.find((row) => row.pageCode === 'SUPPORT_TICKETS')).toEqual({
      pageCode: 'SUPPORT_TICKETS',
      read: true,
      write: true,
    });
    expect(body.pages.find((row) => row.pageCode === 'USERS')).toEqual({
      pageCode: 'USERS',
      read: false,
      write: false,
    });
    await waitFor(() =>
      expect(
        screen.queryByRole('region', { name: 'Unsaved permission changes' }),
      ).not.toBeInTheDocument(),
    );
    expect(write('Support tickets')).toBeChecked();
  });

  it('on a version conflict reloads the latest permissions and says so, never overwriting', async () => {
    signIn();
    useStatefulRoles();
    mockServer.use(
      http.put('/api/v1/roles/:id/access', () => {
        managerDetail = {
          ...managerDetail,
          version: 5,
          pages: managerDetail.pages.map((row) =>
            row.pageCode === 'LEADS' ? { ...row, write: false } : row,
          ),
        };
        roles = roles.map((role) => (role.id === MANAGER_ROLE_ID ? { ...role, version: 5 } : role));
        return problemResponse(409, { code: 'ROLE_VERSION_CONFLICT', title: 'Conflict' });
      }),
    );
    const user = userEvent.setup();
    renderAppAtUrl(`/roles/${MANAGER_ROLE_ID}`);
    await screen.findByRole('heading', { name: 'Manager' });

    await user.click(write('Support tickets'));
    await user.click(screen.getByRole('button', { name: 'Save changes' }));

    expect(
      await screen.findByText(
        'This role was changed by someone else. The latest permissions have been loaded.',
      ),
    ).toBeInTheDocument();
    await waitFor(() => expect(write('Leads')).not.toBeChecked());
    expect(write('Support tickets')).not.toBeChecked();
    expect(
      screen.queryByRole('region', { name: 'Unsaved permission changes' }),
    ).not.toBeInTheDocument();
  });

  it('asks before leaving with unsaved changes, and stays or leaves as chosen', async () => {
    signIn();
    useStatefulRoles();
    const user = userEvent.setup();
    renderAppAtUrl(`/roles/${MANAGER_ROLE_ID}`);
    await screen.findByRole('heading', { name: 'Manager' });

    await user.click(write('Support tickets'));
    await user.click(screen.getByRole('link', { name: 'Back to Roles and access' }));

    const confirm = await screen.findByRole('alertdialog');
    expect(within(confirm).getByText('Discard unsaved permission changes?')).toBeInTheDocument();
    await user.click(within(confirm).getByRole('button', { name: 'Stay on page' }));
    expect(screen.getByRole('heading', { name: 'Manager' })).toBeInTheDocument();
    expect(write('Support tickets')).toBeChecked();

    await user.click(screen.getByRole('link', { name: 'Back to Roles and access' }));
    await user.click(
      within(await screen.findByRole('alertdialog')).getByRole('button', {
        name: 'Discard and leave',
      }),
    );
    expect(await screen.findByRole('link', { name: 'User' })).toBeInTheDocument();
    expect(requests).toEqual([]);
  });

  it('leaves without asking when nothing changed', async () => {
    signIn();
    useStatefulRoles();
    const user = userEvent.setup();
    renderAppAtUrl(`/roles/${MANAGER_ROLE_ID}`);
    await screen.findByRole('heading', { name: 'Manager' });

    await user.click(screen.getByRole('link', { name: 'Back to Roles and access' }));
    expect(await screen.findByRole('link', { name: 'User' })).toBeInTheDocument();
    expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
  });

  it('shows the system Admin role as full access and read-only, with no Save', async () => {
    signIn();
    useStatefulRoles();
    renderAppAtUrl(`/roles/${ADMIN_ROLE_ID}`);

    expect(await screen.findByRole('heading', { name: 'ADMIN' })).toBeInTheDocument();
    expect(
      screen.getByText(
        'The system Admin role has full read and write access to every page and cannot be modified.',
      ),
    ).toBeInTheDocument();
    for (const page of SAMPLE_PAGES) {
      expect(screen.getByRole('switch', { name: `Read: ${page.name}` })).toBeChecked();
      expect(screen.getByRole('switch', { name: `Write: ${page.name}` })).toBeDisabled();
    }
    expect(screen.queryByRole('button', { name: 'All read' })).not.toBeInTheDocument();
  });

  it('shows every switch as read-only when the viewer has Read only on Roles and access', async () => {
    signIn({ ROLES_AND_ACCESS: { read: true, write: false } });
    useStatefulRoles();
    renderAppAtUrl(`/roles/${MANAGER_ROLE_ID}`);
    await screen.findByRole('heading', { name: 'Manager' });

    expect(read('Leads')).toBeDisabled();
    expect(write('Leads')).toBeDisabled();
    expect(screen.queryByRole('button', { name: 'All write' })).not.toBeInTheDocument();
  });

  it('says the role was not found for an unknown id', async () => {
    signIn();
    useStatefulRoles();
    renderAppAtUrl(`/roles/${USER_ROLE_ID.replace('5', '9')}`);

    expect(await screen.findByRole('heading', { name: 'Role not found' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Back to Roles and access' })).toBeInTheDocument();
  });
});
