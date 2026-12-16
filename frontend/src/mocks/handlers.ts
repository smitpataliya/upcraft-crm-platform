import { http, HttpResponse, type HttpHandler } from 'msw';
import type { ProblemDetail } from '@/lib/problem';
import {
  SAMPLE_ACCESS_ADMIN,
  SAMPLE_BUSINESS_SUMMARY,
  SAMPLE_BUSINESSES,
  SAMPLE_CONTACTS,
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
  http.get('/api/v1/businesses', ({ request }) => {
    const requestUrl = new URL(request.url);
    const activeFilter = requestUrl.searchParams.get('active');
    const searchQuery = requestUrl.searchParams.get('q')?.trim().toLowerCase() ?? '';
    const filteredBusinesses = SAMPLE_BUSINESSES.filter((businessItem) => {
      if (activeFilter === 'true' && !businessItem.active) {
        return false;
      }
      if (activeFilter === 'false' && businessItem.active) {
        return false;
      }
      if (searchQuery.length > 0) {
        const haystack =
          `${businessItem.name} ${businessItem.city ?? ''} ${businessItem.industry ?? ''} ${businessItem.code ?? ''}`.toLowerCase();
        return haystack.includes(searchQuery);
      }
      return true;
    });
    return HttpResponse.json({
      content: filteredBusinesses,
      totalElements: filteredBusinesses.length,
      totalPages: Math.max(1, Math.ceil(filteredBusinesses.length / 20)),
      currentPage: Number(requestUrl.searchParams.get('page') ?? '0'),
      pageSize: Number(requestUrl.searchParams.get('size') ?? '20'),
    });
  }),
  http.get('/api/v1/businesses/:businessId', ({ params }) => {
    const matchedBusiness =
      SAMPLE_BUSINESSES.find((businessItem) => businessItem.id === params.businessId) ??
      SAMPLE_BUSINESSES[0];
    return HttpResponse.json(matchedBusiness);
  }),
  http.get('/api/v1/businesses/:businessId/summary', () => {
    return HttpResponse.json(SAMPLE_BUSINESS_SUMMARY);
  }),
  http.get('/api/v1/businesses/:businessId/contacts', ({ params }) => {
    const businessContacts = SAMPLE_CONTACTS.filter(
      (contactItem) => contactItem.businessId === params.businessId,
    );
    return HttpResponse.json(businessContacts);
  }),
  http.post('/api/v1/businesses', async ({ request }) => {
    const payload = (await request.json()) as { name: string };
    return HttpResponse.json(
      {
        ...SAMPLE_BUSINESSES[0],
        id: '88888888-8888-4888-8888-888888888899',
        name: payload.name,
        version: 0,
      },
      { status: 201 },
    );
  }),
  http.patch('/api/v1/businesses/:businessId', async ({ params, request }) => {
    const payload = (await request.json()) as { name?: string; version: number };
    const matchedBusiness =
      SAMPLE_BUSINESSES.find((businessItem) => businessItem.id === params.businessId) ??
      SAMPLE_BUSINESSES[0];
    return HttpResponse.json({
      ...matchedBusiness,
      name: payload.name ?? matchedBusiness?.name ?? 'Business',
      version: payload.version + 1,
    });
  }),
  http.post('/api/v1/businesses/:businessId/deactivate', ({ params }) => {
    const matchedBusiness =
      SAMPLE_BUSINESSES.find((businessItem) => businessItem.id === params.businessId) ??
      SAMPLE_BUSINESSES[0];
    return HttpResponse.json({
      ...matchedBusiness,
      active: false,
      version: (matchedBusiness?.version ?? 0) + 1,
    });
  }),
  http.post('/api/v1/businesses/:businessId/activate', ({ params }) => {
    const matchedBusiness =
      SAMPLE_BUSINESSES.find((businessItem) => businessItem.id === params.businessId) ??
      SAMPLE_BUSINESSES[0];
    return HttpResponse.json({
      ...matchedBusiness,
      active: true,
      version: (matchedBusiness?.version ?? 0) + 1,
    });
  }),
  http.delete('/api/v1/businesses/:businessId', () => {
    return new HttpResponse(null, { status: 204 });
  }),
  http.get('/api/v1/contacts', ({ request }) => {
    const requestUrl = new URL(request.url);
    const activeFilter = requestUrl.searchParams.get('active');
    const businessIdFilter = requestUrl.searchParams.get('businessId');
    const unsubscribedFilter = requestUrl.searchParams.get('emailUnsubscribed');
    const searchQuery = requestUrl.searchParams.get('q')?.trim().toLowerCase() ?? '';
    const filteredContacts = SAMPLE_CONTACTS.filter((contactItem) => {
      if (activeFilter === 'true' && !contactItem.active) {
        return false;
      }
      if (activeFilter === 'false' && contactItem.active) {
        return false;
      }
      if (businessIdFilter && contactItem.businessId !== businessIdFilter) {
        return false;
      }
      if (unsubscribedFilter === 'true' && !contactItem.emailUnsubscribed) {
        return false;
      }
      if (unsubscribedFilter === 'false' && contactItem.emailUnsubscribed) {
        return false;
      }
      if (searchQuery.length > 0) {
        const haystack =
          `${contactItem.fullName} ${contactItem.title} ${contactItem.businessName} ${contactItem.email ?? ''}`.toLowerCase();
        return haystack.includes(searchQuery);
      }
      return true;
    });
    return HttpResponse.json({
      content: filteredContacts,
      totalElements: filteredContacts.length,
      totalPages: Math.max(1, Math.ceil(filteredContacts.length / 20)),
      currentPage: Number(requestUrl.searchParams.get('page') ?? '0'),
      pageSize: Number(requestUrl.searchParams.get('size') ?? '20'),
    });
  }),
  http.post('/api/v1/contacts', async ({ request }) => {
    const payload = (await request.json()) as {
      businessId: string;
      fullName: string;
      title: string;
      responsibility: string;
    };
    return HttpResponse.json(
      {
        ...SAMPLE_CONTACTS[0],
        id: '99999999-9999-4999-9999-999999999999',
        businessId: payload.businessId,
        fullName: payload.fullName,
        title: payload.title,
        responsibility: payload.responsibility,
        version: 0,
      },
      { status: 201 },
    );
  }),
  http.patch('/api/v1/contacts/:contactId', async ({ params, request }) => {
    const payload = (await request.json()) as { fullName?: string; version: number };
    const matchedContact =
      SAMPLE_CONTACTS.find((contactItem) => contactItem.id === params.contactId) ??
      SAMPLE_CONTACTS[0];
    return HttpResponse.json({
      ...matchedContact,
      fullName: payload.fullName ?? matchedContact?.fullName ?? 'Contact',
      version: payload.version + 1,
    });
  }),
  http.delete('/api/v1/contacts/:contactId', () => {
    return new HttpResponse(null, { status: 204 });
  }),
];
