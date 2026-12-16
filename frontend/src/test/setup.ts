import '@testing-library/jest-dom/vitest';
import { cleanup } from '@testing-library/react';
import { afterAll, afterEach, beforeAll } from 'vitest';
import { defaultAuthCoordinator } from '@/features/auth/auth-session';
import { mockServer } from '@/mocks/server';

beforeAll(() => {
  window.scrollTo = () => undefined;
  mockServer.listen({ onUnhandledRequest: 'error' });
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
