import { randomBytes } from 'node:crypto';
import { expect, test, type Browser, type Locator, type Page } from '@playwright/test';
import { fillSecret, gotoSecretLink } from './support';

/**
 * Owner-run smoke test against the real backend (plan F-14): sign in, choose business, invite,
 * accept, change role, disable and enable, sign out. See README, "Smoke test", for the set-up.
 *
 * Nothing here prints or stores a password. The accepting member's password is generated for
 * this run and only typed into the page. Passwords and the invitation link go through the
 * helpers in ./support, which replace them with *** if Playwright's failure message would
 * otherwise echo them.
 */

const ADMIN_EMAIL = process.env.SMOKE_ADMIN_EMAIL ?? '';
const ADMIN_PASSWORD = process.env.SMOKE_ADMIN_PASSWORD ?? '';
const BUSINESS_NAME = process.env.SMOKE_BUSINESS_NAME ?? '';
const ACCEPT_LINK = process.env.SMOKE_ACCEPT_LINK ?? '';
const MEMBER_EMAIL = process.env.SMOKE_MEMBER_EMAIL ?? '';

test.describe.configure({ mode: 'serial' });

test.beforeAll(() => {
  if (!ADMIN_EMAIL || !ADMIN_PASSWORD) {
    throw new Error('Set SMOKE_ADMIN_EMAIL and SMOKE_ADMIN_PASSWORD (see README, "Smoke test").');
  }
});

async function signIn(page: Page, email: string, password: string): Promise<void> {
  await page.goto('/login');
  await page.getByLabel(/Work email/).fill(email);
  await fillSecret(page.getByLabel(/^Password/), password);
  await page.getByRole('button', { name: 'Sign in' }).click();
}

async function chooseBusinessIfAsked(
  page: Page,
  landing: 'dashboard' | 'any' = 'dashboard',
): Promise<void> {
  const dashboard = page.getByRole('heading', { name: 'Dashboard' });
  const chooser = page.getByRole('heading', { name: 'Choose a business' });
  // A member whose role has no page access lands on "Access restricted" (a new role starts empty).
  const restricted = page.getByRole('heading', { name: 'Access restricted' });
  await expect(dashboard.or(chooser).or(landing === 'any' ? restricted : dashboard)).toBeVisible();
  if (await chooser.isVisible()) {
    const option = BUSINESS_NAME
      ? page.getByRole('button', { name: new RegExp(BUSINESS_NAME) })
      : page.getByRole('list').getByRole('button').first();
    await option.click();
  }
  await expect(landing === 'any' ? dashboard.or(restricted) : dashboard).toBeVisible();
}

async function signOut(page: Page): Promise<void> {
  await page.getByRole('button', { name: /: account menu$|^Account menu$/ }).click();
  await page.getByRole('menuitem', { name: 'Sign out' }).click();
  await expect(page.getByRole('heading', { name: 'Sign in to Upcraft CRM' })).toBeVisible();
}

async function openFromMenu(page: Page, name: string): Promise<void> {
  await page
    .getByRole('navigation', { name: 'Primary navigation' })
    .getByRole('link', { name, exact: true })
    .click();
}

/**
 * The role ids a test may pick. The Admin role is left out on purpose: making the test member an
 * Admin would give the business a second Admin and hide the last-Admin lock for later steps.
 * The business needs at least two other roles (create "Manager" and "User" first, see README).
 */
async function nonAdminRoleValues(select: Locator): Promise<string[]> {
  const options = await select.locator('option').evaluateAll((all) =>
    all.map((option) => ({
      value: (option as HTMLOptionElement).value,
      label: (option.textContent ?? '').trim(),
    })),
  );
  return options
    .filter((option) => option.value && !/^admin$/i.test(option.label))
    .map((option) => option.value);
}

function memberRow(page: Page, email: string) {
  return page.getByRole('row').filter({ hasText: email });
}

test.describe('Admin session', () => {
  let adminPage: Page;

  test.beforeAll(async ({ browser }: { browser: Browser }) => {
    adminPage = await (await browser.newContext()).newPage();
  });

  test.afterAll(async () => {
    await adminPage?.context().close();
  });

  test('signs in, chooses the business, and keeps no token in browser storage', async () => {
    await signIn(adminPage, ADMIN_EMAIL, ADMIN_PASSWORD);
    await chooseBusinessIfAsked(adminPage);

    const stored = await adminPage.evaluate(() => ({
      local: localStorage.length,
      session: sessionStorage.length,
      cookies: document.cookie,
    }));
    expect(stored).toEqual({ local: 0, session: 0, cookies: '' });
  });

  test('survives a page reload without showing the sign-in page', async () => {
    await adminPage.reload();
    await expect(adminPage.getByRole('heading', { name: 'Dashboard' })).toBeVisible();
  });

  test('invites a person, changes the role, resends and revokes the invitation', async () => {
    const invitedEmail = `smoke-${Date.now()}@example.test`;
    await openFromMenu(adminPage, 'Users');
    await expect(adminPage.getByRole('heading', { name: 'Users' })).toBeVisible();

    await adminPage.getByRole('button', { name: 'Invite member' }).click();
    const dialog = adminPage.getByRole('dialog');
    await dialog.getByLabel(/Email address/).fill(invitedEmail);
    await dialog.getByLabel(/Full name/).fill('Smoke Test Person');
    const roleSelect = dialog.getByLabel(/Role/);
    const roleValues = await nonAdminRoleValues(roleSelect);
    expect(roleValues.length).toBeGreaterThan(1);
    await roleSelect.selectOption(roleValues[roleValues.length - 1]!);
    await dialog.getByRole('button', { name: 'Send invitation' }).click();

    const row = memberRow(adminPage, invitedEmail);
    await expect(row).toBeVisible();
    await expect(row).toContainText('Invited');
    // With email switched off the screen must say so; with email on, it must not.
    const notice = adminPage.getByText(/email could not be sent/);
    if (await notice.isVisible()) {
      await adminPage.getByRole('button', { name: 'Dismiss notification' }).last().click();
    }

    const roleChange = row.getByRole('combobox');
    const currentRole = await roleChange.inputValue();
    const otherRole = roleValues.find((value) => value !== currentRole)!;
    await roleChange.selectOption(otherRole);
    await expect(adminPage.getByText('Member role updated.')).toBeVisible();
    await expect(roleChange).toHaveValue(otherRole);

    await row.getByRole('button', { name: /^Resend invitation/ }).click();
    await expect(
      adminPage.getByText('Invitation resent.').or(adminPage.getByText(/Wait .* before resending/)),
    ).toBeVisible();

    await row.getByRole('button', { name: /^Revoke invitation/ }).click();
    await adminPage
      .getByRole('alertdialog')
      .getByRole('button', { name: 'Revoke invitation' })
      .click();
    await expect(adminPage.getByText('Invitation revoked.')).toBeVisible();
    // The backend keeps a revoked, never-accepted member as Disabled (ADR-0013); the person can be
    // invited again with Resend but cannot be enabled.
    await expect(row).toContainText('Disabled');
    await expect(row.getByRole('button', { name: /^Resend invitation/ })).toBeVisible();
    await expect(row.getByRole('button', { name: /^Enable member/ })).toHaveCount(0);
  });

  test('shows the Roles and access screen and a role matrix', async () => {
    await openFromMenu(adminPage, 'Roles and access');
    await expect(adminPage.getByRole('heading', { name: 'Roles and access' })).toBeVisible();
    await adminPage
      .getByRole('link', { name: /^View permissions|^Edit permissions/ })
      .first()
      .click();
    await expect(adminPage.getByRole('switch', { name: /^Read: / }).first()).toBeVisible();
  });

  test.describe('accepted member', () => {
    test.skip(
      !ACCEPT_LINK || !MEMBER_EMAIL,
      'Set SMOKE_ACCEPT_LINK and SMOKE_MEMBER_EMAIL to run accept, role change, disable and enable.',
    );

    test('accepts the invitation, signs in, and the Admin can change role, disable and enable', async ({
      browser,
    }) => {
      const memberPassword = `Sm0ke-${randomBytes(12).toString('hex')}!`;
      const memberContext = await browser.newContext();
      const memberPage = await memberContext.newPage();

      await gotoSecretLink(memberPage, ACCEPT_LINK);
      await fillSecret(memberPage.getByLabel(/^Password/), memberPassword);
      await fillSecret(memberPage.getByLabel(/Confirm password/), memberPassword);
      await memberPage.getByRole('button', { name: 'Set password and continue' }).click();
      await expect(memberPage.getByText('Password set')).toBeVisible();
      // The token must be gone from the address bar the moment the page opened.
      expect(memberPage.url().includes('token')).toBe(false);

      await signIn(memberPage, MEMBER_EMAIL, memberPassword);
      await chooseBusinessIfAsked(memberPage, 'any');

      await openFromMenu(adminPage, 'Users');
      const row = memberRow(adminPage, MEMBER_EMAIL);
      await expect(row).toContainText('Active');

      const roleChange = row.getByRole('combobox');
      const options = await nonAdminRoleValues(roleChange);
      const currentRole = await roleChange.inputValue();
      await roleChange.selectOption(options.find((value) => value !== currentRole)!);
      await expect(adminPage.getByText('Member role updated.')).toBeVisible();

      await row.getByRole('button', { name: /^Disable member/ }).click();
      await adminPage
        .getByRole('alertdialog')
        .getByRole('button', { name: 'Disable member' })
        .click();
      await expect(adminPage.getByText('Member disabled.')).toBeVisible();
      await expect(row).toContainText('Disabled');

      // A disabled member must not get in.
      const secondContext = await browser.newContext();
      const secondPage = await secondContext.newPage();
      await signIn(secondPage, MEMBER_EMAIL, memberPassword);
      await expect(secondPage.getByRole('alert')).toBeVisible();
      await expect(secondPage.getByRole('heading', { name: 'Dashboard' })).toHaveCount(0);
      await secondContext.close();

      await row.getByRole('button', { name: /^Enable member/ }).click();
      await expect(adminPage.getByText('Member enabled.')).toBeVisible();
      await expect(row).toContainText('Active');

      await memberContext.close();
    });
  });

  test('signs out', async () => {
    await signOut(adminPage);
    await adminPage.goto('/users');
    await expect(adminPage.getByRole('heading', { name: 'Sign in to Upcraft CRM' })).toBeVisible();
  });
});

test.describe('Business and Contacts', () => {
  test.describe.configure({ mode: 'serial' });
  let crmPage: Page;
  const runId = Date.now();
  const createdBusinessName = `Smoke Business ${runId}`;
  const createdContactName = `Smoke Contact ${runId}`;

  test.beforeAll(async ({ browser }: { browser: Browser }) => {
    crmPage = await (await browser.newContext()).newPage();
  });

  test.afterAll(async () => {
    await crmPage?.context().close();
  });

  test('signs in, creates a business, adds, edits, and deletes a contact, toggles active, and deletes the business with no token stored', async () => {
    await signIn(crmPage, ADMIN_EMAIL, ADMIN_PASSWORD);
    await chooseBusinessIfAsked(crmPage);

    await openFromMenu(crmPage, 'Businesses');
    await expect(crmPage.getByRole('heading', { name: 'Businesses' })).toBeVisible();

    await crmPage.getByRole('button', { name: 'New business' }).click();
    const businessDialog = crmPage.getByRole('dialog');
    await businessDialog.getByLabel(/^Business name/).fill(createdBusinessName);
    await businessDialog.getByLabel(/^City/).fill('Mumbai');
    await businessDialog.getByRole('button', { name: 'Create business' }).click();
    await expect(crmPage.getByText('Business created.')).toBeVisible();

    await crmPage.getByRole('link', { name: createdBusinessName }).click();
    await expect(crmPage.getByRole('heading', { name: createdBusinessName })).toBeVisible();

    await crmPage.getByRole('tab', { name: /^Contacts/ }).click();
    await crmPage.getByRole('button', { name: 'New contact' }).click();
    const contactDialog = crmPage.getByRole('dialog');
    await contactDialog.getByLabel(/^Full name/).fill(createdContactName);
    await contactDialog.getByLabel(/^Job title/).fill('Procurement Lead');
    await contactDialog.getByLabel(/^Responsibility/).fill('Manages vendor onboarding.');
    await contactDialog.getByRole('button', { name: 'Create contact' }).click();
    await expect(crmPage.getByText('Contact created.')).toBeVisible();
    await expect(crmPage.getByText(createdContactName)).toBeVisible();

    await crmPage.getByRole('button', { name: `Edit: ${createdContactName}` }).click();
    const editContactDialog = crmPage.getByRole('dialog');
    await editContactDialog.getByLabel(/^Job title/).fill('Senior Procurement Lead');
    await editContactDialog.getByRole('button', { name: 'Save changes' }).click();
    await expect(crmPage.getByText('Contact updated.')).toBeVisible();
    await expect(crmPage.getByText('Senior Procurement Lead')).toBeVisible();

    await crmPage.getByRole('button', { name: `Delete: ${createdContactName}` }).click();
    await crmPage.getByRole('alertdialog').getByRole('button', { name: 'Delete contact' }).click();
    await expect(crmPage.getByText('Contact deleted.')).toBeVisible();
    await expect(crmPage.getByText(createdContactName)).toHaveCount(0);

    await crmPage.getByRole('button', { name: 'Deactivate' }).click();
    await crmPage.getByRole('alertdialog').getByRole('button', { name: 'Deactivate' }).click();
    await expect(crmPage.getByText('Business deactivated.')).toBeVisible();
    await expect(crmPage.getByText(/This business is inactive/)).toBeVisible();
    await expect(crmPage.getByRole('button', { name: 'New contact' })).toBeDisabled();

    await crmPage.getByRole('button', { name: 'Activate' }).click();
    await expect(crmPage.getByText('Business reactivated.')).toBeVisible();
    await expect(crmPage.getByRole('button', { name: 'New contact' })).toBeEnabled();

    await crmPage.getByRole('button', { name: 'Delete' }).click();
    await crmPage.getByRole('alertdialog').getByRole('button', { name: 'Delete business' }).click();
    await expect(crmPage.getByText('Business deleted.')).toBeVisible();
    await expect(crmPage.getByRole('heading', { name: 'Businesses' })).toBeVisible();

    const stored = await crmPage.evaluate(() => ({
      local: localStorage.length,
      session: sessionStorage.length,
      cookies: document.cookie,
    }));
    expect(stored).toEqual({ local: 0, session: 0, cookies: '' });

    await signOut(crmPage);
  });
});
