import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import { apiClient, unwrapJsonResponse } from '@/lib/api/client';
import {
  SAMPLE_ACCESS_ADMIN,
  SAMPLE_ACCESS_STANDARD_USER,
  SAMPLE_SESSION_SINGLE_TENANT,
  type MyAccessFixture,
} from '@/mocks/fixtures';
import { problemResponse } from '@/mocks/handlers';
import { mockServer } from '@/mocks/server';
import { renderAppAtUrl } from '@/test/render-app';

function signInWithAccess(access: MyAccessFixture) {
  mockServer.use(
    http.post('/api/v1/auth/refresh', () => HttpResponse.json(SAMPLE_SESSION_SINGLE_TENANT)),
    http.get('/api/v1/me/access', () => HttpResponse.json(access)),
  );
}

describe('Access-aware routes and menu (F-8, F-13)', () => {
  it('shows an ordinary member only the Dashboard in the menu, and the 403 page on /users and /roles with no request to those screens', async () => {
    let membersRequests = 0;
    let rolesRequests = 0;
    signInWithAccess(SAMPLE_ACCESS_STANDARD_USER);
    mockServer.use(
      http.get('/api/v1/members', () => {
        membersRequests += 1;
        return HttpResponse.json([]);
      }),
      http.get('/api/v1/roles', () => {
        rolesRequests += 1;
        return HttpResponse.json([]);
      }),
    );

    const { router } = renderAppAtUrl('/users');
    expect(await screen.findByRole('heading', { name: 'Access restricted' })).toBeInTheDocument();

    const navigation = screen.getByRole('navigation', { name: 'Primary navigation' });
    expect(within(navigation).getByRole('link', { name: 'Dashboard' })).toBeInTheDocument();
    expect(within(navigation).queryByRole('link', { name: 'Users' })).not.toBeInTheDocument();
    expect(
      within(navigation).queryByRole('link', { name: 'Roles and access' }),
    ).not.toBeInTheDocument();

    await router.navigate({ to: '/roles/$roleId', params: { roleId: 'abc' } });
    expect(await screen.findByRole('heading', { name: 'Access restricted' })).toBeInTheDocument();

    expect(membersRequests).toBe(0);
    expect(rolesRequests).toBe(0);
  });

  it('lets the Admin open Users and Roles and access from the menu', async () => {
    signInWithAccess(SAMPLE_ACCESS_ADMIN);
    const user = userEvent.setup();
    renderAppAtUrl('/');

    const navigation = await screen.findByRole('navigation', { name: 'Primary navigation' });
    await user.click(await within(navigation).findByRole('link', { name: 'Users' }));
    expect(await screen.findByRole('heading', { name: 'Users' })).toBeInTheDocument();

    await user.click(within(navigation).getByRole('link', { name: 'Roles and access' }));
    expect(await screen.findByRole('heading', { name: 'Roles and access' })).toBeInTheDocument();
  });

  it('offers a way back to the first page the role can open instead of a Dashboard it cannot open', async () => {
    signInWithAccess({
      ...SAMPLE_ACCESS_STANDARD_USER,
      pages: { USERS: { read: true, write: false } },
    });
    const user = userEvent.setup();
    renderAppAtUrl('/roles');

    expect(await screen.findByRole('heading', { name: 'Access restricted' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Back to Dashboard' })).not.toBeInTheDocument();
    await user.click(screen.getByRole('link', { name: 'Go to Users' }));
    expect(await screen.findByRole('heading', { name: 'Users' })).toBeInTheDocument();
  });

  it('says so, without a dead-end link, when the role can open no screen that exists yet', async () => {
    signInWithAccess({
      ...SAMPLE_ACCESS_STANDARD_USER,
      pages: { LEADS: { read: true, write: true } },
    });
    renderAppAtUrl('/');

    expect(await screen.findByRole('heading', { name: 'Access restricted' })).toBeInTheDocument();
    expect(screen.getByText(/ask a business administrator/i)).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Back to Dashboard|Go to/ })).not.toBeInTheDocument();
  });

  it('shows a retryable error, not the 403 page, when the access rights cannot be loaded', async () => {
    let accessRequests = 0;
    mockServer.use(
      http.post('/api/v1/auth/refresh', () => HttpResponse.json(SAMPLE_SESSION_SINGLE_TENANT)),
      http.get('/api/v1/me/access', () => {
        accessRequests += 1;
        return accessRequests <= 1
          ? problemResponse(503, { title: 'Unavailable', code: 'SERVICE_UNAVAILABLE' })
          : HttpResponse.json(SAMPLE_ACCESS_ADMIN);
      }),
    );
    const user = userEvent.setup();
    renderAppAtUrl('/users');

    const alert = await screen.findByRole('alert');
    expect(alert).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Access restricted' })).not.toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Retry' }));
    expect(await screen.findByRole('heading', { name: 'Users' })).toBeInTheDocument();
  });

  it('reloads the rights after the server answers ACCESS_DENIED, so the menu follows a role change made elsewhere', async () => {
    let accessRequests = 0;
    mockServer.use(
      http.post('/api/v1/auth/refresh', () => HttpResponse.json(SAMPLE_SESSION_SINGLE_TENANT)),
      http.get('/api/v1/me/access', () => {
        accessRequests += 1;
        return HttpResponse.json(
          accessRequests === 1 ? SAMPLE_ACCESS_ADMIN : SAMPLE_ACCESS_STANDARD_USER,
        );
      }),
      http.get('/api/v1/members', () =>
        problemResponse(403, { title: 'Access denied', code: 'ACCESS_DENIED' }),
      ),
    );
    const { queryClient } = renderAppAtUrl('/');
    const navigation = await screen.findByRole('navigation', { name: 'Primary navigation' });
    expect(await within(navigation).findByRole('link', { name: 'Users' })).toBeInTheDocument();

    await expect(
      queryClient.fetchQuery({
        queryKey: ['members'],
        queryFn: async () => unwrapJsonResponse(await apiClient.GET('/api/v1/members')),
        retry: false,
      }),
    ).rejects.toThrow();

    await waitFor(() => {
      expect(within(navigation).queryByRole('link', { name: 'Users' })).not.toBeInTheDocument();
    });
    expect(accessRequests).toBe(2);
  });
});
