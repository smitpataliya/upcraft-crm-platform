import { describe, expect, it } from 'vitest';
import { isSafeInternalRedirectPath } from '@/lib/utils';

describe('isSafeInternalRedirectPath', () => {
  it('accepts plain in-app paths, with query strings', () => {
    expect(isSafeInternalRedirectPath('/users')).toBe('/users');
    expect(isSafeInternalRedirectPath('/roles/abc?tab=access')).toBe('/roles/abc?tab=access');
    expect(isSafeInternalRedirectPath('/join')).toBe('/join');
  });

  it.each([
    ['empty', ''],
    ['null', null],
    ['absolute URL', 'https://evil.example/phish'],
    ['protocol-relative', '//evil.example'],
    ['backslash host (browsers read it as //)', '/\\evil.example'],
    ['backslash anywhere', '/users\\..\\x'],
    ['tab inside the scheme slashes', '/\t/evil.example'],
    ['newline', '/users\nSet-Cookie: x'],
    ['javascript scheme', 'javascript:alert(1)'],
    ['login loop', '/login'],
    ['select-business loop', '/select-business?x=1'],
    ['accept-invitation loop', '/accept-invitation'],
  ])('rejects %s', (_label, candidate) => {
    expect(isSafeInternalRedirectPath(candidate)).toBeNull();
  });
});
