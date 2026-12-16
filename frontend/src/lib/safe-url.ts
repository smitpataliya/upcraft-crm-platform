/**
 * Validates that an external URL uses an explicit http:// or https:// scheme without embedded credentials.
 * Returns the normalized href string when safe to render as a link, or null when unsafe/invalid
 * so callers fall back to plain text instead of rendering clickable javascript:/data:/ftp: links.
 */
export function toSafeHttpUrl(rawUrl: string | null | undefined): string | null {
  if (!rawUrl) {
    return null;
  }
  const trimmed = rawUrl.trim();
  if (!trimmed) {
    return null;
  }
  try {
    const parsed = new URL(trimmed);
    const isHttpProtocol = parsed.protocol === 'http:' || parsed.protocol === 'https:';
    if (!isHttpProtocol || parsed.username || parsed.password) {
      return null;
    }
    return parsed.href;
  } catch {
    return null;
  }
}
