import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import axe from 'axe-core';
import { http, HttpResponse } from 'msw';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { BusinessResponseDTO } from '@/features/businesses/businesses-api';
import type { ContactResponseDTO } from '@/features/contacts/contacts-api';
import {
  BUSINESS_ACME_ID,
  BUSINESS_DORMANT_ID,
  SAMPLE_ACCESS_CRM_ADMIN,
  SAMPLE_ACCESS_CRM_READ_ONLY,
  SAMPLE_BUSINESS_ACME,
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

interface RecordedRequest {
  method: string;
  url: string;
  body: unknown;
}

let businessesStore: BusinessResponseDTO[];
let contactsStore: ContactResponseDTO[];
let recordedRequests: RecordedRequest[];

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
 * Installs stateful in-memory MSW handlers for businesses and business contacts.
 */
function useStatefulBusinessesAndContacts() {
  mockServer.use(
    http.get('/api/v1/businesses', ({ request }) => {
      const requestUrl = new URL(request.url);
      recordedRequests.push({
        method: 'GET',
        url: requestUrl.pathname + requestUrl.search,
        body: null,
      });
      const activeParam = requestUrl.searchParams.get('active');
      const searchParam = requestUrl.searchParams.get('q')?.trim().toLowerCase() ?? '';
      const filtered = businessesStore.filter((item) => {
        if (activeParam === 'true' && !item.active) {
          return false;
        }
        if (activeParam === 'false' && item.active) {
          return false;
        }
        if (searchParam.length > 0) {
          const text =
            `${item.name} ${item.city ?? ''} ${item.email ?? ''} ${item.code ?? ''}`.toLowerCase();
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
    http.get('/api/v1/businesses/:businessId', ({ params }) => {
      const found = businessesStore.find((item) => item.id === params.businessId);
      if (!found) {
        return problemResponse(404, { code: 'RESOURCE_NOT_FOUND', title: 'Not found' });
      }
      return HttpResponse.json(found);
    }),
    http.get('/api/v1/businesses/:businessId/summary', ({ params }) => {
      const count = contactsStore.filter((item) => item.businessId === params.businessId).length;
      return HttpResponse.json({ contactCount: count });
    }),
    http.get('/api/v1/businesses/:businessId/contacts', ({ params }) => {
      const items = contactsStore.filter((item) => item.businessId === params.businessId);
      return HttpResponse.json(items);
    }),
    http.get('/api/v1/contacts', () =>
      HttpResponse.json({
        content: contactsStore,
        totalElements: contactsStore.length,
        totalPages: 1,
        currentPage: 0,
        pageSize: 20,
      }),
    ),
    http.post('/api/v1/businesses', async ({ request }) => {
      const body = (await request.json()) as Record<string, unknown>;
      recordedRequests.push({
        method: 'POST',
        url: new URL(request.url).pathname,
        body,
      });
      const created: BusinessResponseDTO = {
        ...SAMPLE_BUSINESS_ACME,
        id: '88888888-8888-4888-8888-888888888877',
        name: String(body.name ?? ''),
        city: typeof body.city === 'string' ? body.city : null,
        website: typeof body.website === 'string' ? body.website : null,
        active: true,
        version: 0,
      };
      businessesStore = [...businessesStore, created];
      return HttpResponse.json(created, { status: 201 });
    }),
    http.patch('/api/v1/businesses/:businessId', async ({ params, request }) => {
      const body = (await request.json()) as Record<string, unknown>;
      recordedRequests.push({
        method: 'PATCH',
        url: new URL(request.url).pathname,
        body,
      });
      const existing = businessesStore.find((item) => item.id === params.businessId);
      if (!existing) {
        return problemResponse(404, { code: 'RESOURCE_NOT_FOUND', title: 'Not found' });
      }
      const updated: BusinessResponseDTO = {
        ...existing,
        name: typeof body.name === 'string' ? body.name : existing.name,
        city: typeof body.city === 'string' ? body.city : existing.city,
        version: existing.version + 1,
      };
      businessesStore = businessesStore.map((item) => (item.id === updated.id ? updated : item));
      contactsStore = contactsStore.map((item) =>
        item.businessId === updated.id ? { ...item, businessName: updated.name } : item,
      );
      return HttpResponse.json(updated);
    }),
    http.post('/api/v1/businesses/:businessId/deactivate', ({ params }) => {
      const existing = businessesStore.find((item) => item.id === params.businessId);
      if (!existing) {
        return problemResponse(404, { code: 'RESOURCE_NOT_FOUND', title: 'Not found' });
      }
      const updated: BusinessResponseDTO = {
        ...existing,
        active: false,
        version: existing.version + 1,
      };
      businessesStore = businessesStore.map((item) => (item.id === updated.id ? updated : item));
      contactsStore = contactsStore.map((item) =>
        item.businessId === updated.id ? { ...item, businessName: updated.name } : item,
      );
      return HttpResponse.json(updated);
    }),
    http.post('/api/v1/businesses/:businessId/activate', ({ params }) => {
      const existing = businessesStore.find((item) => item.id === params.businessId);
      if (!existing) {
        return problemResponse(404, { code: 'RESOURCE_NOT_FOUND', title: 'Not found' });
      }
      const updated: BusinessResponseDTO = {
        ...existing,
        active: true,
        version: existing.version + 1,
      };
      businessesStore = businessesStore.map((item) => (item.id === updated.id ? updated : item));
      contactsStore = contactsStore.map((item) =>
        item.businessId === updated.id ? { ...item, businessName: updated.name } : item,
      );
      return HttpResponse.json(updated);
    }),
    http.delete('/api/v1/businesses/:businessId', ({ params }) => {
      const hasContacts = contactsStore.some((item) => item.businessId === params.businessId);
      if (hasContacts) {
        return problemResponse(409, {
          code: 'BUSINESS_HAS_CONTACTS',
          title: 'Conflict',
        });
      }
      businessesStore = businessesStore.filter((item) => item.id !== params.businessId);
      return new HttpResponse(null, { status: 204 });
    }),
    http.post('/api/v1/contacts', async ({ request }) => {
      const body = (await request.json()) as Record<string, unknown>;
      const businessId = String(body.businessId ?? '');
      const business = businessesStore.find((item) => item.id === businessId);
      const created: ContactResponseDTO = {
        ...SAMPLE_CONTACT_MAYA,
        id: '99999999-9999-4999-9999-999999999988',
        businessId,
        businessName: business?.name ?? 'Business',
        fullName: String(body.fullName ?? ''),
        title: String(body.title ?? ''),
        responsibility: String(body.responsibility ?? ''),
        linkedinUrl: typeof body.linkedinUrl === 'string' ? body.linkedinUrl : null,
        active: true,
        version: 0,
      };
      contactsStore = [...contactsStore, created];
      return HttpResponse.json(created, { status: 201 });
    }),
    http.delete('/api/v1/contacts/:contactId', ({ params }) => {
      contactsStore = contactsStore.filter((item) => item.id !== params.contactId);
      return new HttpResponse(null, { status: 204 });
    }),
  );
}

beforeEach(() => {
  businessesStore = structuredClone(SAMPLE_BUSINESSES);
  contactsStore = structuredClone(SAMPLE_CONTACTS);
  recordedRequests = [];
});

describe('Businesses list and detail screens (BC-16 to BC-19)', () => {
  it('filters by status, searches, and creates a new business', async () => {
    const user = userEvent.setup();
    signInWithCrmAccess();
    useStatefulBusinessesAndContacts();

    renderAppAtUrl('/businesses');
    expect(
      await screen.findByRole('link', { name: 'Acme Industrial Ltd' }, { timeout: 10_000 }),
    ).toBeInTheDocument();
    expect(await screen.findByText('Beta Dormant Inc')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /^Active$/ }));
    await waitFor(() => {
      expect(screen.queryByText('Beta Dormant Inc')).not.toBeInTheDocument();
    });

    await user.click(screen.getByRole('button', { name: /^All$/ }));
    await screen.findByText('Beta Dormant Inc');

    await user.click(screen.getByRole('button', { name: 'New business' }));
    const dialog = await screen.findByRole('dialog');
    await user.type(within(dialog).getByLabelText(/^Business name/), 'Zenith Components Pvt');
    await user.type(within(dialog).getByLabelText(/^City/), 'Bengaluru');
    await user.click(within(dialog).getByRole('button', { name: 'Create business' }));

    expect(await screen.findByText('Zenith Components Pvt')).toBeInTheDocument();
    expect(
      recordedRequests.some(
        (entry) => entry.method === 'POST' && entry.url === '/api/v1/businesses',
      ),
    ).toBe(true);
  });

  it('shows BUSINESS_HAS_CONTACTS conflict alert on delete and handles BUSINESS_VERSION_CONFLICT on edit', async () => {
    const user = userEvent.setup();
    signInWithCrmAccess();
    useStatefulBusinessesAndContacts();

    renderAppAtUrl('/businesses');
    await screen.findByRole('link', { name: 'Acme Industrial Ltd' });

    await user.click(screen.getByRole('button', { name: 'Delete: Acme Industrial Ltd' }));
    const deleteDialog = await screen.findByRole('alertdialog');
    await user.click(within(deleteDialog).getByRole('button', { name: 'Delete business' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(/still has contacts/i);
    expect(screen.getByRole('link', { name: 'Acme Industrial Ltd' })).toBeInTheDocument();

    mockServer.use(
      http.patch('/api/v1/businesses/:businessId', () =>
        problemResponse(409, {
          code: 'BUSINESS_VERSION_CONFLICT',
          title: 'Version conflict',
        }),
      ),
    );
    await user.click(screen.getByRole('button', { name: 'Edit business: Acme Industrial Ltd' }));
    const editDialog = await screen.findByRole('dialog');
    const nameInput = within(editDialog).getByLabelText(/^Business name/);
    await user.clear(nameInput);
    await user.type(nameInput, 'Acme Renamed');
    await user.click(within(editDialog).getByRole('button', { name: 'Save changes' }));

    expect(await within(editDialog).findByRole('alert')).toHaveTextContent(
      /changed by someone else/i,
    );
  });

  it('gates Contacts tab Add, Edit, and Delete buttons on CONTACTS write permission (BC-16)', async () => {
    const user = userEvent.setup();
    signInWithCrmAccess(SAMPLE_ACCESS_CRM_ADMIN);
    useStatefulBusinessesAndContacts();

    const firstRender = renderAppAtUrl(`/businesses/${BUSINESS_ACME_ID}`);
    await screen.findByRole('heading', { name: 'Acme Industrial Ltd' });
    await user.click(screen.getByRole('tab', { name: /Contacts/i }));
    expect(await screen.findByText('Maya Patel')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'New contact' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Edit: Maya Patel' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Delete: Maya Patel' })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'New contact' }));
    const contactDialog = await screen.findByRole('dialog');
    await user.type(within(contactDialog).getByLabelText(/^Full name/), 'Karan Mehta');
    await user.type(within(contactDialog).getByLabelText(/^Job title/), 'Head of IT');
    await user.type(
      within(contactDialog).getByLabelText(/^Responsibility/),
      'Approves security and SSO integrations.',
    );
    await user.click(within(contactDialog).getByRole('button', { name: 'Create contact' }));
    expect(await screen.findByText('Karan Mehta')).toBeInTheDocument();

    firstRender.unmount();

    signInWithCrmAccess(SAMPLE_ACCESS_CRM_READ_ONLY);
    useStatefulBusinessesAndContacts();
    renderAppAtUrl(`/businesses/${BUSINESS_ACME_ID}`);
    await screen.findByRole('heading', { name: 'Acme Industrial Ltd' }, { timeout: 10_000 });
    await user.click(screen.getByRole('tab', { name: /Contacts/i }));
    await screen.findByText('Maya Patel');

    expect(screen.queryByRole('button', { name: 'New contact' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Edit: Maya Patel' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Delete: Maya Patel' })).not.toBeInTheDocument();
  });

  it('renders unsafe stored website schemes as plain text and safe URLs as links (BC-17)', async () => {
    businessesStore = businessesStore.map((item) =>
      item.id === BUSINESS_DORMANT_ID ? { ...item, website: 'javascript:alert(1)' } : item,
    );
    signInWithCrmAccess();
    useStatefulBusinessesAndContacts();

    const unsafeRender = renderAppAtUrl(`/businesses/${BUSINESS_DORMANT_ID}`);
    await screen.findByRole('heading', { name: 'Beta Dormant Inc' });
    expect(screen.getByText('javascript:alert(1)')).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /javascript:alert/i })).not.toBeInTheDocument();
    expect(document.querySelector('a[href^="javascript:"]')).toBeNull();
    expect(screen.getByText(/This business is inactive/i)).toBeInTheDocument();
    unsafeRender.unmount();

    signInWithCrmAccess();
    useStatefulBusinessesAndContacts();
    renderAppAtUrl(`/businesses/${BUSINESS_ACME_ID}`);
    await screen.findByRole('heading', { name: 'Acme Industrial Ltd' }, { timeout: 10_000 });
    const safeLink = await screen.findByRole('link', { name: 'https://acme.example.com' });
    expect(safeLink).toHaveAttribute('href', 'https://acme.example.com/');
    expect(safeLink).toHaveAttribute('rel', 'noopener noreferrer');
  });

  it('does not leak previous-tenant businesses when switching tenants (BC-18)', async () => {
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
      http.get('/api/v1/businesses', () => {
        const tenantRow: BusinessResponseDTO =
          activeTenantId === TENANT_ALPHA.id
            ? {
                ...SAMPLE_BUSINESS_ACME,
                id: '88888888-8888-4888-8888-888888888811',
                name: 'Alpha Motors Ltd',
              }
            : {
                ...SAMPLE_BUSINESS_ACME,
                id: '88888888-8888-4888-8888-888888888822',
                name: 'Beta Haulage Co',
              };
        return HttpResponse.json({
          content: [tenantRow],
          totalElements: 1,
          totalPages: 1,
          currentPage: 0,
          pageSize: 20,
        });
      }),
    );

    renderAppAtUrl('/businesses');
    expect(
      await screen.findByText('Alpha Motors Ltd', {}, { timeout: 10_000 }),
    ).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /: switch business$/ }));
    await user.click(await screen.findByRole('menuitem', { name: 'Northstar Logistics' }));

    expect(await screen.findByText('Beta Haulage Co')).toBeInTheDocument();
    expect(screen.queryByText('Alpha Motors Ltd')).not.toBeInTheDocument();
  });

  it('passes axe-core accessibility checks on Businesses list and detail tabs (BC-19)', async () => {
    const user = userEvent.setup();
    signInWithCrmAccess();
    useStatefulBusinessesAndContacts();

    const listRender = renderAppAtUrl('/businesses');
    await screen.findByRole('link', { name: 'Acme Industrial Ltd' });
    await expectNoAccessibilityViolations();
    listRender.unmount();

    signInWithCrmAccess();
    useStatefulBusinessesAndContacts();
    renderAppAtUrl(`/businesses/${BUSINESS_ACME_ID}`);
    await screen.findByRole('heading', { name: 'Acme Industrial Ltd' }, { timeout: 10_000 });
    await expectNoAccessibilityViolations();

    await user.click(screen.getByRole('tab', { name: /Contacts/i }));
    await screen.findByText('Maya Patel');
    await expectNoAccessibilityViolations();
  });

  it('passes axe-core checks on the New business dialog (BC-19)', async () => {
    const user = userEvent.setup();
    signInWithCrmAccess();
    useStatefulBusinessesAndContacts();

    renderAppAtUrl('/businesses');
    await screen.findByRole('link', { name: 'Acme Industrial Ltd' });
    await user.click(screen.getByRole('button', { name: 'New business' }));
    await screen.findByRole('dialog');
    await expectNoAccessibilityViolations();
  });

  it('passes axe-core checks on the delete confirmation (BC-19)', async () => {
    const user = userEvent.setup();
    signInWithCrmAccess();
    useStatefulBusinessesAndContacts();

    renderAppAtUrl('/businesses');
    await screen.findByRole('link', { name: 'Acme Industrial Ltd' });
    await user.click(screen.getByRole('button', { name: 'Delete: Acme Industrial Ltd' }));
    await screen.findByRole('alertdialog');
    await expectNoAccessibilityViolations();
  });

  it('opens the New business dialog from the keyboard and returns focus to the button on Escape (BC-19)', async () => {
    const user = userEvent.setup();
    signInWithCrmAccess();
    useStatefulBusinessesAndContacts();

    renderAppAtUrl('/businesses');
    await screen.findByRole('link', { name: 'Acme Industrial Ltd' });

    const newBusinessButton = screen.getByRole('button', { name: 'New business' });
    newBusinessButton.focus();
    await user.keyboard('{Enter}');
    expect(await screen.findByRole('dialog')).toBeInTheDocument();

    await user.keyboard('{Escape}');
    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
    expect(newBusinessButton).toHaveFocus();
  });

  it('shows inline messages for a missing name and a non-http website and sends nothing', async () => {
    const user = userEvent.setup();
    signInWithCrmAccess();
    useStatefulBusinessesAndContacts();

    renderAppAtUrl('/businesses');
    await screen.findByRole('link', { name: 'Acme Industrial Ltd' });
    await user.click(screen.getByRole('button', { name: 'New business' }));
    const createDialog = await screen.findByRole('dialog');

    await user.type(within(createDialog).getByLabelText(/^Website/), 'javascript:alert(1)');
    await user.click(within(createDialog).getByRole('button', { name: 'Create business' }));

    expect(await within(createDialog).findByText('Enter a business name.')).toBeInTheDocument();
    expect(
      within(createDialog).getByText('Enter a full http:// or https:// web address.'),
    ).toBeInTheDocument();
    expect(recordedRequests.some((entry) => entry.method === 'POST')).toBe(false);
  });

  it('shows the error with a Retry button when loading businesses fails, then recovers', async () => {
    const user = userEvent.setup();
    signInWithCrmAccess();
    useStatefulBusinessesAndContacts();
    let failLoading = true;
    mockServer.use(
      http.get('/api/v1/businesses', () =>
        failLoading
          ? problemResponse(500, { code: 'INTERNAL_ERROR', title: 'Server error' })
          : HttpResponse.json({
              content: SAMPLE_BUSINESSES,
              totalElements: SAMPLE_BUSINESSES.length,
              totalPages: 1,
              currentPage: 0,
              pageSize: 20,
            }),
      ),
    );

    renderAppAtUrl('/businesses');
    expect(await screen.findByRole('alert')).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Acme Industrial Ltd' })).not.toBeInTheDocument();

    failLoading = false;
    await user.click(screen.getByRole('button', { name: 'Retry' }));
    expect(await screen.findByRole('link', { name: 'Acme Industrial Ltd' })).toBeInTheDocument();
  });

  it('shows the empty state when there are no businesses', async () => {
    signInWithCrmAccess();
    useStatefulBusinessesAndContacts();
    businessesStore = [];

    renderAppAtUrl('/businesses');
    expect(await screen.findByText('No businesses found')).toBeInTheDocument();
  });

  it('lets the user save again after BUSINESS_VERSION_CONFLICT because the dialog reloads the current version', async () => {
    const user = userEvent.setup();
    const sentVersions: number[] = [];
    signInWithCrmAccess();
    useStatefulBusinessesAndContacts();
    mockServer.use(
      http.patch(`/api/v1/businesses/${BUSINESS_ACME_ID}`, async ({ request }) => {
        const body = (await request.json()) as { version: number; name: string };
        sentVersions.push(body.version);
        const currentBusiness = businessesStore.find((item) => item.id === BUSINESS_ACME_ID);
        if (!currentBusiness || body.version !== currentBusiness.version) {
          return problemResponse(409, {
            code: 'BUSINESS_VERSION_CONFLICT',
            title: 'Version conflict',
          });
        }
        const updatedBusiness = {
          ...currentBusiness,
          name: body.name,
          version: currentBusiness.version + 1,
        };
        businessesStore = businessesStore.map((item) =>
          item.id === updatedBusiness.id ? updatedBusiness : item,
        );
        return HttpResponse.json(updatedBusiness);
      }),
    );

    renderAppAtUrl('/businesses');
    await screen.findByRole('link', { name: 'Acme Industrial Ltd' });
    await user.click(screen.getByRole('button', { name: 'Edit business: Acme Industrial Ltd' }));
    const editDialog = await screen.findByRole('dialog');

    // Someone else renames the business first: the stored row moves to the next version.
    businessesStore = businessesStore.map((item) =>
      item.id === BUSINESS_ACME_ID
        ? { ...item, name: 'Acme Industrial Group', version: item.version + 1 }
        : item,
    );
    await user.click(within(editDialog).getByRole('button', { name: 'Save changes' }));

    expect(await within(editDialog).findByRole('alert')).toHaveTextContent(
      /changed by someone else/i,
    );
    await waitFor(() => {
      expect(within(editDialog).getByLabelText(/^Business name/)).toHaveValue(
        'Acme Industrial Group',
      );
    });
    expect(within(editDialog).getByRole('alert')).toHaveTextContent(/changed by someone else/i);

    await user.click(within(editDialog).getByRole('button', { name: 'Save changes' }));
    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
    expect(sentVersions).toEqual([SAMPLE_BUSINESS_ACME.version, SAMPLE_BUSINESS_ACME.version + 1]);
  });

  it('does not show the previous tenant business on the detail page after a tenant switch (BC-18)', async () => {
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
      http.get('/api/v1/businesses/:businessId', () =>
        HttpResponse.json({
          ...SAMPLE_BUSINESS_ACME,
          name: activeTenantId === TENANT_ALPHA.id ? 'Alpha Motors Ltd' : 'Beta Haulage Co',
        }),
      ),
      http.get('/api/v1/businesses/:businessId/summary', () =>
        HttpResponse.json({ contactCount: 0 }),
      ),
      http.get('/api/v1/businesses/:businessId/contacts', () => HttpResponse.json([])),
    );

    renderAppAtUrl(`/businesses/${BUSINESS_ACME_ID}`);
    expect(await screen.findByRole('heading', { name: 'Alpha Motors Ltd' })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /: switch business$/ }));
    await user.click(await screen.findByRole('menuitem', { name: 'Northstar Logistics' }));

    expect(await screen.findByRole('heading', { name: 'Beta Haulage Co' })).toBeInTheDocument();
    expect(screen.queryByText('Alpha Motors Ltd')).not.toBeInTheDocument();
  });

  it('blocks over-limit city in the business dialog and accepts values at OpenAPI limits (FC-1)', async () => {
    const user = userEvent.setup();
    signInWithCrmAccess();
    useStatefulBusinessesAndContacts();

    renderAppAtUrl('/businesses');
    await screen.findByRole('link', { name: 'Acme Industrial Ltd' });
    await user.click(screen.getByRole('button', { name: 'New business' }));
    const createDialog = await screen.findByRole('dialog');

    const nameInput = within(createDialog).getByLabelText(/^Business name/);
    const cityInput = within(createDialog).getByLabelText(/^City/);
    const codeInput = within(createDialog).getByLabelText(/^Business code/);
    const externalRefInput = within(createDialog).getByLabelText(/^External reference/);

    await user.type(nameInput, 'Limit Test Corp');
    await user.click(cityInput);
    await user.paste('a'.repeat(101));
    await user.click(within(createDialog).getByRole('button', { name: 'Create business' }));

    await waitFor(() => {
      expect(cityInput).toHaveAttribute('aria-invalid', 'true');
    });
    expect(recordedRequests.some((entry) => entry.method === 'POST')).toBe(false);

    await user.clear(cityInput);
    await user.click(cityInput);
    await user.paste('a'.repeat(100));
    await user.click(codeInput);
    await user.paste('c'.repeat(60));
    await user.click(externalRefInput);
    await user.paste('b'.repeat(120));
    await user.click(within(createDialog).getByRole('button', { name: 'Create business' }));

    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
    expect(
      recordedRequests.some(
        (entry) => entry.method === 'POST' && entry.url === '/api/v1/businesses',
      ),
    ).toBe(true);
  });

  it('deactivates and reactivates a business from the list with confirmation and toast announcements (FC-2)', async () => {
    const user = userEvent.setup();
    signInWithCrmAccess();
    useStatefulBusinessesAndContacts();

    renderAppAtUrl('/businesses');
    await screen.findByRole('link', { name: 'Acme Industrial Ltd' });

    const acmeRow = screen.getByRole('row', { name: /Acme Industrial Ltd/ });
    await user.click(
      within(acmeRow).getByRole('button', { name: 'Deactivate: Acme Industrial Ltd' }),
    );
    const confirmDialog = await screen.findByRole('alertdialog');
    await user.click(within(confirmDialog).getByRole('button', { name: 'Deactivate' }));

    expect(await screen.findByText('Business deactivated.')).toBeInTheDocument();
    const updatedRowAfterDeactivate = screen.getByRole('row', { name: /Acme Industrial Ltd/ });
    expect(within(updatedRowAfterDeactivate).getByText('Inactive')).toBeInTheDocument();
    expect(
      within(updatedRowAfterDeactivate).getByRole('button', {
        name: 'Activate: Acme Industrial Ltd',
      }),
    ).toBeInTheDocument();

    await user.click(
      within(updatedRowAfterDeactivate).getByRole('button', {
        name: 'Activate: Acme Industrial Ltd',
      }),
    );
    expect(await screen.findByText('Business reactivated.')).toBeInTheDocument();
    const updatedRowAfterActivate = screen.getByRole('row', { name: /Acme Industrial Ltd/ });
    expect(within(updatedRowAfterActivate).getByText('Active')).toBeInTheDocument();
    expect(
      within(updatedRowAfterActivate).getByRole('button', {
        name: 'Deactivate: Acme Industrial Ltd',
      }),
    ).toBeInTheDocument();
  });

  it('deactivates and reactivates from the detail page and disables Add contact while inactive (FC-2)', async () => {
    const user = userEvent.setup();
    signInWithCrmAccess();
    useStatefulBusinessesAndContacts();

    renderAppAtUrl(`/businesses/${BUSINESS_ACME_ID}`);
    await screen.findByRole('heading', { name: 'Acme Industrial Ltd' });

    await user.click(screen.getByRole('button', { name: 'Deactivate' }));
    const confirmDialog = await screen.findByRole('alertdialog');
    await user.click(within(confirmDialog).getByRole('button', { name: 'Deactivate' }));

    expect(await screen.findByText('Business deactivated.')).toBeInTheDocument();
    expect(screen.getByText('Inactive')).toBeInTheDocument();
    expect(screen.getByText(/This business is inactive/i)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Activate' })).toBeInTheDocument();

    await user.click(screen.getByRole('tab', { name: /Contacts/i }));
    expect(await screen.findByText('Maya Patel')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'New contact' })).toBeDisabled();

    await user.click(screen.getByRole('button', { name: 'Activate' }));
    expect(await screen.findByText('Business reactivated.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Deactivate' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'New contact' })).toBeEnabled();
  });

  it('updates businessName on cached Contacts list and business Contacts tab after renaming a business (FC-6)', async () => {
    const user = userEvent.setup();
    signInWithCrmAccess();
    useStatefulBusinessesAndContacts();

    renderAppAtUrl('/contacts');
    expect(await screen.findByText('Maya Patel')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Acme Industrial Ltd' })).toBeInTheDocument();

    await user.click(screen.getByRole('link', { name: 'Acme Industrial Ltd' }));
    expect(await screen.findByRole('heading', { name: 'Acme Industrial Ltd' })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Edit business' }));
    const editDialog = await screen.findByRole('dialog');
    const nameInput = within(editDialog).getByLabelText(/^Business name/);
    await user.clear(nameInput);
    await user.type(nameInput, 'Acme Global Ltd');
    await user.click(within(editDialog).getByRole('button', { name: 'Save changes' }));

    expect(await screen.findByRole('heading', { name: 'Acme Global Ltd' })).toBeInTheDocument();

    await user.click(screen.getByRole('tab', { name: /Contacts/i }));
    await user.click(await screen.findByRole('button', { name: 'Edit: Maya Patel' }));
    const contactDialog = await screen.findByRole('dialog');
    expect(within(contactDialog).getByLabelText(/^Business/)).toHaveValue('Acme Global Ltd');
    await user.click(within(contactDialog).getByRole('button', { name: 'Cancel' }));

    const navigation = screen.getByRole('navigation', { name: 'Primary navigation' });
    await user.click(within(navigation).getByRole('link', { name: 'Contacts' }));

    await waitFor(
      () => {
        const contactsTable = screen.getByRole('table');
        expect(
          within(contactsTable).getByRole('link', { name: 'Acme Global Ltd' }),
        ).toBeInTheDocument();
        expect(within(contactsTable).queryByText('Acme Industrial Ltd')).not.toBeInTheDocument();
      },
      { timeout: 5_000 },
    );
  });

  it('shows a cap notice when total contacts exceed the loaded list and keeps the tab count total (FC-4)', async () => {
    const user = userEvent.setup();
    signInWithCrmAccess();
    useStatefulBusinessesAndContacts();
    mockServer.use(
      http.get(`/api/v1/businesses/${BUSINESS_ACME_ID}/summary`, () =>
        HttpResponse.json({ contactCount: 245 }),
      ),
    );

    renderAppAtUrl(`/businesses/${BUSINESS_ACME_ID}`);
    await screen.findByRole('heading', { name: 'Acme Industrial Ltd' });

    const contactsTab = screen.getByRole('tab', { name: 'Contacts (245)' });
    expect(contactsTab).toBeInTheDocument();
    await user.click(contactsTab);

    expect(await screen.findByText('Maya Patel')).toBeInTheDocument();
    expect(screen.getByText('Showing 1 of 245 contacts.')).toBeInTheDocument();
  });

  it('supports WAI-ARIA keyboard navigation and tab-panel linkage on Business detail tabs (FC-5)', async () => {
    const user = userEvent.setup();
    signInWithCrmAccess();
    useStatefulBusinessesAndContacts();

    renderAppAtUrl(`/businesses/${BUSINESS_ACME_ID}`);
    await screen.findByRole('heading', { name: 'Acme Industrial Ltd' });

    const overviewTab = screen.getByRole('tab', { name: 'Overview' });
    const contactsTab = screen.getByRole('tab', { name: /Contacts/i });

    expect(overviewTab).toHaveAttribute('tabindex', '0');
    expect(contactsTab).toHaveAttribute('tabindex', '-1');

    const overviewPanelId = overviewTab.getAttribute('aria-controls');
    expect(overviewPanelId).toBeTruthy();
    const overviewPanel = screen.getByRole('tabpanel');
    expect(overviewPanel).toHaveAttribute('id', overviewPanelId);
    expect(overviewPanel).toHaveAttribute('aria-labelledby', overviewTab.id);

    overviewTab.focus();
    await user.keyboard('{ArrowRight}');
    expect(contactsTab).toHaveFocus();
    expect(contactsTab).toHaveAttribute('aria-selected', 'true');
    expect(contactsTab).toHaveAttribute('tabindex', '0');
    expect(overviewTab).toHaveAttribute('tabindex', '-1');

    const contactsPanelId = contactsTab.getAttribute('aria-controls');
    expect(contactsPanelId).toBeTruthy();
    const contactsPanel = screen.getByRole('tabpanel');
    expect(contactsPanel).toHaveAttribute('id', contactsPanelId);
    expect(contactsPanel).toHaveAttribute('aria-labelledby', contactsTab.id);

    await user.keyboard('{ArrowRight}');
    expect(overviewTab).toHaveFocus();
    expect(overviewTab).toHaveAttribute('aria-selected', 'true');

    await user.keyboard('{End}');
    expect(contactsTab).toHaveFocus();
    expect(contactsTab).toHaveAttribute('aria-selected', 'true');

    await user.keyboard('{Home}');
    expect(overviewTab).toHaveFocus();
    expect(overviewTab).toHaveAttribute('aria-selected', 'true');

    await user.keyboard('{ArrowLeft}');
    expect(contactsTab).toHaveFocus();
    expect(contactsTab).toHaveAttribute('aria-selected', 'true');

    await user.keyboard('{ArrowLeft}');
    expect(overviewTab).toHaveFocus();
    expect(overviewTab).toHaveAttribute('aria-selected', 'true');

    await expectNoAccessibilityViolations();
  });
});
