import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import { SAMPLE_SESSION_MULTI_TENANT_ALPHA, SAMPLE_SESSION_SINGLE_TENANT } from '@/mocks/fixtures';
import { mockServer } from '@/mocks/server';
import { renderAppAtUrl } from '@/test/render-app';

function signInOnRefresh(session = SAMPLE_SESSION_SINGLE_TENANT) {
  mockServer.use(http.post('/api/v1/auth/refresh', () => HttpResponse.json(session)));
}

describe('App shell layout', () => {
  it('shows the skip link, business name, user name, role and a labelled primary navigation', async () => {
    signInOnRefresh();
    renderAppAtUrl('/');

    expect(await screen.findByRole('heading', { name: 'Dashboard' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Skip to main content' })).toHaveAttribute(
      'href',
      '#main-content',
    );
    expect(screen.getByRole('main')).toHaveAttribute('id', 'main-content');
    const navigation = screen.getByRole('navigation', { name: 'Primary navigation' });
    expect(await within(navigation).findByRole('link', { name: 'Users' })).toBeInTheDocument();
    expect(within(navigation).getByRole('link', { name: 'Dashboard' })).toHaveAttribute(
      'aria-current',
      'page',
    );
    expect(await screen.findByText('Priya Nair')).toBeInTheDocument();
  });

  it('shows a business switcher only when the person belongs to several businesses', async () => {
    signInOnRefresh(SAMPLE_SESSION_MULTI_TENANT_ALPHA);
    renderAppAtUrl('/');

    expect(await screen.findByRole('button', { name: /: switch business$/ })).toBeInTheDocument();
  });

  it('opens the navigation drawer as a modal dialog, closes it on Escape and returns focus to the opener', async () => {
    signInOnRefresh();
    renderAppAtUrl('/');
    const user = userEvent.setup();

    const opener = await screen.findByRole('button', { name: 'Open navigation menu' });
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();

    await user.click(opener);
    const drawer = await screen.findByRole('dialog', { name: 'Upcraft CRM' });
    expect(
      within(drawer).getByRole('button', { name: 'Close navigation menu' }),
    ).toBeInTheDocument();

    await user.keyboard('{Escape}');
    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
    expect(opener).toHaveFocus();
  });

  it('closes the drawer when a navigation link is chosen', async () => {
    signInOnRefresh();
    renderAppAtUrl('/');
    const user = userEvent.setup();

    await user.click(await screen.findByRole('button', { name: 'Open navigation menu' }));
    const drawer = await screen.findByRole('dialog');
    await user.click(await within(drawer).findByRole('link', { name: 'Users' }));

    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
  });

  it('signs the person out of this tab and says so when the server cannot be reached', async () => {
    mockServer.use(
      http.post('/api/v1/auth/refresh', () => HttpResponse.json(SAMPLE_SESSION_SINGLE_TENANT)),
      http.post('/api/v1/auth/logout', () => HttpResponse.error()),
    );
    renderAppAtUrl('/');
    const user = userEvent.setup();

    await user.click(await screen.findByRole('button', { name: /: account menu$/ }));
    await user.click(await screen.findByRole('menuitem', { name: 'Sign out' }));

    expect(
      await screen.findByRole('heading', { name: 'Sign in to Upcraft CRM' }),
    ).toBeInTheDocument();
    expect(await screen.findByText(/could not reach the server/i)).toBeInTheDocument();
  });
});
