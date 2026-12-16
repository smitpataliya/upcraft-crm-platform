import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import { defaultAuthCoordinator } from '@/features/auth/auth-session';
import { SAMPLE_SESSION_SINGLE_TENANT } from '@/mocks/fixtures';
import { mockServer } from '@/mocks/server';
import { renderAppAtUrl } from '@/test/render-app';

describe('Auth sign-in flow (F-3)', () => {
  it('signs in a single-business user, lands on Dashboard, and signs out cleanly', async () => {
    const user = userEvent.setup();
    let capturedAuthHeader: string | null = null;

    mockServer.use(
      http.get('/api/v1/me', ({ request }) => {
        capturedAuthHeader = request.headers.get('Authorization');
        return HttpResponse.json({
          userId: 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
          email: 'admin@acme.test',
          fullName: 'Priya Nair',
          tenant: SAMPLE_SESSION_SINGLE_TENANT.tenant,
        });
      }),
    );

    renderAppAtUrl('/login');

    const emailInput = await screen.findByLabelText(/Work email/);
    const passwordInput = screen.getByLabelText(/^Password/);

    await user.type(emailInput, 'admin@acme.test');
    await user.type(passwordInput, 'StrongPass123!');

    const toggleButton = screen.getByRole('button', { name: 'Show password' });
    await user.click(toggleButton);
    expect(passwordInput).toHaveAttribute('type', 'text');

    await user.click(screen.getByRole('button', { name: 'Sign in' }));

    expect(await screen.findByRole('heading', { name: 'Dashboard' })).toBeInTheDocument();
    expect(screen.getByText('CRM modules are on the way')).toBeInTheDocument();
    expect(defaultAuthCoordinator.hasAccessToken()).toBe(true);
    expect(capturedAuthHeader).toBe(`Bearer ${SAMPLE_SESSION_SINGLE_TENANT.accessToken}`);

    // Sign out clears in-memory session and returns to sign-in
    await user.click(screen.getByRole('button', { name: /: account menu$/ }));
    await user.click(screen.getByRole('menuitem', { name: 'Sign out' }));

    expect(
      await screen.findByRole('heading', { name: 'Sign in to Upcraft CRM' }),
    ).toBeInTheDocument();
    expect(defaultAuthCoordinator.hasAccessToken()).toBe(false);
  });

  it('redirects back to the requested protected path after signing in', async () => {
    const user = userEvent.setup();
    renderAppAtUrl('/users');

    await screen.findByRole('heading', { name: 'Sign in to Upcraft CRM' });
    expect(window.location.pathname).toBe('/login');
    expect(window.location.search).toContain('users');
    await user.type(screen.getByLabelText(/Work email/), 'admin@acme.test');
    await user.type(screen.getByLabelText(/^Password/), 'StrongPass123!');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));

    expect(await screen.findByRole('heading', { name: 'Users' })).toBeInTheDocument();
  });
});
