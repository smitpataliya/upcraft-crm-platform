import { cleanup, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import {
  INQUIRY_ONE_ID,
  MASTER_STATUS_ASSIGNED_ID,
  MASTER_STATUS_CLOSED_ID,
  MASTER_STATUS_CUSTOM_ID,
  SAMPLE_ACCESS_INQUIRIES_ADMIN,
  SAMPLE_INQUIRY_ASSIGNMENTS,
  SAMPLE_INQUIRY_ONE,
  SAMPLE_INQUIRY_STATUS_ITEMS,
  SAMPLE_MEMBERS,
  SAMPLE_PAGES_WITH_INQUIRIES,
  SAMPLE_SESSION_SINGLE_TENANT,
} from '@/mocks/fixtures';
import { problemResponse } from '@/mocks/handlers';
import { mockServer } from '@/mocks/server';
import { renderAppAtUrl } from '@/test/render-app';

const PRIYA_MEMBER_ID = '66666666-6666-4666-8666-666666666661';

/**
 * Configures authenticated MSW session, access rights, and INQUIRIES page registry.
 */
function signInForWorkflow(access = SAMPLE_ACCESS_INQUIRIES_ADMIN) {
  mockServer.use(
    http.post('/api/v1/auth/refresh', () => HttpResponse.json(SAMPLE_SESSION_SINGLE_TENANT)),
    http.get('/api/v1/me/access', () => HttpResponse.json(access)),
    http.get('/api/v1/pages', () => HttpResponse.json(SAMPLE_PAGES_WITH_INQUIRIES)),
    http.get('/api/v1/masters/INQUIRY_STATUS/items', () =>
      HttpResponse.json(SAMPLE_INQUIRY_STATUS_ITEMS.filter((item) => item.active)),
    ),
  );
}

describe('Inquiry workflow actions (/inquiries/:inquiryId)', () => {
  it('IQF-9: Change status offers only active ACTIVE-category items, posts statusItemId and version, and updates badge', async () => {
    signInForWorkflow(SAMPLE_ACCESS_INQUIRIES_ADMIN);
    let currentInquiry = { ...SAMPLE_INQUIRY_ONE };
    const statusBodies: unknown[] = [];

    mockServer.use(
      http.get(`/api/v1/inquiries/${INQUIRY_ONE_ID}`, () => HttpResponse.json(currentInquiry)),
      http.post(`/api/v1/inquiries/${INQUIRY_ONE_ID}/status`, async ({ request }) => {
        const body = (await request.json()) as { statusItemId: string; version: number };
        statusBodies.push(body);
        currentInquiry = {
          ...currentInquiry,
          status: {
            id: MASTER_STATUS_CUSTOM_ID,
            code: 'QUALIFYING',
            label: 'Qualifying',
            category: 'ACTIVE',
          },
          version: currentInquiry.version + 1,
        };
        return HttpResponse.json(currentInquiry);
      }),
    );

    const user = userEvent.setup();
    renderAppAtUrl(`/inquiries/${INQUIRY_ONE_ID}`);

    const statusSelect = await screen.findByLabelText('Change status');
    expect(await within(statusSelect).findByText('Assigned')).toBeInTheDocument();
    expect(within(statusSelect).getByText('Qualifying')).toBeInTheDocument();
    expect(within(statusSelect).queryByText('New')).not.toBeInTheDocument();
    expect(within(statusSelect).queryByText('Paused')).not.toBeInTheDocument();
    expect(within(statusSelect).queryByText('Converted')).not.toBeInTheDocument();
    expect(within(statusSelect).queryByText('Closed')).not.toBeInTheDocument();

    await user.selectOptions(statusSelect, MASTER_STATUS_CUSTOM_ID);
    await user.click(screen.getByRole('button', { name: 'Update status' }));

    await waitFor(() =>
      expect(statusBodies).toEqual([{ statusItemId: MASTER_STATUS_CUSTOM_ID, version: 0 }]),
    );
    expect(await screen.findByText('Inquiry status is now Qualifying.')).toBeInTheDocument();
  });

  it('IQF-10: hides Assign without USERS read; assigns member, updates to ASSIGNED, refetches assignments, and handles duplicate error', async () => {
    signInForWorkflow({
      ...SAMPLE_ACCESS_INQUIRIES_ADMIN,
      pages: {
        ...SAMPLE_ACCESS_INQUIRIES_ADMIN.pages,
        USERS: { read: false, write: false },
      },
    });
    renderAppAtUrl(`/inquiries/${INQUIRY_ONE_ID}`);
    await screen.findByLabelText('Change status');
    expect(screen.queryByLabelText('Assign team member')).not.toBeInTheDocument();

    cleanup();
    signInForWorkflow(SAMPLE_ACCESS_INQUIRIES_ADMIN);
    let currentInquiry = { ...SAMPLE_INQUIRY_ONE };
    let assignCalls = 0;

    mockServer.use(
      http.get('/api/v1/members', () => HttpResponse.json(SAMPLE_MEMBERS)),
      http.get(`/api/v1/inquiries/${INQUIRY_ONE_ID}`, () => HttpResponse.json(currentInquiry)),
      http.get(`/api/v1/inquiries/${INQUIRY_ONE_ID}/assignments`, () =>
        HttpResponse.json(SAMPLE_INQUIRY_ASSIGNMENTS),
      ),
      http.post(`/api/v1/inquiries/${INQUIRY_ONE_ID}/assign`, async () => {
        assignCalls += 1;
        if (assignCalls === 1) {
          currentInquiry = {
            ...currentInquiry,
            status: {
              id: MASTER_STATUS_ASSIGNED_ID,
              code: 'ASSIGNED',
              label: 'Assigned',
              category: 'ACTIVE',
            },
            version: currentInquiry.version + 1,
          };
          return HttpResponse.json(currentInquiry);
        }
        return problemResponse(409, {
          code: 'ENGAGEMENT_ASSIGNEE_ALREADY_ASSIGNED',
          title: 'Already assigned',
        });
      }),
    );

    const user = userEvent.setup();
    renderAppAtUrl(`/inquiries/${INQUIRY_ONE_ID}`);
    const assignSelect = await screen.findByLabelText('Assign team member');
    await within(assignSelect).findByText('Priya Nair');
    await user.selectOptions(assignSelect, PRIYA_MEMBER_ID);
    await user.click(screen.getByRole('button', { name: 'Assign' }));

    expect(await screen.findByText('Inquiry status is now Assigned.')).toBeInTheDocument();

    await user.selectOptions(assignSelect, PRIYA_MEMBER_ID);
    await user.click(screen.getByRole('button', { name: 'Assign' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(/already assigned/i);
  });

  it('IQF-11: Close requires reason (1..500), shows Closed banner and hides change actions; 409 INQUIRY_CLOSED refetches and shows banner', async () => {
    signInForWorkflow(SAMPLE_ACCESS_INQUIRIES_ADMIN);
    let currentInquiry = { ...SAMPLE_INQUIRY_ONE };

    mockServer.use(
      http.get(`/api/v1/inquiries/${INQUIRY_ONE_ID}`, () => HttpResponse.json(currentInquiry)),
      http.post(`/api/v1/inquiries/${INQUIRY_ONE_ID}/close`, async ({ request }) => {
        const body = (await request.json()) as { reason: string; version: number };
        currentInquiry = {
          ...currentInquiry,
          status: {
            id: MASTER_STATUS_CLOSED_ID,
            code: 'CLOSED',
            label: 'Closed',
            category: 'CLOSED',
          },
          closedAt: '2026-12-17T10:00:00Z',
          closedByUserId: PRIYA_MEMBER_ID,
          closedReason: body.reason,
          version: currentInquiry.version + 1,
        };
        return HttpResponse.json(currentInquiry);
      }),
    );

    const user = userEvent.setup();
    renderAppAtUrl(`/inquiries/${INQUIRY_ONE_ID}`);
    await user.click(await screen.findByRole('button', { name: 'Close inquiry' }));
    const dialog = await screen.findByRole('dialog');

    await user.click(within(dialog).getByRole('button', { name: 'Close inquiry' }));
    expect(
      await within(dialog).findByText('Enter a reason for closing this inquiry.'),
    ).toBeInTheDocument();

    await user.type(within(dialog).getByLabelText(/Reason for closing/), 'Resolved by phone call');
    await user.click(within(dialog).getByRole('button', { name: 'Close inquiry' }));

    const closedRegion = await screen.findByRole('region', { name: 'Closed' });
    expect(closedRegion).toHaveTextContent('Reason: Resolved by phone call');
    expect(screen.queryByRole('heading', { name: 'Edit inquiry' })).not.toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Workflow actions' })).not.toBeInTheDocument();

    cleanup();
    let staleInquiry = { ...SAMPLE_INQUIRY_ONE };
    mockServer.use(
      http.get(`/api/v1/inquiries/${INQUIRY_ONE_ID}`, () => HttpResponse.json(staleInquiry)),
      http.post(`/api/v1/inquiries/${INQUIRY_ONE_ID}/status`, () => {
        staleInquiry = {
          ...staleInquiry,
          status: {
            id: MASTER_STATUS_CLOSED_ID,
            code: 'CLOSED',
            label: 'Closed',
            category: 'CLOSED',
          },
          closedAt: '2026-12-17T10:30:00Z',
          closedByUserId: PRIYA_MEMBER_ID,
          closedReason: 'Closed in another tab',
          version: 3,
        };
        return problemResponse(409, { code: 'INQUIRY_CLOSED', title: 'Closed' });
      }),
    );

    renderAppAtUrl(`/inquiries/${INQUIRY_ONE_ID}`);
    const statusSelect = await screen.findByLabelText('Change status');
    await within(statusSelect).findByText('Qualifying');
    await user.selectOptions(statusSelect, MASTER_STATUS_CUSTOM_ID);
    await user.click(screen.getByRole('button', { name: 'Update status' }));

    const refetchedClosedBanner = await screen.findByRole('region', { name: 'Closed' });
    expect(refetchedClosedBanner).toHaveTextContent('Reason: Closed in another tab');
    expect(screen.queryByRole('heading', { name: 'Workflow actions' })).not.toBeInTheDocument();
  });
});
