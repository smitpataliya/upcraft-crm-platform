import { screen, waitFor } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import { SAMPLE_SESSION_SINGLE_TENANT } from '@/mocks/fixtures';
import { mockServer } from '@/mocks/server';
import { renderAppAtUrl } from '@/test/render-app';

describe('Session bootstrap on page reload (F-7)', () => {
  it('calls POST /auth/refresh once, shows loading state without flashing sign-in, and lands on /users', async () => {
    let refreshCalls = 0;
    let resolveRefresh: (() => void) | null = null;

    mockServer.use(
      http.post('/api/v1/auth/refresh', async () => {
        refreshCalls += 1;
        await new Promise<void>((resolve) => {
          resolveRefresh = resolve;
        });
        return HttpResponse.json(SAMPLE_SESSION_SINGLE_TENANT);
      }),
    );

    renderAppAtUrl('/users');

    expect(screen.getByRole('status')).toHaveTextContent('Restoring your workspace...');
    expect(
      screen.queryByRole('heading', { name: 'Sign in to Upcraft CRM' }),
    ).not.toBeInTheDocument();

    await waitFor(() => {
      expect(resolveRefresh).not.toBeNull();
    });
    resolveRefresh?.();

    expect(await screen.findByRole('heading', { name: 'Users' })).toBeInTheDocument();
    expect(refreshCalls).toBe(1);
  });
});
