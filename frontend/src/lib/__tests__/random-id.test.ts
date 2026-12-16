import { afterEach, describe, expect, it, vi } from 'vitest';
import { createRandomId } from '@/lib/random-id';

describe('createRandomId', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('returns different ids', () => {
    expect(createRandomId()).not.toBe(createRandomId());
  });

  it('still works where crypto.randomUUID is missing (plain http on a LAN address)', () => {
    vi.stubGlobal('crypto', {
      getRandomValues: (bytes: Uint8Array) => {
        bytes.forEach((_, index) => {
          bytes[index] = index + 1;
        });
        return bytes;
      },
    });
    expect(createRandomId()).toBe('0102030405060708090a0b0c0d0e0f10');
  });
});
