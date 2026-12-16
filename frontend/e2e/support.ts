import type { Locator, Page } from '@playwright/test';

/**
 * Helpers that keep secrets out of failure output. Playwright prints the typed value in its
 * call log (`fill("...")`) and the page address in navigation errors, so a failing smoke run
 * would otherwise leak the Admin password, the generated member password or the invitation
 * token into a terminal or CI log.
 */

const MASK = '***';

export function scrubSecrets(text: string, secrets: readonly string[]): string {
  let scrubbed = text;
  for (const secret of secrets) {
    if (secret.length > 0) {
      scrubbed = scrubbed.split(secret).join(MASK);
    }
  }
  return scrubbed;
}

/** Runs an action; if it throws, rethrows an error with every secret replaced by `***`. */
export async function withoutSecrets<T>(
  secrets: readonly string[],
  action: () => Promise<T>,
): Promise<T> {
  try {
    return await action();
  } catch (caught) {
    if (caught instanceof Error) {
      const safe = new Error(scrubSecrets(caught.message, secrets));
      safe.name = caught.name;
      safe.stack = scrubSecrets(caught.stack ?? caught.message, secrets);
      throw safe;
    }
    throw new Error(scrubSecrets(String(caught), secrets));
  }
}

export function fillSecret(locator: Locator, value: string): Promise<void> {
  return withoutSecrets([value], () => locator.fill(value));
}

/** Opens a link that carries a secret (an invitation token) without echoing it on failure. */
export function gotoSecretLink(page: Page, link: string): Promise<unknown> {
  const fragmentStart = link.indexOf('#');
  const secretPart = fragmentStart >= 0 ? link.slice(fragmentStart + 1) : link;
  return withoutSecrets([link, secretPart, safeDecode(secretPart)], () => page.goto(link));
}

function safeDecode(value: string): string {
  try {
    return decodeURIComponent(value);
  } catch {
    return value;
  }
}
