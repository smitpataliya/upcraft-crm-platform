import { screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { renderAppAtUrl } from '@/test/render-app';

describe('App entry', () => {
  it('renders sign-in screen when unauthenticated', async () => {
    renderAppAtUrl('/');
    expect(
      await screen.findByRole('heading', { name: 'Sign in to Upcraft CRM' }),
    ).toBeInTheDocument();
  });
});
