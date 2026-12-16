import { http, HttpResponse } from 'msw';
import { describe, expect, it, vi } from 'vitest';
import { createAuthSessionCoordinator } from '@/features/auth/auth-session';
import { SAMPLE_ME_ADMIN, SAMPLE_SESSION_SINGLE_TENANT } from '@/mocks/fixtures';
import { problemResponse } from '@/mocks/handlers';
import { mockServer } from '@/mocks/server';

describe('Single-flight token refresh within a tab (F-6)', () => {
  it('sends exactly one POST /auth/refresh for three simultaneous 401 responses and retries each once', async () => {
    let refreshCallCount = 0;
    let meCallCount = 0;

    mockServer.use(
      http.post('/api/v1/auth/refresh', async () => {
        refreshCallCount += 1;
        await new Promise((resolve) => setTimeout(resolve, 25));
        return HttpResponse.json({
          ...SAMPLE_SESSION_SINGLE_TENANT,
          accessToken: 'fresh-access-token-v2',
        });
      }),
      http.get('/api/v1/me', ({ request }) => {
        meCallCount += 1;
        const authHeader = request.headers.get('Authorization');
        if (authHeader !== 'Bearer fresh-access-token-v2') {
          return problemResponse(401, {
            title: 'Unauthorized',
            code: 'UNAUTHENTICATED',
          });
        }
        return HttpResponse.json(SAMPLE_ME_ADMIN);
      }),
    );

    const coordinator = createAuthSessionCoordinator({
      channelName: 'test-singleflight-channel',
      lockName: 'test-singleflight-lock',
    });
    coordinator.applyAuthenticatedSession({
      ...SAMPLE_SESSION_SINGLE_TENANT,
      accessToken: 'expired-access-token-v1',
    });

    const responses = await Promise.all([
      coordinator.authenticatedFetch('/api/v1/me'),
      coordinator.authenticatedFetch('/api/v1/me'),
      coordinator.authenticatedFetch('/api/v1/me'),
    ]);

    expect(refreshCallCount).toBe(1);
    expect(meCallCount).toBe(6);
    for (const response of responses) {
      expect(response.status).toBe(200);
    }

    coordinator.destroyForTests();
  });

  it('invokes onSessionExpired when refresh fails so the user is sent to sign in', async () => {
    const onSessionExpired = vi.fn();
    mockServer.use(
      http.get('/api/v1/me', () => {
        return problemResponse(401, {
          title: 'Unauthorized',
          code: 'UNAUTHENTICATED',
        });
      }),
      http.post('/api/v1/auth/refresh', () => {
        return problemResponse(401, {
          title: 'Session expired',
          code: 'INVALID_REFRESH_TOKEN',
        });
      }),
    );

    const coordinator = createAuthSessionCoordinator({
      channelName: 'test-expired-channel',
      lockName: 'test-expired-lock',
      onSessionExpired,
    });
    coordinator.applyAuthenticatedSession(SAMPLE_SESSION_SINGLE_TENANT);

    const response = await coordinator.authenticatedFetch('/api/v1/me');
    expect(response.status).toBe(401);
    expect(onSessionExpired).toHaveBeenCalledTimes(1);
    expect(coordinator.getSnapshot().status).toBe('unauthenticated');

    coordinator.destroyForTests();
  });
});
