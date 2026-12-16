import createClient from 'openapi-fetch';
import type { paths } from '@/lib/api/schema.generated';
import { parseProblemResponse } from '@/lib/problem';
import { defaultAuthCoordinator } from '@/features/auth/auth-session';

/**
 * Creates a typed openapi-fetch client bound to same-origin credentials and custom fetch middleware.
 */
export function createApiClient(fetchImplementation: typeof fetch) {
  const sameOriginBaseUrl = typeof window !== 'undefined' ? window.location.origin : '';
  return createClient<paths>({
    baseUrl: sameOriginBaseUrl,
    credentials: 'same-origin',
    fetch: fetchImplementation,
  });
}

/**
 * Primary application API client using in-memory Bearer injection and single-flight 401 refresh.
 */
export const apiClient = createApiClient(defaultAuthCoordinator.authenticatedFetch);

/**
 * Unwraps an openapi-fetch JSON response, throwing an ApiProblemError on any non-2xx outcome.
 * Does not branch on documented status codes (200 vs 201) per OpenAPI snapshot rules.
 */
export function unwrapJsonResponse<TData>(result: {
  data?: TData;
  error?: unknown;
  response: Response;
}): TData {
  if (!result.response.ok || result.error !== undefined || result.data === undefined) {
    throw parseProblemResponse(result.response, result.error);
  }
  return result.data;
}

/**
 * Verifies an openapi-fetch void/204 response succeeded, throwing ApiProblemError otherwise.
 */
export function unwrapVoidResponse(result: { error?: unknown; response: Response }): void {
  if (!result.response.ok || result.error !== undefined) {
    throw parseProblemResponse(result.response, result.error);
  }
}
