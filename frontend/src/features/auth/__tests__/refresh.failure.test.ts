import { http, HttpResponse } from 'msw';
import { describe, expect, it, vi } from 'vitest';
import { createAuthSessionCoordinator } from '@/features/auth/auth-session';
import { SAMPLE_SESSION_SINGLE_TENANT } from '@/mocks/fixtures';
import { problemResponse } from '@/mocks/handlers';
import { mockServer } from '@/mocks/server';

describe('Refresh failure clears cached data', () => {
  it('clears the query cache and signs the tab out when the refresh request fails at network level', async () => {
    mockServer.use(
      http.get('/api/v1/me', () =>
        problemResponse(401, { title: 'Unauthorized', code: 'UNAUTHENTICATED' }),
      ),
      http.post('/api/v1/auth/refresh', () => HttpResponse.error()),
    );
    const clearQueryCache = vi.fn();
    const coordinator = createAuthSessionCoordinator({
      channelName: 'test-refresh-failure-channel',
      lockName: 'test-refresh-failure-lock',
      onClearQueryCache: clearQueryCache,
    });
    coordinator.applyAuthenticatedSession({
      ...SAMPLE_SESSION_SINGLE_TENANT,
      accessToken: 'expired-access-token',
    });
    clearQueryCache.mockClear();

    await coordinator.authenticatedFetch('/api/v1/me').catch(() => undefined);

    expect(clearQueryCache).toHaveBeenCalled();
    expect(coordinator.getSnapshot().status).toBe('unauthenticated');

    coordinator.destroyForTests();
  });
});
