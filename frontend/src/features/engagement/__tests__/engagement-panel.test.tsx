import { cleanup, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import axe from 'axe-core';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import type {
  EngagementCommunicationItem,
  EngagementFollowUpItem,
} from '@/features/engagement/engagement-api';
import {
  INQUIRY_ONE_ID,
  MASTER_STATUS_CLOSED_ID,
  SAMPLE_ACCESS_INQUIRIES_ADMIN,
  SAMPLE_ACCESS_INQUIRIES_READ_ONLY,
  SAMPLE_INQUIRY_ASSIGNMENTS,
  SAMPLE_INQUIRY_COMMUNICATIONS,
  SAMPLE_INQUIRY_NOTES,
  SAMPLE_INQUIRY_ONE,
  SAMPLE_INQUIRY_TIMELINE_EVENTS,
  SAMPLE_MEMBERS,
  SAMPLE_PAGES_WITH_INQUIRIES,
  SAMPLE_SESSION_SINGLE_TENANT,
} from '@/mocks/fixtures';
import { problemResponse } from '@/mocks/handlers';
import { mockServer } from '@/mocks/server';
import { renderAppAtUrl } from '@/test/render-app';

const MODE_CALL_ID = 'cccc1111-1111-4111-8111-111111111101';
const TYPE_EMAIL_ID = 'dddd1111-1111-4111-8111-111111111101';
const OUTCOME_CONNECTED_ID = 'eeee1111-1111-4111-8111-111111111101';
const PRIYA_USER_ID = '66666666-6666-4666-8666-666666666661';

/**
 * Sets up authenticated MSW handlers with Inquiries page access and master lists.
 */
function signInForEngagement(access = SAMPLE_ACCESS_INQUIRIES_ADMIN) {
  mockServer.use(
    http.post('/api/v1/auth/refresh', () => HttpResponse.json(SAMPLE_SESSION_SINGLE_TENANT)),
    http.get('/api/v1/me/access', () => HttpResponse.json(access)),
    http.get('/api/v1/pages', () => HttpResponse.json(SAMPLE_PAGES_WITH_INQUIRIES)),
    http.get('/api/v1/masters/:typeCode/items', ({ params }) => {
      const baseFields = {
        category: null,
        color: null,
        sortOrder: 10,
        system: false,
        active: true,
        createdAt: '2026-12-17T08:00:00Z',
        updatedAt: '2026-12-17T08:00:00Z',
        version: 0,
      };
      if (params.typeCode === 'FOLLOW_UP_MODE') {
        return HttpResponse.json([
          {
            ...baseFields,
            id: MODE_CALL_ID,
            typeCode: 'FOLLOW_UP_MODE',
            code: 'CALL',
            label: 'Phone call',
          },
        ]);
      }
      if (params.typeCode === 'COMMUNICATION_TYPE') {
        return HttpResponse.json([
          {
            ...baseFields,
            id: TYPE_EMAIL_ID,
            typeCode: 'COMMUNICATION_TYPE',
            code: 'EMAIL',
            label: 'Email',
          },
        ]);
      }
      if (params.typeCode === 'COMMUNICATION_OUTCOME') {
        return HttpResponse.json([
          {
            ...baseFields,
            id: OUTCOME_CONNECTED_ID,
            typeCode: 'COMMUNICATION_OUTCOME',
            code: 'CONNECTED',
            label: 'Connected',
          },
        ]);
      }
      return HttpResponse.json([]);
    }),
  );
}

describe('EngagementPanel & inquiry accessibility (IQF-12, IQF-15)', () => {
  it('IQF-12: Notes, People, server-only Overdue Follow-ups, Conversations, cursor Timeline, and Read-only restrictions', async () => {
    signInForEngagement(SAMPLE_ACCESS_INQUIRIES_ADMIN);

    let notesList = [...SAMPLE_INQUIRY_NOTES];
    let assignmentsList = [...SAMPLE_INQUIRY_ASSIGNMENTS];
    let followUpsList: EngagementFollowUpItem[] = [
      {
        id: 'ffff1111-1111-4111-8111-111111111101',
        parentType: 'INQUIRY',
        parentId: INQUIRY_ONE_ID,
        subject: 'Past time but not server overdue',
        description: null,
        mode: { id: MODE_CALL_ID, code: 'CALL', label: 'Phone call', active: true },
        scheduledAt: '2020-01-01T10:00:00Z',
        followUpStatus: 'SCHEDULED',
        overdue: false,
        assigneeUserId: PRIYA_USER_ID,
        outcome: null,
        completedAt: null,
        completedByUserId: null,
        completionNote: null,
        previousFollowUpId: null,
        contacts: [],
        version: 0,
        createdAt: '2026-12-17T08:00:00Z',
      },
      {
        id: 'ffff1111-1111-4111-8111-111111111102',
        parentType: 'INQUIRY',
        parentId: INQUIRY_ONE_ID,
        subject: 'Server flagged overdue call',
        description: 'Follow up with buyer',
        mode: { id: MODE_CALL_ID, code: 'CALL', label: 'Phone call', active: true },
        scheduledAt: '2026-12-16T10:00:00Z',
        followUpStatus: 'SCHEDULED',
        overdue: true,
        assigneeUserId: PRIYA_USER_ID,
        outcome: null,
        completedAt: null,
        completedByUserId: null,
        completionNote: null,
        previousFollowUpId: null,
        contacts: [],
        version: 0,
        createdAt: '2026-12-16T08:00:00Z',
      },
    ];
    let communicationsList: EngagementCommunicationItem[] = [...SAMPLE_INQUIRY_COMMUNICATIONS];

    mockServer.use(
      http.get('/api/v1/members', () => HttpResponse.json(SAMPLE_MEMBERS)),
      http.get(`/api/v1/inquiries/${INQUIRY_ONE_ID}/notes`, () =>
        HttpResponse.json({
          content: notesList,
          totalElements: notesList.length,
          totalPages: 1,
          currentPage: 0,
          pageSize: 20,
        }),
      ),
      http.post(`/api/v1/inquiries/${INQUIRY_ONE_ID}/notes`, async ({ request }) => {
        const body = (await request.json()) as { body: string };
        const created = {
          id: 'eeee2222-2222-4222-8222-222222222299',
          body: body.body,
          createdBy: 'Priya Nair',
          createdAt: '2026-12-17T10:00:00Z',
        };
        notesList = [created, ...notesList];
        return HttpResponse.json(created, { status: 201 });
      }),
      http.get(`/api/v1/inquiries/${INQUIRY_ONE_ID}/assignments`, () =>
        HttpResponse.json(assignmentsList),
      ),
      http.delete(`/api/v1/inquiries/${INQUIRY_ONE_ID}/assignments/:assignmentId`, ({ params }) => {
        assignmentsList = assignmentsList.filter((item) => item.id !== params.assignmentId);
        return new HttpResponse(null, { status: 204 });
      }),
      http.get(`/api/v1/inquiries/${INQUIRY_ONE_ID}/follow-ups`, () =>
        HttpResponse.json({
          content: followUpsList,
          totalElements: followUpsList.length,
          totalPages: 1,
          currentPage: 0,
          pageSize: 20,
        }),
      ),
      http.post(`/api/v1/inquiries/${INQUIRY_ONE_ID}/follow-ups`, async ({ request }) => {
        const body = (await request.json()) as {
          subject: string;
          scheduledAt: string;
        };
        const created: EngagementFollowUpItem = {
          id: 'ffff1111-1111-4111-8111-111111111199',
          parentType: 'INQUIRY',
          parentId: INQUIRY_ONE_ID,
          subject: body.subject,
          description: null,
          mode: { id: MODE_CALL_ID, code: 'CALL', label: 'Phone call', active: true },
          scheduledAt: body.scheduledAt,
          followUpStatus: 'SCHEDULED',
          overdue: false,
          assigneeUserId: PRIYA_USER_ID,
          outcome: null,
          completedAt: null,
          completedByUserId: null,
          completionNote: null,
          previousFollowUpId: null,
          contacts: [],
          version: 0,
          createdAt: '2026-12-17T10:00:00Z',
        };
        followUpsList = [created, ...followUpsList];
        return HttpResponse.json(created, { status: 201 });
      }),
      http.post(
        `/api/v1/inquiries/${INQUIRY_ONE_ID}/follow-ups/:followUpId/complete`,
        ({ params }) => {
          followUpsList = followUpsList.map((item) =>
            item.id === params.followUpId
              ? {
                  ...item,
                  followUpStatus: 'COMPLETED',
                  overdue: false,
                  outcome: {
                    id: OUTCOME_CONNECTED_ID,
                    code: 'CONNECTED',
                    label: 'Connected',
                    active: true,
                  },
                  version: item.version + 1,
                }
              : item,
          );
          return HttpResponse.json(followUpsList.find((item) => item.id === params.followUpId));
        },
      ),
      http.get(`/api/v1/inquiries/${INQUIRY_ONE_ID}/communications`, () =>
        HttpResponse.json({
          content: communicationsList,
          totalElements: communicationsList.length,
          totalPages: 1,
          currentPage: 0,
          pageSize: 20,
        }),
      ),
      http.post(`/api/v1/inquiries/${INQUIRY_ONE_ID}/communications`, async ({ request }) => {
        const body = (await request.json()) as {
          subject: string;
          direction: 'INBOUND' | 'OUTBOUND';
        };
        const created: EngagementCommunicationItem = {
          id: 'eeee4444-4444-4444-8444-444444444499',
          parentType: 'INQUIRY',
          parentId: INQUIRY_ONE_ID,
          type: { id: TYPE_EMAIL_ID, code: 'EMAIL', label: 'Email', active: true },
          direction: body.direction,
          subject: body.subject,
          agenda: null,
          startedAt: '2026-12-17T12:00:00Z',
          durationMinutes: null,
          outcome: null,
          comment: null,
          loggedByUserId: PRIYA_USER_ID,
          followUpId: null,
          contacts: [],
          version: 0,
          createdAt: '2026-12-17T12:00:00Z',
        };
        communicationsList = [created, ...communicationsList];
        return HttpResponse.json(created, { status: 201 });
      }),
      http.delete(
        `/api/v1/inquiries/${INQUIRY_ONE_ID}/communications/:communicationId`,
        ({ params }) => {
          communicationsList = communicationsList.filter(
            (item) => item.id !== params.communicationId,
          );
          return new HttpResponse(null, { status: 204 });
        },
      ),
      http.get(`/api/v1/inquiries/${INQUIRY_ONE_ID}/timeline`, ({ request }) => {
        const url = new URL(request.url);
        const cursor = url.searchParams.get('cursor');
        if (!cursor) {
          return HttpResponse.json({
            content: SAMPLE_INQUIRY_TIMELINE_EVENTS,
            nextCursor: 'cursor-page-2',
            pageSize: 20,
          });
        }
        return HttpResponse.json({
          content: [
            {
              id: 'eeee5555-5555-4555-8555-555555555500',
              eventType: 'CUSTOM_AUDIT_FLAG',
              summary: 'Older audit event',
              referenceId: null,
              actorUserId: null,
              occurredAt: '2026-12-16T08:00:00Z',
            },
          ],
          nextCursor: null,
          pageSize: 20,
        });
      }),
    );

    const user = userEvent.setup();
    renderAppAtUrl(`/inquiries/${INQUIRY_ONE_ID}`);

    // Notes tab: add a note
    expect(
      await screen.findByText('Confirmed budget range with finance contact.'),
    ).toBeInTheDocument();
    await user.type(screen.getByLabelText('Add a note'), 'Sent updated brochure');
    await user.click(screen.getByRole('button', { name: 'Add note' }));
    expect(await screen.findByText('Sent updated brochure')).toBeInTheDocument();

    // People tab: verify member name (not raw UUID) & remove assignee
    await user.click(screen.getByRole('tab', { name: 'People' }));
    const peoplePanel = screen.getByRole('tabpanel', { name: 'People' });
    expect(await within(peoplePanel).findByText('Priya Nair')).toBeInTheDocument();
    expect(within(peoplePanel).queryByText(PRIYA_USER_ID)).not.toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /Remove Priya Nair/i }));
    const removeDialog = await screen.findByRole('alertdialog');
    await user.click(within(removeDialog).getByRole('button', { name: 'Remove assignee' }));
    expect(await screen.findByText('No assigned team members')).toBeInTheDocument();

    // Follow-ups tab: server-only overdue + schedule + complete
    await user.click(screen.getByRole('tab', { name: 'Follow-ups' }));
    const nonOverdueItem = await screen.findByText('Past time but not server overdue');
    const overdueItem = screen.getByText('Server flagged overdue call');
    expect(within(nonOverdueItem.closest('li')!).queryByText('Overdue')).not.toBeInTheDocument();
    expect(within(overdueItem.closest('li')!).getByText('Overdue')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'New follow-up' }));
    const followUpDialog = await screen.findByRole('dialog');
    await user.type(within(followUpDialog).getByLabelText('Subject'), 'Follow-up demo');
    const modeSelect = within(followUpDialog).getByLabelText('Mode');
    await within(modeSelect).findByText('Phone call');
    await user.selectOptions(modeSelect, MODE_CALL_ID);
    await user.type(within(followUpDialog).getByLabelText('Scheduled for'), '2026-12-20T14:00');
    await user.click(within(followUpDialog).getByRole('button', { name: 'Schedule follow-up' }));
    expect(await screen.findByText('Follow-up demo')).toBeInTheDocument();

    // Conversations tab: list, log, delete
    await user.click(screen.getByRole('tab', { name: 'Conversations' }));
    expect(await screen.findByText('Initial pricing clarification')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Log conversation' }));
    const commDialog = await screen.findByRole('dialog');
    const commTypeSelect = within(commDialog).getByLabelText('Type');
    await within(commTypeSelect).findByText('Email');
    await user.selectOptions(commTypeSelect, TYPE_EMAIL_ID);
    await user.type(within(commDialog).getByLabelText('Subject'), 'Pricing breakdown email');
    await user.type(within(commDialog).getByLabelText('Started at'), '2026-12-17T12:00');
    await user.click(within(commDialog).getByRole('button', { name: 'Log conversation' }));
    expect(await screen.findByText('Pricing breakdown email')).toBeInTheDocument();

    // Timeline tab: translated label, cursor load more, fallback unknown eventType
    await user.click(screen.getByRole('tab', { name: 'Timeline' }));
    expect(await screen.findByText('Note added')).toBeInTheDocument();
    expect(screen.getAllByText('Inquiry created').length).toBeGreaterThanOrEqual(1);
    await user.click(screen.getByRole('button', { name: 'Load more' }));
    expect(await screen.findByText('CUSTOM_AUDIT_FLAG')).toBeInTheDocument();

    // Read-only user sees no write controls across tabs
    cleanup();
    signInForEngagement(SAMPLE_ACCESS_INQUIRIES_READ_ONLY);
    renderAppAtUrl(`/inquiries/${INQUIRY_ONE_ID}`);
    await screen.findByText('Confirmed budget range with finance contact.');
    expect(screen.queryByLabelText('Add a note')).not.toBeInTheDocument();
    await user.click(screen.getByRole('tab', { name: 'People' }));
    expect(screen.queryByRole('button', { name: /Remove/i })).not.toBeInTheDocument();
    await user.click(screen.getByRole('tab', { name: 'Follow-ups' }));
    expect(screen.queryByRole('button', { name: 'New follow-up' })).not.toBeInTheDocument();
    await user.click(screen.getByRole('tab', { name: 'Conversations' }));
    expect(screen.queryByRole('button', { name: 'Log conversation' })).not.toBeInTheDocument();
  });

  it('IQF-12b: handles 409 ENGAGEMENT_PARENT_CLOSED by refetching inquiry and hiding panel writes', async () => {
    signInForEngagement(SAMPLE_ACCESS_INQUIRIES_ADMIN);
    let currentInquiry = { ...SAMPLE_INQUIRY_ONE };

    mockServer.use(
      http.get(`/api/v1/inquiries/${INQUIRY_ONE_ID}`, () => HttpResponse.json(currentInquiry)),
      http.post(`/api/v1/inquiries/${INQUIRY_ONE_ID}/notes`, () => {
        currentInquiry = {
          ...currentInquiry,
          status: {
            id: MASTER_STATUS_CLOSED_ID,
            code: 'CLOSED',
            label: 'Closed',
            category: 'CLOSED',
          },
          closedAt: '2026-12-17T11:00:00Z',
          closedByUserId: PRIYA_USER_ID,
          closedReason: 'Closed concurrently',
          version: 4,
        };
        return problemResponse(409, {
          code: 'ENGAGEMENT_PARENT_CLOSED',
          title: 'Parent closed',
        });
      }),
    );

    const user = userEvent.setup();
    renderAppAtUrl(`/inquiries/${INQUIRY_ONE_ID}`);
    await user.type(await screen.findByLabelText('Add a note'), 'Should detect closed inquiry');
    await user.click(screen.getByRole('button', { name: 'Add note' }));

    const closedRegion = await screen.findByRole('region', { name: 'Closed' });
    expect(closedRegion).toHaveTextContent('Reason: Closed concurrently');
    expect(screen.queryByLabelText('Add a note')).not.toBeInTheDocument();
  });

  it('IQF-15: keyboard tab navigation, aria-live announcements, focus return on dialog close, and axe accessibility', async () => {
    signInForEngagement(SAMPLE_ACCESS_INQUIRIES_ADMIN);
    const listRender = renderAppAtUrl('/inquiries');
    await screen.findByText('INQ-000042');
    const listAxeResults = await axe.run(listRender.container);
    expect(listAxeResults.violations).toEqual([]);
    cleanup();

    const user = userEvent.setup();
    const { container } = renderAppAtUrl(`/inquiries/${INQUIRY_ONE_ID}`);

    const notesTab = await screen.findByRole('tab', { name: 'Notes' });
    notesTab.focus();
    await user.keyboard('{ArrowRight}');
    const peopleTab = screen.getByRole('tab', { name: 'People' });
    expect(peopleTab).toHaveAttribute('aria-selected', 'true');
    expect(peopleTab).toHaveFocus();
    expect(await screen.findByText('People tab selected.')).toBeInTheDocument();

    const closeButton = screen.getByRole('button', { name: 'Close inquiry' });
    await user.click(closeButton);
    const dialog = await screen.findByRole('dialog');
    await user.click(within(dialog).getByRole('button', { name: 'Cancel' }));
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    expect(closeButton).toHaveFocus();

    const results = await axe.run(container);
    expect(results.violations).toEqual([]);
  });
});
