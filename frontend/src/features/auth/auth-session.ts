import { authSessionResponseSchema } from '@/features/auth/auth-schemas';
import type { components } from '@/lib/api/schema.generated';
import { createRandomId } from '@/lib/random-id';

const REFRESH_LOCK_NAME = 'crm-refresh';
const AUTH_BROADCAST_CHANNEL_NAME = 'crm-auth-session';

const PUBLIC_AUTH_PATHS = new Set<string>([
  '/api/v1/auth/login',
  '/api/v1/auth/refresh',
  '/api/v1/auth/logout',
  '/api/v1/auth/accept-invitation',
]);

/**
 * Generated tenant summary DTO alias from the OpenAPI snapshot.
 */
export type TenantSummaryDTO = components['schemas']['TenantSummaryResponseDTO'];

/**
 * Generated auth session DTO alias from the OpenAPI snapshot.
 */
export type AuthSessionDTO = components['schemas']['AuthSessionResponseDTO'];

/**
 * Lifecycle state of the in-memory browser session.
 */
export type AuthSessionStatus =
  'loading' | 'authenticated' | 'tenant_selection_required' | 'unauthenticated';

/**
 * Read-only snapshot exposed to React components via useSyncExternalStore.
 * Does not expose the raw access token to general UI components.
 */
export interface AuthSessionSnapshot {
  status: AuthSessionStatus;
  tenant: TenantSummaryDTO | null;
  tenants: TenantSummaryDTO[];
  hasPendingJoinToken: boolean;
}

type AuthBroadcastMessage =
  | {
      type: 'TOKEN_REFRESHED';
      senderTabId: string;
      accessToken: string;
      tenant: TenantSummaryDTO | null;
      tenants: TenantSummaryDTO[];
      tenantSelectionRequired: boolean;
    }
  | {
      type: 'TENANT_SELECTED';
      senderTabId: string;
      accessToken: string;
      tenant: TenantSummaryDTO | null;
      tenants: TenantSummaryDTO[];
    }
  | {
      type: 'SIGNED_OUT';
      senderTabId: string;
    };

/**
 * Configuration options for creating an isolated auth session coordinator (used directly in multi-tab tests).
 */
export interface AuthSessionCoordinatorOptions {
  channelName?: string;
  lockName?: string;
  fetchImplementation?: typeof fetch;
  onClearQueryCache?: () => void;
  onSessionExpired?: () => void;
}

/**
 * Resolves a root-relative API path against window.location.origin so Request construction works
 * consistently in both browsers and Node/JSDOM fetch environments without hardcoding any host.
 */
function resolveSameOriginInput(input: RequestInfo | URL): RequestInfo | URL {
  if (typeof input === 'string' && input.startsWith('/')) {
    return new URL(input, window.location.origin).toString();
  }
  return input;
}

/**
 * Extracts the pathname of a Request or URL string without leaking query/hash.
 */
function extractRequestPathname(requestUrl: string): string {
  try {
    return new URL(requestUrl, window.location.origin).pathname;
  } catch {
    return requestUrl;
  }
}

/**
 * Builds a coordinator that keeps the access token strictly in module/closure memory,
 * serializes refresh across requests and browser tabs via Web Locks + BroadcastChannel,
 * and retries 401 responses once with the refreshed token.
 */
export function createAuthSessionCoordinator(options: AuthSessionCoordinatorOptions = {}) {
  const channelName = options.channelName ?? AUTH_BROADCAST_CHANNEL_NAME;
  const lockName = options.lockName ?? REFRESH_LOCK_NAME;
  const fetchImplementation =
    options.fetchImplementation ??
    ((input: RequestInfo | URL, init?: RequestInit) => globalThis.fetch(input, init));

  const tabId = createRandomId();
  const subscribers = new Set<() => void>();

  let currentAccessToken: string | null = null;
  let pendingJoinToken: string | null = null;
  let activeInTabRefreshPromise: Promise<string | null> | null = null;
  let bootstrapPromise: Promise<void> | null = null;
  let clearQueryCacheCallback: (() => void) | undefined = options.onClearQueryCache;
  let sessionExpiredCallback: (() => void) | undefined = options.onSessionExpired;

  let snapshot: AuthSessionSnapshot = {
    status: 'loading',
    tenant: null,
    tenants: [],
    hasPendingJoinToken: false,
  };

  let broadcastChannel: BroadcastChannel | null = null;

  function notifySubscribers(): void {
    for (const subscriber of subscribers) {
      subscriber();
    }
  }

  function updateSnapshot(nextSnapshot: AuthSessionSnapshot): void {
    snapshot = nextSnapshot;
    notifySubscribers();
  }

  function postChannelMessage(message: AuthBroadcastMessage): void {
    if (broadcastChannel) {
      broadcastChannel.postMessage(message);
    }
  }

  function handleChannelMessage(event: MessageEvent<AuthBroadcastMessage>): void {
    const payload = event.data;
    if (!payload || payload.senderTabId === tabId) {
      return;
    }

    if (payload.type === 'TOKEN_REFRESHED') {
      currentAccessToken = payload.accessToken;
      updateSnapshot({
        status: payload.tenantSelectionRequired ? 'tenant_selection_required' : 'authenticated',
        tenant: payload.tenant,
        tenants: payload.tenants,
        hasPendingJoinToken: pendingJoinToken !== null,
      });
      return;
    }

    if (payload.type === 'TENANT_SELECTED') {
      currentAccessToken = payload.accessToken;
      clearQueryCacheCallback?.();
      updateSnapshot({
        status: 'authenticated',
        tenant: payload.tenant,
        tenants: payload.tenants,
        hasPendingJoinToken: pendingJoinToken !== null,
      });
      return;
    }

    if (payload.type === 'SIGNED_OUT') {
      currentAccessToken = null;
      clearQueryCacheCallback?.();
      updateSnapshot({
        status: 'unauthenticated',
        tenant: null,
        tenants: [],
        hasPendingJoinToken: pendingJoinToken !== null,
      });
    }
  }

  function initializeChannel(): void {
    if (typeof BroadcastChannel === 'undefined') {
      return;
    }
    broadcastChannel = new BroadcastChannel(channelName);
    broadcastChannel.addEventListener('message', handleChannelMessage);
  }

  initializeChannel();

  async function withCrossTabRefreshLock<TResult>(
    callback: () => Promise<TResult>,
  ): Promise<TResult> {
    if (typeof navigator !== 'undefined' && navigator.locks?.request) {
      return navigator.locks.request(lockName, callback);
    }
    return callback();
  }

  async function executeLockedRefresh(
    tokenSeenBeforeWait: string | null,
    forceRefresh: boolean,
  ): Promise<string | null> {
    return withCrossTabRefreshLock(async () => {
      if (
        !forceRefresh &&
        currentAccessToken !== null &&
        currentAccessToken !== tokenSeenBeforeWait
      ) {
        return currentAccessToken;
      }

      try {
        const refreshUrl = new URL('/api/v1/auth/refresh', window.location.origin).toString();
        const refreshResponse = await fetchImplementation(refreshUrl, {
          method: 'POST',
          credentials: 'same-origin',
        });

        if (!refreshResponse.ok) {
          currentAccessToken = null;
          clearQueryCacheCallback?.();
          updateSnapshot({
            status: 'unauthenticated',
            tenant: null,
            tenants: [],
            hasPendingJoinToken: pendingJoinToken !== null,
          });
          postChannelMessage({ type: 'SIGNED_OUT', senderTabId: tabId });
          return null;
        }

        const rawJson: unknown = await refreshResponse.json();
        const parsedSession = authSessionResponseSchema.parse(rawJson);
        const nextTenant = parsedSession.tenant ?? null;

        currentAccessToken = parsedSession.accessToken;
        updateSnapshot({
          status: parsedSession.tenantSelectionRequired
            ? 'tenant_selection_required'
            : 'authenticated',
          tenant: nextTenant,
          tenants: parsedSession.tenants,
          hasPendingJoinToken: pendingJoinToken !== null,
        });

        postChannelMessage({
          type: 'TOKEN_REFRESHED',
          senderTabId: tabId,
          accessToken: parsedSession.accessToken,
          tenant: nextTenant,
          tenants: parsedSession.tenants,
          tenantSelectionRequired: parsedSession.tenantSelectionRequired,
        });

        // Allow BroadcastChannel listeners in peer tabs waiting on the lock to process the new token before release.
        await new Promise<void>((resolve) => {
          setTimeout(resolve, 0);
        });

        return parsedSession.accessToken;
      } catch {
        // A network or parse failure also ends this tab's session, so the previous
        // user's cached data must not stay readable. SIGNED_OUT is deliberately not
        // broadcast: a transient failure here must not sign out other tabs whose
        // cookie may still be valid.
        currentAccessToken = null;
        clearQueryCacheCallback?.();
        updateSnapshot({
          status: 'unauthenticated',
          tenant: null,
          tenants: [],
          hasPendingJoinToken: pendingJoinToken !== null,
        });
        return null;
      }
    });
  }

  /**
   * Refreshes the session once across concurrent in-tab callers and across browser tabs.
   */
  function refreshSessionSingleFlight(optionsArg?: {
    forceRefresh?: boolean;
  }): Promise<string | null> {
    if (activeInTabRefreshPromise) {
      return activeInTabRefreshPromise;
    }

    const tokenSeenBeforeWait = currentAccessToken;
    const forceRefresh = optionsArg?.forceRefresh ?? false;

    activeInTabRefreshPromise = executeLockedRefresh(tokenSeenBeforeWait, forceRefresh).finally(
      () => {
        activeInTabRefreshPromise = null;
      },
    );
    return activeInTabRefreshPromise;
  }

  /**
   * Restores the session on app start-up by calling POST /api/v1/auth/refresh at most once.
   */
  function bootstrapSession(): Promise<void> {
    if (bootstrapPromise) {
      return bootstrapPromise;
    }
    bootstrapPromise = refreshSessionSingleFlight({ forceRefresh: true }).then(() => undefined);
    return bootstrapPromise;
  }

  /**
   * Stores an authenticated session returned by login or refresh into memory.
   */
  function applyAuthenticatedSession(session: AuthSessionDTO): void {
    const nextTenant = session.tenant ?? null;
    currentAccessToken = session.accessToken;
    updateSnapshot({
      status: session.tenantSelectionRequired ? 'tenant_selection_required' : 'authenticated',
      tenant: nextTenant,
      tenants: session.tenants,
      hasPendingJoinToken: pendingJoinToken !== null,
    });
    postChannelMessage({
      type: 'TOKEN_REFRESHED',
      senderTabId: tabId,
      accessToken: session.accessToken,
      tenant: nextTenant,
      tenants: session.tenants,
      tenantSelectionRequired: session.tenantSelectionRequired,
    });
  }

  /**
   * Updates the in-memory session after select-tenant, clears the query cache, and notifies peer tabs.
   */
  function applySelectedTenantSession(session: AuthSessionDTO): void {
    const nextTenant = session.tenant ?? null;
    currentAccessToken = session.accessToken;
    clearQueryCacheCallback?.();
    updateSnapshot({
      status: 'authenticated',
      tenant: nextTenant,
      tenants: session.tenants,
      hasPendingJoinToken: pendingJoinToken !== null,
    });
    postChannelMessage({
      type: 'TENANT_SELECTED',
      senderTabId: tabId,
      accessToken: session.accessToken,
      tenant: nextTenant,
      tenants: session.tenants,
    });
  }

  /**
   * Clears the in-memory token and query cache and notifies peer tabs of sign-out.
   */
  function clearSessionLocally(): void {
    currentAccessToken = null;
    bootstrapPromise = null;
    clearQueryCacheCallback?.();
    updateSnapshot({
      status: 'unauthenticated',
      tenant: null,
      tenants: [],
      hasPendingJoinToken: pendingJoinToken !== null,
    });
    postChannelMessage({ type: 'SIGNED_OUT', senderTabId: tabId });
  }

  /**
   * Stores an invitation token for the /join flow in memory so it survives sign-in.
   */
  function setPendingJoinToken(token: string | null): void {
    pendingJoinToken = token;
    updateSnapshot({
      ...snapshot,
      hasPendingJoinToken: token !== null,
    });
  }

  /**
   * Reads the in-memory /join invitation token without exposing it to logs or storage.
   */
  function getPendingJoinToken(): string | null {
    return pendingJoinToken;
  }

  /**
   * Registers callbacks for clearing TanStack Query cache and redirecting on unrecoverable 401s.
   */
  function registerCallbacks(callbacks: {
    onClearQueryCache?: () => void;
    onSessionExpired?: () => void;
  }): void {
    clearQueryCacheCallback = callbacks.onClearQueryCache;
    sessionExpiredCallback = callbacks.onSessionExpired;
  }

  /**
   * Fetch wrapper passed to openapi-fetch that injects the Bearer token in memory
   * and performs a single-flight refresh + single retry on 401 responses.
   */
  async function authenticatedFetch(
    input: RequestInfo | URL,
    init?: RequestInit,
  ): Promise<Response> {
    const resolvedInput = resolveSameOriginInput(input);
    const baseRequest =
      resolvedInput instanceof Request ? resolvedInput : new Request(resolvedInput, init);
    const requestPathname = extractRequestPathname(baseRequest.url);
    const isPublicAuthEndpoint = PUBLIC_AUTH_PATHS.has(requestPathname);

    const retryTemplate = isPublicAuthEndpoint ? null : baseRequest.clone();

    // The token this request is sent with. If a 401 comes back after another request (or another
    // tab) already replaced it, the session is fine: retry with the newer token instead of
    // refreshing a second time.
    const tokenSentWithRequest = isPublicAuthEndpoint ? null : currentAccessToken;
    const outboundHeaders = new Headers(baseRequest.headers);
    if (tokenSentWithRequest) {
      outboundHeaders.set('Authorization', `Bearer ${tokenSentWithRequest}`);
    }

    const authorizedRequest = new Request(baseRequest, {
      headers: outboundHeaders,
      credentials: 'same-origin',
    });

    const initialResponse = await fetchImplementation(authorizedRequest);

    if (initialResponse.status !== 401 || isPublicAuthEndpoint || !retryTemplate) {
      return initialResponse;
    }

    const isTokenAlreadyReplaced =
      currentAccessToken !== null && currentAccessToken !== tokenSentWithRequest;
    const refreshedAccessToken = isTokenAlreadyReplaced
      ? currentAccessToken
      : await refreshSessionSingleFlight({ forceRefresh: false });
    if (!refreshedAccessToken) {
      sessionExpiredCallback?.();
      return initialResponse;
    }

    const retryHeaders = new Headers(retryTemplate.headers);
    retryHeaders.set('Authorization', `Bearer ${refreshedAccessToken}`);

    const retriedRequest = new Request(retryTemplate, {
      headers: retryHeaders,
      credentials: 'same-origin',
    });

    const retriedResponse = await fetchImplementation(retriedRequest);
    if (retriedResponse.status === 401) {
      clearSessionLocally();
      sessionExpiredCallback?.();
    }
    return retriedResponse;
  }

  /**
   * Subscribes to session snapshot changes (compatible with React useSyncExternalStore).
   */
  function subscribe(listener: () => void): () => void {
    subscribers.add(listener);
    return () => {
      subscribers.delete(listener);
    };
  }

  /**
   * Returns the current immutable AuthSessionSnapshot.
   */
  function getSnapshot(): AuthSessionSnapshot {
    return snapshot;
  }

  /**
   * Returns the current access token strictly for verification in unit tests.
   */
  function hasAccessToken(): boolean {
    return currentAccessToken !== null;
  }

  /**
   * Closes the BroadcastChannel and resets in-memory session state for isolated tests.
   */
  function destroyForTests(): void {
    if (broadcastChannel) {
      broadcastChannel.removeEventListener('message', handleChannelMessage);
      broadcastChannel.close();
      broadcastChannel = null;
    }
    currentAccessToken = null;
    pendingJoinToken = null;
    activeInTabRefreshPromise = null;
    bootstrapPromise = null;
    subscribers.clear();
  }

  /**
   * Resets the singleton coordinator back to its initial loading state between test cases.
   */
  function resetForTests(initialStatus: AuthSessionStatus = 'loading'): void {
    currentAccessToken = null;
    pendingJoinToken = null;
    activeInTabRefreshPromise = null;
    bootstrapPromise = null;
    snapshot = {
      status: initialStatus,
      tenant: null,
      tenants: [],
      hasPendingJoinToken: false,
    };
    notifySubscribers();
  }

  return {
    authenticatedFetch,
    bootstrapSession,
    refreshSessionSingleFlight,
    applyAuthenticatedSession,
    applySelectedTenantSession,
    clearSessionLocally,
    setPendingJoinToken,
    getPendingJoinToken,
    registerCallbacks,
    subscribe,
    getSnapshot,
    hasAccessToken,
    destroyForTests,
    resetForTests,
  };
}

/**
 * Default application-wide in-memory auth session coordinator.
 */
export const defaultAuthCoordinator = createAuthSessionCoordinator();
