import { cleanup, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import type { FollowUpItem, FollowUpQueuePageResponse } from '@/features/follow-ups/follow-ups-api';
import type { components } from '@/lib/api/schema.generated';
import {
  SAMPLE_ACCESS_ADMIN,
  SAMPLE_ACCESS_NO_PAGES,
  SAMPLE_ACCESS_STANDARD_USER,
  SAMPLE_FOLLOW_UPS,
  SAMPLE_MEMBERS,
  SAMPLE_PAGES,
  SAMPLE_SESSION_SINGLE_TENANT,
} from '@/mocks/fixtures';
import { problemResponse } from '@/mocks/handlers';
import { mockServer } from '@/mocks/server';
import { renderAppAtUrl } from '@/test/render-app';

const UNKNOWN_MEMBER_ID = '66666666-6666-4666-8666-666666666662';
const PRIYA_MEMBER_ID = '66666666-6666-4666-8666-666666666661';

/**
 * Configures authenticated MSW session, access rights, and page registry for a test case.
 */
function signInAs(access = SAMPLE_ACCESS_ADMIN) {
  mockServer.use(
    http.post('/api/v1/auth/refresh', () => HttpResponse.json(SAMPLE_SESSION_SINGLE_TENANT)),
    http.get('/api/v1/me/access', () => HttpResponse.json(access)),
    http.get('/api/v1/pages', () => HttpResponse.json(SAMPLE_PAGES)),
  );
}

/**
 * Builds a typed empty page payload for GET /api/v1/follow-ups.
 */
function buildFollowUpPage(
  items: FollowUpItem[],
  page = 0,
  size = 20,
  totalElements = items.length,
): components['schemas']['PageResponseDTOFollowUpResponseDTO'] {
  const payload: FollowUpQueuePageResponse = {
    content: items,
    totalElements,
    totalPages: Math.max(1, Math.ceil(totalElements / size)),
    currentPage: page,
    pageSize: size,
  };
  return payload as unknown as components['schemas']['PageResponseDTOFollowUpResponseDTO'];
}

describe('My follow-ups queue (/follow-ups)', () => {
  it('Q-1: loads once with default params (no bucket, no assigneeId, page=0, size=20) and All tab selected', async () => {
    signInAs(SAMPLE_ACCESS_ADMIN);
    const capturedRequests: URL[] = [];

    mockServer.use(
      http.get('/api/v1/follow-ups', ({ request }) => {
        capturedRequests.push(new URL(request.url));
        return HttpResponse.json(buildFollowUpPage(SAMPLE_FOLLOW_UPS));
      }),
    );

    renderAppAtUrl('/follow-ups');

    expect(await screen.findByRole('heading', { name: 'My follow-ups' })).toBeInTheDocument();
    expect(await screen.findByText('Confirm enterprise pricing quote')).toBeInTheDocument();

    const allTab = screen.getByRole('tab', { name: 'All' });
    expect(allTab).toHaveAttribute('aria-selected', 'true');
    expect(screen.getByText('Aarav Mehta, Divya Shah')).toBeInTheDocument();
    expect(screen.getByText('+1')).toBeInTheDocument();
    expect(screen.getByText('Inquiry')).toBeInTheDocument();
    expect(screen.getByText('CUSTOM_RECORD')).toBeInTheDocument();
    expect(screen.getByText('Email')).toBeInTheDocument();

    expect(capturedRequests).toHaveLength(1);
    const firstQuery = capturedRequests[0]?.searchParams;
    expect(firstQuery?.get('bucket')).toBeNull();
    expect(firstQuery?.get('assigneeId')).toBeNull();
    expect(firstQuery?.get('page')).toBe('0');
    expect(firstQuery?.get('size')).toBe('20');
  });

  it('Q-2: switches bucket tabs into URL, honors URL reload, and falls back unknown bucket to All', async () => {
    signInAs(SAMPLE_ACCESS_STANDARD_USER);
    const user = userEvent.setup();
    const recordedBuckets: (string | null)[] = [];

    mockServer.use(
      http.get('/api/v1/follow-ups', ({ request }) => {
        recordedBuckets.push(new URL(request.url).searchParams.get('bucket'));
        return HttpResponse.json(buildFollowUpPage(SAMPLE_FOLLOW_UPS));
      }),
    );

    renderAppAtUrl('/follow-ups');
    await screen.findByText('Confirm enterprise pricing quote');

    await user.click(screen.getByRole('tab', { name: 'Overdue' }));
    await waitFor(() => expect(window.location.search).toBe('?bucket=overdue'));
    expect(screen.getByRole('tab', { name: 'Overdue' })).toHaveAttribute('aria-selected', 'true');

    await user.click(screen.getByRole('tab', { name: 'Today' }));
    await waitFor(() => expect(window.location.search).toBe('?bucket=today'));

    await user.click(screen.getByRole('tab', { name: 'Upcoming' }));
    await waitFor(() => expect(window.location.search).toBe('?bucket=upcoming'));

    expect(recordedBuckets).toEqual([null, 'overdue', 'today', 'upcoming']);

    recordedBuckets.length = 0;
    cleanup();
    renderAppAtUrl('/follow-ups?bucket=today');
    await waitFor(() => expect(recordedBuckets).toEqual(['today']));
    expect(screen.getByRole('tab', { name: 'Today' })).toHaveAttribute('aria-selected', 'true');

    recordedBuckets.length = 0;
    cleanup();
    renderAppAtUrl('/follow-ups?bucket=something_unknown');
    await waitFor(() => expect(recordedBuckets).toEqual([null]));
    expect(screen.getByRole('tab', { name: 'All' })).toHaveAttribute('aria-selected', 'true');
  });

  it('Q-3: trusts server overdue flag rather than calculating overdue from past scheduledAt', async () => {
    signInAs(SAMPLE_ACCESS_STANDARD_USER);

    const overdueAndPastItems: FollowUpItem[] = [
      SAMPLE_FOLLOW_UPS[0]!,
      {
        ...SAMPLE_FOLLOW_UPS[1]!,
        scheduledAt: '2018-03-01T08:00:00Z',
        overdue: false,
      },
    ];

    mockServer.use(
      http.get('/api/v1/follow-ups', () =>
        HttpResponse.json(buildFollowUpPage(overdueAndPastItems)),
      ),
    );

    renderAppAtUrl('/follow-ups');
    const overdueRowSubject = await screen.findByText('Confirm enterprise pricing quote');
    const overdueRow = overdueRowSubject.closest('tr');
    const nonOverduePastRow = screen.getByText('Send revised onboarding checklist').closest('tr');

    expect(overdueRow).not.toBeNull();
    expect(within(overdueRow!).getByText('Overdue')).toBeInTheDocument();
    expect(within(overdueRow!).getByText(/ago/)).toBeInTheDocument();

    expect(nonOverduePastRow).not.toBeNull();
    expect(within(nonOverduePastRow!).queryByText('Overdue')).not.toBeInTheDocument();
  });

  it('Q-4: paginates server-side with Next and resets page to 0 when switching buckets', async () => {
    signInAs(SAMPLE_ACCESS_STANDARD_USER);
    const user = userEvent.setup();
    const requestHistory: { page: string | null; size: string | null; bucket: string | null }[] =
      [];

    mockServer.use(
      http.get('/api/v1/follow-ups', ({ request }) => {
        const searchParams = new URL(request.url).searchParams;
        const page = Number(searchParams.get('page') ?? '0');
        requestHistory.push({
          page: searchParams.get('page'),
          size: searchParams.get('size'),
          bucket: searchParams.get('bucket'),
        });
        const items: FollowUpItem[] = Array.from({ length: page === 0 ? 20 : 5 }, (_, index) => ({
          ...SAMPLE_FOLLOW_UPS[0]!,
          id: `ffff1111-1111-4111-8111-${String(page * 20 + index + 1).padStart(12, '0')}`,
          subject: `Follow-up item ${page * 20 + index + 1}`,
        }));
        return HttpResponse.json(buildFollowUpPage(items, page, 20, 25));
      }),
    );

    renderAppAtUrl('/follow-ups');
    await screen.findByText('Follow-up item 1');

    await user.click(screen.getByRole('button', { name: 'Next' }));
    await screen.findByText('Follow-up item 21');
    expect(screen.getByText('Page 2 of 2')).toBeInTheDocument();

    await user.click(screen.getByRole('tab', { name: 'Overdue' }));
    await screen.findByText('Follow-up item 1');

    expect(requestHistory).toEqual([
      { page: '0', size: '20', bucket: null },
      { page: '1', size: '20', bucket: null },
      { page: '0', size: '20', bucket: 'overdue' },
    ]);
  });

  it('Q-5: links INQUIRY follow-ups to inquiry detail and renders plain subject when PARENT_TYPE_ROUTES has no route', async () => {
    signInAs(SAMPLE_ACCESS_STANDARD_USER);
    renderAppAtUrl('/follow-ups');

    const inquiryLink = await screen.findByRole('link', {
      name: 'Confirm enterprise pricing quote',
    });
    expect(inquiryLink).toHaveAttribute('href', '/inquiries/99991111-1111-4111-8111-111111111101');

    mockServer.use(
      http.get('/api/v1/follow-ups', () =>
        HttpResponse.json({
          content: [
            {
              ...SAMPLE_FOLLOW_UPS[0],
              id: '88881111-1111-4111-8111-111111111999',
              parentType: 'UNREGISTERED_KIND',
              subject: 'Follow up on unregistered kind',
            },
          ],
          totalElements: 1,
          totalPages: 1,
          currentPage: 0,
          pageSize: 20,
        }),
      ),
    );

    cleanup();
    renderAppAtUrl('/follow-ups');
    const unlinkedSubject = await screen.findByText('Follow up on unregistered kind');
    expect(unlinkedSubject.closest('a')).toBeNull();
    const firstRow = unlinkedSubject.closest('tr');
    expect(within(firstRow!).queryByRole('link')).not.toBeInTheDocument();
    expect(within(firstRow!).queryByRole('button')).not.toBeInTheDocument();
  });

  it('Q-6a: hides assignee picker and ignores URL assigneeId without USERS read', async () => {
    signInAs(SAMPLE_ACCESS_STANDARD_USER);
    const nonAdminRequests: { assigneeId: string | null }[] = [];
    let membersRequestedCount = 0;

    mockServer.use(
      http.get('/api/v1/members', () => {
        membersRequestedCount += 1;
        return HttpResponse.json([]);
      }),
      http.get('/api/v1/follow-ups', ({ request }) => {
        nonAdminRequests.push({
          assigneeId: new URL(request.url).searchParams.get('assigneeId'),
        });
        return HttpResponse.json(buildFollowUpPage(SAMPLE_FOLLOW_UPS));
      }),
    );

    renderAppAtUrl(`/follow-ups?assigneeId=${UNKNOWN_MEMBER_ID}`);
    await screen.findByText('Confirm enterprise pricing quote');

    expect(screen.queryByLabelText('Team member')).not.toBeInTheDocument();
    expect(membersRequestedCount).toBe(0);
    expect(nonAdminRequests).toEqual([{ assigneeId: null }]);
  });

  it('Q-6b: shows assignee picker with USERS read, filters by assignee, updates heading/URL, and clears cleanly', async () => {
    signInAs(SAMPLE_ACCESS_ADMIN);
    const user = userEvent.setup();
    const adminAssignees: (string | null)[] = [];
    const priyaOnlyItem: FollowUpItem = {
      ...SAMPLE_FOLLOW_UPS[0]!,
      id: 'ffff1111-1111-4111-8111-111111111199',
      subject: 'Priya dedicated audit call',
      assigneeUserId: PRIYA_MEMBER_ID,
    };
    mockServer.use(
      http.get('/api/v1/members', () => HttpResponse.json(SAMPLE_MEMBERS)),
      http.get('/api/v1/follow-ups', ({ request }) => {
        const assigneeId = new URL(request.url).searchParams.get('assigneeId');
        adminAssignees.push(assigneeId);
        return HttpResponse.json(
          buildFollowUpPage(assigneeId === PRIYA_MEMBER_ID ? [priyaOnlyItem] : SAMPLE_FOLLOW_UPS),
        );
      }),
    );

    renderAppAtUrl('/follow-ups');
    expect(await screen.findByText('Confirm enterprise pricing quote')).toBeInTheDocument();
    const assigneeSelect = await screen.findByLabelText('Team member');
    expect(await within(assigneeSelect).findByText('Priya Nair')).toBeInTheDocument();
    expect(within(assigneeSelect).queryByText('newcomer@acme.test')).not.toBeInTheDocument();
    expect(within(assigneeSelect).getByText('Unknown member')).toBeInTheDocument();

    await user.selectOptions(assigneeSelect, PRIYA_MEMBER_ID);
    expect(
      await screen.findByRole('heading', { name: 'Follow-ups of Priya Nair' }),
    ).toBeInTheDocument();
    expect(await screen.findByText('Priya dedicated audit call')).toBeInTheDocument();
    await waitFor(() => expect(window.location.search).toBe(`?assigneeId=${PRIYA_MEMBER_ID}`));

    await user.selectOptions(assigneeSelect, '');
    expect(await screen.findByRole('heading', { name: 'My follow-ups' })).toBeInTheDocument();
    expect(await screen.findByText('Confirm enterprise pricing quote')).toBeInTheDocument();
    expect(screen.queryByText('Priya dedicated audit call')).not.toBeInTheDocument();
    await waitFor(() => expect(window.location.search).toBe(''));
    expect(adminAssignees).toEqual([null, PRIYA_MEMBER_ID]);
  });

  it('Q-7: shows bucket-specific empty states and handles 400, 403, 429 Retry-After, and 500 with retry', async () => {
    signInAs(SAMPLE_ACCESS_STANDARD_USER);
    const user = userEvent.setup();

    mockServer.use(http.get('/api/v1/follow-ups', () => HttpResponse.json(buildFollowUpPage([]))));

    renderAppAtUrl('/follow-ups');
    expect(await screen.findByText('You have no open follow-ups')).toBeInTheDocument();
    expect(
      screen.getByText('Follow-ups are created from a record, such as an inquiry.'),
    ).toBeInTheDocument();

    await user.click(screen.getByRole('tab', { name: 'Overdue' }));
    expect(await screen.findByText('Nothing overdue')).toBeInTheDocument();

    await user.click(screen.getByRole('tab', { name: 'Today' }));
    expect(await screen.findByText('Nothing due today')).toBeInTheDocument();

    await user.click(screen.getByRole('tab', { name: 'Upcoming' }));
    expect(await screen.findByText('Nothing upcoming')).toBeInTheDocument();

    for (const errorConfig of [
      { status: 400, code: 'VALIDATION_FAILED', expectedText: /highlighted fields/i },
      { status: 403, code: 'ACCESS_DENIED', expectedText: /permission/i },
      {
        status: 429,
        code: 'TOO_MANY_REQUESTS',
        headers: { 'Retry-After': '12' },
        expectedText: /12 seconds/i,
      },
      { status: 500, code: 'INTERNAL_ERROR', expectedText: /unexpected server error/i },
    ]) {
      mockServer.use(
        http.get('/api/v1/follow-ups', () =>
          problemResponse(
            errorConfig.status,
            { code: errorConfig.code, title: 'Error' },
            errorConfig.headers,
          ),
        ),
      );

      cleanup();
      renderAppAtUrl('/follow-ups');
      const alertBanner = await screen.findByRole('alert');
      expect(alertBanner).toHaveTextContent(errorConfig.expectedText);

      mockServer.use(
        http.get('/api/v1/follow-ups', () =>
          HttpResponse.json(buildFollowUpPage(SAMPLE_FOLLOW_UPS)),
        ),
      );

      await user.click(screen.getByRole('button', { name: 'Retry' }));
      expect(await screen.findByText('Confirm enterprise pricing quote')).toBeInTheDocument();

      await user.click(screen.getByRole('tab', { name: 'Overdue' }));
      expect(screen.getByRole('tab', { name: 'Overdue' })).toHaveAttribute('aria-selected', 'true');
    }
  });

  it('Q-8: escapes script/HTML payloads in subject and description and supports stacked cards on narrow viewports', async () => {
    signInAs(SAMPLE_ACCESS_STANDARD_USER);
    const xssPayload = '<script>window.__xssExecuted=true</script><b>Urgent</b>';
    const xssItem: FollowUpItem = {
      ...SAMPLE_FOLLOW_UPS[0]!,
      subject: xssPayload,
      description: '<i>Note</i> <img src=x onerror="window.__xssExecuted=true" />',
    };

    mockServer.use(
      http.get('/api/v1/follow-ups', () => HttpResponse.json(buildFollowUpPage([xssItem]))),
    );

    renderAppAtUrl('/follow-ups');
    expect(await screen.findByText(xssPayload)).toBeInTheDocument();
    expect(
      screen.getByText('<i>Note</i> <img src=x onerror="window.__xssExecuted=true" />'),
    ).toBeInTheDocument();
    expect((window as unknown as { __xssExecuted?: boolean }).__xssExecuted).toBeUndefined();
    expect(document.querySelector('table script')).toBeNull();

    const originalMatchMedia = window.matchMedia;
    window.matchMedia = (query: string): MediaQueryList => ({
      matches: query === '(max-width: 767px)',
      media: query,
      onchange: null,
      addEventListener: () => undefined,
      removeEventListener: () => undefined,
      addListener: () => undefined,
      removeListener: () => undefined,
      dispatchEvent: () => false,
    });
    try {
      cleanup();
      renderAppAtUrl('/follow-ups');
      const cardList = await screen.findByRole('list', { name: 'My follow-ups' });
      expect(within(cardList).getByText(xssPayload)).toBeInTheDocument();
      expect(screen.queryByRole('table')).not.toBeInTheDocument();
    } finally {
      window.matchMedia = originalMatchMedia;
    }
  });

  it('Q-9: shows sidebar entry for zero-page-rights user and admin, supports keyboard tabs + aria-live, and redirects guests', async () => {
    renderAppAtUrl('/follow-ups');
    await waitFor(() => expect(window.location.pathname).toBe('/login'));

    const user = userEvent.setup();
    signInAs(SAMPLE_ACCESS_NO_PAGES);
    cleanup();
    renderAppAtUrl('/follow-ups');

    const navigation = await screen.findByRole('navigation', { name: 'Primary navigation' });
    expect(within(navigation).getByText('My work')).toBeInTheDocument();
    const myFollowUpsLink = within(navigation).getByRole('link', { name: 'My follow-ups' });
    expect(myFollowUpsLink).toHaveAttribute('aria-current', 'page');
    expect(await screen.findByText('Confirm enterprise pricing quote')).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Access restricted' })).not.toBeInTheDocument();

    const allTab = screen.getByRole('tab', { name: 'All' });
    allTab.focus();
    await user.keyboard('{ArrowRight}');
    const overdueTab = screen.getByRole('tab', { name: 'Overdue' });
    expect(overdueTab).toHaveFocus();
    expect(overdueTab).toHaveAttribute('aria-selected', 'true');
    await waitFor(() =>
      expect(screen.getByText(/Overdue follow-ups: 1 total, page 1 of 1\./)).toBeInTheDocument(),
    );

    signInAs(SAMPLE_ACCESS_ADMIN);
    cleanup();
    renderAppAtUrl('/');
    const adminNavigation = await screen.findByRole('navigation', { name: 'Primary navigation' });
    expect(within(adminNavigation).getByText('My work')).toBeInTheDocument();
    expect(
      within(adminNavigation).getByRole('link', { name: 'My follow-ups' }),
    ).toBeInTheDocument();
  });
});
