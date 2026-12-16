import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import {
  SAMPLE_SESSION_MULTI_TENANT_ALPHA,
  SAMPLE_SESSION_MULTI_TENANT_UNSELECTED,
} from '@/mocks/fixtures';
import { problemResponse } from '@/mocks/handlers';
import { mockServer } from '@/mocks/server';
import { renderAppAtUrl } from '@/test/render-app';

describe('Join existing account flow (F-10)', () => {
  it('keeps the token in memory across sign-in, calls accept-invitation/signed-in, and opens business chooser', async () => {
    const user = userEvent.setup();
    let acceptedToken: string | null = null;
    let isAfterJoin = false;

    mockServer.use(
      http.post('/api/v1/auth/login', () => {
        return HttpResponse.json(SAMPLE_SESSION_MULTI_TENANT_UNSELECTED);
      }),
      http.post('/api/v1/auth/accept-invitation/signed-in', async ({ request }) => {
        const body = (await request.json()) as { token: string };
        acceptedToken = body.token;
        isAfterJoin = true;
        return new HttpResponse(null, { status: 204 });
      }),
      http.post('/api/v1/auth/refresh', () => {
        if (!isAfterJoin) {
          return problemResponse(401, {
            title: 'Session expired',
            code: 'INVALID_REFRESH_TOKEN',
          });
        }
        return HttpResponse.json(SAMPLE_SESSION_MULTI_TENANT_ALPHA);
      }),
    );

    renderAppAtUrl('/join#join-token-789');

    expect(
      await screen.findByRole('heading', { name: 'Join business workspace' }),
    ).toBeInTheDocument();
    expect(window.location.hash).toBe('');
    expect(localStorage.length).toBe(0);
    expect(sessionStorage.length).toBe(0);

    await user.click(screen.getByRole('link', { name: 'Sign in to continue' }));

    await user.type(await screen.findByLabelText(/Work email/), 'existing@acme.test');
    await user.type(screen.getByLabelText(/^Password/), 'StrongPass123!');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));

    expect(await screen.findByRole('heading', { name: 'Choose a business' })).toBeInTheDocument();
    expect(acceptedToken).toBe('join-token-789');
  });

  it('shows the generic invalid-invitation message when the token belongs to another account', async () => {
    mockServer.use(
      http.post('/api/v1/auth/refresh', () => {
        return HttpResponse.json(SAMPLE_SESSION_MULTI_TENANT_ALPHA);
      }),
      http.post('/api/v1/auth/accept-invitation/signed-in', () => {
        return problemResponse(400, {
          title: 'Invitation link is not valid',
          code: 'INVALID_INVITATION',
        });
      }),
    );

    renderAppAtUrl('/join#wrong-account-token');

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('This invitation link is invalid or has expired.');
  });
});
