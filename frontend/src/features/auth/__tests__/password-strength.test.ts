import { describe, expect, it } from 'vitest';
import { evaluatePasswordStrength } from '@/features/auth/password-strength';

describe('evaluatePasswordStrength', () => {
  it('is weak below 12 characters whatever the variety', () => {
    expect(evaluatePasswordStrength('Ab1!Ab1!Ab1')).toBe('weak');
  });

  it('is weak for 12 to 15 characters of one kind', () => {
    expect(evaluatePasswordStrength('abcdefghijkl')).toBe('weak');
  });

  it('is fair for two kinds and strong for three kinds at 12 characters', () => {
    expect(evaluatePasswordStrength('abcdefgh1234')).toBe('fair');
    expect(evaluatePasswordStrength('Abcdefgh1234')).toBe('strong');
  });

  it('treats a long single-case passphrase as strong', () => {
    expect(evaluatePasswordStrength('correct horse battery staple')).toBe('strong');
    expect(evaluatePasswordStrength('abcdefghijklmnop')).toBe('strong');
  });
});
