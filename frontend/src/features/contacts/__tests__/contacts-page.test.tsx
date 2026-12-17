import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import axe from 'axe-core';
import { http, HttpResponse } from 'msw';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { ContactResponseDTO } from '@/features/contacts/contacts-api';
import {
  BUSINESS_ACME_ID,
  CONTACT_MAYA_ID,
  SAMPLE_ACCESS_CRM_ADMIN,
  SAMPLE_BUSINESSES,
  SAMPLE_CONTACT_MAYA,
  SAMPLE_CONTACTS,
  SAMPLE_PAGES_WITH_CRM,
  SAMPLE_SESSION_MULTI_TENANT_ALPHA,
  SAMPLE_SESSION_MULTI_TENANT_BETA,
  SAMPLE_SESSION_SINGLE_TENANT,
  TENANT_ALPHA,
  TENANT_BETA,
} from '@/mocks/fixtures';
import { problemResponse } from '@/mocks/handlers';
import { mockServer } from '@/mocks/server';
import { renderAppAtUrl } from '@/test/render-app';

vi.setConfig({ testTimeout: 20_000 });

let contactsStore: ContactResponseDTO[];

/**
 * Runs axe-core on the rendered document body while ignoring color-contrast in JSDOM.
 */
async function expectNoAccessibilityViolations(): Promise<void> {
  const results = await axe.run(document.body, {
    rules: { 'color-contrast': { enabled: false } },
  });
  const summary = results.violations.map(
    (violation) =>
      `${violation.id}: ${violation.help} -> ${violation.nodes.map((node) => node.target.join(' ')).join(', ')}`,
  );
  expect(summary).toEqual([]);
}

/**
 * Configures MSW auth and access handlers with CRM page definitions enabled.
 */
function signInWithCrmAccess(
  access = SAMPLE_ACCESS_CRM_ADMIN,
  session = SAMPLE_SESSION_SINGLE_TENANT,
) {
  mockServer.use(
    http.post('/api/v1/auth/refresh', () => HttpResponse.json(session)),
    http.get('/api/v1/me/access', () => HttpResponse.json(access)),
    http.get('/api/v1/pages', () => HttpResponse.json(SAMPLE_PAGES_WITH_CRM)),
  );
}

/**
 * Installs stateful in-memory MSW handlers for CRM contacts and business picker.
 */
function useStatefulContacts() {
  mockServer.use(
    http.get('/api/v1/businesses', () =>
      HttpResponse.json({
        content: SAMPLE_BUSINESSES,
        totalElements: SAMPLE_BUSINESSES.length,
        totalPages: 1,
        currentPage: 0,
        pageSize: 100,
      }),
    ),
    http.get('/api/v1/contacts', ({ request }) => {
      const requestUrl = new URL(request.url);
      const activeParam = requestUrl.searchParams.get('active');
      const businessIdParam = requestUrl.searchParams.get('businessId');
      const unsubscribedParam = requestUrl.searchParams.get('emailUnsubscribed');
      const searchParam = requestUrl.searchParams.get('q')?.trim().toLowerCase() ?? '';
      const filtered = contactsStore.filter((item) => {
        if (activeParam === 'true' && !item.active) {
          return false;
        }
        if (activeParam === 'false' && item.active) {
          return false;
        }
        if (businessIdParam && item.businessId !== businessIdParam) {
          return false;
        }
        if (unsubscribedParam === 'true' && !item.emailUnsubscribed) {
          return false;
        }
        if (searchParam.length > 0) {
          const text =
            `${item.fullName} ${item.title} ${item.businessName} ${item.email ?? ''}`.toLowerCase();
          return text.includes(searchParam);
        }
        return true;
      });
      return HttpResponse.json({
        content: filtered,
        totalElements: filtered.length,
        totalPages: 1,
        currentPage: 0,
        pageSize: 20,
      });
    }),
    http.post('/api/v1/contacts', async ({ request }) => {
      const body = (await request.json()) as Record<string, unknown>;
      const businessId = String(body.businessId ?? '');
      const business = SAMPLE_BUSINESSES.find((item) => item.id === businessId);
      const created: ContactResponseDTO = {
        ...SAMPLE_CONTACT_MAYA,
        id: '99999999-9999-4999-9999-999999999955',
        businessId,
        businessName: business?.name ?? 'Business',
        fullName: String(body.fullName ?? ''),
        title: String(body.title ?? ''),
        responsibility: String(body.responsibility ?? ''),
        traits: Array.isArray(body.traits) ? (body.traits as ContactResponseDTO['traits']) : [],
        active: true,
        version: 0,
      };
      contactsStore = [...contactsStore, created];
      return HttpResponse.json(created, { status: 201 });
    }),
    http.patch('/api/v1/contacts/:contactId', async ({ params, request }) => {
      const body = (await request.json()) as Record<string, unknown>;
      const existing = contactsStore.find((item) => item.id === params.contactId);
      if (!existing) {
        return problemResponse(404, { code: 'RESOURCE_NOT_FOUND', title: 'Not found' });
      }
      const updated: ContactResponseDTO = {
        ...existing,
        title: typeof body.title === 'string' ? body.title : existing.title,
        version: existing.version + 1,
      };
      contactsStore = contactsStore.map((item) => (item.id === updated.id ? updated : item));
      return HttpResponse.json(updated);
    }),
    http.delete('/api/v1/contacts/:contactId', ({ params }) => {
      contactsStore = contactsStore.filter((item) => item.id !== params.contactId);
      return new HttpResponse(null, { status: 204 });
    }),
  );
}

beforeEach(() => {
  contactsStore = structuredClone(SAMPLE_CONTACTS);
});

describe('Contacts screen (BC-16 to BC-19)', () => {
  it('filters by status, unsubscribed toggle, and business picker', async () => {
    const user = userEvent.setup();
    signInWithCrmAccess();
    useStatefulContacts();

    renderAppAtUrl('/contacts');
    expect(await screen.findByText('Maya Patel', {}, { timeout: 10_000 })).toBeInTheDocument();
    expect(screen.getByText('Rohan Shah')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Unsubscribed only' }));
    await waitFor(() => {
      expect(screen.queryByText('Maya Patel')).not.toBeInTheDocument();
    });
    expect(screen.getByText('Rohan Shah')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Unsubscribed only' }));
    await screen.findByText('Maya Patel');

    await screen.findByRole('option', { name: 'Acme Industrial Ltd' });
    await user.selectOptions(
      screen.getByRole('combobox', { name: 'Filter by business' }),
      BUSINESS_ACME_ID,
    );
    await waitFor(() => {
      expect(screen.queryByText('Rohan Shah')).not.toBeInTheDocument();
    });
  });

  it('validates working hours pair, creates a contact with traits, locks business on edit, and deletes', async () => {
    const user = userEvent.setup();
    signInWithCrmAccess();
    useStatefulContacts();

    renderAppAtUrl('/contacts');
    await screen.findByText('Maya Patel');

    await user.click(screen.getByRole('button', { name: 'New contact' }));
    const createDialog = await screen.findByRole('dialog');
    await within(createDialog).findByRole('option', { name: 'Acme Industrial Ltd' });
    await user.selectOptions(within(createDialog).getByLabelText(/^Business/), BUSINESS_ACME_ID);
    await user.type(within(createDialog).getByLabelText(/^Full name/), 'Neha Kapoor');
    await user.type(within(createDialog).getByLabelText(/^Job title/), 'Finance Director');
    await user.type(
      within(createDialog).getByLabelText(/^Responsibility/),
      'Approves commercial terms and PO releases.',
    );
    await user.type(within(createDialog).getByLabelText(/^Working hours start/), '09:00');
    await user.click(within(createDialog).getByRole('button', { name: 'Create contact' }));

    expect(
      await within(createDialog).findByText(
        'Enter both working hours start and end, or leave both blank.',
      ),
    ).toBeInTheDocument();

    await user.type(within(createDialog).getByLabelText(/^Working hours end/), '18:00');
    await user.click(within(createDialog).getByRole('button', { name: 'Analytical' }));
    await user.click(within(createDialog).getByRole('button', { name: 'Create contact' }));

    expect(await screen.findByText('Neha Kapoor')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Edit: Maya Patel' }));
    const editDialog = await screen.findByRole('dialog');
    expect(within(editDialog).getByLabelText(/^Business/)).toBeDisabled();
    const titleInput = within(editDialog).getByLabelText(/^Job title/);
    await user.clear(titleInput);
    await user.type(titleInput, 'Chief Procurement Officer');
    await user.click(within(editDialog).getByRole('button', { name: 'Save changes' }));

    expect(await screen.findByText('Chief Procurement Officer')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Delete: Rohan Shah' }));
    const deleteDialog = await screen.findByRole('alertdialog');
    await user.click(within(deleteDialog).getByRole('button', { name: 'Delete contact' }));

    await waitFor(() => {
      expect(screen.queryByText('Rohan Shah')).not.toBeInTheDocument();
    });
  });

  it('surfaces CONTACT_VERSION_CONFLICT cleanly when updating a stale contact', async () => {
    const user = userEvent.setup();
    signInWithCrmAccess();
    useStatefulContacts();
    mockServer.use(
      http.patch(`/api/v1/contacts/${CONTACT_MAYA_ID}`, () =>
        problemResponse(409, {
          code: 'CONTACT_VERSION_CONFLICT',
          title: 'Version conflict',
        }),
      ),
    );

    renderAppAtUrl('/contacts');
    await screen.findByText('Maya Patel');

    await user.click(screen.getByRole('button', { name: 'Edit: Maya Patel' }));
    const editDialog = await screen.findByRole('dialog');
    await user.click(within(editDialog).getByRole('button', { name: 'Save changes' }));

    expect(await within(editDialog).findByRole('alert')).toHaveTextContent(
      /changed by someone else/i,
    );
  });

  it('renders unsafe LinkedIn URL as plain text rather than an anchor link (BC-17)', async () => {
    contactsStore = [
      {
        ...SAMPLE_CONTACT_MAYA,
        linkedinUrl: 'javascript:alert(2)',
      },
    ];
    signInWithCrmAccess();
    useStatefulContacts();

    renderAppAtUrl('/contacts');
    await screen.findByText('Maya Patel');
    expect(document.querySelector('a[href^="javascript:"]')).toBeNull();
  });

  it('does not leak previous-tenant contacts across tenant switch (BC-18)', async () => {
    const user = userEvent.setup();
    let activeTenantId = TENANT_ALPHA.id;

    mockServer.use(
      http.post('/api/v1/auth/refresh', () =>
        HttpResponse.json(
          activeTenantId === TENANT_ALPHA.id
            ? SAMPLE_SESSION_MULTI_TENANT_ALPHA
            : SAMPLE_SESSION_MULTI_TENANT_BETA,
        ),
      ),
      http.post('/api/v1/auth/select-tenant', () => {
        activeTenantId = TENANT_BETA.id;
        return HttpResponse.json(SAMPLE_SESSION_MULTI_TENANT_BETA);
      }),
      http.get('/api/v1/me/access', () => HttpResponse.json(SAMPLE_ACCESS_CRM_ADMIN)),
      http.get('/api/v1/pages', () => HttpResponse.json(SAMPLE_PAGES_WITH_CRM)),
      http.get('/api/v1/businesses', () =>
        HttpResponse.json({
          content: SAMPLE_BUSINESSES,
          totalElements: SAMPLE_BUSINESSES.length,
          totalPages: 1,
          currentPage: 0,
          pageSize: 100,
        }),
      ),
      http.get('/api/v1/contacts', () => {
        const tenantContact: ContactResponseDTO =
          activeTenantId === TENANT_ALPHA.id
            ? {
                ...SAMPLE_CONTACT_MAYA,
                id: '99999999-9999-4999-9999-999999999911',
                fullName: 'Alpha Contact One',
              }
            : {
                ...SAMPLE_CONTACT_MAYA,
                id: '99999999-9999-4999-9999-999999999922',
                fullName: 'Beta Contact Two',
              };
        return HttpResponse.json({
          content: [tenantContact],
          totalElements: 1,
          totalPages: 1,
          currentPage: 0,
          pageSize: 20,
        });
      }),
    );

    renderAppAtUrl('/contacts');
    expect(await screen.findByText('Alpha Contact One')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /: switch business$/ }));
    await user.click(await screen.findByRole('menuitem', { name: 'Northstar Logistics' }));

    expect(await screen.findByText('Beta Contact Two')).toBeInTheDocument();
    expect(screen.queryByText('Alpha Contact One')).not.toBeInTheDocument();
  });

  it('passes axe-core accessibility checks on Contacts list (BC-19)', async () => {
    signInWithCrmAccess();
    useStatefulContacts();

    renderAppAtUrl('/contacts');
    await screen.findByText('Maya Patel');
    await expectNoAccessibilityViolations();
  });

  it('passes axe-core checks on the New contact dialog (BC-19)', async () => {
    const user = userEvent.setup();
    signInWithCrmAccess();
    useStatefulContacts();

    renderAppAtUrl('/contacts');
    await screen.findByText('Maya Patel');

    await user.click(screen.getByRole('button', { name: 'New contact' }));
    const createDialog = await screen.findByRole('dialog');
    await within(createDialog).findByRole('option', { name: 'Acme Industrial Ltd' });
    await expectNoAccessibilityViolations();
  });

  it('passes axe-core checks on the delete confirmation (BC-19)', async () => {
    const user = userEvent.setup();
    signInWithCrmAccess();
    useStatefulContacts();

    renderAppAtUrl('/contacts');
    await screen.findByText('Maya Patel');

    await user.click(screen.getByRole('button', { name: 'Delete: Maya Patel' }));
    await screen.findByRole('alertdialog');
    await expectNoAccessibilityViolations();
  });

  it('opens the New contact dialog from the keyboard and returns focus to the button on Escape (BC-19)', async () => {
    const user = userEvent.setup();
    signInWithCrmAccess();
    useStatefulContacts();

    renderAppAtUrl('/contacts');
    await screen.findByText('Maya Patel');

    const newContactButton = screen.getByRole('button', { name: 'New contact' });
    newContactButton.focus();
    await user.keyboard('{Enter}');
    expect(await screen.findByRole('dialog')).toBeInTheDocument();

    await user.keyboard('{Escape}');
    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
    expect(newContactButton).toHaveFocus();
  });

  it('shows inline messages for the required fields and sends nothing', async () => {
    const user = userEvent.setup();
    let createRequestCount = 0;
    signInWithCrmAccess();
    useStatefulContacts();
    mockServer.use(
      http.post('/api/v1/contacts', () => {
        createRequestCount += 1;
        return HttpResponse.json({}, { status: 201 });
      }),
    );

    renderAppAtUrl('/contacts');
    await screen.findByText('Maya Patel');
    await user.click(screen.getByRole('button', { name: 'New contact' }));
    const createDialog = await screen.findByRole('dialog');
    await user.click(within(createDialog).getByRole('button', { name: 'Create contact' }));

    expect(await within(createDialog).findByText('Choose a business.')).toBeInTheDocument();
    expect(within(createDialog).getByText("Enter the contact's full name.")).toBeInTheDocument();
    expect(within(createDialog).getByText("Enter the contact's job title.")).toBeInTheDocument();
    expect(
      within(createDialog).getByText("Describe the contact's responsibility."),
    ).toBeInTheDocument();
    expect(createRequestCount).toBe(0);
  });

  it('shows the error with a Retry button when loading contacts fails, then recovers', async () => {
    const user = userEvent.setup();
    let failLoading = true;
    signInWithCrmAccess();
    useStatefulContacts();
    mockServer.use(
      http.get('/api/v1/contacts', () =>
        failLoading
          ? problemResponse(500, { code: 'INTERNAL_ERROR', title: 'Server error' })
          : HttpResponse.json({
              content: SAMPLE_CONTACTS,
              totalElements: SAMPLE_CONTACTS.length,
              totalPages: 1,
              currentPage: 0,
              pageSize: 20,
            }),
      ),
    );

    renderAppAtUrl('/contacts');
    expect(await screen.findByRole('alert')).toBeInTheDocument();
    expect(screen.queryByText('Maya Patel')).not.toBeInTheDocument();

    failLoading = false;
    await user.click(screen.getByRole('button', { name: 'Retry' }));
    expect(await screen.findByText('Maya Patel')).toBeInTheDocument();
  });

  it('shows the empty state when there are no contacts', async () => {
    signInWithCrmAccess();
    useStatefulContacts();
    contactsStore = [];

    renderAppAtUrl('/contacts');
    expect(await screen.findByText('No contacts found')).toBeInTheDocument();
  });

  it('sends the typed search to the server and never loads more than one page of businesses', async () => {
    const user = userEvent.setup();
    const businessListRequests: URL[] = [];
    signInWithCrmAccess();
    useStatefulContacts();
    mockServer.use(
      http.get('/api/v1/businesses', ({ request }) => {
        businessListRequests.push(new URL(request.url));
        return HttpResponse.json({
          content: SAMPLE_BUSINESSES,
          totalElements: 4200,
          totalPages: 84,
          currentPage: 0,
          pageSize: 50,
        });
      }),
    );

    renderAppAtUrl('/contacts');
    await screen.findByText('Maya Patel');
    await user.click(screen.getByRole('button', { name: 'New contact' }));
    const createDialog = await screen.findByRole('dialog');

    expect(
      await within(createDialog).findByText(/Showing the first 2 matches/),
    ).toBeInTheDocument();
    await user.type(
      within(createDialog).getByRole('searchbox', { name: 'Search businesses' }),
      'zen',
    );

    await waitFor(() => {
      expect(businessListRequests.some((url) => url.searchParams.get('q') === 'zen')).toBe(true);
    });
    const pickerRequests = businessListRequests.filter(
      (url) => url.searchParams.get('active') === 'true',
    );
    expect(pickerRequests.length).toBeGreaterThan(0);
    expect(pickerRequests.every((url) => url.searchParams.get('size') === '50')).toBe(true);
  });

  it('hides New contact when the user can write contacts but cannot read businesses', async () => {
    signInWithCrmAccess({
      ...SAMPLE_ACCESS_CRM_ADMIN,
      pages: {
        ...SAMPLE_ACCESS_CRM_ADMIN.pages,
        BUSINESSES: { read: false, write: false },
      },
    });
    useStatefulContacts();

    renderAppAtUrl('/contacts');
    await screen.findByText('Maya Patel');

    expect(screen.queryByRole('button', { name: 'New contact' })).not.toBeInTheDocument();
    expect(screen.queryByRole('combobox', { name: 'Filter by business' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Edit: Maya Patel' })).toBeInTheDocument();
  });

  it('lets the user save again after CONTACT_VERSION_CONFLICT because the dialog reloads the current version', async () => {
    const user = userEvent.setup();
    const sentVersions: number[] = [];
    signInWithCrmAccess();
    useStatefulContacts();
    mockServer.use(
      http.patch(`/api/v1/contacts/${CONTACT_MAYA_ID}`, async ({ request }) => {
        const body = (await request.json()) as { version: number; title: string };
        sentVersions.push(body.version);
        const currentContact = contactsStore.find((item) => item.id === CONTACT_MAYA_ID);
        if (!currentContact || body.version !== currentContact.version) {
          return problemResponse(409, {
            code: 'CONTACT_VERSION_CONFLICT',
            title: 'Version conflict',
          });
        }
        const updatedContact = {
          ...currentContact,
          title: body.title,
          version: currentContact.version + 1,
        };
        contactsStore = contactsStore.map((item) =>
          item.id === updatedContact.id ? updatedContact : item,
        );
        return HttpResponse.json(updatedContact);
      }),
    );

    renderAppAtUrl('/contacts');
    await screen.findByText('Maya Patel');
    await user.click(screen.getByRole('button', { name: 'Edit: Maya Patel' }));
    const editDialog = await screen.findByRole('dialog');

    // Someone else saves first: the stored row moves to version 2 with a new title.
    contactsStore = contactsStore.map((item) =>
      item.id === CONTACT_MAYA_ID
        ? { ...item, title: 'Head of Procurement', version: item.version + 1 }
        : item,
    );
    await user.click(within(editDialog).getByRole('button', { name: 'Save changes' }));

    expect(await within(editDialog).findByRole('alert')).toHaveTextContent(
      /changed by someone else/i,
    );
    await waitFor(() => {
      expect(within(editDialog).getByLabelText(/^Job title/)).toHaveValue('Head of Procurement');
    });
    expect(within(editDialog).getByRole('alert')).toHaveTextContent(/changed by someone else/i);

    await user.click(within(editDialog).getByRole('button', { name: 'Save changes' }));
    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
    expect(sentVersions).toEqual([1, 2]);
  });

  it('renders a contact with an unknown trait and displays the raw trait text on edit without breaking (FC-7)', async () => {
    const user = userEvent.setup();
    contactsStore = contactsStore.map((item) =>
      item.id === CONTACT_MAYA_ID
        ? {
            ...item,
            traits: ['ANALYTICAL', 'FUTURE_TRAIT' as ContactResponseDTO['traits'][number]],
          }
        : item,
    );
    signInWithCrmAccess();
    useStatefulContacts();

    renderAppAtUrl('/contacts');
    expect(await screen.findByText('Maya Patel')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Edit: Maya Patel' }));
    const editDialog = await screen.findByRole('dialog');
    expect(within(editDialog).getByRole('button', { name: 'Analytical' })).toHaveAttribute(
      'aria-pressed',
      'true',
    );
    expect(within(editDialog).getByText('FUTURE_TRAIT')).toBeInTheDocument();

    await user.click(within(editDialog).getByRole('button', { name: 'Save changes' }));
    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
  });
});
