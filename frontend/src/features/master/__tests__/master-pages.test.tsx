import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import axe from 'axe-core';
import { http, HttpResponse } from 'msw';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { MasterItemResponseDTO } from '@/features/master/master-api';
import {
  MASTER_STATUS_ARCHIVED_CUSTOM_ID,
  MASTER_STATUS_ASSIGNED_ID,
  MASTER_STATUS_CUSTOM_ID,
  MASTER_STATUS_NEW_ID,
  SAMPLE_ACCESS_MASTER_ADMIN,
  SAMPLE_ACCESS_MASTER_READ_ONLY,
  SAMPLE_ACCESS_STANDARD_USER,
  SAMPLE_MASTER_ITEMS_BY_TYPE,
  SAMPLE_MASTER_TYPES,
  SAMPLE_PAGES_WITH_MASTER,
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

interface RecordedMasterRequest {
  method: string;
  url: string;
  body: unknown;
}

let masterItemsStore: Record<string, MasterItemResponseDTO[]>;
let recordedRequests: RecordedMasterRequest[];

/**
 * Runs axe-core accessibility checks on the rendered page while disabling JSDOM-unsupported color-contrast.
 */
async function expectNoAccessibilityViolations(): Promise<void> {
  const results = await axe.run(document.body, {
    rules: { 'color-contrast': { enabled: false } },
  });
  const violations = results.violations.map(
    (violation) =>
      `${violation.id}: ${violation.help} -> ${violation.nodes.map((node) => node.target.join(' ')).join(', ')}`,
  );
  expect(violations).toEqual([]);
}

/**
 * Configures MSW auth, page registry, and access responses with master data pages enabled.
 */
function signInWithMasterAccess(
  access = SAMPLE_ACCESS_MASTER_ADMIN,
  session = SAMPLE_SESSION_SINGLE_TENANT,
) {
  mockServer.use(
    http.post('/api/v1/auth/refresh', () => HttpResponse.json(session)),
    http.get('/api/v1/me/access', () => HttpResponse.json(access)),
    http.get('/api/v1/pages', () => HttpResponse.json(SAMPLE_PAGES_WITH_MASTER)),
  );
}

/**
 * Installs stateful in-memory MSW handlers for master-types and master item endpoints.
 */
function useStatefulMasterLists() {
  mockServer.use(
    http.get('/api/v1/master-types', () => HttpResponse.json(SAMPLE_MASTER_TYPES)),
    http.get('/api/v1/masters/:typeCode/items', ({ params, request }) => {
      const typeCode = String(params.typeCode ?? '');
      const requestUrl = new URL(request.url);
      recordedRequests.push({
        method: 'GET',
        url: requestUrl.pathname + requestUrl.search,
        body: null,
      });
      const activeParam = requestUrl.searchParams.get('active');
      const items = [...(masterItemsStore[typeCode] ?? [])].sort(
        (firstItem, secondItem) => firstItem.sortOrder - secondItem.sortOrder,
      );
      const filteredItems = items.filter((masterItem) => {
        if (activeParam === 'true') {
          return masterItem.active;
        }
        if (activeParam === 'false') {
          return !masterItem.active;
        }
        return true;
      });
      return HttpResponse.json(filteredItems);
    }),
    http.post('/api/v1/masters/:typeCode/items', async ({ params, request }) => {
      const typeCode = String(params.typeCode ?? '');
      const body = (await request.json()) as {
        code?: string;
        label: string;
        category?: string;
        color?: string;
        sortOrder?: number;
      };
      recordedRequests.push({
        method: 'POST',
        url: new URL(request.url).pathname,
        body,
      });
      const currentList = masterItemsStore[typeCode] ?? [];
      const generatedCode =
        body.code ??
        body.label
          .trim()
          .toUpperCase()
          .replace(/[^A-Z0-9]+/g, '_');
      const createdItem: MasterItemResponseDTO = {
        id: `aaaa1111-1111-4111-8111-1111111112${String(currentList.length + 10)}`,
        typeCode,
        code: generatedCode,
        label: body.label,
        category: body.category ?? null,
        color: body.color ?? null,
        sortOrder: body.sortOrder ?? (currentList.length + 1) * 10,
        system: false,
        active: true,
        createdAt: '2026-12-17T08:10:00Z',
        updatedAt: '2026-12-17T08:10:00Z',
        version: 0,
      };
      masterItemsStore[typeCode] = [...currentList, createdItem];
      return HttpResponse.json(createdItem);
    }),
    http.patch('/api/v1/masters/:typeCode/items/:itemId', async ({ params, request }) => {
      const typeCode = String(params.typeCode ?? '');
      const itemId = String(params.itemId ?? '');
      const body = (await request.json()) as {
        code: string;
        label: string;
        category?: string;
        color?: string;
        sortOrder: number;
        version: number;
      };
      recordedRequests.push({
        method: 'PATCH',
        url: new URL(request.url).pathname,
        body,
      });
      const currentList = masterItemsStore[typeCode] ?? [];
      const existingItem = currentList.find((item) => item.id === itemId);
      if (!existingItem) {
        return problemResponse(404, { code: 'RESOURCE_NOT_FOUND', title: 'Not found' });
      }
      if (body.version !== existingItem.version) {
        return problemResponse(409, {
          code: 'MASTER_ITEM_VERSION_CONFLICT',
          title: 'Version conflict',
        });
      }
      const updatedItem: MasterItemResponseDTO = {
        ...existingItem,
        code: body.code,
        label: body.label,
        category: body.category ?? null,
        color: body.color ?? null,
        sortOrder: body.sortOrder,
        version: existingItem.version + 1,
        updatedAt: '2026-12-17T08:20:00Z',
      };
      masterItemsStore[typeCode] = currentList.map((item) =>
        item.id === updatedItem.id ? updatedItem : item,
      );
      return HttpResponse.json(updatedItem);
    }),
    http.post('/api/v1/masters/:typeCode/items/:itemId/deactivate', ({ params, request }) => {
      const typeCode = String(params.typeCode ?? '');
      const itemId = String(params.itemId ?? '');
      recordedRequests.push({ method: 'POST', url: new URL(request.url).pathname, body: null });
      const currentList = masterItemsStore[typeCode] ?? [];
      const existingItem = currentList.find((item) => item.id === itemId);
      if (!existingItem) {
        return problemResponse(404, { code: 'RESOURCE_NOT_FOUND', title: 'Not found' });
      }
      const updatedItem: MasterItemResponseDTO = {
        ...existingItem,
        active: false,
        version: existingItem.version + 1,
      };
      masterItemsStore[typeCode] = currentList.map((item) =>
        item.id === updatedItem.id ? updatedItem : item,
      );
      return HttpResponse.json(updatedItem);
    }),
    http.post('/api/v1/masters/:typeCode/items/:itemId/reactivate', ({ params, request }) => {
      const typeCode = String(params.typeCode ?? '');
      const itemId = String(params.itemId ?? '');
      recordedRequests.push({ method: 'POST', url: new URL(request.url).pathname, body: null });
      const currentList = masterItemsStore[typeCode] ?? [];
      const existingItem = currentList.find((item) => item.id === itemId);
      if (!existingItem) {
        return problemResponse(404, { code: 'RESOURCE_NOT_FOUND', title: 'Not found' });
      }
      const updatedItem: MasterItemResponseDTO = {
        ...existingItem,
        active: true,
        version: existingItem.version + 1,
      };
      masterItemsStore[typeCode] = currentList.map((item) =>
        item.id === updatedItem.id ? updatedItem : item,
      );
      return HttpResponse.json(updatedItem);
    }),
    http.post('/api/v1/masters/:typeCode/reorder', async ({ params, request }) => {
      const typeCode = String(params.typeCode ?? '');
      const body = (await request.json()) as { orderedItemIds: string[] };
      recordedRequests.push({
        method: 'POST',
        url: new URL(request.url).pathname,
        body,
      });
      const currentList = masterItemsStore[typeCode] ?? [];
      const byId = new Map(currentList.map((item) => [item.id, item]));
      const reorderedList = body.orderedItemIds
        .map((id, index) => {
          const matched = byId.get(id);
          return matched ? { ...matched, sortOrder: (index + 1) * 10 } : null;
        })
        .filter((item): item is MasterItemResponseDTO => item !== null);
      masterItemsStore[typeCode] = reorderedList;
      return HttpResponse.json(reorderedList);
    }),
    http.delete('/api/v1/masters/:typeCode/items/:itemId', ({ params, request }) => {
      const typeCode = String(params.typeCode ?? '');
      const itemId = String(params.itemId ?? '');
      recordedRequests.push({ method: 'DELETE', url: new URL(request.url).pathname, body: null });
      const currentList = masterItemsStore[typeCode] ?? [];
      masterItemsStore[typeCode] = currentList.filter((item) => item.id !== itemId);
      return new HttpResponse(null, { status: 200 });
    }),
  );
}

beforeEach(() => {
  masterItemsStore = structuredClone(SAMPLE_MASTER_ITEMS_BY_TYPE);
  recordedRequests = [];
});

describe('Master data screens (QUERY_TYPES and FOLLOW_UP_LISTS)', () => {
  it('renders lists for Query types and Follow-up lists dynamically with badges, swatches, raw unknown categories, and keyboard tabs', async () => {
    const user = userEvent.setup();
    masterItemsStore.INQUIRY_STATUS = masterItemsStore.INQUIRY_STATUS!.map((item) =>
      item.id === MASTER_STATUS_CUSTOM_ID ? { ...item, category: 'FUTURE_CATEGORY' } : item,
    );
    signInWithMasterAccess();
    useStatefulMasterLists();

    renderAppAtUrl('/master/query-types');
    expect(await screen.findByRole('heading', { name: 'Query types' })).toBeInTheDocument();
    expect(await screen.findByText('New')).toBeInTheDocument();

    const newRow = screen.getByRole('row', { name: /New/ });
    expect(within(newRow).getByText('Default')).toBeInTheDocument();
    expect(within(newRow).getByText('#2563EB')).toBeInTheDocument();
    expect(within(newRow).queryByRole('button', { name: /Delete: New/ })).not.toBeInTheDocument();

    const qualifyingRow = screen.getByRole('row', { name: /Qualifying/ });
    expect(within(qualifyingRow).getByText('FUTURE_CATEGORY')).toBeInTheDocument();
    expect(
      within(qualifyingRow).getByRole('button', { name: 'Delete: Qualifying' }),
    ).toBeInTheDocument();

    const statusesTab = screen.getByRole('tab', { name: 'Inquiry statuses' });
    const queryTypesTab = screen.getByRole('tab', { name: 'Inquiry query types' });
    statusesTab.focus();
    await user.keyboard('{ArrowRight}');
    expect(queryTypesTab).toHaveFocus();
    expect(await screen.findByText('General')).toBeInTheDocument();

    const navigation = screen.getByRole('navigation', { name: 'Primary navigation' });
    await user.click(within(navigation).getByRole('link', { name: 'Follow-up lists' }));
    expect(await screen.findByRole('heading', { name: 'Follow-up lists' })).toBeInTheDocument();
    expect(await screen.findByText('Call')).toBeInTheDocument();
    expect(screen.getByRole('tab', { name: 'Communication types' })).toBeInTheDocument();
    expect(screen.getByRole('tab', { name: 'Communication outcomes' })).toBeInTheDocument();

    await expectNoAccessibilityViolations();
  });

  it('validates fields against OpenAPI limits and creates a new item with optional auto-generated code', async () => {
    const user = userEvent.setup();
    signInWithMasterAccess();
    useStatefulMasterLists();

    renderAppAtUrl('/master/query-types');
    await screen.findByText('New');

    await user.click(screen.getByRole('button', { name: 'New item' }));
    const createDialog = await screen.findByRole('dialog');

    await user.type(within(createDialog).getByLabelText(/^Code/), 'bad-code');
    await user.type(within(createDialog).getByLabelText(/^Colour/), '#123');
    await user.click(within(createDialog).getByRole('button', { name: 'Create item' }));

    expect(await within(createDialog).findByText('Enter an item label.')).toBeInTheDocument();
    expect(
      within(createDialog).getByText(/uppercase letters, digits, and underscores/i),
    ).toBeInTheDocument();
    expect(within(createDialog).getByText('Choose a category.')).toBeInTheDocument();
    expect(
      within(createDialog).getByText('Enter a 6-digit hex colour such as #2563EB.'),
    ).toBeInTheDocument();
    expect(recordedRequests.some((entry) => entry.method === 'POST')).toBe(false);

    await user.clear(within(createDialog).getByLabelText(/^Code/));
    await user.type(within(createDialog).getByLabelText(/^Label/), 'Waiting on client');
    await user.selectOptions(within(createDialog).getByLabelText(/^Category/), 'ACTIVE');
    await user.clear(within(createDialog).getByLabelText(/^Colour/));
    await user.type(within(createDialog).getByLabelText(/^Colour/), '#10B981');
    await user.click(within(createDialog).getByRole('button', { name: 'Create item' }));

    expect(await screen.findByText('Waiting on client')).toBeInTheDocument();
    expect(screen.getByText('WAITING_ON_CLIENT')).toBeInTheDocument();
    expect(screen.getByText('Master item created.')).toBeInTheDocument();
  });

  it('locks code and category on system items and keeps typed input on MASTER_ITEM_VERSION_CONFLICT reload', async () => {
    const user = userEvent.setup();
    signInWithMasterAccess();
    useStatefulMasterLists();

    renderAppAtUrl('/master/query-types');
    await screen.findByText('New');

    await user.click(screen.getByRole('button', { name: 'Edit: New' }));
    const systemDialog = await screen.findByRole('dialog');
    expect(within(systemDialog).getByLabelText(/^Code/)).toBeDisabled();
    expect(within(systemDialog).getByLabelText(/^Category/)).toBeDisabled();
    await user.click(within(systemDialog).getByRole('button', { name: 'Cancel' }));
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());

    await user.click(screen.getByRole('button', { name: 'Edit: Qualifying' }));
    const editDialog = await screen.findByRole('dialog');

    // Simulate a concurrent edit moving Qualifying from version 1 to version 2.
    masterItemsStore.INQUIRY_STATUS = masterItemsStore.INQUIRY_STATUS!.map((item) =>
      item.id === MASTER_STATUS_CUSTOM_ID
        ? { ...item, label: 'Server Renamed', version: item.version + 1 }
        : item,
    );

    const labelInput = within(editDialog).getByLabelText(/^Label/);
    await user.clear(labelInput);
    await user.type(labelInput, 'My Updated Label');
    await user.click(within(editDialog).getByRole('button', { name: 'Save changes' }));

    expect(await within(editDialog).findByRole('alert')).toHaveTextContent(
      /changed by someone else\. The latest data has been reloaded\./i,
    );
    // User's typed input must remain preserved across the conflict reload.
    expect(labelInput).toHaveValue('My Updated Label');

    await waitFor(() => {
      expect(screen.getByText('Server Renamed')).toBeInTheDocument();
    });

    await user.click(within(editDialog).getByRole('button', { name: 'Save changes' }));
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    expect(await screen.findByText('My Updated Label')).toBeInTheDocument();

    const patchCalls = recordedRequests.filter((entry) => entry.method === 'PATCH');
    expect(patchCalls.map((call) => (call.body as { version: number }).version)).toEqual([1, 2]);
  });

  it('deactivates, reactivates, deletes non-system items, and maps all master error codes', async () => {
    const user = userEvent.setup();
    signInWithMasterAccess();
    useStatefulMasterLists();

    mockServer.use(
      http.post(`/api/v1/masters/INQUIRY_STATUS/items/${MASTER_STATUS_NEW_ID}/deactivate`, () =>
        problemResponse(409, {
          code: 'MASTER_ITEM_LAST_IN_CATEGORY',
          title: 'Last item in category',
        }),
      ),
      http.delete(`/api/v1/masters/INQUIRY_STATUS/items/${MASTER_STATUS_CUSTOM_ID}`, () =>
        problemResponse(409, {
          code: 'MASTER_ITEM_IN_USE',
          title: 'Item in use',
        }),
      ),
    );

    renderAppAtUrl('/master/query-types');
    await screen.findByText('New');

    await user.click(screen.getByRole('button', { name: 'Deactivate: New' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(/last active item in its category/i);

    await user.click(screen.getByRole('button', { name: 'Deactivate: Qualifying' }));
    expect(await screen.findByText('Master item deactivated.')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Reactivate: Qualifying' }));
    expect(await screen.findByText('Master item reactivated.')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Delete: Qualifying' }));
    const confirmInUseDialog = await screen.findByRole('alertdialog');
    await user.click(within(confirmInUseDialog).getByRole('button', { name: 'Delete item' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(
      /currently in use and cannot be deleted/i,
    );

    // Delete the inactive custom item cleanly.
    await user.click(screen.getByRole('button', { name: 'Delete: Paused' }));
    const confirmDeleteDialog = await screen.findByRole('alertdialog');
    await user.click(within(confirmDeleteDialog).getByRole('button', { name: 'Delete item' }));
    expect(await screen.findByText('Master item deleted.')).toBeInTheDocument();
    expect(screen.queryByText('Paused')).not.toBeInTheDocument();
  });

  it('loads the unfiltered list before reordering so every active and inactive item ID is sent', async () => {
    const user = userEvent.setup();
    signInWithMasterAccess();
    useStatefulMasterLists();

    renderAppAtUrl('/master/query-types');
    await screen.findByText('Paused');

    await user.click(screen.getByRole('button', { name: 'Active only' }));
    await waitFor(() => {
      expect(screen.queryByText('Paused')).not.toBeInTheDocument();
    });

    await user.click(screen.getByRole('button', { name: 'Move down: New' }));
    expect(await screen.findByText('List order updated.')).toBeInTheDocument();

    const reorderCall = recordedRequests.find((entry) =>
      entry.url.endsWith('/masters/INQUIRY_STATUS/reorder'),
    );
    expect(reorderCall).toBeDefined();
    expect((reorderCall?.body as { orderedItemIds: string[] }).orderedItemIds).toEqual([
      MASTER_STATUS_ASSIGNED_ID,
      MASTER_STATUS_NEW_ID,
      MASTER_STATUS_CUSTOM_ID,
      MASTER_STATUS_ARCHIVED_CUSTOM_ID,
    ]);
  });

  it('hides write controls without WRITE and blocks access without READ', async () => {
    signInWithMasterAccess(SAMPLE_ACCESS_MASTER_READ_ONLY);
    useStatefulMasterLists();

    const readOnlyRender = renderAppAtUrl('/master/query-types');
    expect(await screen.findByText('New')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'New item' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Move up/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Edit/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Deactivate/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Delete/ })).not.toBeInTheDocument();
    readOnlyRender.unmount();

    signInWithMasterAccess(SAMPLE_ACCESS_STANDARD_USER);
    useStatefulMasterLists();
    const { router } = renderAppAtUrl('/master/query-types');
    expect(await screen.findByRole('heading', { name: 'Access restricted' })).toBeInTheDocument();

    const navigation = screen.getByRole('navigation', { name: 'Primary navigation' });
    expect(within(navigation).queryByRole('link', { name: 'Query types' })).not.toBeInTheDocument();
    expect(
      within(navigation).queryByRole('link', { name: 'Follow-up lists' }),
    ).not.toBeInTheDocument();

    await router.navigate({ to: '/master/follow-up-lists' });
    expect(await screen.findByRole('heading', { name: 'Access restricted' })).toBeInTheDocument();
  });

  it('shows retryable error state and empty state, and clears previous-tenant items on tenant switch', async () => {
    const user = userEvent.setup();
    let failFirstLoad = true;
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
      http.get('/api/v1/me/access', () => HttpResponse.json(SAMPLE_ACCESS_MASTER_ADMIN)),
      http.get('/api/v1/pages', () => HttpResponse.json(SAMPLE_PAGES_WITH_MASTER)),
      http.get('/api/v1/master-types', () => HttpResponse.json(SAMPLE_MASTER_TYPES)),
      http.get('/api/v1/masters/:typeCode/items', () => {
        if (failFirstLoad) {
          failFirstLoad = false;
          return problemResponse(500, { code: 'INTERNAL_ERROR', title: 'Server error' });
        }
        return HttpResponse.json(
          activeTenantId === TENANT_ALPHA.id
            ? [
                {
                  ...SAMPLE_MASTER_ITEMS_BY_TYPE.INQUIRY_STATUS![0]!,
                  label: 'Alpha Status',
                },
              ]
            : [],
        );
      }),
    );

    renderAppAtUrl('/master/query-types');
    expect(await screen.findByRole('alert')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Retry' }));
    expect(await screen.findByText('Alpha Status')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /: switch business$/ }));
    await user.click(await screen.findByRole('menuitem', { name: 'Northstar Logistics' }));

    expect(await screen.findByText('No items found')).toBeInTheDocument();
    expect(screen.queryByText('Alpha Status')).not.toBeInTheDocument();
  });

  it('maps remaining master error codes to friendly messages', async () => {
    const user = userEvent.setup();
    let nextCreateErrorCode: string = 'MASTER_ITEM_CODE_TAKEN';
    signInWithMasterAccess();
    useStatefulMasterLists();
    mockServer.use(
      http.post('/api/v1/masters/INQUIRY_STATUS/items', () =>
        problemResponse(
          nextCreateErrorCode === 'ACCESS_DENIED'
            ? 403
            : nextCreateErrorCode === 'MASTER_TYPE_NOT_FOUND'
              ? 404
              : 409,
          { code: nextCreateErrorCode, title: 'Master error' },
        ),
      ),
    );

    renderAppAtUrl('/master/query-types');
    await screen.findByText('New');
    await user.click(screen.getByRole('button', { name: 'New item' }));
    const createDialog = await screen.findByRole('dialog');
    await user.type(within(createDialog).getByLabelText(/^Label/), 'Duplicate Status');
    await user.selectOptions(within(createDialog).getByLabelText(/^Category/), 'ACTIVE');

    const expectedByCode: Array<[string, RegExp]> = [
      ['MASTER_ITEM_CODE_TAKEN', /code already exists in this list/i],
      ['MASTER_ITEM_LIMIT_REACHED', /maximum of 200 items/i],
      ['MASTER_ITEM_SYSTEM_LOCKED', /cannot be deleted and keep their code and category/i],
      ['MASTER_TYPE_NOT_FOUND', /master list could not be found/i],
      ['ACCESS_DENIED', /do not have permission/i],
    ];

    for (const [errorCode, expectedPattern] of expectedByCode) {
      nextCreateErrorCode = errorCode;
      await user.click(within(createDialog).getByRole('button', { name: 'Create item' }));
      expect(await within(createDialog).findByRole('alert')).toHaveTextContent(expectedPattern);
    }
  });
});
