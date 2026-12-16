import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import {
  SAMPLE_ME_ADMIN,
  SAMPLE_SESSION_MULTI_TENANT_ALPHA,
  SAMPLE_SESSION_MULTI_TENANT_BETA,
  SAMPLE_SESSION_MULTI_TENANT_UNSELECTED,
  TENANT_ALPHA,
  TENANT_BETA,
} from '@/mocks/fixtures';
import { mockServer } from '@/mocks/server';
import { renderAppAtUrl } from '@/test/render-app';

describe('Choose and switch business (F-4)', () => {
  it('prompts multi-business users to pick a business, then clears query cache when switching businesses', async () => {
    const user = userEvent.setup();
    let activeTenantId: string = TENANT_ALPHA.id;
    let meFetchCount = 0;

    mockServer.use(
      http.post('/api/v1/auth/login', () => {
        return HttpResponse.json(SAMPLE_SESSION_MULTI_TENANT_UNSELECTED);
      }),
      http.post('/api/v1/auth/select-tenant', async ({ request }) => {
        const body = (await request.json()) as { tenantId: string };
        activeTenantId = body.tenantId;
        if (body.tenantId === TENANT_BETA.id) {
          return HttpResponse.json(SAMPLE_SESSION_MULTI_TENANT_BETA);
        }
        return HttpResponse.json(SAMPLE_SESSION_MULTI_TENANT_ALPHA);
      }),
      http.get('/api/v1/me', () => {
        meFetchCount += 1;
        return HttpResponse.json({
          ...SAMPLE_ME_ADMIN,
          tenant: activeTenantId === TENANT_BETA.id ? TENANT_BETA : TENANT_ALPHA,
        });
      }),
    );

    const { queryClient } = renderAppAtUrl('/login');

    await user.type(await screen.findByLabelText(/Work email/), 'admin@acme.test');
    await user.type(screen.getByLabelText(/^Password/), 'StrongPass123!');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));

    expect(await screen.findByRole('heading', { name: 'Choose a business' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Acme Industrial Ltd/ })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Northstar Logistics/ })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Acme Industrial Ltd/ }));

    expect(await screen.findByRole('heading', { name: 'Dashboard' })).toBeInTheDocument();
    expect(screen.getByText(`Workspace overview for ${TENANT_ALPHA.name}`)).toBeInTheDocument();

    // Seed a sentinel entry in query cache to verify selectTenant clears the entire cache
    queryClient.setQueryData(['stale-tenant-check'], 'alpha-only-value');
    const fetchesBeforeSwitch = meFetchCount;

    await user.click(screen.getByRole('button', { name: /: switch business$/ }));
    await user.click(screen.getByRole('menuitem', { name: /Northstar Logistics/ }));

    expect(
      await screen.findByText(`Workspace overview for ${TENANT_BETA.name}`),
    ).toBeInTheDocument();
    expect(queryClient.getQueryData(['stale-tenant-check'])).toBeUndefined();
    expect(meFetchCount).toBeGreaterThan(fetchesBeforeSwitch);
  });

  it('says so when Sign out on the business chooser cannot reach the server', async () => {
    const user = userEvent.setup();
    mockServer.use(
      http.post('/api/v1/auth/login', () =>
        HttpResponse.json(SAMPLE_SESSION_MULTI_TENANT_UNSELECTED),
      ),
      http.post('/api/v1/auth/logout', () => HttpResponse.error()),
    );

    renderAppAtUrl('/login');
    await user.type(await screen.findByLabelText(/Work email/), 'admin@acme.test');
    await user.type(screen.getByLabelText(/^Password/), 'StrongPass123!');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByRole('heading', { name: 'Choose a business' })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Sign out' }));

    expect(await screen.findByText(/could not reach the server/i)).toBeInTheDocument();
    expect(
      await screen.findByRole('heading', { name: 'Sign in to Upcraft CRM' }),
    ).toBeInTheDocument();
  });
});
