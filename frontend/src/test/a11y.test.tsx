import { cleanup, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import axe from 'axe-core';
import { http, HttpResponse } from 'msw';
import { describe, expect, it, vi } from 'vitest';
import {
  MANAGER_ROLE_ID,
  SAMPLE_ACCESS_ADMIN,
  SAMPLE_ACCESS_MASTER_ADMIN,
  SAMPLE_ACCESS_NO_PAGES,
  SAMPLE_ACCESS_STANDARD_USER,
  SAMPLE_MANAGER_ROLE_DETAIL,
  SAMPLE_PAGES_WITH_MASTER,
  SAMPLE_SESSION_MULTI_TENANT_UNSELECTED,
  SAMPLE_SESSION_SINGLE_TENANT,
} from '@/mocks/fixtures';
import { problemResponse } from '@/mocks/handlers';
import { mockServer } from '@/mocks/server';
import { renderAppAtUrl } from '@/test/render-app';

/**
 * Runs axe-core on what is on screen. Colour contrast needs real layout and paint, which jsdom
 * does not have, so it is left to the manual browser pass; every other rule runs.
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

function signIn(access = SAMPLE_ACCESS_ADMIN) {
  mockServer.use(
    http.post('/api/v1/auth/refresh', () => HttpResponse.json(SAMPLE_SESSION_SINGLE_TENANT)),
    http.get('/api/v1/me/access', () => HttpResponse.json(access)),
    http.get('/api/v1/roles/:id', () => HttpResponse.json(SAMPLE_MANAGER_ROLE_DETAIL)),
  );
}

// axe-core walks the whole page, which takes a few seconds on the larger screens.
vi.setConfig({ testTimeout: 20_000 });

describe('Accessibility of every screen (F-15)', () => {
  it('sign-in page, also with an error shown', async () => {
    const user = userEvent.setup();
    mockServer.use(
      http.post('/api/v1/auth/login', () =>
        problemResponse(401, { code: 'INVALID_CREDENTIALS', title: 'No' }),
      ),
    );
    renderAppAtUrl('/login');
    await user.type(await screen.findByLabelText(/Work email/), 'a@acme.test');
    await expectNoAccessibilityViolations();
    await user.type(screen.getByLabelText(/^Password/), 'wrong-password-1');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByRole('alert')).toBeInTheDocument();
    await expectNoAccessibilityViolations();
  });

  it('accept-invitation page', async () => {
    renderAppAtUrl('/accept-invitation#token=some-invitation-token');
    await screen.findByLabelText(/^Password/);
    await expectNoAccessibilityViolations();
  });

  it('choose-business page', async () => {
    mockServer.use(
      http.post('/api/v1/auth/refresh', () =>
        HttpResponse.json(SAMPLE_SESSION_MULTI_TENANT_UNSELECTED),
      ),
    );
    renderAppAtUrl('/select-business');
    await screen.findByText('Acme Industrial Ltd');
    await expectNoAccessibilityViolations();
  });

  it('dashboard', async () => {
    signIn(SAMPLE_ACCESS_STANDARD_USER);
    renderAppAtUrl('/');
    await screen.findByRole('heading', { name: 'Dashboard' });
    await expectNoAccessibilityViolations();
  });

  it('403 page', async () => {
    signIn(SAMPLE_ACCESS_STANDARD_USER);
    renderAppAtUrl('/users');
    await screen.findByRole('heading', { name: 'Access restricted' });
    await expectNoAccessibilityViolations();
  });

  it('users list, invite dialog (with errors) and confirmation dialog', async () => {
    signIn();
    const user = userEvent.setup();
    renderAppAtUrl('/users');
    await screen.findByText('newcomer@acme.test');
    await expectNoAccessibilityViolations();

    await user.click(screen.getByRole('button', { name: 'Invite member' }));
    const dialog = await screen.findByRole('dialog');
    await user.click(within(dialog).getByRole('button', { name: 'Send invitation' }));
    await within(dialog).findByText('Enter an email address.');
    await expectNoAccessibilityViolations();
    await user.click(within(dialog).getByRole('button', { name: 'Cancel' }));
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());

    await user.click(screen.getByRole('button', { name: 'Revoke invitation: newcomer@acme.test' }));
    await screen.findByRole('alertdialog');
    await expectNoAccessibilityViolations();
  });

  it('roles list, role dialog, matrix and unsaved bar', async () => {
    signIn();
    const user = userEvent.setup();
    const { router } = renderAppAtUrl('/roles');
    await screen.findByRole('link', { name: 'Manager' });
    await expectNoAccessibilityViolations();

    await user.click(screen.getByRole('button', { name: 'New role' }));
    await screen.findByRole('dialog');
    await expectNoAccessibilityViolations();
    await user.keyboard('{Escape}');
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());

    await router.navigate({ to: '/roles/$roleId', params: { roleId: MANAGER_ROLE_ID } });
    await screen.findByRole('switch', { name: 'Read: Leads' });
    await expectNoAccessibilityViolations();
    await user.click(screen.getByRole('switch', { name: 'Write: Support tickets' }));
    await screen.findByRole('region', { name: 'Unsaved permission changes' });
    await expectNoAccessibilityViolations();
  });

  it('master data pages (Query types and Follow-up lists) and item dialog', async () => {
    signIn(SAMPLE_ACCESS_MASTER_ADMIN);
    mockServer.use(http.get('/api/v1/pages', () => HttpResponse.json(SAMPLE_PAGES_WITH_MASTER)));
    const user = userEvent.setup();
    const { router } = renderAppAtUrl('/master/query-types');
    await screen.findByText('New');
    await expectNoAccessibilityViolations();

    await user.click(screen.getByRole('button', { name: 'New item' }));
    await screen.findByRole('dialog');
    await expectNoAccessibilityViolations();
    await user.keyboard('{Escape}');
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());

    await router.navigate({ to: '/master/follow-up-lists' });
    await screen.findByText('Call');
    await expectNoAccessibilityViolations();
  });

  it('my follow-ups queue page for zero-rights user and admin with assignee picker', async () => {
    signIn(SAMPLE_ACCESS_NO_PAGES);
    renderAppAtUrl('/follow-ups');
    await screen.findByText('Confirm enterprise pricing quote');
    await expectNoAccessibilityViolations();

    cleanup();
    signIn(SAMPLE_ACCESS_ADMIN);
    renderAppAtUrl('/follow-ups');
    const assigneeSelect = await screen.findByLabelText('Team member');
    await within(assigneeSelect).findByText('Priya Nair');
    await expectNoAccessibilityViolations();
  });
});
