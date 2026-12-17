import { cleanup, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import {
  MASTER_STATUS_ASSIGNED_ID,
  SAMPLE_ACCESS_CRM_ADMIN,
  SAMPLE_ACCESS_INQUIRIES_ADMIN,
  SAMPLE_ACCESS_INQUIRIES_READ_ONLY,
  SAMPLE_INQUIRIES,
  SAMPLE_INQUIRY_SUMMARY,
  SAMPLE_MEMBERS,
  SAMPLE_PAGES_WITH_INQUIRIES,
  SAMPLE_SESSION_SINGLE_TENANT,
} from '@/mocks/fixtures';
import { problemResponse } from '@/mocks/handlers';
import { mockServer } from '@/mocks/server';
import { renderAppAtUrl } from '@/test/render-app';

const PRIYA_MEMBER_ID = '66666666-6666-4666-8666-666666666661';

/**
 * Configures authenticated MSW session, access rights, and page registry with INQUIRIES included.
 */
function signInForInquiries(access = SAMPLE_ACCESS_INQUIRIES_ADMIN) {
  mockServer.use(
    http.post('/api/v1/auth/refresh', () => HttpResponse.json(SAMPLE_SESSION_SINGLE_TENANT)),
    http.get('/api/v1/me/access', () => HttpResponse.json(access)),
    http.get('/api/v1/pages', () => HttpResponse.json(SAMPLE_PAGES_WITH_INQUIRIES)),
  );
}

describe('Inquiries list (/inquiries)', () => {
  it('IQF-1: loads /api/v1/inquiries once with page=0&size=20 and /summary with tile totals', async () => {
    signInForInquiries(SAMPLE_ACCESS_INQUIRIES_ADMIN);
    const listRequests: URL[] = [];
    let summaryRequestCount = 0;

    mockServer.use(
      http.get('/api/v1/inquiries/summary', () => {
        summaryRequestCount += 1;
        return HttpResponse.json(SAMPLE_INQUIRY_SUMMARY);
      }),
      http.get('/api/v1/inquiries', ({ request }) => {
        listRequests.push(new URL(request.url));
        return HttpResponse.json({
          content: SAMPLE_INQUIRIES,
          totalElements: SAMPLE_INQUIRIES.length,
          totalPages: 1,
          currentPage: 0,
          pageSize: 20,
        });
      }),
    );

    renderAppAtUrl('/inquiries');

    expect(await screen.findByRole('heading', { name: 'Inquiries' })).toBeInTheDocument();
    expect(await screen.findByText('INQ-000042')).toBeInTheDocument();

    expect(summaryRequestCount).toBe(1);
    expect(listRequests).toHaveLength(1);
    const query = listRequests[0]?.searchParams;
    expect(query?.get('page')).toBe('0');
    expect(query?.get('size')).toBe('20');
    expect(query?.get('category')).toBeNull();
    expect(query?.get('status')).toBeNull();
    expect(query?.get('q')).toBeNull();
    expect(query?.get('assigneeId')).toBeNull();
    expect(query?.get('sortBy')).toBeNull();
    expect(query?.get('sortDirection')).toBeNull();

    const summaryRegion = screen.getByRole('region', { name: 'Inquiry summary counts' });
    const allTile = within(summaryRegion).getByRole('button', { name: /All/ });
    expect(allTile).toHaveAttribute('aria-pressed', 'true');
    expect(allTile).toHaveTextContent('3');
    expect(within(summaryRegion).getByRole('button', { name: /Converted/ })).toHaveTextContent('0');
  });

  it('IQF-2: syncs category tiles and status chips with URL and ignores unknown sortBy/category', async () => {
    signInForInquiries(SAMPLE_ACCESS_INQUIRIES_ADMIN);
    const user = userEvent.setup();
    const recordedUrls: URL[] = [];

    mockServer.use(
      http.get('/api/v1/inquiries', ({ request }) => {
        recordedUrls.push(new URL(request.url));
        return HttpResponse.json({
          content: SAMPLE_INQUIRIES,
          totalElements: SAMPLE_INQUIRIES.length,
          totalPages: 1,
          currentPage: 0,
          pageSize: 20,
        });
      }),
    );

    renderAppAtUrl('/inquiries');
    await screen.findByText('INQ-000042');

    await user.click(screen.getByRole('button', { name: /Active/ }));
    await waitFor(() => expect(window.location.search).toContain('category=ACTIVE'));
    expect(recordedUrls.at(-1)?.searchParams.get('category')).toBe('ACTIVE');

    const chipsGroup = screen.getByRole('group', { name: 'Filter by inquiry status' });
    await user.click(within(chipsGroup).getByRole('button', { name: /Assigned/ }));
    await waitFor(() =>
      expect(window.location.search).toContain(`status=${MASTER_STATUS_ASSIGNED_ID}`),
    );
    expect(recordedUrls.at(-1)?.searchParams.get('category')).toBe('ACTIVE');
    expect(recordedUrls.at(-1)?.searchParams.get('status')).toBe(MASTER_STATUS_ASSIGNED_ID);

    recordedUrls.length = 0;
    cleanup();
    renderAppAtUrl('/inquiries?category=BOGUS&sortBy=status');
    await screen.findByText('INQ-000042');
    expect(recordedUrls).toHaveLength(1);
    expect(recordedUrls[0]?.searchParams.get('category')).toBeNull();
    expect(recordedUrls[0]?.searchParams.get('sortBy')).toBeNull();
  });

  it('IQF-3: debounces search input and preserves % and _ characters as typed', async () => {
    signInForInquiries(SAMPLE_ACCESS_INQUIRIES_ADMIN);
    const user = userEvent.setup();
    const recordedQueries: (string | null)[] = [];

    mockServer.use(
      http.get('/api/v1/inquiries', ({ request }) => {
        recordedQueries.push(new URL(request.url).searchParams.get('q'));
        return HttpResponse.json({
          content: SAMPLE_INQUIRIES,
          totalElements: SAMPLE_INQUIRIES.length,
          totalPages: 1,
          currentPage: 0,
          pageSize: 20,
        });
      }),
    );

    renderAppAtUrl('/inquiries');
    await screen.findByText('INQ-000042');
    recordedQueries.length = 0;

    const searchInput = screen.getByLabelText('Search');
    await user.type(searchInput, '100%_deal');

    await waitFor(() => expect(recordedQueries).toEqual(['100%_deal']));
    expect(window.location.search).toContain('q=100%25_deal');
  });

  it('IQF-4: hides assignee filter and ignores URL assigneeId without USERS read; applies it with USERS read', async () => {
    signInForInquiries(SAMPLE_ACCESS_INQUIRIES_READ_ONLY);
    const nonAdminAssigneeParams: (string | null)[] = [];
    let membersRequestedCount = 0;

    mockServer.use(
      http.get('/api/v1/members', () => {
        membersRequestedCount += 1;
        return HttpResponse.json(SAMPLE_MEMBERS);
      }),
      http.get('/api/v1/inquiries', ({ request }) => {
        nonAdminAssigneeParams.push(new URL(request.url).searchParams.get('assigneeId'));
        return HttpResponse.json({
          content: SAMPLE_INQUIRIES,
          totalElements: SAMPLE_INQUIRIES.length,
          totalPages: 1,
          currentPage: 0,
          pageSize: 20,
        });
      }),
    );

    renderAppAtUrl(`/inquiries?assigneeId=${PRIYA_MEMBER_ID}`);
    await screen.findByText('INQ-000042');
    expect(screen.queryByLabelText('Assignee')).not.toBeInTheDocument();
    expect(membersRequestedCount).toBe(0);
    expect(nonAdminAssigneeParams).toEqual([null]);

    cleanup();
    signInForInquiries(SAMPLE_ACCESS_INQUIRIES_ADMIN);
    const adminAssigneeParams: (string | null)[] = [];
    mockServer.use(
      http.get('/api/v1/members', () => HttpResponse.json(SAMPLE_MEMBERS)),
      http.get('/api/v1/inquiries', ({ request }) => {
        const assigneeId = new URL(request.url).searchParams.get('assigneeId');
        adminAssigneeParams.push(assigneeId);
        const filtered = assigneeId === PRIYA_MEMBER_ID ? [SAMPLE_INQUIRIES[1]!] : SAMPLE_INQUIRIES;
        return HttpResponse.json({
          content: filtered,
          totalElements: filtered.length,
          totalPages: 1,
          currentPage: 0,
          pageSize: 20,
        });
      }),
    );

    const user = userEvent.setup();
    renderAppAtUrl('/inquiries');
    const assigneeSelect = await screen.findByLabelText('Assignee');
    expect(await within(assigneeSelect).findByText('Priya Nair')).toBeInTheDocument();
    expect(within(assigneeSelect).queryByText('admin@acme.test')).not.toBeInTheDocument();
    expect(within(assigneeSelect).getByText('Unknown member')).toBeInTheDocument();

    await user.selectOptions(assigneeSelect, PRIYA_MEMBER_ID);
    await waitFor(() => expect(window.location.search).toContain(`assigneeId=${PRIYA_MEMBER_ID}`));
    await waitFor(() => expect(screen.queryByText('INQ-000042')).not.toBeInTheDocument());
    expect(screen.getByText('INQ-000041')).toBeInTheDocument();

    await user.selectOptions(assigneeSelect, '');
    await waitFor(() => expect(window.location.search).not.toContain('assigneeId'));
    expect(await screen.findByText('INQ-000042')).toBeInTheDocument();
    expect(adminAssigneeParams).toEqual([null, PRIYA_MEMBER_ID]);
  });

  it('IQF-13 & empty/error states: enforces INQUIRIES access, hides write controls for Read-only, and renders empty/error states', async () => {
    signInForInquiries(SAMPLE_ACCESS_CRM_ADMIN);
    renderAppAtUrl('/inquiries');
    expect(await screen.findByRole('heading', { name: 'Access restricted' })).toBeInTheDocument();
    const restrictedNav = screen.getByRole('navigation', { name: 'Primary navigation' });
    expect(
      within(restrictedNav).queryByRole('link', { name: 'Inquiries' }),
    ).not.toBeInTheDocument();

    cleanup();
    signInForInquiries(SAMPLE_ACCESS_INQUIRIES_READ_ONLY);
    mockServer.use(
      http.get('/api/v1/inquiries', () =>
        problemResponse(500, { code: 'INTERNAL_ERROR', title: 'Server error' }),
      ),
    );
    renderAppAtUrl('/inquiries');
    const alertBanner = await screen.findByRole('alert');
    expect(alertBanner).toHaveTextContent(/unexpected server error/i);
    const readOnlyNav = screen.getByRole('navigation', { name: 'Primary navigation' });
    expect(within(readOnlyNav).getByRole('link', { name: 'Inquiries' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'New inquiry' })).not.toBeInTheDocument();

    const user = userEvent.setup();
    mockServer.use(
      http.get('/api/v1/inquiries', () =>
        HttpResponse.json({
          content: [],
          totalElements: 0,
          totalPages: 1,
          currentPage: 0,
          pageSize: 20,
        }),
      ),
    );
    await user.click(screen.getByRole('button', { name: 'Retry' }));
    expect(await screen.findByText('No inquiries yet')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'New inquiry' })).not.toBeInTheDocument();
  });
});
