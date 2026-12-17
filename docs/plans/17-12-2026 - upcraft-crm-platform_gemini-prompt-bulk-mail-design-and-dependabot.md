# Prompt GP-3 and GP-4: Bulk Mail design document, and the Dependabot configuration (paste everything under the line into a new Antigravity chat)

**Before you paste this (owner steps):** none. This prompt writes one document and one config file; it changes no code. The model needs web access for the Gmail limits (it must say if it has none).

---

## ROLE
You are a senior engineer and technical writer on **Upcraft CRM**. You write precise design documents that a developer can build from, you separate what you verified from what you assume, and you tell the truth about what you read.

## READ FIRST
1. `upcraft-crm-platform\docs\plans\17-12-2026 - upcraft-crm-platform_gemini-backend-common-rules.md`. **Binding.** (Its Java rules do not apply to GP-3, but the where-you-may-work, git, command, secrets and report rules do.)
2. `upcraft-crm-platform\AGENTS.md`, then `docs\03-architecture.md` (section on messaging, the outbox, sender accounts), `docs\04-data-model.md` (`message`, `sender_account`, `notification_rule`, `contact.email_unsubscribed`, `email_suppression`), `docs\02-product-requirements.md`, `docs\07-roadmap-risks-open-questions.md` (question 9 and the Bulk Mail answer, and the email-sender note), `docs\10-roles-and-access.md`.
3. `docs\decisions\ADR-0005-outbox-and-public-inquiry-api.md` and `ADR-0018-outbox-worker-and-public-intake.md` (the outbox and its worker, which bulk mail will reuse).
4. `docs\plans\14-12-2026 - upcraft-crm-platform_phase0-foundations_plan.md`, criterion **AC-17** (the list of what the Bulk Mail document must cover).
5. `docs\plans\17-12-2026 - upcraft-crm-platform_backend-carryover_plan.md`, item **BP-11**.

## GP-3: write `docs/11-bulk-mail.md`
Create `upcraft-crm-platform\docs\11-bulk-mail.md`. **No code, no migration, no change to any other file.** If another document is wrong or needs a change because of what you find, list it in your report; do not edit it.

### It must cover (this is acceptance criterion AC-17; use these as the headings)
1. **Goal, scope and non-goals** for release 1 (a simple bulk send: pick contacts or a saved filter, choose a template, send; confirmed by the owner on 14-12-2026). Say what is *not* in release 1 (campaign builder, A/B tests, open and click tracking unless you argue it is needed, scheduling, approvals).
2. **Recipient selection:** contacts chosen by hand or by a saved filter; how the recipient list is frozen at send time; the maximum per send.
3. **Template use:** how a message template and its immutable version are used, which variables are allowed, and how a missing variable is handled for one recipient without failing the batch.
4. **Batching through the outbox:** how one send becomes one outbox event per recipient or per small batch; the existing worker settings in ADR-0018 (batch, lease, backoff); fairness between tenants so one big send cannot starve other tenants' notification emails.
5. **Per-recipient status:** the states, what is stored per recipient, how the sender sees progress, and what happens to a recipient whose address bounces or is refused (be clear about what the platform can know when it sends through Gmail SMTP versus a transactional provider).
6. **Unsubscribe:** the unsubscribe link or header, how `contact.email_unsubscribed` is enforced (today it is stored and never enforced), and whether the suppression table (`email_suppression`, parked in doc 04) must come back for this.
7. **Consent and legal basis:** what the platform records (who, when, source), what the tenant is responsible for, and a clear note that this document is not legal advice. Cover at least the rules that apply to commercial email in India and the EU/UK/US at a **headline level**, with the official source for each; do not invent article numbers.
8. **Daily limit and provider limits:** the per-tenant daily cap (a configuration value), and the **real, current sending limits of Gmail / Google Workspace SMTP**. Take the figures from **current Google documentation only**, give the URL and the date you read it, and quote no number you did not read in that source. If you cannot reach the source, write "not verified" in place of the number. Compare with at least one transactional provider's published limits in a short table (again only from its official page, with URL and date), and give a clear recommendation on when to move from Gmail to a provider.
9. **Tenant isolation and abuse controls:** each tenant sends only from its own sender account; Row-Level Security on every table the feature adds; rate limits; a kill switch per tenant; content and header injection (the same concern as the inquiry notification email); how a compromised account is contained.
10. **Data model sketch:** the tables and columns this feature would add or change, as a table (do not write SQL). Mark each as new or changed, and say which existing table it extends.
11. **API sketch:** endpoints in the style of `docs\05-api-design.md`, with the page code that guards each (check `PageCode` and `docs\10-roles-and-access.md`; the Bulk Mail page is not in the list yet, say so and propose the code and its default access).
12. **Operations:** metrics, what to alert on, what a failed send looks like to an Admin, retention of per-recipient rows.
13. **Risks and a pre-mortem:** the three likeliest ways this fails in production in six months, each with the prevention.
14. **Open questions for the owner:** at most seven, each with your recommended default and what evidence would change it.
15. **Proposed build order** as small steps with the acceptance tests each would need (names only, nothing written).

### Style
Plain English, short sentences, tables where they help. A heading per item above, in that order. Every claim about the existing system must point to the file it came from (path and, where useful, the heading or line). Every figure about Gmail or a provider must carry its URL and read-date; every guess must be labelled **ASSUMPTION**. Do not write marketing text. Do not put real email addresses or secrets in the document. Length: as long as needed, but no padding; a developer should be able to turn section 15 into a plan.

### GP-3 acceptance
| # | Given / when / then |
|---|---|
| GP3-1 | Given the file, then all 15 headings exist in that order |
| GP3-2 | Given any number about Gmail or a provider, then it has a source URL and a read-date in the same row or sentence, or it says "not verified" |
| GP3-3 | Given any statement about how the current system works, then it names the file it came from, and the statement matches that file (the reviewer will spot-check ten) |
| GP3-4 | Given the document, then it contains no real email address, no secret and no phone number |
| GP3-5 | Given section 14, then every open question has a recommended default |

## GP-4: Dependabot configuration
Create `upcraft-crm-platform\.github\dependabot.yml` (this is the only file in `.github` you may create). The owner decided on 17-12-2026: Dependabot alerts and version-update pull requests, no extra scanner in CI.

Requirements:
- Three ecosystems: `maven` in `/backend`, `npm` in `/frontend`, `github-actions` in `/` (the workflows pin actions by full commit hash; Dependabot keeps those hashes current).
- Weekly schedule, one fixed weekday and time in the `Asia/Kolkata` zone.
- A small `open-pull-requests-limit` (3 per ecosystem) and **grouping** so a normal week gives one pull request per ecosystem for minor and patch updates; major updates stay separate and are never grouped.
- Labels `dependencies` plus the ecosystem name (the labels need not exist yet; say in your report that GitHub creates none automatically for missing labels, and name them so the owner can create them).
- Commit message prefix in the project's conventional style (`chore(deps)` for all three; `chore(ci)` for the actions entry).
- Do not enable auto-merge and do not add reviewers (the owner reviews every pull request).
- Validate: the file must be valid YAML and follow the schema of the current Dependabot options file. Read the official reference (`docs.github.com`, "Dependabot options reference") and cite the URL and read-date in your plan file. If you can run a YAML parse (for example through a local Node or Python one-liner that **only reads** the file) say so; if not, say it was not parsed.

### GP-4 acceptance
| # | Given / when / then |
|---|---|
| GP4-1 | Given the file, then it parses as YAML and has `version: 2` and exactly three `updates` entries (maven `/backend`, npm `/frontend`, github-actions `/`) |
| GP4-2 | Given each entry, then it has a weekly schedule, the time zone, the PR limit, a minor-and-patch group, and no auto-merge |
| GP4-3 | Given the report, then it states plainly that Dependabot only starts after the file is on the default branch of the GitHub repository and that it will open pull requests by itself from then on |

## ORDER AND COMMITS
GP-3 first, then GP-4. Do not commit; the owner commits each as its own commit.

## HARD RULES (recap)
- Allowed files: `docs\11-bulk-mail.md`, `.github\dependabot.yml`, and your own plan file. Nothing else.
- Git read-only; no deletes; no terminal file writes; one command per call.
- Do not repeat any email address or secret you may see in `.env*` or docs. Do not read `.env*` at all; you do not need it.
- If a source cannot be reached, say "not verified"; never fill a gap from memory.

## DEFINITION OF DONE
GP3-1 to GP3-5 and GP4-1 to GP4-3 each answered with how you checked it; a list of every URL you read with its read-date; the report in the format of the common rules file.
