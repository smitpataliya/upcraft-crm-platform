const PASSWORD_MINIMUM_LENGTH = 12;
const PASSWORD_STRONG_LENGTH = 16;

/**
 * Evaluates password strength purely in memory without storing or logging the input.
 */
export function evaluatePasswordStrength(passwordValue: string): 'weak' | 'fair' | 'strong' {
  if (passwordValue.length < PASSWORD_MINIMUM_LENGTH) {
    return 'weak';
  }
  const hasLower = /[a-z]/.test(passwordValue);
  const hasUpper = /[A-Z]/.test(passwordValue);
  const hasDigit = /\d/.test(passwordValue);
  const hasSymbol = /[^A-Za-z0-9]/.test(passwordValue);
  const categoryCount = [hasLower, hasUpper, hasDigit, hasSymbol].filter(Boolean).length;

  // Length counts as much as variety: a long passphrase of one letter case is strong.
  if (passwordValue.length >= PASSWORD_STRONG_LENGTH || categoryCount >= 3) {
    return 'strong';
  }
  if (categoryCount >= 2) {
    return 'fair';
  }
  return 'weak';
}
