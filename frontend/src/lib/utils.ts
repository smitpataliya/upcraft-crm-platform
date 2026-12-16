import { clsx, type ClassValue } from 'clsx';
import { twMerge } from 'tailwind-merge';

/**
 * Merges Tailwind CSS class names safely while resolving conflicting utilities.
 * Used by UI primitives and kit components.
 */
export function cn(...classInputs: ClassValue[]): string {
  return twMerge(clsx(classInputs));
}

/**
 * Validates that a redirect target is a safe, relative in-app path.
 * Rejects protocol-relative URLs, external origins, and auth callback loops.
 */
export function isSafeInternalRedirectPath(
  candidatePath: string | null | undefined,
): string | null {
  if (!candidatePath) {
    return null;
  }
  const trimmedPath = candidatePath.trim();
  if (!trimmedPath.startsWith('/') || trimmedPath.startsWith('//')) {
    return null;
  }
  // Browsers read a backslash as a slash and drop tabs and newlines inside a URL, so `/\host`
  // and `/<TAB>/host` would become `//host` (another site). No legitimate in-app path has them.
  // eslint-disable-next-line no-control-regex
  if (/[\\\u0000-\u001f\u007f]/.test(trimmedPath)) {
    return null;
  }
  if (
    trimmedPath.startsWith('/login') ||
    trimmedPath.startsWith('/select-business') ||
    trimmedPath.startsWith('/accept-invitation')
  ) {
    return null;
  }
  return trimmedPath;
}
