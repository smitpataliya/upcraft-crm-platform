/**
 * Reads an invitation token from the current URL fragment (`#token=...` or `#<token>`)
 * and immediately removes the fragment from browser history via history.replaceState.
 * Never logs the token or places it into query parameters.
 */
export function extractAndScrubFragmentToken(): string | null {
  const rawHash = window.location.hash;
  if (!rawHash || rawHash === '#') {
    return null;
  }

  const scrubbedUrl = `${window.location.pathname}${window.location.search}`;
  window.history.replaceState(null, '', scrubbedUrl);

  const hashPayload = rawHash.startsWith('#') ? rawHash.slice(1) : rawHash;
  if (!hashPayload) {
    return null;
  }

  if (hashPayload.startsWith('token=')) {
    const fragmentParams = new URLSearchParams(hashPayload);
    const extractedToken = fragmentParams.get('token')?.trim() ?? '';
    return extractedToken.length > 0 ? extractedToken : null;
  }

  const decodedToken = decodeURIComponent(hashPayload).trim();
  return decodedToken.length > 0 ? decodedToken : null;
}
