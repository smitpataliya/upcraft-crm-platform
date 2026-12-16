import { http, HttpResponse, type HttpHandler } from 'msw';
import type { ProblemDetail } from '@/lib/problem';
import {
  SAMPLE_ACCESS_ADMIN,
  SAMPLE_ME_ADMIN,
  SAMPLE_MEMBERS,
  SAMPLE_PAGES,
  SAMPLE_ROLES,
  SAMPLE_SESSION_SINGLE_TENANT,
} from '@/mocks/fixtures';

/**
 * Helper building an RFC 9457 problem+json HttpResponse for MSW mocks.
 */
export function problemResponse(
  status: number,
  problem: ProblemDetail,
  headers?: Record<string, string>,
): HttpResponse<ProblemDetail> {
  return HttpResponse.json(
    {
      status,
      traceId: problem.traceId ?? 'test-trace-001',
      ...problem,
    },
    {
      status,
      headers: {
        'Content-Type': 'application/problem+json',
        ...headers,
      },
    },
  );
}

/**
 * Default MSW request handlers returning standard authenticated admin data (unauthenticated on refresh by default).
 */
export const defaultMockHandlers: HttpHandler[] = [
  http.post('/api/v1/auth/refresh', () => {
    return problemResponse(401, {
      title: 'Session expired',
      code: 'INVALID_REFRESH_TOKEN',
    });
  }),
  http.post('/api/v1/auth/login', () => {
    return HttpResponse.json(SAMPLE_SESSION_SINGLE_TENANT);
  }),
  http.post('/api/v1/auth/logout', () => {
    return new HttpResponse(null, { status: 204 });
  }),
  http.post('/api/v1/auth/select-tenant', () => {
    return HttpResponse.json(SAMPLE_SESSION_SINGLE_TENANT);
  }),
  http.post('/api/v1/auth/accept-invitation', () => {
    return new HttpResponse(null, { status: 204 });
  }),
  http.post('/api/v1/auth/accept-invitation/signed-in', () => {
    return new HttpResponse(null, { status: 204 });
  }),
  http.get('/api/v1/me', () => {
    return HttpResponse.json(SAMPLE_ME_ADMIN);
  }),
  http.get('/api/v1/me/access', () => {
    return HttpResponse.json(SAMPLE_ACCESS_ADMIN);
  }),
  http.get('/api/v1/pages', () => {
    return HttpResponse.json(SAMPLE_PAGES);
  }),
  http.get('/api/v1/members', () => {
    return HttpResponse.json(SAMPLE_MEMBERS);
  }),
  http.get('/api/v1/roles', () => {
    return HttpResponse.json(SAMPLE_ROLES);
  }),
];
