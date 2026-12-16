import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import { problemResponse } from '@/mocks/handlers';
import { mockServer } from '@/mocks/server';
import { renderAppAtUrl } from '@/test/render-app';

describe('Accept invitation flow (F-9)', () => {
  it('scrubs the URL fragment immediately, enforces 12-128 password rules, and activates account', async () => {
    const user = userEvent.setup();
    let submittedPayload: { token: string; password: string } | null = null;

    mockServer.use(
      http.post('/api/v1/auth/accept-invitation', async ({ request }) => {
        submittedPayload = (await request.json()) as { token: string; password: string };
        return new HttpResponse(null, { status: 204 });
      }),
    );

    renderAppAtUrl('/accept-invitation#token=invite-secret-token-123');

    expect(
      await screen.findByRole('heading', { name: 'Accept your invitation' }),
    ).toBeInTheDocument();
    expect(window.location.hash).toBe('');

    const passwordInput = screen.getByLabelText(/^Password/);
    const confirmInput = screen.getByLabelText(/^Confirm password/);

    await user.type(passwordInput, 'short');
    await user.type(confirmInput, 'short');
    await user.click(screen.getByRole('button', { name: 'Set password and continue' }));

    expect(await screen.findByText('Password must be at least 12 characters')).toBeInTheDocument();

    await user.clear(passwordInput);
    await user.clear(confirmInput);
    await user.type(passwordInput, 'CorrectHorseBatteryStaple99!');
    await user.type(confirmInput, 'DifferentPassword99!');
    await user.click(screen.getByRole('button', { name: 'Set password and continue' }));

    expect(await screen.findByText('Passwords do not match')).toBeInTheDocument();

    await user.clear(confirmInput);
    await user.type(confirmInput, 'CorrectHorseBatteryStaple99!');
    await user.click(screen.getByRole('button', { name: 'Set password and continue' }));

    expect(await screen.findByRole('heading', { name: 'Password set' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Sign in' })).toBeInTheDocument();
    expect(submittedPayload).toEqual({
      token: 'invite-secret-token-123',
      password: 'CorrectHorseBatteryStaple99!',
    });
  });

  it('shows the same generic message when the token is missing', async () => {
    renderAppAtUrl('/accept-invitation');
    const missingAlert = await screen.findByRole('alert');
    expect(missingAlert).toHaveTextContent('This invitation link is invalid or has expired.');
  });

  it('shows the same generic message when the server rejects a bad token', async () => {
    const user = userEvent.setup();
    mockServer.use(
      http.post('/api/v1/auth/accept-invitation', () => {
        return problemResponse(400, {
          title: 'Invitation link is not valid',
          code: 'INVALID_INVITATION',
        });
      }),
    );

    renderAppAtUrl('/accept-invitation#bad-token-value');
    await user.type(await screen.findByLabelText(/^Password/), 'CorrectHorseBatteryStaple99!');
    await user.type(screen.getByLabelText(/^Confirm password/), 'CorrectHorseBatteryStaple99!');
    await user.click(screen.getByRole('button', { name: 'Set password and continue' }));

    const invalidAlert = await screen.findByRole('alert');
    expect(invalidAlert).toHaveTextContent('This invitation link is invalid or has expired.');
  });

  it('shows a server field error under the field once, not again in the alert', async () => {
    const user = userEvent.setup();
    mockServer.use(
      http.post('/api/v1/auth/accept-invitation', () => {
        return problemResponse(400, {
          title: 'Validation failed',
          code: 'VALIDATION_FAILED',
          errors: [{ field: 'password', message: 'Password is too common.' }],
        });
      }),
    );

    renderAppAtUrl('/accept-invitation#token=tok-1');
    await user.type(await screen.findByLabelText(/^Password/), 'CorrectHorseBatteryStaple99!');
    await user.type(screen.getByLabelText(/^Confirm password/), 'CorrectHorseBatteryStaple99!');
    await user.click(screen.getByRole('button', { name: 'Set password and continue' }));

    expect(await screen.findByText('Password is too common.')).toBeInTheDocument();
    expect(screen.getAllByText('Password is too common.')).toHaveLength(1);
    expect(screen.queryByText(/review the highlighted fields/i)).toBeNull();
  });

  it('shows the invalid-link message for a malformed fragment instead of the error page', async () => {
    renderAppAtUrl('/accept-invitation#%E0%A4%A');
    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('This invitation link is invalid or has expired.');
  });
});
