# 11 — Bulk Mail (Release 1 Design)

Design specification for the **Bulk Mail** feature (phase 0 acceptance criterion `AC-17` in `docs/plans/14-12-2026 - upcraft-crm-platform_phase0-foundations_plan.md`; carry-over item `BP-11` in `docs/plans/17-12-2026 - upcraft-crm-platform_backend-carryover_plan.md`).

> **Scope note:** This document designs a simple bulk send only. No code, Flyway migration, or frontend screen exists for Bulk Mail, Message Templates, or Sender Accounts yet (`AGENTS.md` overview and `docs/07-roadmap-risks-open-questions.md` Section 6). Every proposed threshold not already fixed in existing files is marked **ASSUMPTION**.

---

## 1. Goal, scope and non-goals for release 1

- **Goal:** Let an authorized tenant member send one email template to a chosen list of contacts in the background, track delivery per recipient, enforce `contact.email_unsubscribed` and a daily send cap, and give recipients a working one-click unsubscribe link (`AGENTS.md` Section 5 item 7; `docs/07-roadmap-risks-open-questions.md` Question 9).
- **In scope (release 1):**
  1. Pick contacts manually or via a saved filter (`AGENTS.md` Section 5 item 7).
  2. Pick an active `EMAIL`-channel message template and lock to its current immutable version (`docs/04-data-model.md` Section 3.4).
  3. Freeze the eligible recipient snapshot at send time, enqueue batches into `outbox_event`, and record per-recipient `message` and status rows (`docs/03-architecture.md` Sections 7.2 and 9, `ADR-0018`).
  4. Enforce per-tenant daily send caps, `contact.email_unsubscribed`, and a suppression list (`docs/04-data-model.md` Sections 3.2 and 3.4).
  5. Provide a public, token-authenticated unsubscribe endpoint that flips `contact.email_unsubscribed` and records suppression.
- **Non-goals (explicitly out of release 1):**
  - **Campaigns, drip sequences, and campaign analytics:** Parked (`docs/02-product-requirements.md` Section 3.12; `docs/03-architecture.md` Section 7.2).
  - **Mail approvals:** Parked (`docs/02-product-requirements.md` Section 3.12; `AGENTS.md` Section 5 item 7).
  - **Open and click tracking:** Excluded from release 1 (**ASSUMPTION**; avoids tracking-pixel privacy issues, link-rewriting complexity, and spam-filter triggers until a transactional provider is active).
  - **Scheduled future sends and recurring digests:** Excluded (**ASSUMPTION**; sends start immediately upon confirmation; `JobRunr` / `db-scheduler` is not in `backend/pom.xml` per `ADR-0018` Decision Drivers).
  - **A/B testing and multi-channel bulk (WhatsApp / SMS):** Excluded; email only in release 1.
  - **Planner and Reports exports:** Parked (`docs/02-product-requirements.md` Sections 3.6 and 3.9).

---

## 2. Recipient selection

- **Manual selection:** The sender selects specific `contact` IDs belonging to the current tenant (`ContactEntity` in `backend/src/main/java/com/upcraft/crm/contact/entity/ContactEntity.java`).
- **Saved filter:** The sender selects a saved contact filter (stored filter criteria matching `ContactServiceImpl.listContacts` parameters: `searchText`, `businessId`, `active`, `emailUnsubscribed`, plus `traits` and `business.isActive` — **ASSUMPTION**, because saved filters do not exist yet in `docs/04-data-model.md`).
- **Freeze at send time:** When the sender clicks **Send**, the backend evaluates the selected IDs or saved filter inside a single read transaction bound to `tenant_id`, excludes ineligible contacts, deduplicates by normalized lowercase email (`lower(trim(email))`), and inserts immutable `bulk_mail_recipient` snapshot rows for that `bulk_mail_job`. Later edits to contacts or saved filters do not change a running send (**ASSUMPTION**).
- **Eligibility filter applied at freeze time:**
  - `contact.status <> 9` (not soft-deleted per `AuditableEntity.java` and `V7__business_and_contact.sql`).
  - `contact.is_active = true` (`ContactEntity.java`).
  - `contact.email IS NOT NULL` and non-blank.
  - `contact.email_unsubscribed = false` (`V7__business_and_contact.sql`).
  - Email address not present in `email_suppression` for that tenant (Section 6).
- **Maximum recipients per send:**
  - Hard ceiling of **500** frozen recipients per `bulk_mail_job` when the tenant uses Gmail/SMTP, or **5,000** when using a verified transactional provider (`ASSUMPTION`; sized to keep the freeze transaction fast and fit within daily limits in Section 8). Until a provider is configured, the remaining daily quota (default 100, Section 8) is the tighter limit, so a send on the default settings never exceeds 100 recipients.
  - Creating a job whose eligible count exceeds either the per-send cap or the remaining daily quota is rejected at submit time with `409` or `422` (`docs/05-api-design.md` Section 1).

---

## 3. Template use

- **Template model (not yet built):** `docs/03-architecture.md` Section 6 and `docs/04-data-model.md` Section 3.4 define `message_template` (with `channel`, `is_active`, `current_version`) and immutable `message_template_version` (`subject`, `body`, `variable_names[]`).
- **Version pinning:** At send-submit time, the `bulk_mail_job` records `template_version_id` pointing to the template's `current_version`. Edits to the template after submission create a new `message_template_version` and never mutate an in-flight bulk send (`docs/03-architecture.md` Section 6).
- **Allowed variables:** Only the code-defined variable registry for `CONTACT` / `BUSINESS` / `USER` / `TENANT` contexts is allowed (`docs/03-architecture.md` Section 6):
  - `contact.fullName`, `contact.title`, `contact.email` (`ContactEntity.java`).
  - `business.name`, `business.city`, `business.country`, `business.website` (`BusinessEntity.java`).
  - `tenant.name` (`V1__identity_baseline.sql` / `docs/04-data-model.md` Section 3.1).
  - `sender.fullName` (`app_user.full_name` in `docs/04-data-model.md` Section 3.1).
  - System-injected variable `unsubscribeUrl` (mandatory for bulk email; rejected at template-save or send-submit if missing from a bulk email template — **ASSUMPTION**).
- **Safe rendering:** Use a logic-less template engine with HTML escaping enabled and no expression evaluation (never SpEL or Thymeleaf on user-authored text, per `docs/03-architecture.md` Section 6 and risk `R8` in `docs/07-roadmap-risks-open-questions.md`). Plain-text fallback is generated alongside HTML (`body_format` in `docs/04-data-model.md` Section 3.3).
- **Missing variable handling per recipient:**
  - Validate required template variables against the recipient snapshot **before** calling the mail provider:
    - If a variable has a configured fallback in the template syntax or is optional (e.g., `business.city`), render empty string (**ASSUMPTION**).
    - If a template marks a variable required (or if `contact.email` / `unsubscribeUrl` is missing), mark **only that `bulk_mail_recipient` row** as `SKIPPED_MISSING_DATA` (with the missing variable key name in `error_code`, never PII) and continue the rest of the batch (**ASSUMPTION**). One incomplete contact must never abort or fail the entire send.

---

## 4. Batching through the outbox

- **One send -> chunked outbox events:**
  - A `bulk_mail_job` with up to 500–5,000 recipients should **not** run all SMTP calls in one outbox event (a 5-minute lease would expire mid-loop) and does not need 5,000 outbox rows inside the submit transaction if chunked cleanly (**ASSUMPTION**).
  - **Recommended chunking (**ASSUMPTION**):** Split the frozen `bulk_mail_recipient` rows into `bulk_mail_batch` chunks of **25 recipients** (or 1 event per recipient if batch size is set to 1 via config). Each chunk writes one `outbox_event` (`event_type = 'BulkMailChunkRequested'`, `aggregate_type = 'BULK_MAIL_JOB'`, `aggregate_id = jobId`, `payload = {jobId, batchId}`) in the same transaction that freezes the recipients.
  - Inside the outbox handler (`OutboxEventHandler` per `ADR-0018`), each recipient is still sent as its own individual SMTP/API message (never exposing other recipients in `To`/`CC`/`BCC`) and writes its own `message` row keyed by `(bulk_mail_recipient_id)` for idempotency (`ADR-0018` Decision 1).
- **Reusing `ADR-0018` worker settings:**
  - `outbox_event` schema and states (`PENDING`, `PROCESSING`, `DONE`, `FAILED`) claimed via the `SECURITY DEFINER` function owned by `app_migrator` using `FOR UPDATE SKIP LOCKED` (`ADR-0018` Options Considered 3 and Decision 1).
  - Existing worker defaults in `docs/plans/17-12-2026 - upcraft-crm-platform_inquiry-vertical-slice_plan.md` Section 6: poll interval **5 seconds**, batch **20 events**, lease **5 minutes**, max **8 attempts**, exponential backoff **30 seconds** doubling up to **1 hour**, off by default via `crm.outbox.enabled=false` (`ADR-0018` Decision 1 and 2).
  - Each event runs in its own transaction bound to `event.tenant_id` via `TenantTaskRunner` (`ADR-0018` Option 3).
- **Fairness between tenants and priority over bulk:**
  - **Problem:** A single tenant queuing 200 bulk chunks could monopolize `OutboxRelay`'s 20-event claim batch and delay another tenant's `InquiryReceived` notification emails (`ADR-0018`).
  - **Design (**ASSUMPTION**):**
    1. Add `priority` (e.g., `10` for transactional notifications/password-less invites, `100` for `BulkMailChunkRequested`) and `channel_lane` on `outbox_event`, or order the claim query by `(priority ASC, next_attempt_at ASC, id ASC)`.
    2. Cap bulk events claimed per poll per tenant (e.g., at most `2` bulk chunks per tenant per relay poll cycle, via a window function `row_number() over (partition by tenant_id ...)` inside the claim function) so no tenant can starve another tenant's inquiry notifications or bulk sends.

---

## 5. Per-recipient status

- **Recipient lifecycle states (**ASSUMPTION**, aligned with `message.status` in `docs/04-data-model.md` Section 3.3):**
  - `QUEUED` — frozen in `bulk_mail_recipient`, awaiting chunk execution.
  - `SENT` — handed off to SMTP server (`250 OK`) or transactional provider API (`202` / message ID returned).
  - `DELIVERED` — confirmed delivered by provider webhook (transactional provider only).
  - `BOUNCED` — hard or soft bounce reported by provider webhook (or synchronous `550` SMTP permanent failure).
  - `FAILED` — permanent failure after exhausting outbox retries, or a permanent refusal by the mail server.
  - `SKIPPED_SUPPRESSED` — not sent because the address is unsubscribed or suppressed (checked at freeze time and again just before sending). Counted in `skipped_count`, not in `failed_count`.
  - `SKIPPED_MISSING_DATA` — not sent because a required template variable or the address is missing for this recipient. Counted in `skipped_count`, not in `failed_count`.
  - `CANCELLED` — remaining `QUEUED` recipients stopped when an Admin uses the tenant kill switch or cancels the job.
- **Stored per recipient (`bulk_mail_recipient` + `message`):**
  - Recipient snapshot: `contact_id`, `email_snapshot` (never logged), `status`, `message_id` (nullable FK to `message`), `provider_message_id`, `error_code` (fixed enum/code only, **never** containing email address or personal data per `ADR-0018` Decision 9), `sent_at`, `updated_at`.
  - Job summary counters (`total_count`, `queued_count`, `sent_count`, `failed_count`, `bounced_count`, `skipped_count`) updated transactionally or computed via indexed count query so the UI displays a progress bar (`SENT + FAILED + SKIPPED / total_count`) without scanning `message`.
- **Gmail SMTP vs. transactional provider observability:**

| Signal | Gmail / Google Workspace SMTP (`smtp.gmail.com`) | Transactional Provider (e.g. Amazon SES / Postmark) |
|---|---|---|
| Accepted by relay (`SENT`) | Synchronous SMTP `250 OK` only | Synchronous API message ID |
| Asynchronous delivery (`DELIVERED`) | **Not available** via SMTP | Webhook event |
| Asynchronous hard bounce (`BOUNCED`) | **Not available** inside CRM (bounce goes to sender mailbox as DSN email) | Webhook event -> sets `BOUNCED` + auto-suppresses hard bounces |
| Spam complaint (`COMPLAINED`) | **Not available** inside CRM | Webhook event -> auto-suppresses immediately |

- **Bounce / refusal handling:**
  - On synchronous `5xx` SMTP permanent error (e.g. `550 5.1.1 User Unknown`), mark recipient `FAILED` (do not retry in outbox) and add the address to `email_suppression` with reason `HARD_BOUNCE` (**ASSUMPTION**).
  - On `4xx` transient SMTP error or `429` / `454` throttling, throw a retryable exception so `OutboxRelay` backs off (`30s` -> `1h`, `ADR-0018`).
  - When a transactional provider is wired in a later step, signed bounce/complaint webhooks transition `message` and `bulk_mail_recipient` to `BOUNCED` and populate `email_suppression`.

---

## 6. Unsubscribe

- **Current state:** `contact.email_unsubscribed boolean NOT NULL DEFAULT false` already exists (`V7__business_and_contact.sql` line 57; `ContactEntity.java` line 70) and is exposed in contact create/update (`ContactServiceImpl.java` lines 167, 190), **but is never enforced anywhere** (`docs/plans/17-12-2026 - upcraft-crm-platform_backend-carryover_plan.md` Section 1.2 gap `G10`).
- **Unsubscribe link and header (release 1):**
  - Every bulk email includes:
    1. A signed, single-purpose `unsubscribeUrl` link (`GET /public/v1/unsubscribe?token=...` confirming or one-click `POST /public/v1/unsubscribe?token=...` per RFC 8058 `List-Unsubscribe-Post: List-Unsubscribe=One-Click` — **ASSUMPTION**).
    2. `List-Unsubscribe` and `List-Unsubscribe-Post` email headers (**ASSUMPTION**; required by major mailbox providers for bulk senders and supports one-click opt-out without login).
  - Token format (**ASSUMPTION**): opaque random 256-bit token stored hashed (SHA-256) in `unsubscribe_token` with `tenant_id`, `contact_id`, `email_hash`, `expires_at` (minimum 60 days, never requiring authentication).
- **Enforcement flow:**
  1. When `POST /public/v1/unsubscribe` receives a valid token, it runs inside `TenantScope(token.tenantId)` (same pattern as `ADR-0018` API-key scope resolution) and in one transaction: sets `contact.email_unsubscribed = true` for all contacts in that tenant matching that email, inserts/upserts into `email_suppression`, and writes a `HISTORY_EVENT` / `AUDIT_LOG` entry.
  2. Enforcement happens at **two** gates so race conditions between freezing and sending never violate an opt-out: (a) at freeze time (Section 2), and (b) immediately before each email is handed to the mail sender in the outbox handler (re-checks `contact.email_unsubscribed` and `email_suppression`, marking `SKIPPED_SUPPRESSED` if opted out in between).
- **Should `email_suppression` come back?**
  - **Yes (**ASSUMPTION**).** `docs/04-data-model.md` Section 3.4 parked `email_suppression` ("Until then only `contact.email_unsubscribed` is honoured"). However, relying solely on `contact.email_unsubscribed` fails in three cases: (1) the same email exists on two contacts or a contact is deleted and re-created later; (2) hard bounces / spam complaints apply to an email address, not just a single contact row; (3) compliance requires keeping a minimal suppression proof after contact deletion/erasure without retaining full contact PII (storing a salted/keyed `email_hmac` or normalized email in `email_suppression` per tenant). `docs/04-data-model.md` Section 3.4 should be updated when Bulk Mail is approved.

---

## 7. Consent and legal basis

> **Not legal advice:** This section summarizes headline technical requirements from official public guidance so the platform captures the right data. Each tenant (and Upcraft for its own sends) must obtain qualified legal counsel for its jurisdictions and message types.

| Jurisdiction | Headline rule (sources read 2026-12-17 unless the row says otherwise) | Official source | Platform & tenant responsibilities |
|---|---|---|---|
| **India (DPDP Act, 2023)** | Processing personal data generally requires clear, itemized notice and free, specific, informed, unambiguous consent; withdrawing consent must be as easy as giving it, and processing must stop within a reasonable time after withdrawal. | [MeitY DPDP Act 2023 PDF](https://www.meity.gov.in/static/uploads/2024/06/2bf1f0e9f04e6fb4f8fef35e82c42aa5.pdf) (the link answered HTTP 403 to an automated fetch on 2026-12-17, so this row is **not verified** against the source; the owner should open the link, confirm it is the Act, and check the wording before relying on the row) | Platform stores consent metadata on contacts/inquiries (`consent`, `consent_at` already in `inquiry` design per `ADR-0018` Decision 9) and provides one-click opt-out; tenant ensures notice language and valid lawful basis before uploading/messaging contacts. |
| **UK (PECR & UK GDPR)** | Electronic mail marketing to individuals (including sole traders and some partnerships) requires prior opt-in consent meeting UK GDPR standards, unless the narrow existing-customer "soft opt-in" applies; B2B corporate subscribers do not require prior consent under PECR, but opt-outs and suppression lists must be honoured; every message must include a free, simple opt-out. | [ICO PECR Electronic Mail Marketing](https://ico.org.uk/for-organisations/direct-marketing-and-privacy-and-electronic-communications/guide-to-pecr/electronic-and-telephone-marketing/electronic-mail-marketing/) (read 2026-12-17; the page says the guidance is under review because of the Data (Use and Access) Act, so check it again before launch) | Platform enforces `email_unsubscribed` + `email_suppression` and requires an unsubscribe link; tenant classifies whether contacts are individuals vs. corporate subscribers and verifies opt-in / soft opt-in eligibility. |
| **EU (ePrivacy Directive & GDPR)** | Direct marketing emails to natural persons require prior opt-in consent (subject to Member State soft opt-in rules for existing sales relationships), an easy free opt-out in every message, and an unconditional right to object to direct marketing; Member States vary on B2B corporate addresses. | [EUR-Lex](https://eur-lex.europa.eu) for `Directive 2002/58/EC` and `Regulation (EU) 2016/679` (root site only; the exact pages were not read, so this row is **not verified** against the texts) | Same as UK above; platform records who consented, when, and from which source, and honours opt-out immediately across future sends. |
| **US (CAN-SPAM Act)** | Commercial emails must use accurate header and routing info, non-deceptive subject lines, clear disclosure if an ad, a **valid physical postal address**, and a clear opt-out mechanism that requires no fee, login, or extra PII and is honoured within 10 business days. | [FTC CAN-SPAM Compliance Guide](https://www.ftc.gov/business-guidance/resources/can-spam-act-compliance-guide-business) (read 2026-12-17) | Platform enforces immediate opt-out with no login, and adds a required `postal_address` field on `tenant` / `sender_account` (**ASSUMPTION**) so templates can inject `{{tenant.postalAddress}}`; tenant ensures truthful subjects/headers and proper ad disclosure. |

- **What the platform records per contact (`contact_consent` or columns on `contact`):** `consent_status` (`UNKNOWN | OPTED_IN | SOFT_OPT_IN | OPTED_OUT`), `consent_recorded_at`, `consent_source` (`WEBSITE_INQUIRY | MANUAL | IMPORT | UNSUBSCRIBE_LINK`), and `consent_recorded_by_user_id` (**ASSUMPTION**).
- **What the tenant owns:** Verifying that imported/created contacts actually gave valid consent (or qualify under B2B / soft opt-in rules in their target country), maintaining accurate physical address settings, and writing non-deceptive subjects/bodies.

---

## 8. Daily limit and provider limits

- **Per-tenant daily cap:** Configurable property `crm.bulk-mail.default-daily-limit` (default **100** per tenant per rolling 24 hours: a deliberately cautious product choice, not a Google figure; overridable per `sender_account.daily_limit` as designed in `docs/04-data-model.md` Section 3.4 — **ASSUMPTION**). Checked atomically per tenant inside `TenantAdvisoryLockRepository` before freezing a `bulk_mail_job` and decremented/counted against `message` rows sent in the trailing 24 hours.
- **Published provider limits (read from the official pages on `2026-12-17`; a figure marked "not verified" was not found on the page read, and provider limits can change without notice):**

| Provider / Mode | Daily / 24h Sending Limit | Per-Message / Rate Limit | Source URL & Read-Date |
|---|---|---|---|
| **Consumer `@gmail.com`** | The page names **500** emails sent in a day as the point where Gmail shows "You have reached a limit for sending mail"; sending works again within **1 to 24 hours**. The page gives no separate SMTP figure and does not distinguish web, SMTP or mail clients; an SMTP-only figure (for example 100/day) is **not verified** | **500** recipients in a single email (same page, same error) | `https://support.google.com/mail/answer/22839` (read 2026-12-17) |
| **Google Workspace user account (`smtp.gmail.com`)** | **2,000** messages per day (paid; **1,500** for mail merge) / **500** (trial); unique recipients per day **3,000** in total, of which **2,000** external (paid) or **500** external (trial). Google says limits can change without notice | **2,000** recipients per message, of which at most **500** external | `https://knowledge.workspace.google.com/admin/gmail/gmail-sending-limits-in-google-workspace` (the old `https://support.google.com/a/answer/166852` redirects here; read 2026-12-17 from an extracted summary of the page, in which one line also listed a 10,000 recipients/day figure that conflicts with the above: **not verified**, re-check the live page) |
| **Google Workspace SMTP relay (`smtp-relay.gmail.com`)** | **10,000** messages per user per rolling 24-hour window; **10,000** unique recipients per user/24h | **100** recipients per SMTP transaction (for `smtp-relay.gmail.com`); the per-user limit may be lower while the account is on a trial | `https://knowledge.workspace.google.com/admin/gmail/advanced/route-outgoing-smtp-relay-messages-through-google` (the old `https://support.google.com/a/answer/2956491` redirects here; read 2026-12-17 from an extracted summary of the page) |
| **Amazon SES (Sandbox)** | **200** emails per rolling 24-hour window | **1** email per second; max message size **40 MB** (SES v2 / SMTP) or **10 MB** (SES v1) | `https://docs.aws.amazon.com/ses/latest/dg/manage-sending-quotas.html` (read 2026-12-17) |
| **Amazon SES (Production)** | Account-specific rolling 24-hour quota (requested via Service Quotas; scales with sending history and bounce/complaint health — exact starting figure varies by account, `"not verified"` as a fixed guarantee) | Account-specific per-second send rate (`ThrottlingException` / `454 Throttling failure` if exceeded) | `https://docs.aws.amazon.com/ses/latest/dg/manage-sending-quotas.html` (read 2026-12-17) |
| **Postmark** | Daily send limit, spam-complaint threshold and bounce-rate threshold: **not verified** (not stated on the pages read) | Email API: **10 MB** per request; Batch API: up to **500** messages and **50 MB** per call. Recipients per message and SMTP connection limits: **not verified** | `https://postmarkapp.com/developer/api/overview` and `https://postmarkapp.com/developer/user-guide/send-email-with-api/batch-emails` (read 2026-12-17) |

- **Recommendation on when to move from Gmail to a transactional provider:**
  1. **Use Gmail / Google Workspace SMTP only** for low-volume inquiry notifications (`M4`) and small initial pilot sends (within the default daily cap of 100 per tenant, or small internal Workspace sends), behind the `SenderAccount` abstraction (`docs/03-architecture.md` Section 7; `docs/07-roadmap-risks-open-questions.md` Risk `R4`).
  2. **Move to Amazon SES or Postmark immediately** when any of these conditions holds (**ASSUMPTION**):
     - Any tenant expects **> 200 emails/day** or any bulk send to external prospects (consumer Gmail blocks sending for 1 to 24 hours once its daily limit is exceeded; the page names 500 emails/day, see the table above; the 200 threshold is our own **ASSUMPTION**).
     - The platform needs **automated bounce and spam-complaint tracking** (`BOUNCED` status and automatic suppression via webhooks, which SMTP alone cannot provide).
     - Separate IP/domain reputation is needed so bulk mail cannot block transactional inquiry notifications or invitation emails (whether Postmark's separate sending streams or SES configuration sets and dedicated IPs fit is **not verified** here; check each provider's documentation before choosing).

---

## 9. Tenant isolation and abuse controls

- **Own sender account only:** Every `bulk_mail_job` requires an explicit, verified `sender_account_id` belonging to the caller's `tenant_id` (enforced by composite FK `(sender_account_id, tenant_id)` referencing `sender_account(id, tenant_id)`, matching the `V7`/`V10` pattern). Environment SMTP (`M4`) is reserved for system/inquiry notifications only if a tenant has not configured bulk mail, or disabled for bulk sends (**ASSUMPTION** — see Open Question 2).
- **Row-Level Security on every new table:** Every table introduced by Bulk Mail (`sender_account`, `message_template`, `message_template_version`, `message`, `bulk_mail_job`, `bulk_mail_batch`, `bulk_mail_recipient`, `email_suppression`, `unsubscribe_token`) carries `tenant_id`, `ENABLE ROW LEVEL SECURITY`, `FORCE ROW LEVEL SECURITY`, a `tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid` policy, and least-privilege `app_runtime` grants (no `DELETE`), guarded automatically by `RlsCatalogGuardTest` (`docs/04-data-model.md` Section 4; `RlsCatalogGuardTest.java`).
- **Sender-account secret protection:** SMTP passwords / API tokens are encrypted at rest with AES-GCM (`secret_ciphertext`, `secret_key_id` in `docs/04-data-model.md` Section 3.4), write-only in `SenderAccount` DTOs (`docs/05-api-design.md` Section 3), and never logged.
- **Rate limits and daily caps:**
  - Per-tenant daily send cap (`sender_account.daily_limit` / `crm.bulk-mail.default-daily-limit`).
  - Per-tenant job creation rate limit (e.g., max **5** active/pending bulk jobs per tenant at once — **ASSUMPTION**).
  - Public `unsubscribe` endpoint rate-limited per IP (same fixed-window limiter pattern as `ADR-0018` Decision 7).
- **Per-tenant kill switch:**
  - `tenant.bulk_mail_enabled` (platform-operator flag, default `false` until verified) plus `sender_account.is_paused` (automatic or operator pause on high bounce/error rates — **ASSUMPTION**).
  - Calling cancel on a job or tripping the kill switch sets `bulk_mail_job.status = 'CANCELLED'`; `OutboxEventHandler` checks `job.status` and `tenant.bulk_mail_enabled` before each email send and marks remaining `QUEUED` recipients `CANCELLED`.
- **Content and header injection controls:**
  - Strip CR/LF (`\r`, `\n`) from `subject`, display names, and addresses before passing to Jakarta Mail (same rule as `ADR-0018` Decision 8).
  - Sanitize any HTML template body with OWASP Java HTML Sanitizer before storage/rendering (`docs/03-architecture.md` Section 8), and disallow unescaped raw variable injection.
- **Containing a compromised tenant account:**
  1. Platform operator flips `tenant.bulk_mail_enabled = false` (or suspends `tenant.status = SUSPENDED` per `docs/04-data-model.md` Section 3.1).
  2. Revoke/rotate `sender_account` credentials (`sender_account.is_active = false`), revoke active sessions/refresh tokens (`refresh_token` in `V2`), and cancel in-flight `bulk_mail_job` rows.
  3. All other tenants remain unaffected because sender credentials, daily limits, suppression lists, and outbox worker tenant scopes (`TenantTaskRunner`) are isolated per `tenant_id`.

---

## 10. Data model sketch

Every new tenant-owned table includes the 8 standard audit columns + `version` (`AuditableEntity.java`, `docs/04-data-model.md` Section 1) and forced RLS. No SQL DDL is included here.

| Table | Status | Extends / Relates To | Key Columns |
|---|---|---|---|
| `contact` | **Changed** (existing in `V7`) | Existing `contact` | Keep `email_unsubscribed`; add `consent_status`, `consent_recorded_at`, `consent_source`, `consent_recorded_by_user_id` (if consent tracking is enabled in release 1 — **ASSUMPTION**). |
| `tenant` | **Changed** (existing in `V1`) | Existing `tenant` | Add `bulk_mail_enabled` (boolean, default `false`), `postal_address` (text, nullable until bulk mail activated — **ASSUMPTION**). |
| `sender_account` | **New** (designed in `docs/04-data-model.md` §3.4) | `tenant` | `id`, `tenant_id`, `display_name`, `from_address`, `provider` (`SMTP \| SES \| POSTMARK`), `host`, `port`, `username`, `secret_ciphertext`, `secret_key_id`, `daily_limit`, `is_active`, `is_paused`, `verified_at`, `is_default`. Unique `(id, tenant_id)`. |
| `message_template` | **New** (designed in `docs/04-data-model.md` §3.4) | `tenant` | `id`, `tenant_id`, `name`, `channel`, `category`, `sequence_no`, `language`, `is_system`, `is_active`, `current_version`. |
| `message_template_version` | **New** (designed in `docs/04-data-model.md` §3.4) | `message_template` | `id`, `tenant_id`, `template_id`, `version_number`, `subject`, `body_html`, `body_text`, `variable_names[]`. Immutable. |
| `message` | **New** (designed in `docs/04-data-model.md` §3.4 / `M4`) | Polymorphic parent (`CONTACT` / `INQUIRY` / `LEAD` / `DEAL` / `TICKET`) + `sender_account` + `message_template_version` | `id`, `tenant_id`, `parent_type`, `parent_id`, `channel`, `direction`, `subject`, `body_rendered`, `body_format`, `to_addresses_hash` / snapshot, `template_version_id`, `sender_account_id`, `send_mode`, `message_status` (`QUEUED \| SENT \| DELIVERED \| FAILED \| BOUNCED`), `provider_message_id`, `outbox_event_id`, `bulk_mail_recipient_id`, `error_code`, `sent_by_user_id`, `sent_at`. |
| `bulk_mail_job` | **New** | `tenant`, `message_template_version`, `sender_account` | `id`, `tenant_id`, `name`, `template_version_id`, `sender_account_id`, `selection_mode` (`MANUAL \| SAVED_FILTER`), `filter_snapshot_json`, `job_status` (`QUEUED \| SENDING \| COMPLETED \| COMPLETED_WITH_ERRORS \| CANCELLED`), `total_count`, `sent_count`, `failed_count`, `bounced_count`, `skipped_count`, `started_by_user_id`, `started_at`, `completed_at`. |
| `bulk_mail_batch` | **New** | `bulk_mail_job` | `id`, `tenant_id`, `bulk_mail_job_id`, `batch_number`, `batch_status` (`PENDING \| PROCESSING \| DONE \| FAILED`), `recipient_count`. |
| `bulk_mail_recipient` | **New** | `bulk_mail_job`, `bulk_mail_batch`, `contact`, `message` | `id`, `tenant_id`, `bulk_mail_job_id`, `bulk_mail_batch_id`, `contact_id`, `email_snapshot`, `recipient_status` (`QUEUED \| SENT \| DELIVERED \| BOUNCED \| FAILED \| SKIPPED_SUPPRESSED \| SKIPPED_MISSING_DATA \| CANCELLED`), `message_id`, `error_code`, `sent_at`. Unique `(tenant_id, bulk_mail_job_id, email_snapshot)`. |
| `email_suppression` | **New** (unparked from `docs/04-data-model.md` §3.4) | `tenant` | `id`, `tenant_id`, `email_normalized`, `email_hash`, `reason` (`UNSUBSCRIBED \| HARD_BOUNCE \| COMPLAINT \| MANUAL`), `source_contact_id`, `suppressed_at`. Unique active `(tenant_id, email_hash)`. |
| `unsubscribe_token` | **New** | `tenant`, `contact` | `id`, `tenant_id`, `contact_id`, `token_hash` (SHA-256), `email_hash`, `expires_at`, `used_at`. |
| `outbox_event` | **Changed** (from `M4` / `ADR-0018`) | Existing `outbox_event` | Add `priority` (smallint, default `10` for transactional, `100` for bulk) so bulk chunks never starve inquiry notifications. |

---

## 11. API sketch

Follows `docs/05-api-design.md` conventions (`PageResponseDTO`, RFC 9457 `application/problem+json`, `version` for updates, `@RequiresAccess` or `@PublicEndpoint` on every controller method per `docs/05-api-design.md` Section 3 and `docs/03-architecture.md` Section 8).

- **Missing `PageCode` finding:** Checking `backend/src/main/java/com/upcraft/crm/iam/access/PageCode.java` and `docs/10-roles-and-access.md` Section 3.1 confirms **there is no `BULK_MAIL` page code yet** (and `PageRegistryGuardTest` requires `PageCode.java` and the `page` table migration to match).
- **Proposed new `PageCode`:**
  - `BULK_MAIL(PageGroup.MESSAGING, "Bulk mail", "Send an email template to picked contacts or a saved filter", 95, false)` (**ASSUMPTION**; placed right after `MESSAGE_TEMPLATES` sort order `90`).
  - Default role access: **ADMIN** gets Read + Write automatically (`docs/10-roles-and-access.md` Rule 2); **User / Manager** starter roles get **no access by default** (`can_read = false, can_write = false`) until an Admin explicitly grants it (`docs/10-roles-and-access.md` Section 3.1).

| Endpoint | Page / Guard | Purpose | Notes / Error Codes |
|---|---|---|---|
| `POST /api/v1/bulk-mail/preview` | `@RequiresAccess(page = BULK_MAIL, level = READ)` | Evaluates manual IDs or filter, returns eligible count, skipped counts, and remaining daily quota | Never exposes other tenants' contacts |
| `GET /api/v1/bulk-mail/jobs` | `@RequiresAccess(page = BULK_MAIL, level = READ)` | Paged list of bulk send jobs (`PageResponseDTO`) | Allow-listed sort (`startedAt`, `createdAt`) |
| `POST /api/v1/bulk-mail/jobs` | `@RequiresAccess(page = BULK_MAIL, level = WRITE)` (also verifies `READ` on `CONTACTS` and `MESSAGE_TEMPLATES` — **ASSUMPTION**) | Freezes recipients, creates job + batches + outbox events in one transaction; accepts `Idempotency-Key` | `403 ACCESS_DENIED`, `409 BULK_MAIL_DAILY_LIMIT_EXCEEDED`, `409 BULK_MAIL_DISABLED`, `422 BULK_MAIL_RECIPIENT_LIMIT_EXCEEDED`, `400 SENDER_ACCOUNT_UNVERIFIED` |
| `GET /api/v1/bulk-mail/jobs/{jobId}` | `@RequiresAccess(page = BULK_MAIL, level = READ)` | Job detail + progress counters | `404 RESOURCE_NOT_FOUND` |
| `GET /api/v1/bulk-mail/jobs/{jobId}/recipients` | `@RequiresAccess(page = BULK_MAIL, level = READ)` | Paged per-recipient status (`?status=`) | `PageResponseDTO`; capped `size <= 100` |
| `POST /api/v1/bulk-mail/jobs/{jobId}/cancel` | `@RequiresAccess(page = BULK_MAIL, level = WRITE)` | Cancels remaining `QUEUED` recipients (`version` required) | `409 BULK_MAIL_JOB_FINISHED` |
| `GET /public/v1/unsubscribe?token=...` | `@PublicEndpoint` | Validates token and returns tenant/opt-out confirmation screen metadata (safe for email link scanners — does **not** mutate on `GET` unless one-click `POST` is used; **ASSUMPTION**) | `400 INVALID_UNSUBSCRIBE_TOKEN` |
| `POST /public/v1/unsubscribe` | `@PublicEndpoint` | Marks contact `email_unsubscribed = true` and adds `email_suppression` row (`token` in body or query) | Idempotent `204` or `200`; rate-limited per IP (`429`) |
| `POST /public/v1/webhooks/email/{provider}` | `@PublicEndpoint` (provider signature verified) | Optional phase-2 webhook for `DELIVERED` / `BOUNCED` / `COMPLAINT` when SES or Postmark is wired | Out of Gmail-SMTP release; listed here so `message` schema accommodates it |

*(Sender accounts `/api/v1/sender-accounts` and Templates `/api/v1/templates` are already sketched in `docs/05-api-design.md` Section 3 under `SENDER_ACCOUNTS` and `MESSAGE_TEMPLATES`.)*

---

## 12. Operations

- **Metrics (Micrometer, `docs/03-architecture.md` Section 10):**
  - `crm.bulk_mail.recipients.total` tagged by `status` (`sent`, `failed`, `bounced`, `skipped_suppressed`, `skipped_missing_data`) — **never** tagged by `tenant_id` if cardinality is high, or kept in logs.
  - `crm.bulk_mail.daily_quota.rejected.total` (daily cap hits).
  - `crm.outbox.lag.seconds` tagged by `priority` (`transactional` vs. `bulk`).
- **Alerts:**
  - Outbox `bulk` lane oldest `PENDING` age > 15 minutes (`OutboxRelay` stuck or SMTP down).
  - `FAILED` dead-letter events > 0 in the last 15 minutes.
  - Tenant bounce or SMTP rejection rate > 5% in one job (triggers auto-pause on `sender_account.is_paused` and operator alert — **ASSUMPTION**).
- **What a failed send looks like to an Admin:**
  - The `BulkMailJob` shows `COMPLETED_WITH_ERRORS` (or `FAILED` counters > 0), and the job's recipient table shows the exact per-recipient status (`FAILED`, `SKIPPED_SUPPRESSED`, `SKIPPED_MISSING_DATA`) plus a non-PII `errorCode` (e.g., `SMTP_RATE_LIMIT`, `MISSING_VARIABLE:business.name`, `DAILY_LIMIT_EXCEEDED`). Outbox dead-letter rows (`outbox_event.status = FAILED`) remain visible without exposing personal data (`ADR-0018` Decision 9).
- **Retention of per-recipient rows (**ASSUMPTION**):**
  - Keep `bulk_mail_recipient` and `message` rows for **12 months** active, then archive/purge or anonymize `email_snapshot` on contact erasure (`docs/02-product-requirements.md` Section 4 Privacy), while keeping `email_suppression` (`email_hash`) indefinitely (or until the tenant explicitly re-opts in / requests full tenant purge) so erased/unsubscribed contacts are not accidentally re-emailed on future imports.

---

## 13. Risks and a pre-mortem

Assume Bulk Mail fails in production six months after launch. Top three failure modes and their preventions:

1. **Tenant sends bulk mail through Gmail SMTP, hits the provider's daily limit, and locks the sender account (blocking inquiry notifications too).**
   - *Prevention:* Separate `sender_account` for bulk mail vs. system inquiry notifications; enforce `crm.bulk-mail.default-daily-limit` before freezing jobs; map `550 5.4.5` / `454` responses cleanly and pause the bulk job; require Amazon SES / Postmark before allowing more than the default daily cap per tenant.
2. **A 5,000-recipient bulk send starves `OutboxRelay` and delays `InquiryReceived` notification emails by hours.**
   - *Prevention:* Priority column + per-tenant bulk cap inside the `outbox_event` claim function (Section 4), so transactional events (`InquiryReceived`, invitations) always jump ahead of bulk chunks.
3. **Spam complaints or sending to unsubscribed/unconsented lists destroys domain/IP reputation or creates DPDP/PECR/CAN-SPAM liability.**
   - *Prevention:* Dual opt-out check (at freeze time and inside the outbox handler right before send), mandatory `email_suppression` table, mandatory unsubscribe link + `List-Unsubscribe-Post` headers, kill switch (`tenant.bulk_mail_enabled`), and automatic pause on > 5% failure/bounce rate.

---

## 14. Open questions for the owner

1. **Unsubscribe token behavior for email security scanners:** Should `GET /public/v1/unsubscribe?token=...` render a quick confirmation page ("Click to unsubscribe") while `POST /public/v1/unsubscribe` (used by RFC 8058 one-click headers) unsubscribes immediately?
   - *Recommended default:* Yes (`GET` shows confirmation button, `POST` executes immediately), so link-prefetching corporate security scanners do not accidentally unsubscribe recipients.
   - *Evidence that would change it:* Users complain that clicking the footer link requires two clicks; switch to a minimal interstitial or immediate `GET` with bot filtering.
2. **Shared environment SMTP fallback:** May a tenant run Bulk Mail using the platform's shared environment SMTP (`M4`), or must Bulk Mail require the tenant's own verified `sender_account` (or verified domain on SES/Postmark)?
   - *Recommended default:* Require a tenant-owned `sender_account` (no bulk mail on the shared inquiry SMTP), so one tenant's bad list cannot ruin Upcraft's own Gmail/domain reputation.
   - *Evidence that would change it:* Early Upcraft-only internal usage before `sender_account` UI is built — allow only when `tenant.bulk_mail_enabled` is turned on for Upcraft's own tenant.
3. **Transactional provider choice when leaving Gmail:** Amazon SES or Postmark?
   - *Recommended default:* Amazon SES for cost at scale (or Postmark if strict stream separation and simplicity outweigh cost); keep both behind `SenderAccount` / `MessageChannelProvider`.
   - *Evidence that would change it:* First paying tenant's volume, budget, or AWS account preference.
4. **Per-send and daily default caps for Gmail:** Keep the default daily limit at **100** per tenant (a cautious product choice, below the 500 emails/day Google names for consumer Gmail) and the per-send ceiling at **500** (a send can never exceed the remaining daily quota, so on the default it is at most 100)?
   - *Recommended default:* **100/day** per tenant until a verified SES/Postmark sender account is configured (stays well under the 500 emails/day Google names for consumer Gmail; the 100 figure is our choice, not a Google limit).
   - *Evidence that would change it:* Tenants use paid Google Workspace SMTP relay (10,000/24h) or SES/Postmark from day one.
5. **Unparking `email_suppression`:** Approve adding `email_suppression` alongside Bulk Mail (reversing the `docs/04-data-model.md` note that parked it with Campaigns)?
   - *Recommended default:* Yes — required to honour opt-outs across duplicate/re-imported contacts and hard bounces.
   - *Evidence that would change it:* Only if strict `contact.email_unsubscribed` per contact ID is acceptable and duplicate emails per tenant are prevented by a unique constraint.
6. **Consent fields on `contact`:** Add `consent_status`, `consent_recorded_at`, `consent_source` on `contact` now, or ship with only `email_unsubscribed` + an Admin confirmation checkbox ("I confirm these contacts opted in") in release 1?
   - *Recommended default:* Add `consent_status` / `consent_recorded_at` / `consent_source` columns now (default `UNKNOWN`, required non-opted-out) plus the confirmation checkbox.
   - *Evidence that would change it:* Desire to keep `contact` schema unchanged until CSV import is built.
7. **Cross-page permission check for sending:** Should sending bulk mail require `BULK_MAIL:WRITE` only, or also `CONTACTS:READ` and `MESSAGE_TEMPLATES:READ` (`docs/10-roles-and-access.md` Section 4.1)?
   - *Recommended default:* Require `BULK_MAIL:WRITE` + `CONTACTS:READ` + `MESSAGE_TEMPLATES:READ` (matches `docs/10-roles-and-access.md` Rule 4.1).
   - *Evidence that would change it:* A role needs to send pre-approved templates without browsing the full Contacts page.

---

## 15. Proposed build order

Prerequisite modules that do not exist yet in `backend/` (`AGENTS.md` overview, `M3`–`M5` plans): `template` (`message_template`, `message_template_version`), `sender_account`, `outbox` + `message` (`M4`), and saved contact filters (or manual contact IDs first).

1. **Step B1 — Templates & Sender Accounts (prerequisite):** Migrations + entities + CRUD/preview endpoints for `message_template`, `message_template_version`, `sender_account` (AES-GCM encrypted credentials).
   - *Acceptance tests:* `TemplateVersioningTest`, `TemplateVariableEscapingTest`, `SenderAccountEncryptionTest`, `SenderAccountIsolationTest`.
2. **Step B2 — Outbox priority & `email_suppression`:** Migration adding `priority` to `outbox_event`, `email_suppression`, `unsubscribe_token`, `tenant.bulk_mail_enabled`, `tenant.postal_address`, `PageCode.BULK_MAIL`; update `OutboxRelay` claim query for priority + per-tenant bulk cap.
   - *Acceptance tests:* `OutboxPriorityFairnessTest`, `BulkMailRlsCatalogGuardTest`, `PageRegistryGuardTest`.
3. **Step B3 — Public unsubscribe flow:** `GET`/`POST /public/v1/unsubscribe` controller (`@PublicEndpoint`), token hashing/lookup (`SECURITY DEFINER` or scoped lookup), updates `contact.email_unsubscribed` + `email_suppression`, IP rate limit.
   - *Acceptance tests:* `UnsubscribeEndpointTest`, `UnsubscribeIsolationTest`, `UnsubscribeRateLimitTest`.
4. **Step B4 — Bulk Mail job freeze, preview, & outbox sender:** `bulk_mail_job`, `bulk_mail_batch`, `bulk_mail_recipient` migrations + services; freeze snapshot with deduplication, suppression/opt-out check, daily cap lock, missing-variable per-recipient isolation, CR/LF stripping, kill switch / cancel.
   - *Acceptance tests:* `BulkMailFreezeTest`, `BulkMailDailyLimitTest`, `BulkMailMissingVariableIsolationTest`, `BulkMailUnsubscribeRaceTest`, `BulkMailKillSwitchTest`, `BulkMailAccessTest`, `BulkMailIsolationTest`, `BulkMailEmailInjectionTest`, `BulkMailLoggingTest`, `ModularityTest`.
5. **Step B5 — Frontend Bulk Mail screens & transactional provider adapter (SES/Postmark):** Regenerate OpenAPI types, build `/bulk-mail` list, wizard, and job-progress UI; add SES/Postmark adapter + bounce/complaint webhooks in a follow-on step.
   - *Acceptance tests:* Frontend Vitest + MSW suite (`BulkMailWizard.test.tsx`, `BulkMailJobDetail.test.tsx`, `a11y.test.tsx`), backend `ProviderWebhookSignatureTest`, `BounceSuppressionTest`.
