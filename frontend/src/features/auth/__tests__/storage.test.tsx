import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { SAMPLE_SESSION_SINGLE_TENANT } from '@/mocks/fixtures';
import { renderAppAtUrl } from '@/test/render-app';

describe('Token storage safety (F-3)', () => {
  it('never writes the access token or email to localStorage, sessionStorage, or document.cookie', async () => {
    const user = userEvent.setup();
    renderAppAtUrl('/login');

    await user.type(await screen.findByLabelText(/Work email/), 'admin@acme.test');
    await user.type(screen.getByLabelText(/^Password/), 'StrongPass123!');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));

    await screen.findByRole('heading', { name: 'Dashboard' });

    expect(localStorage.length).toBe(0);
    expect(sessionStorage.length).toBe(0);
    expect(document.cookie).toBe('');
    expect(JSON.stringify(localStorage)).not.toContain(SAMPLE_SESSION_SINGLE_TENANT.accessToken);
    expect(JSON.stringify(sessionStorage)).not.toContain(SAMPLE_SESSION_SINGLE_TENANT.accessToken);
  });
});
