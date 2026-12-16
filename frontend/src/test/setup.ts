import '@testing-library/jest-dom/vitest';
import { cleanup } from '@testing-library/react';
import { afterAll, afterEach, beforeAll } from 'vitest';
import { defaultAuthCoordinator } from '@/features/auth/auth-session';
import { mockServer } from '@/mocks/server';

beforeAll(() => {
  window.scrollTo = () => undefined;
  // jsdom has no matchMedia; report "no match" (narrow viewport) so the shell drawer stays usable.
  window.matchMedia = (query: string): MediaQueryList => ({
    matches: false,
    media: query,
    onchange: null,
    addEventListener: () => undefined,
    removeEventListener: () => undefined,
    addListener: () => undefined,
    removeListener: () => undefined,
    dispatchEvent: () => false,
  });
  mockServer.listen({ onUnhandledFrame: 'error' });
});

afterEach(() => {
  cleanup();
  mockServer.resetHandlers();
  defaultAuthCoordinator.resetForTests('loading');
  localStorage.clear();
  sessionStorage.clear();
  window.history.replaceState(null, '', '/');
});

afterAll(() => {
  mockServer.close();
});
