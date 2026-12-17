import { cleanup, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import {
  BUSINESS_ACME_ID,
  INQUIRY_ONE_ID,
  SAMPLE_ACCESS_INQUIRIES_ADMIN,
  SAMPLE_ACCESS_INQUIRIES_READ_ONLY,
  SAMPLE_INQUIRIES,
  SAMPLE_INQUIRY_ONE,
  SAMPLE_PAGES_WITH_INQUIRIES,
  SAMPLE_SESSION_SINGLE_TENANT,
} from '@/mocks/fixtures';
import { problemResponse } from '@/mocks/handlers';
import { mockServer } from '@/mocks/server';
import { renderAppAtUrl } from '@/test/render-app';

const QUERY_TYPE_GENERAL_ID = 'bbbb1111-1111-4111-8111-111111111101';
const QUERY_TYPE_PRICING_ID = 'bbbb1111-1111-4111-8111-111111111102';
const CREATED_INQUIRY_ID = '99991111-1111-4111-8111-111111111199';

/**
 * Configures authenticated MSW session, access rights, and INQUIRIES page registry.
 */
function signInForInquiryDetail(access = SAMPLE_ACCESS_INQUIRIES_ADMIN) {
  mockServer.use(
    http.post('/api/v1/auth/refresh', () => HttpResponse.json(SAMPLE_SESSION_SINGLE_TENANT)),
    http.get('/api/v1/me/access', () => HttpResponse.json(access)),
    http.get('/api/v1/pages', () => HttpResponse.json(SAMPLE_PAGES_WITH_INQUIRIES)),
  );
}

describe('Inquiry create, detail, and edit (/inquiries/:inquiryId)', () => {
  it('IQF-5: validates create form limits client-side, posts valid inquiry, navigates to detail, and hides New for Read-only', async () => {
    signInForInquiryDetail(SAMPLE_ACCESS_INQUIRIES_READ_ONLY);
    renderAppAtUrl('/inquiries');
    expect(await screen.findByRole('heading', { name: 'Inquiries' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'New inquiry' })).not.toBeInTheDocument();

    cleanup();
    signInForInquiryDetail(SAMPLE_ACCESS_INQUIRIES_ADMIN);
    let postCallCount = 0;
    const createdRecord = {
      ...SAMPLE_INQUIRY_ONE,
      id: CREATED_INQUIRY_ID,
      number: 'INQ-000099',
      source: 'MANUAL' as const,
      requesterName: 'Kavita Sharma',
      requesterEmail: 'kavita@alpha.test',
      companyName: 'Alpha Stores',
      subject: 'POS integration',
      message: 'Need storefront sync.',
      version: 0,
    };

    mockServer.use(
      http.post('/api/v1/inquiries', () => {
        postCallCount += 1;
        return HttpResponse.json(createdRecord, { status: 201 });
      }),
      http.get(`/api/v1/inquiries/${CREATED_INQUIRY_ID}`, () => HttpResponse.json(createdRecord)),
    );

    const user = userEvent.setup();
    renderAppAtUrl('/inquiries');
    await user.click(await screen.findByRole('button', { name: 'New inquiry' }));
    const dialog = await screen.findByRole('dialog');

    await user.click(within(dialog).getByRole('button', { name: 'Create inquiry' }));
    expect(await within(dialog).findByText("Enter the requester's name.")).toBeInTheDocument();
    expect(within(dialog).getByText("Enter the requester's email address.")).toBeInTheDocument();
    expect(within(dialog).getByText('Choose a query type.')).toBeInTheDocument();
    expect(within(dialog).getByText('Enter a subject.')).toBeInTheDocument();
    expect(within(dialog).getByText('Enter the inquiry message.')).toBeInTheDocument();

    await user.type(within(dialog).getByLabelText(/Requester name/), 'Kavita Sharma');
    await user.type(within(dialog).getByLabelText(/Requester email/), 'not-an-email');
    await user.type(within(dialog).getByLabelText(/Company name/), 'A'.repeat(201));
    await user.type(within(dialog).getByLabelText(/Subject/), 'POS integration');
    const messageInput = within(dialog).getByLabelText(/Message/);
    await user.click(messageInput);
    await user.paste('M'.repeat(5001));
    await user.click(within(dialog).getByRole('button', { name: 'Create inquiry' }));

    expect(await within(dialog).findByText('Enter a valid email address.')).toBeInTheDocument();
    expect(
      within(dialog).getByText('Company name must be 200 characters or fewer.'),
    ).toBeInTheDocument();
    expect(
      within(dialog).getByText('Message must be 5000 characters or fewer.'),
    ).toBeInTheDocument();
    expect(postCallCount).toBe(0);

    await user.clear(within(dialog).getByLabelText(/Requester email/));
    await user.type(within(dialog).getByLabelText(/Requester email/), 'kavita@alpha.test');
    await user.clear(within(dialog).getByLabelText(/Company name/));
    await user.type(within(dialog).getByLabelText(/Company name/), 'Alpha Stores');
    await user.clear(messageInput);
    await user.type(messageInput, 'Need storefront sync.');
    await user.selectOptions(within(dialog).getByLabelText(/Query type/), QUERY_TYPE_GENERAL_ID);
    await user.click(within(dialog).getByRole('button', { name: 'Create inquiry' }));

    await waitFor(() => expect(postCallCount).toBe(1));
    expect(
      await screen.findByRole('heading', { name: /INQ-000099 — POS integration/ }),
    ).toBeInTheDocument();
  });

  it('IQF-6: handles VALIDATION_FAILED, INQUIRY_BUSINESS_INVALID, and INQUIRY_MASTER_ITEM_INVALID while keeping typed values', async () => {
    signInForInquiryDetail(SAMPLE_ACCESS_INQUIRIES_ADMIN);
    let queryTypeFetchCount = 0;

    mockServer.use(
      http.get('/api/v1/masters/INQUIRY_QUERY_TYPE/items', () => {
        queryTypeFetchCount += 1;
        return HttpResponse.json([
          {
            id: QUERY_TYPE_GENERAL_ID,
            typeCode: 'INQUIRY_QUERY_TYPE',
            code: 'GENERAL',
            label: 'General',
            category: null,
            color: null,
            sortOrder: 10,
            system: true,
            active: true,
            createdAt: '2026-12-17T08:00:00Z',
            updatedAt: '2026-12-17T08:00:00Z',
            version: 0,
          },
        ]);
      }),
    );

    const user = userEvent.setup();
    renderAppAtUrl('/inquiries');
    await user.click(await screen.findByRole('button', { name: 'New inquiry' }));
    const dialog = await screen.findByRole('dialog');

    await user.type(within(dialog).getByLabelText(/Requester name/), 'Devika Patel');
    await user.type(within(dialog).getByLabelText(/Requester email/), 'devika@corp.test');
    await user.selectOptions(within(dialog).getByLabelText(/Query type/), QUERY_TYPE_GENERAL_ID);
    await user.type(within(dialog).getByLabelText(/Subject/), 'Pricing check');
    await user.type(within(dialog).getByLabelText(/Message/), 'Please share rates.');

    mockServer.use(
      http.post('/api/v1/inquiries', () =>
        problemResponse(400, {
          code: 'VALIDATION_FAILED',
          title: 'Validation failed',
          errors: [{ field: 'subject', message: 'Subject rejected by server' }],
        }),
      ),
    );
    await user.click(within(dialog).getByRole('button', { name: 'Create inquiry' }));
    expect(await within(dialog).findByText('Subject rejected by server')).toBeInTheDocument();
    expect(within(dialog).getByLabelText(/Requester name/)).toHaveValue('Devika Patel');

    mockServer.use(
      http.post('/api/v1/inquiries', () =>
        problemResponse(400, {
          code: 'INQUIRY_BUSINESS_INVALID',
          title: 'Invalid business',
        }),
      ),
    );
    await user.click(within(dialog).getByRole('button', { name: 'Create inquiry' }));
    expect(await within(dialog).findByRole('alert')).toHaveTextContent(/Pick another business/i);
    expect(within(dialog).getByLabelText(/Message/)).toHaveValue('Please share rates.');

    const fetchesBeforeMasterInvalid = queryTypeFetchCount;
    mockServer.use(
      http.post('/api/v1/inquiries', () =>
        problemResponse(400, {
          code: 'INQUIRY_MASTER_ITEM_INVALID',
          title: 'Inactive query type',
        }),
      ),
    );
    await user.click(within(dialog).getByRole('button', { name: 'Create inquiry' }));
    expect(await within(dialog).findByRole('alert')).toHaveTextContent(/no longer active/i);
    await waitFor(() => expect(queryTypeFetchCount).toBeGreaterThan(fetchesBeforeMasterInvalid));
    expect(within(dialog).getByLabelText(/Requester name/)).toHaveValue('Devika Patel');
  });

  it('IQF-7: renders requester details and message as read-only plain text without executing HTML/script', async () => {
    signInForInquiryDetail(SAMPLE_ACCESS_INQUIRIES_READ_ONLY);
    const xssMessage =
      '<script>window.__inquiryXss=true</script><img src=x onerror="window.__inquiryXss=true" />';
    const xssInquiry = {
      ...SAMPLE_INQUIRY_ONE,
      requesterName: '<b>Neha</b>',
      subject: '<script>window.__inquiryXss=true</script>Subject',
      message: xssMessage,
    };
    mockServer.use(
      http.get(`/api/v1/inquiries/${INQUIRY_ONE_ID}`, () => HttpResponse.json(xssInquiry)),
    );

    renderAppAtUrl(`/inquiries/${INQUIRY_ONE_ID}`);

    expect(await screen.findByText('<b>Neha</b>')).toBeInTheDocument();
    expect(screen.getByText(xssMessage)).toBeInTheDocument();
    expect(screen.getByText('neha@northstar.test')).toBeInTheDocument();
    expect(screen.getByText('neha@northstar.test').closest('a')).toBeNull();
    expect((window as unknown as { __inquiryXss?: boolean }).__inquiryXss).toBeUndefined();
    expect(document.querySelector('main script')).toBeNull();
    expect(screen.queryByRole('heading', { name: 'Edit inquiry' })).not.toBeInTheDocument();
  });

  it('IQF-8: Save sends only businessId, queryTypeItemId, companyName and version; 409 conflict keeps values and Reload refreshes', async () => {
    signInForInquiryDetail(SAMPLE_ACCESS_INQUIRIES_ADMIN);
    let currentServerInquiry = { ...SAMPLE_INQUIRIES[0]! };
    const patchBodies: unknown[] = [];

    mockServer.use(
      http.get(`/api/v1/inquiries/${INQUIRY_ONE_ID}`, () =>
        HttpResponse.json(currentServerInquiry),
      ),
      http.patch(`/api/v1/inquiries/${INQUIRY_ONE_ID}`, async ({ request }) => {
        const body = (await request.json()) as {
          businessId?: string;
          queryTypeItemId: string;
          companyName?: string;
          version: number;
        };
        patchBodies.push(body);
        if (body.version !== currentServerInquiry.version) {
          return problemResponse(409, {
            code: 'INQUIRY_VERSION_CONFLICT',
            title: 'Conflict',
          });
        }
        currentServerInquiry = {
          ...currentServerInquiry,
          companyName: body.companyName ?? null,
          version: currentServerInquiry.version + 1,
        };
        return HttpResponse.json(currentServerInquiry);
      }),
    );

    const user = userEvent.setup();
    renderAppAtUrl(`/inquiries/${INQUIRY_ONE_ID}`);

    const editHeading = await screen.findByRole('heading', { name: 'Edit inquiry' });
    const editSection =
      editHeading.closest('div[data-slot="card"]') ?? editHeading.parentElement!.parentElement!;
    const saveButton = within(editSection as HTMLElement).getByRole('button', {
      name: 'Save changes',
    });
    expect(saveButton).toBeDisabled();

    const companyInput = within(editSection as HTMLElement).getByLabelText(/Company name/);
    await user.clear(companyInput);
    await user.type(companyInput, 'Northstar Updated');
    expect(saveButton).toBeEnabled();

    currentServerInquiry = {
      ...currentServerInquiry,
      companyName: 'Server Concurrent Edit',
      version: 5,
    };

    await user.click(saveButton);
    expect(patchBodies[0]).toEqual({
      businessId: BUSINESS_ACME_ID,
      queryTypeItemId: QUERY_TYPE_PRICING_ID,
      companyName: 'Northstar Updated',
      version: 0,
    });
    expect(
      await within(editSection as HTMLElement).findByText(
        'This inquiry changed since you opened it',
      ),
    ).toBeInTheDocument();
    expect(companyInput).toHaveValue('Northstar Updated');

    await user.click(within(editSection as HTMLElement).getByRole('button', { name: 'Reload' }));
    await waitFor(() => expect(companyInput).toHaveValue('Server Concurrent Edit'));

    await user.clear(companyInput);
    await user.type(companyInput, 'Final Company Name');
    await user.click(saveButton);
    await waitFor(() =>
      expect(patchBodies[1]).toEqual({
        businessId: BUSINESS_ACME_ID,
        queryTypeItemId: QUERY_TYPE_PRICING_ID,
        companyName: 'Final Company Name',
        version: 5,
      }),
    );
  });
});
