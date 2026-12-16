# Frontend review report (S8): code review and security review

Date: 16-12-2026. Scope: `frontend/src`, `frontend/e2e`, `playwright.config.ts`, `vite.config.ts`, `index.html` at commit `d77b164`. Plan: `16-12-2026 - upcraft-crm-platform_frontend-shell_plan.md`. Status: **findings reported, none fixed yet.** The smoke test against the real backend (F-14) is still the owner's.

How it was done: the built-in code-review skill at high effort (four read-through angles over the whole frontend source, no separate verifier), and a manual security review (the built-in security-review skill could not run because the repository has no `origin/HEAD`). Two findings were confirmed by running code; the rest are from reading.

## Findings

| # | Severity | Area | Finding | Evidence | Status |
|---|---|---|---|---|---|
| 1 | Important | Correctness | `DataTable` keeps the page index when its data shrinks. On page 2 or later, picking a Users status filter (or deleting the last row of the last page) shows "No team members match" and hides Previous / Next | Confirmed by a throwaway test (30 rows, Next, re-render with 3 rows: first rows never appear) | Fixed 16-12-2026: `DataTable` clamps the page index to the last existing page when client-side data shrinks (effect in `DataTable.tsx`); regression test `data-table-paging.test.tsx` fails without the fix. The library may also reset the page itself a moment later, so the visible symptom was a flash of the empty state; the clamp makes it immediate and keeps the user on the last page rather than page 1 |
| 2 | Important | Security | The smoke test's failure output prints typed passwords (`fill("...")` in Playwright's call log), against "never print credentials" (AGENTS.md) and the README sentence | Confirmed by forcing a `fill` timeout and reading the log | Fixed 16-12-2026: passwords and the invitation link now go through `e2e/support.ts` (`fillSecret`, `gotoSecretLink`), which replaces them with `***` in failure messages and stacks; verified with a forced failure (scrubbed run prints `fill("***")`, an unscrubbed control prints the value); URL assertion no longer prints the address; README updated; smoke re-run 6/6 against the fake API |
| 3 | Important | Security | When the refresh request fails by network error or unparsable answer, the tab signs out but the query cache is not cleared and other tabs are not told (the non-OK branch does both). The next person to sign in on that tab sees the previous business's cached data first | Read; compare `auth-session.ts` lines 90 and 265 | Fixed 16-12-2026: the catch branch of the refresh now also clears the query cache (test `refresh.failure.test.ts`, fails without the fix). SIGNED_OUT is deliberately not broadcast from this branch: a transient network error must not sign out other tabs whose cookie may still be valid |
| 4 | Nit | Correctness | Every failed query is retried once, including 403, 404 and 409; slow error pages and a repeated request | Read (`retry: 1`); tests hide it with `retry: false` | Open |
| 5 | Low | Security | After a failed logout request the refresh cookie is still valid, so reloading signs the person back in while the toast says they are signed out in this browser | Read | Open |
| 6 | Nit | Correctness | Password strength meter: dead branch, a long lowercase passphrase reads "weak" while 12 characters with three types read "strong" | Read | Open |
| 7 | Nit | Conventions | Field errors show the server's English text (and twice on two forms); README says errors are shown by code | Read | Open |
| 8 | Low | Security | `extractAndScrubFragmentToken` calls `decodeURIComponent` unguarded: `/accept-invitation#%E0%A4%A` throws `URIError` in an effect and lands on the error page (the fragment is already scrubbed, so nothing leaks) | Confirmed `URIError` in Node; effect path read | Open |
| 9 | Low | Hardening | (a) `frame-ancestors` cannot be set by a meta tag, so clickjacking protection exists only if the production proxy sends it (README says so, but there is no `X-Frame-Options` / `frame-ancestors` in the dev or preview headers); (b) `style-src 'unsafe-inline'` could be narrowed to `style-src-attr 'unsafe-inline'` once checked in a browser; (c) `crypto.randomUUID` needs a secure context, so the app would not start over plain http on a LAN address (fine on https and localhost) | Read | Open |

## Checked and found sound

- Access token only in memory; no storage, cookie or log writes (`security.test.ts`, `storage.test.tsx`); refresh by HttpOnly cookie; single refresh across requests and tabs.
- The token travels over `BroadcastChannel`: same-origin only, and a script that can read it there could read it in memory anyway. Accepted.
- Redirect targets: only in-app paths, backslash, control characters, `//` and auth pages rejected (`utils.test.ts`).
- Invitation tokens: read from the fragment, scrubbed from the address bar before use, kept in memory, sent only in the request body, never in a query key (tests plus a browser check).
- No raw HTML sinks, no `eval`, no `window.open`, no `javascript:` links, no `target=_blank` (grep plus `security.test.ts`).
- Server error text is not rendered except field messages (finding 7); `traceId` is rendered as escaped text.
- Rights: menu, guard and buttons follow `/me/access`, 403 reloads the rights, nothing protected is rendered while rights are unknown; the backend remains the authority.
- Dependencies: `npm audit` reports 0 vulnerabilities (runtime and dev), lockfile installs with `npm ci` from a fresh clone.
- CSP in `index.html`: `default-src 'self'`, no `unsafe-eval`, no inline scripts, `object-src 'none'`, `base-uri 'self'`, `form-action 'self'`; fonts and assets are not inlined so the policy does not block them (a real bug found at S6 and fixed).
- Form fields carry correct `autocomplete` values (`current-password`, `new-password`, `email`).

## Not reviewed

The backend (separately reviewed); production proxy and TLS set-up (not built); behaviour against the real backend (F-14); screen readers and browsers other than Chromium.
