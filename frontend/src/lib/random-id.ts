/**
 * Creates a random identifier for client-only use (toast ids, a tab id for cross-tab messages).
 * `crypto.randomUUID` exists only in secure contexts (https or localhost), so over plain http on a
 * LAN address it is missing and the whole app would fail at start-up. `getRandomValues` works in
 * every context, so it is the fallback. These ids are never secrets and never sent to the server.
 */
export function createRandomId(): string {
  if (typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  const bytes = crypto.getRandomValues(new Uint8Array(16));
  return Array.from(bytes, (byte) => byte.toString(16).padStart(2, '0')).join('');
}
