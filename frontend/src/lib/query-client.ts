import { MutationCache, QueryCache, QueryClient } from '@tanstack/react-query';
import { queryKeys } from '@/lib/query-keys';
import { ApiProblemError } from '@/lib/problem';

const DEFAULT_QUERY_STALE_TIME_MS = 30_000;
const MAX_QUERY_RETRIES = 1;

/**
 * Retries a failed query once, but only for failures that may be temporary (network errors, 5xx).
 * A 4xx answer (403, 404, 409, 429...) is the server's decision and repeating it only slows the
 * error page down.
 */
export function shouldRetryQuery(failureCount: number, error: unknown): boolean {
  if (error instanceof ApiProblemError && error.status >= 400 && error.status < 500) {
    return false;
  }
  return failureCount < MAX_QUERY_RETRIES;
}

/**
 * Creates a QueryClient configured with explicit staleTime and conservative retries.
 * When the server answers ACCESS_DENIED the person's rights changed since they were loaded
 * (an Admin edited the role), so the rights are reloaded and the menu and buttons follow.
 */
export function createAppQueryClient(): QueryClient {
  const reloadRightsOnAccessDenied = (error: unknown, failedKey?: readonly unknown[]) => {
    const isAccessDenied =
      error instanceof ApiProblemError && error.status === 403 && error.code === 'ACCESS_DENIED';
    // The rights request itself failing must not trigger another rights request.
    const isRightsRequest = failedKey?.[0] === 'me';
    if (isAccessDenied && !isRightsRequest) {
      void queryClient.invalidateQueries({ queryKey: queryKeys.myAccess() });
    }
  };

  const queryClient: QueryClient = new QueryClient({
    queryCache: new QueryCache({
      onError: (error, query) => reloadRightsOnAccessDenied(error, query.queryKey),
    }),
    mutationCache: new MutationCache({
      onError: (error) => reloadRightsOnAccessDenied(error),
    }),
    defaultOptions: {
      queries: {
        staleTime: DEFAULT_QUERY_STALE_TIME_MS,
        retry: shouldRetryQuery,
        refetchOnWindowFocus: false,
      },
      mutations: {
        retry: false,
      },
    },
  });
  return queryClient;
}
