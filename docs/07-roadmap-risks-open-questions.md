# 07 — Roadmap, Risks, Open Questions

## 1. Phased delivery

Effort figures are rough, for 1–2 experienced developers, and are meant to compare phases, not to promise dates.

| Phase | Outcome | Contents | Rough effort |
|---|---|---|---|
| **0. Foundations** | Skeleton you can build on safely | Repos and CI, Docker Compose (Postgres, MinIO, MailHog), Flyway baseline, **tenant context + RLS + isolation test harness**, IAM (login, refresh, roles), error/paging/ID conventions, OpenAPI → TS client pipeline, UI kit (DataTable, FilterBar, forms) | 3–4 weeks |
| **1. CRM core (MVP)** | Upcraft can run its own sales on it | **Roles and per-page read/write access (Admin created with the business)**, **master data** (22 masters, generic admin page), business, contact, inquiry, lead, deal, **tickets**; **engagement engine** (follow-ups, logs, notes, attachments, assignments); timeline/history; lookups and pipeline settings; my-follow-ups queue | 6–8 weeks |
| **2. Messaging + inquiry API** | upcraft.tech feeds the system; email works | Templates (versions, variables, preview), sender accounts (encrypted), email sending via outbox, notification rules, **public inquiry API**, **public ticket API and the Support page on upcraft.tech**, API keys, message history, manual WhatsApp/Instagram logging | 3–4 weeks |
| **3. Hardening** | Safe to show customers | Dashboard, audit log, MFA, rate limiting, observability, backup/restore drill, load test, security review | 3–4 weeks |
| **4. Productise** | Sell it | Plans/billing, tenant onboarding, branding/sub-domain, data import, onboarding emails, docs and demo tenant | 4–6 weeks |
| **5. Expansion** | Competitive depth | Webhooks, custom fields, inbound email, WhatsApp provider, SSO, invoices/projects as optional modules. **Campaigns, mail approvals, planner and reports stay parked until you re-open them** | ongoing |

Effect of the 14-12-2026 additions (tickets, master pages, role matrix, support page): I estimate roughly +3–4 weeks in phase 1 and +1 week in phase 2. The parked pages were never in phases 0–2, so parking them does not give that time back; it only keeps phases 3 and 5 smaller.

Order rationale: phases 0–1 carry all the irreversible decisions (tenancy, engagement engine); phase 2 delivers the two things you named (templates page and website inquiry → email); billing waits until the product is proven on a real tenant (yours).

## 2. Definition of done for each phase

Compile and unit tests green; tenant-isolation tests green for every new endpoint; OpenAPI diff reviewed; migration reviewed and reversible by roll-forward; no secrets in the repository; code review and security review run; what was *not* verified is listed in the hand-off.

## 3. Risks and mitigations

| # | Risk | Impact | Mitigation |
|---|---|---|---|
| R1 | **Cross-tenant data leak** | Product-ending | Two layers (Hibernate `@TenantId` + RLS), non-owner DB role, isolation tests in CI, security review before first external tenant |
| R2 | Polymorphic parent loses foreign-key integrity | Orphan engagement rows | Single resolver validates parent on write; nightly orphan check; keep the option to add per-parent FKs later |
| R3 | Spring Boot 4 / Modulith / Hibernate `@TenantId` library gaps | Delays | Spike in phase 0 (one week max); fallback Spring Boot 3.5 |
| R4 | Gmail SMTP limits and app-password policy | Inquiry notifications blocked | Per-tenant sender abstraction; move to SES/Postmark before volume; outbox retries so nothing is lost |
| R5 | Spam on the public inquiry endpoint | Noise, abuse, cost | Publishable scoped key, origin allow-list, CAPTCHA, rate limit, duplicate detection |
| R6 | Scope creep toward "everything Market Access has" | Never ships | MVP list in doc 02 is the contract; campaigns, mail approvals, planner and reports are explicitly parked |
| R7 | Building too much UI kit before screens | Slow start | Build kit components just in time, in the first screens |
| R8 | Template injection through user-authored templates | Security | Logic-less engine, escaped output, variable allow-list |
| R9 | Secrets pasted into chat or committed | Credential leak | Env vars and encrypted store only; rotate any credential shared in plain text |
| R10 | Single database as the shared bottleneck | Performance later | Indexes led by `tenant_id`, partitioning plan for `history_event` and `message`, ability to move a large tenant to its own database |

### 3.1 Added risks (14-12-2026)

| # | Risk | Mitigation |
|---|---|---|
| R11 | Public support form abused (spam, huge uploads, malware files) | Scoped publishable key, CAPTCHA, rate limit, file type/size allow-list (3 files, 5 MB), store outside the web root, scan hook before staff download |
| R12 | A role matrix mistake exposes data (for example Write granted by accident) | Admin-only pages cannot be granted, audit of every change, "view as role" preview, generated endpoint × access-level tests |
| R13 | Admin locks everyone out | Last-Admin guard; Admin role immutable; platform console can re-invite an Admin |
| R14 | "Master table" interpreted differently from what you meant | Doc 09 section 0 states the interpretation; confirm before building |
| R15 | Master lists edited so that workflow breaks (a status renamed to mean something else) | Fixed workflow categories, system items locked, deactivate-not-delete |
| R16 | Flood of automated tickets (Market Access has 140 near-duplicates) | Fingerprint de-duplication with occurrence counter, separate system key with its own rate limit |

## 4. Open questions (default in brackets; tell me where to differ)

1. **Scope and vertical.** Is this a general CRM for service businesses and agencies, with healthcare-style vocabularies just seed data? *[Yes, general; vocabularies are tenant-configurable.]*
2. **Where do upcraft.tech inquiries go?** Only into this new platform, or also forwarded to Topia's Market Access? Your message said "send call into market-access". *[This new platform only; a webhook can forward later.]*
3. **Database.** PostgreSQL instead of MySQL, because Row-Level Security is the backbone of the tenancy design. *[PostgreSQL.]*
4. **Hosting.** Where will it run (your own VPS with Docker, AWS, other) and who owns backups? *[Docker on a cloud VM or managed Postgres; decide before phase 3.]*
5. **Selling model.** Per-seat subscription via Stripe, Razorpay, or manual invoicing at first? *[Manual first; billing in phase 4.]*

Added 14-12-2026 (your message left these unknown, so they are open):

6. **Deadline and reviewer.** Who reviews and approves each phase, and is there a date for the first live support page? **ANSWERED 14-12-2026: only the owner reviews; no deadline.**
7. **Which "master table"?** Doc 09 assumes "all reference lists and catalogues". **ANSWERED 14-12-2026: all 22 reference lists.**
8. **upcraft.tech source and deployment.** **PARTLY ANSWERED 14-12-2026: `Upcraft-tech` is the live site. How it is deployed is still unknown and is needed before the Support page can go live.** Nothing in either folder is touched until the owner approves the Support page work.
9. **Is the Bulk Mail page parked with Campaigns?** **ANSWERED 14-12-2026: no, Bulk Mail is in scope.** First release is a simple bulk send (pick contacts or a saved filter, choose a template, send in batches through the outbox, per-recipient status, unsubscribe link, daily send limit, no approval step). Not yet designed in docs 02-05; it is added in the Phase 0 plan as a design task. Gmail SMTP daily limits (risk R4) apply strongly here. Campaigns, Mail approvals, Planner and Reports stay parked.
10. **Starter roles.** **ANSWERED 14-12-2026: offer editable Manager and User starter roles.**

**Decisions, 14-12-2026:** ADR-0001 to ADR-0007 accepted as written, including PostgreSQL over MySQL and shared-schema tenancy.

Also assumed, unless you object: WhatsApp via a provider is optional and later (as decided for your storefront products); one repository with `backend/` and `frontend/` folders; project name `upcraft-crm-platform` is a placeholder.

## 5. Credentials handling

The website email sender (`upcraft.tech@gmail.com` with a Gmail app password) and the notification recipient (`smitsoni004@gmail.com`) are configuration, not code. Do **not** paste the app password into chat. At setup time it goes into either a local `.env` file that is git-ignored (development) or the encrypted `sender_account` record entered through the admin screen (staging/production). The Market Access QA login you shared is only for read-only reference and is not stored anywhere in these documents; consider changing that password since it was shared in plain text.

## 6. What this documentation does and does not establish

- **Based on observation:** everything in doc 01 sections 1.1–1.12 (UI behaviour of Market Access on 14-12-2026) and section 3 (agency-os source).
- **Inferences, not verified:** Market Access backend design, library choices, how a completed follow-up creates a communication log, and whether its inquiry records have a detail view.
- **Design proposals, not yet built or tested:** everything in docs 03–06 and 08–10. No code, database or running system exists yet.
- **Not live:** the Support page on upcraft.tech and the ticket module do not exist yet. Nothing was changed in the upcraft.tech projects, `upcraft-agency-os`, or Market Access. The four parked pages were only looked at before the instruction to skip them (their findings in doc 01 are kept for later); they were not touched.
- **Observed on 14-12-2026 for tickets and access:** ticket list, create form, category/priority lists, account menu with role and company switcher. Not verified: ticket detail page, any role-management screen, any master-data screen.
