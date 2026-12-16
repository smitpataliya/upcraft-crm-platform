import { afterEach, describe, expect, it } from 'vitest';
import { extractAndScrubFragmentToken } from '@/features/auth/invitation-fragment';

describe('extractAndScrubFragmentToken', () => {
  afterEach(() => {
    window.history.replaceState(null, '', '/');
  });

  it('reads #token=... and removes the fragment', () => {
    window.history.replaceState(null, '', '/accept-invitation#token=abc%2Bdef');
    expect(extractAndScrubFragmentToken()).toBe('abc+def');
    expect(window.location.hash).toBe('');
  });

  it('reads a bare #<token> and removes the fragment', () => {
    window.history.replaceState(null, '', '/accept-invitation#abc%20def');
    expect(extractAndScrubFragmentToken()).toBe('abc def');
    expect(window.location.hash).toBe('');
  });

  it('treats a malformed escape sequence as no token instead of throwing', () => {
    window.history.replaceState(null, '', '/accept-invitation#%E0%A4%A');
    expect(extractAndScrubFragmentToken()).toBeNull();
    expect(window.location.hash).toBe('');
  });
});
