import { screen, waitFor } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import { defaultAuthCoordinator } from '@/features/auth/auth-session';
import { SAMPLE_SESSION_SINGLE_TENANT } from '@/mocks/fixtures';
import { problemResponse } from '@/mocks/handlers';
import { mockServer } from '@/mocks/server';
import { renderAppAtUrl } from '@/test/render-app';

describe('Session the server stops accepting while the app is open (F-6)', () => {
  it('sends the person to sign in with the page they were on remembered, and drops the in-memory token', async () => {
    let refreshCalls = 0;
    mockServer.use(
      // Start-up restores the session; after that the server refuses the token and any refresh.
      http.post('/api/v1/auth/refresh', () => {
        refreshCalls += 1;
        return refreshCalls === 1
          ? HttpResponse.json(SAMPLE_SESSION_SINGLE_TENANT)
          : problemResponse(401, { title: 'Session expired', code: 'INVALID_REFRESH_TOKEN' });
      }),
      http.get('/api/v1/me', () =>
        problemResponse(401, { title: 'Unauthorized', code: 'UNAUTHENTICATED' }),
      ),
    );

    renderAppAtUrl('/users');

    expect(
      await screen.findByRole('heading', { name: 'Sign in to Upcraft CRM' }),
    ).toBeInTheDocument();
    await waitFor(() => {
      expect(window.location.pathname).toBe('/login');
    });
    expect(new URLSearchParams(window.location.search).get('redirect')).toBe('/users');
    expect(defaultAuthCoordinator.hasAccessToken()).toBe(false);
  });
});
