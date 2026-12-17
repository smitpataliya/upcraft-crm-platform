import { http, HttpResponse, type HttpHandler } from 'msw';
import type { FollowUpQueuePageResponse } from '@/features/follow-ups/follow-ups-api';
import type { components } from '@/lib/api/schema.generated';
import type { ProblemDetail } from '@/lib/problem';
import {
  SAMPLE_ACCESS_ADMIN,
  SAMPLE_BUSINESS_SUMMARY,
  SAMPLE_BUSINESSES,
  SAMPLE_CONTACTS,
  SAMPLE_FOLLOW_UPS,
  SAMPLE_INQUIRIES,
  SAMPLE_INQUIRY_ASSIGNMENTS,
  SAMPLE_INQUIRY_COMMUNICATIONS,
  SAMPLE_INQUIRY_NOTES,
  SAMPLE_INQUIRY_SUMMARY,
  SAMPLE_INQUIRY_TIMELINE_EVENTS,
  SAMPLE_MASTER_ITEMS_BY_TYPE,
  SAMPLE_MASTER_TYPES,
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
  http.get('/api/v1/master-types', () => {
    return HttpResponse.json(SAMPLE_MASTER_TYPES);
  }),
  http.get('/api/v1/masters/:typeCode/items', ({ params, request }) => {
    const typeCode = String(params.typeCode ?? '');
    const items = SAMPLE_MASTER_ITEMS_BY_TYPE[typeCode] ?? [];
    const activeFilter = new URL(request.url).searchParams.get('active');
    const filteredItems = items.filter((masterItem) => {
      if (activeFilter === 'true') {
        return masterItem.active;
      }
      if (activeFilter === 'false') {
        return !masterItem.active;
      }
      return true;
    });
    return HttpResponse.json(filteredItems);
  }),
  http.post('/api/v1/masters/:typeCode/items', async ({ params, request }) => {
    const typeCode = String(params.typeCode ?? '');
    const payload = (await request.json()) as {
      code?: string;
      label: string;
      category?: string;
      color?: string;
      sortOrder?: number;
    };
    const generatedCode =
      payload.code ??
      payload.label
        .trim()
        .toUpperCase()
        .replace(/[^A-Z0-9]+/g, '_');
    return HttpResponse.json({
      id: 'aaaa1111-1111-4111-8111-111111111199',
      typeCode,
      code: generatedCode,
      label: payload.label,
      category: payload.category ?? null,
      color: payload.color ?? null,
      sortOrder: payload.sortOrder ?? 100,
      system: false,
      active: true,
      createdAt: '2026-12-17T08:10:00Z',
      updatedAt: '2026-12-17T08:10:00Z',
      version: 0,
    });
  }),
  http.patch('/api/v1/masters/:typeCode/items/:itemId', async ({ params, request }) => {
    const typeCode = String(params.typeCode ?? '');
    const itemId = String(params.itemId ?? '');
    const payload = (await request.json()) as {
      code: string;
      label: string;
      category?: string;
      color?: string;
      sortOrder: number;
      version: number;
    };
    const existing = (SAMPLE_MASTER_ITEMS_BY_TYPE[typeCode] ?? []).find(
      (masterItem) => masterItem.id === itemId,
    );
    return HttpResponse.json({
      ...(existing ?? {
        id: itemId,
        typeCode,
        system: false,
        active: true,
        createdAt: '2026-12-17T08:00:00Z',
      }),
      code: payload.code,
      label: payload.label,
      category: payload.category ?? null,
      color: payload.color ?? null,
      sortOrder: payload.sortOrder,
      updatedAt: '2026-12-17T08:15:00Z',
      version: payload.version + 1,
    });
  }),
  http.post('/api/v1/masters/:typeCode/items/:itemId/deactivate', ({ params }) => {
    const typeCode = String(params.typeCode ?? '');
    const itemId = String(params.itemId ?? '');
    const existing = (SAMPLE_MASTER_ITEMS_BY_TYPE[typeCode] ?? [])[0];
    return HttpResponse.json({
      ...existing,
      id: itemId,
      active: false,
      version: (existing?.version ?? 0) + 1,
    });
  }),
  http.post('/api/v1/masters/:typeCode/items/:itemId/reactivate', ({ params }) => {
    const typeCode = String(params.typeCode ?? '');
    const itemId = String(params.itemId ?? '');
    const existing = (SAMPLE_MASTER_ITEMS_BY_TYPE[typeCode] ?? [])[0];
    return HttpResponse.json({
      ...existing,
      id: itemId,
      active: true,
      version: (existing?.version ?? 0) + 1,
    });
  }),
  http.post('/api/v1/masters/:typeCode/reorder', async ({ params, request }) => {
    const typeCode = String(params.typeCode ?? '');
    const payload = (await request.json()) as { orderedItemIds: string[] };
    const items = SAMPLE_MASTER_ITEMS_BY_TYPE[typeCode] ?? [];
    const itemsById = new Map(items.map((masterItem) => [masterItem.id, masterItem]));
    const reordered = payload.orderedItemIds
      .map((itemId, index) => {
        const matched = itemsById.get(itemId);
        return matched ? { ...matched, sortOrder: (index + 1) * 10 } : null;
      })
      .filter((masterItem) => masterItem !== null);
    return HttpResponse.json(reordered);
  }),
  http.delete('/api/v1/masters/:typeCode/items/:itemId', () => {
    return new HttpResponse(null, { status: 200 });
  }),
  http.get('/api/v1/follow-ups', ({ request }) => {
    const requestUrl = new URL(request.url);
    const bucketParam = requestUrl.searchParams.get('bucket')?.toLowerCase();
    const assigneeIdParam = requestUrl.searchParams.get('assigneeId');
    const pageNumber = Number(requestUrl.searchParams.get('page') ?? '0');
    const pageSize = Number(requestUrl.searchParams.get('size') ?? '20');

    const matchingItems = SAMPLE_FOLLOW_UPS.filter((followUpItem) => {
      if (assigneeIdParam && followUpItem.assigneeUserId !== assigneeIdParam) {
        return false;
      }
      if (bucketParam === 'overdue') {
        return followUpItem.overdue;
      }
      if (bucketParam === 'today') {
        return !followUpItem.overdue && followUpItem.id.endsWith('02');
      }
      if (bucketParam === 'upcoming') {
        return !followUpItem.overdue && followUpItem.id.endsWith('03');
      }
      return true;
    });

    const startOffset = pageNumber * pageSize;
    const pagedContent = matchingItems.slice(startOffset, startOffset + pageSize);
    const payload: FollowUpQueuePageResponse = {
      content: pagedContent,
      totalElements: matchingItems.length,
      totalPages: Math.max(1, Math.ceil(matchingItems.length / pageSize)),
      currentPage: pageNumber,
      pageSize,
    };

    return HttpResponse.json(
      payload as unknown as components['schemas']['PageResponseDTOFollowUpResponseDTO'],
    );
  }),
  http.get('/api/v1/inquiries', ({ request }) => {
    const requestUrl = new URL(request.url);
    const categoryParam = requestUrl.searchParams.get('category')?.toUpperCase();
    const statusParam = requestUrl.searchParams.get('status');
    const searchQuery = requestUrl.searchParams.get('q')?.trim().toLowerCase() ?? '';
    const pageNumber = Number(requestUrl.searchParams.get('page') ?? '0');
    const pageSize = Number(requestUrl.searchParams.get('size') ?? '20');

    const matchingInquiries = SAMPLE_INQUIRIES.filter((inquiry) => {
      if (categoryParam && inquiry.status.category?.toUpperCase() !== categoryParam) {
        return false;
      }
      if (statusParam && inquiry.status.id !== statusParam) {
        return false;
      }
      if (searchQuery.length > 0) {
        const haystack =
          `${inquiry.number} ${inquiry.requesterName} ${inquiry.requesterEmail} ${inquiry.subject} ${inquiry.companyName ?? ''}`.toLowerCase();
        return haystack.includes(searchQuery);
      }
      return true;
    });

    const startOffset = pageNumber * pageSize;
    return HttpResponse.json({
      content: matchingInquiries.slice(startOffset, startOffset + pageSize),
      totalElements: matchingInquiries.length,
      totalPages: Math.max(1, Math.ceil(matchingInquiries.length / pageSize)),
      currentPage: pageNumber,
      pageSize,
    });
  }),
  http.get('/api/v1/inquiries/summary', () => {
    return HttpResponse.json(SAMPLE_INQUIRY_SUMMARY);
  }),
  http.get('/api/v1/inquiries/:inquiryId', ({ params }) => {
    const matched = SAMPLE_INQUIRIES.find((inquiry) => inquiry.id === params.inquiryId);
    if (!matched) {
      return problemResponse(404, { code: 'RESOURCE_NOT_FOUND', title: 'Not found' });
    }
    return HttpResponse.json(matched);
  }),
  http.post('/api/v1/inquiries', async ({ request }) => {
    const payload = (await request.json()) as {
      requesterName: string;
      requesterEmail: string;
      requesterPhone?: string;
      companyName?: string;
      businessId?: string;
      queryTypeItemId: string;
      subject: string;
      message: string;
    };
    return HttpResponse.json(
      {
        ...SAMPLE_INQUIRIES[0],
        id: '99991111-1111-4111-8111-111111111199',
        number: 'INQ-000099',
        source: 'MANUAL',
        requesterName: payload.requesterName,
        requesterEmail: payload.requesterEmail.toLowerCase(),
        requesterPhone: payload.requesterPhone ?? null,
        companyName: payload.companyName ?? null,
        businessId: payload.businessId ?? null,
        businessName: payload.businessId ? 'Acme Industrial Ltd' : null,
        subject: payload.subject,
        message: payload.message,
        version: 0,
      },
      { status: 201 },
    );
  }),
  http.patch('/api/v1/inquiries/:inquiryId', async ({ params, request }) => {
    const payload = (await request.json()) as {
      businessId?: string;
      queryTypeItemId: string;
      companyName?: string;
      version: number;
    };
    const matched = SAMPLE_INQUIRIES.find((inquiry) => inquiry.id === params.inquiryId);
    if (!matched) {
      return problemResponse(404, { code: 'RESOURCE_NOT_FOUND', title: 'Not found' });
    }
    return HttpResponse.json({
      ...matched,
      businessId: payload.businessId ?? null,
      businessName: payload.businessId ? 'Acme Industrial Ltd' : null,
      companyName: payload.companyName ?? null,
      version: payload.version + 1,
    });
  }),
  http.get('/api/v1/inquiries/:inquiryId/notes', ({ request }) => {
    const requestUrl = new URL(request.url);
    return HttpResponse.json({
      content: SAMPLE_INQUIRY_NOTES,
      totalElements: SAMPLE_INQUIRY_NOTES.length,
      totalPages: 1,
      currentPage: Number(requestUrl.searchParams.get('page') ?? '0'),
      pageSize: Number(requestUrl.searchParams.get('size') ?? '20'),
    });
  }),
  http.get('/api/v1/inquiries/:inquiryId/assignments', () => {
    return HttpResponse.json(SAMPLE_INQUIRY_ASSIGNMENTS);
  }),
  http.get('/api/v1/inquiries/:inquiryId/follow-ups', ({ request }) => {
    const requestUrl = new URL(request.url);
    const parentFollowUps = SAMPLE_FOLLOW_UPS.slice(0, 1);
    return HttpResponse.json({
      content: parentFollowUps,
      totalElements: parentFollowUps.length,
      totalPages: 1,
      currentPage: Number(requestUrl.searchParams.get('page') ?? '0'),
      pageSize: Number(requestUrl.searchParams.get('size') ?? '20'),
    });
  }),
  http.get('/api/v1/inquiries/:inquiryId/communications', ({ request }) => {
    const requestUrl = new URL(request.url);
    return HttpResponse.json({
      content: SAMPLE_INQUIRY_COMMUNICATIONS,
      totalElements: SAMPLE_INQUIRY_COMMUNICATIONS.length,
      totalPages: 1,
      currentPage: Number(requestUrl.searchParams.get('page') ?? '0'),
      pageSize: Number(requestUrl.searchParams.get('size') ?? '20'),
    });
  }),
  http.get('/api/v1/inquiries/:inquiryId/timeline', () => {
    return HttpResponse.json({
      content: SAMPLE_INQUIRY_TIMELINE_EVENTS,
      nextCursor: null,
      pageSize: 20,
    });
  }),
];
