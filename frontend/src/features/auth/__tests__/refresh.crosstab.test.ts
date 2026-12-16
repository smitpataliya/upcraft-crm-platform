import { http, HttpResponse } from 'msw';
import { afterEach, describe, expect, it } from 'vitest';
import { createAuthSessionCoordinator } from '@/features/auth/auth-session';
import { SAMPLE_ME_ADMIN, SAMPLE_SESSION_SINGLE_TENANT } from '@/mocks/fixtures';
import { problemResponse } from '@/mocks/handlers';
import { mockServer } from '@/mocks/server';

/**
 * Installs a genuine serialized Web Locks queue on navigator.locks for JSDOM multi-tab testing.
 */
function installSerializedWebLocks() {
  const lockQueues = new Map<string, Promise<void>>();
  const originalLocksDescriptor = Object.getOwnPropertyDescriptor(navigator, 'locks');

  const lockManager = {
    request: async <TResult>(
      lockName: string,
      callback: () => Promise<TResult>,
    ): Promise<TResult> => {
      const previousLock = lockQueues.get(lockName) ?? Promise.resolve();
      let releaseCurrentLock: () => void = () => undefined;
      const currentLock = new Promise<void>((resolve) => {
        releaseCurrentLock = resolve;
      });
      lockQueues.set(
        lockName,
        previousLock.then(() => currentLock),
      );

      await previousLock;
      try {
        return await callback();
      } finally {
        releaseCurrentLock();
      }
    },
  };

  Object.defineProperty(navigator, 'locks', {
    configurable: true,
    value: lockManager,
  });

  return () => {
    if (originalLocksDescriptor) {
      Object.defineProperty(navigator, 'locks', originalLocksDescriptor);
    } else {
      Reflect.deleteProperty(navigator, 'locks');
    }
  };
}

describe('Cross-tab token refresh coordination (F-6)', () => {
  let restoreLocks: (() => void) | null = null;

  afterEach(() => {
    restoreLocks?.();
    restoreLocks = null;
  });

  it('serializes refresh across two tabs via Web Locks + BroadcastChannel so only one refresh runs', async () => {
    restoreLocks = installSerializedWebLocks();

    let refreshCount = 0;
    mockServer.use(
      http.post('/api/v1/auth/refresh', async () => {
        refreshCount += 1;
        await new Promise((resolve) => setTimeout(resolve, 25));
        return HttpResponse.json({
          ...SAMPLE_SESSION_SINGLE_TENANT,
          accessToken: 'rotated-token-v2',
        });
      }),
      http.get('/api/v1/me', ({ request }) => {
        if (request.headers.get('Authorization') !== 'Bearer rotated-token-v2') {
          return problemResponse(401, {
            title: 'Unauthorized',
            code: 'UNAUTHENTICATED',
          });
        }
        return HttpResponse.json(SAMPLE_ME_ADMIN);
      }),
    );

    const sharedChannelName = `crm-crosstab-test-${crypto.randomUUID()}`;
    const sharedLockName = `crm-crosstab-lock-${crypto.randomUUID()}`;

    const tabACoordinator = createAuthSessionCoordinator({
      channelName: sharedChannelName,
      lockName: sharedLockName,
    });
    const tabBCoordinator = createAuthSessionCoordinator({
      channelName: sharedChannelName,
      lockName: sharedLockName,
    });

    const staleSession = {
      ...SAMPLE_SESSION_SINGLE_TENANT,
      accessToken: 'stale-token-v1',
    };
    tabACoordinator.applyAuthenticatedSession(staleSession);
    tabBCoordinator.applyAuthenticatedSession(staleSession);

    const [tabAResponse, tabBResponse] = await Promise.all([
      tabACoordinator.authenticatedFetch('/api/v1/me'),
      tabBCoordinator.authenticatedFetch('/api/v1/me'),
    ]);

    expect(refreshCount).toBe(1);
    expect(tabAResponse.status).toBe(200);
    expect(tabBResponse.status).toBe(200);

    tabACoordinator.destroyForTests();
    tabBCoordinator.destroyForTests();
  });
});
