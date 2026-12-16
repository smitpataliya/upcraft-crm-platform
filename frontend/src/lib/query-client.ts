import { MutationCache, QueryCache, QueryClient } from '@tanstack/react-query';
import { queryKeys } from '@/lib/query-keys';
import { ApiProblemError } from '@/lib/problem';

const DEFAULT_QUERY_STALE_TIME_MS = 30_000;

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
        retry: 1,
        refetchOnWindowFocus: false,
      },
      mutations: {
        retry: false,
      },
    },
  });
  return queryClient;
}
