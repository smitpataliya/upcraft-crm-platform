import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http } from 'msw';
import { describe, expect, it } from 'vitest';
import { problemResponse } from '@/mocks/handlers';
import { mockServer } from '@/mocks/server';
import { renderAppAtUrl } from '@/test/render-app';

describe('Sign-in error handling (F-5)', () => {
  it('shows generic message on invalid/locked credentials without revealing which field was wrong', async () => {
    const user = userEvent.setup();
    mockServer.use(
      http.post('/api/v1/auth/login', () => {
        return problemResponse(401, {
          title: 'Invalid email or password',
          code: 'INVALID_CREDENTIALS',
          traceId: 'trace-invalid-01',
        });
      }),
    );

    renderAppAtUrl('/login');
    await user.type(await screen.findByLabelText(/Work email/), 'user@acme.test');
    await user.type(screen.getByLabelText(/^Password/), 'WrongPass123!');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent(
      'Invalid email or password. Repeated failed attempts may temporarily lock your account.',
    );
    expect(alert).toHaveTextContent('Reference ID: trace-invalid-01');
  });

  it('shows wait time from Retry-After on 429 throttled responses', async () => {
    const user = userEvent.setup();
    mockServer.use(
      http.post('/api/v1/auth/login', () => {
        return problemResponse(
          429,
          {
            title: 'Too many requests',
            code: 'TOO_MANY_REQUESTS',
            traceId: 'trace-429-01',
          },
          { 'Retry-After': '45' },
        );
      }),
    );

    renderAppAtUrl('/login');
    await user.type(await screen.findByLabelText(/Work email/), 'user@acme.test');
    await user.type(screen.getByLabelText(/^Password/), 'StrongPass123!');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('45 seconds');
  });

  it('explains invitation requirement on 403 NO_ACTIVE_BUSINESS', async () => {
    const user = userEvent.setup();
    mockServer.use(
      http.post('/api/v1/auth/login', () => {
        return problemResponse(403, {
          title: 'No active business',
          code: 'NO_ACTIVE_BUSINESS',
        });
      }),
    );

    renderAppAtUrl('/login');
    await user.type(await screen.findByLabelText(/Work email/), 'orphan@acme.test');
    await user.type(screen.getByLabelText(/^Password/), 'StrongPass123!');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('Ask a business administrator to invite you.');
  });

  it('validates email/password locally and maps server field errors', async () => {
    const user = userEvent.setup();
    mockServer.use(
      http.post('/api/v1/auth/login', () => {
        return problemResponse(400, {
          title: 'Validation failed',
          code: 'VALIDATION_FAILED',
          errors: [{ field: 'email', message: 'Email format is invalid on server' }],
        });
      }),
    );

    renderAppAtUrl('/login');
    await user.click(await screen.findByRole('button', { name: 'Sign in' }));
    expect(await screen.findByText('Email is required')).toBeInTheDocument();

    await user.type(screen.getByLabelText(/Work email/), 'valid@acme.test');
    await user.type(screen.getByLabelText(/^Password/), 'StrongPass123!');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));

    expect(await screen.findByText('Email format is invalid on server')).toBeInTheDocument();
  });
});
