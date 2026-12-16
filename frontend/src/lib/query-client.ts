import { QueryClient } from '@tanstack/react-query';

const DEFAULT_QUERY_STALE_TIME_MS = 30_000;

/**
 * Creates a QueryClient configured with explicit staleTime and conservative retries.
 */
export function createAppQueryClient(): QueryClient {
  return new QueryClient({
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
}
