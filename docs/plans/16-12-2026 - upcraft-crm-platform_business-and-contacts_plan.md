# Upcraft CRM Platform - Business and Contacts Plan

## Task Level: T3 (first CRM module, sets the pattern for every later one; personal data of the buyer's customers; new tenant tables)
## Status: BACKEND + FRONTEND IMPLEMENTED AND VERIFIED LOCALLY, 17-12-2026 (backend: 199 tests, 0 failures on Docker 17-12-2026, 196 before `ModularityTest`; frontend committed in `9018d3f` plus completion fixes: `33` frontend test files / `197` tests, `typecheck`, `lint`, `api:check`, `build`, and changed-file `prettier --check` pass). The owner answered section 2 on 16-12-2026: all six recommended answers (C-D1 to C-D6) are confirmed. Security-reviewed backend 16-12-2026 (section 6b); ADR-0014 is Accepted (17-12-2026); `npm run smoke`, `C-D1` workspace wording confirmation, and the completion-fix commit remain.

Deviations from the text below (all found while building):
- `PATCH` carries every editable field plus `version` (an empty optional field is cleared), the same convention as the role update, not a partial update. Reason: JSON cannot tell "leave" from "clear" without extra machinery.
- Request bodies with fields the DTO has no place for (`tenantId`, `id`, `businessId` on an edit, `version` on create) are **ignored, not refused**: the application's JSON handling ignores unknown fields everywhere. BC-9 and BC-10 are therefore proven as "never bound" (a tenant id in the body cannot change the tenant, a business id in an edit cannot move the contact), not as a 400. Rejecting unknown fields everywhere is a separate, global decision (recommended, small; it changes every existing endpoint).
- No `pg_trgm` index (C-D6 fallback): the migration role's right to create the extension is not verified. Search is `ILIKE` on btree-indexed lower-case columns.
- Audit names are `CRM_BUSINESS_*` and entity type `CRM_BUSINESS`, because `BUSINESS_PROVISIONED` and `TENANT` already mean the buyer's company (C-D1).
- `GET /businesses/{id}/summary` returns `contactCount` only; the contact module answers it through a small interface (`BusinessDependents`) so the business module does not depend on the contact module.

## 1. Confirmed Understanding
- Business goal: a signed-in member of a business (tenant) can keep a list of the organizations they sell to (CRM "Business") and the people at them (Contact), search and filter both, and see the people of one organization on its page. This is the base that Inquiry, Lead, Deal and Ticket attach to (doc 02 B1 to B3, doc 04 section 3.2, doc 05 catalogue).
- Why Business is in this plan: a contact belongs to exactly one business (`contact.business_id`, doc 02 B3). Contacts cannot be built alone. The handoff said "Contacts, then Inquiry"; the real order is Business and Contacts together, then Inquiry.
- In scope:
  - Backend: tables `business` and `contact` with Row-Level Security, endpoints from doc 05 (`/businesses`, `/contacts`, `/businesses/{id}/contacts`, `/businesses/{id}/summary`), page-level access on the existing `BUSINESSES` and `CONTACTS` pages, optimistic locking, soft delete, audit entries, input limits.
  - Frontend: Businesses list, Business detail (overview and a Contacts tab), Contacts list, create and edit dialogs or forms, deactivate and delete, access-aware menu entries, English strings.
- Out of scope (non-goals, each has a later home):
  - Business type and other master lists (the master step), the owner/responsible user (needs a member lookup that non-admins may use), `preferred_channel` (messaging step), custom fields (doc 02 B6), duplicate detection and merge (B4), CSV/Excel import and export (B5).
  - Counts of leads and deals, and the "Create lead" / "Create deal" actions on the business card (they arrive with those modules; the summary returns the contact count only for now).
  - The engagement panel and history timeline on a business or contact (engagement step), adding a contact from inside a lead or deal, the public API upsert of contacts (`POST /public/v1/contacts`).
  - Honouring `email_unsubscribed` when sending (Bulk Mail step); here it is only stored and editable.
  - Card view of the list (table first), erase/export of one contact's data (privacy step).

## 2. Owner decisions needed (recommended answer first)
| ID | Question | Recommendation | Why it matters |
|---|---|---|---|
| C-D1 | The word "business" now means two things: the buyer's company (tenant, used by sign-in, "Choose business", the provisioning command) and the CRM organization (doc 04 table `business`, page `BUSINESSES`, already in the access matrix) | Keep "Business" for the CRM records, as in the approved docs. In new code call the buyer's company "tenant". Rename the sign-in wording "Choose business" to "Choose workspace" in a small separate change | Two meanings in one UI will confuse buyers and support; renaming later costs more once Businesses pages exist |
| C-D2 | Master lists (business type, contact traits) are not built | Skip business type for now (add the `type_id` column with the master step; adding a nullable column later is cheap). Contact traits: the eight fixed traits from Market Access as a code list, stored as `text[]`, checked in the service and by a database check | Building the 22-master engine first would delay the first visible CRM page by a full step; a free-text type would need a data migration later |
| C-D3 | What does delete mean for a business that has contacts? | Two actions: **Deactivate** (`is_active=false`, always allowed, hides it from pickers, keeps everything) and **Delete** (soft delete, refused with `BUSINESS_HAS_CONTACTS` while it has contacts; later also while it has leads or deals) | Prevents orphaned people and silent loss of history |
| C-D4 | Duplicates | No unique constraint on name or email in this step; contact email is stored lower-case and indexed. Duplicate warnings and merge come with B4 | A hard unique rule would block real cases (two branches with the same name, a shared info@ address) and makes the later public-API upsert rule harder to choose |
| C-D5 | May a contact be moved to another business? | No in release 1: `businessId` cannot be changed after creation | Keeps the timeline and ownership simple; a person who changed employer is a new contact |
| C-D6 | Search | `q` matches name, email and phone with `ILIKE`; add `pg_trgm` GIN indexes if the migration role may create the extension, otherwise plain indexes and a note | Doc 04 section 5 starts with `pg_trgm` |

If you answer "all as recommended", I build exactly what is below.

## 3. Assumptions and constraints
| Item | Class | Detail |
|---|---|---|
| `BUSINESSES` and `CONTACTS` are already rows of `PageCode` and of the `page` table, and are not admin-only | CONFIRMED (`PageCode`, V5) | No page migration needed; endpoints use `@RequiresAccess(page = ..., level = READ/WRITE)` |
| Every tenant table has `tenant_id`, `@TenantId`, `ENABLE` and `FORCE` Row-Level Security, and the runtime role owns nothing | CONFIRMED (ADR-0002, ADR-0008, doc 04 section 4) | New migration `V7` follows the pattern of V5 |
| Entities extend `AuditableEntity` (UUIDv7, eight audit columns, `version`, soft delete through `status = 9`) | CONFIRMED | Both new entities use it |
| Lists return `PageResponseDTO`, errors are problem+json with an `ErrorCode`, DTOs only | CONFIRMED (ADR-0010) | New codes listed in section 5 |
| The runtime role gets SELECT, INSERT, UPDATE and no DELETE on the new tables | ASSUMPTION (matches V5: nothing is hard-deleted) | Erasure on request needs a separate, audited path later |
| Composite foreign key `(tenant_id, business_id)` from contact to business | ASSUMPTION (defence in depth, not in doc 04) | A bug cannot attach a contact to another tenant's business even if a query forgets the tenant |
| The eight traits are fixed and not tenant-editable in release 1 | ASSUMPTION (doc 09 row 15 says "those eight"; its last column's meaning is not stated) | If tenants must edit them, the check constraint becomes a master list |
| Working hours are two plain times (start and end, both or neither, start before end), without a time zone | ASSUMPTION | Overnight shifts and zones are a known limit; a `timezone` column can be added later |
| `website` and `linkedin_url` accept only `http://` or `https://` addresses and are shown as links only for those | ASSUMPTION (frontend-data-security: a `javascript:` link must never render) | Checked in the backend and again in the UI |
| Phone is stored as typed (trimmed, max 40 characters); no E.164 normalisation yet | ASSUMPTION | Normalisation is needed with the WhatsApp/SMS channels; not now |
| `pg_trgm` can be created by `app_migrator` (trusted extension in PostgreSQL 13 and later) | NOT VERIFIED | Checked when the migration first runs; fallback in C-D6 |
| Limits: 5,000 businesses and 20,000 contacts per tenant, 200 contacts per business shown unpaged on the business page | ASSUMPTION (settings, changeable) | Stops runaway import-like abuse before the import step exists |

## 4. Pre-mortem and risks
- Weakest link: contacts are personal data of people who are not our users. A leak through logs, audit values, error messages or another tenant would be the worst failure. Mitigation: audit rows hold ids and changed field names only, never values; no email or phone in logs or problem details; a test scans captured logs and audit rows; RLS plus the composite foreign key plus a tenant-isolation test for every endpoint.
- Failure 1: a read-only member changes data, or a member with no Contacts access reads contacts through the business page. Mitigation: each endpoint names its page and level; `GET /businesses/{id}/contacts` requires `CONTACTS` read, not only `BUSINESSES` read; access tests for all four combinations.
- Failure 2: two people edit the same record and one silently overwrites the other. Mitigation: `version` in the body, 409 `*_VERSION_CONFLICT`, tested.
- Failure 3: an unsafe link (`javascript:`) saved in website or LinkedIn runs when clicked. Mitigation: scheme allow-list in the DTO validation and in the UI renderer, tested on both sides.
- Failure 4: the "business" naming collision leaks into code and a developer queries the wrong table. Mitigation: package `com.upcraft.crm.business` for the CRM organization, "tenant" for the buyer's company in new code, glossary line in the module doc.
- Failure 5: search is slow at 5,000 or more rows. Mitigation: indexes starting with `tenant_id`, keyset or offset paging with a hard size cap of 100, a measured check in the build.
- Failure 6: the frontend list shows data of the previous tenant after a tenant switch. Mitigation: query keys include the tenant id (the shell already does this for users and roles; reuse the same helper), tested.
- Hidden requirement noted, not in this step: contacts will later need an erase-on-request path (doc 02 privacy), which conflicts with "never hard delete"; the answer is a dedicated audited erase job, not a DELETE grant.

## 5. Design
### 5.1 Data (migration `V7__business_and_contact.sql`, run by the owner role)
- `business`: `tenant_id`, `name` (required, max 200), `website`, `email`, `phone_primary`, `phone_secondary`, `address_line`, `city`, `state`, `country`, `industry`, `services` (text, max 500), `code`, `external_ref`, `is_active` (default true), plus the standard audit columns and `version`. Unique `(tenant_id, id)` so contacts can reference it. Indexes: `(tenant_id, lower(name))`, `(tenant_id, is_active, created_at DESC)`, optional trigram on name.
- `contact`: `tenant_id`, `business_id` (required), `full_name` (required, max 200), `title` (the role, required, max 120), `email` (stored lower-case), `phone`, `linkedin_url`, `responsibility` (required in Market Access; here required, max 500), `remarks` (max 2,000), `working_hours_start`, `working_hours_end` (`time`), `is_active`, `email_unsubscribed` (default false), `traits text[]` (checked against the eight values). Composite foreign key `(tenant_id, business_id)` to `business (tenant_id, id)`. Indexes: `(tenant_id, business_id)`, `(tenant_id, lower(email))`, `(tenant_id, lower(full_name))`.
- Row-Level Security on both: `ENABLE`, `FORCE`, policy `tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid` for USING and WITH CHECK. Grants to `app_runtime`: SELECT, INSERT, UPDATE.

### 5.2 API (`/api/v1`, DTOs only)
| Endpoint | Page and level | Notes |
|---|---|---|
| `GET /businesses` | BUSINESSES read | `q`, `isActive`, `page`, `size` (max 100), `sortBy` from an allow-list (`name`, `createdAt`, `city`), `sortDirection` |
| `POST /businesses` | BUSINESSES write | 201 with the new DTO |
| `GET /businesses/{id}` | BUSINESSES read | 404 for another tenant's id (same as not found) |
| `PATCH /businesses/{id}` | BUSINESSES write | partial update, `version` required, 409 on stale |
| `POST /businesses/{id}/deactivate`, `/activate` | BUSINESSES write | idempotent |
| `DELETE /businesses/{id}` | BUSINESSES write | 204; 409 `BUSINESS_HAS_CONTACTS` |
| `GET /businesses/{id}/summary` | BUSINESSES read | `{ contactCount }` for now |
| `GET /contacts` | CONTACTS read | `q`, `businessId`, `isActive`, `emailUnsubscribed`, paging as above |
| `POST /contacts` | CONTACTS write | business must exist in the tenant and be active, else 404 / 409 `BUSINESS_INACTIVE` |
| `GET /contacts/{id}`, `PATCH /contacts/{id}`, `DELETE /contacts/{id}` | CONTACTS read / write / write | `businessId` not changeable (C-D5) |
| `GET /businesses/{id}/contacts` | CONTACTS read | the business page's tab |

New error codes: `BUSINESS_VERSION_CONFLICT`, `CONTACT_VERSION_CONFLICT`, `BUSINESS_HAS_CONTACTS`, `BUSINESS_INACTIVE`, `BUSINESS_LIMIT_REACHED`, `CONTACT_LIMIT_REACHED` (all 409). Unknown fields in a request body are rejected; text fields are trimmed and control characters refused.

### 5.3 Backend layout
Top-level packages `com.upcraft.crm.business` and `com.upcraft.crm.contact` with `controller`, `service` (+ `impl`), `repository`, `entity`, `dto`, `mapper` (MapStruct), `enums`, as in `iam`. `contact` reaches `business` only through a small public lookup interface (Spring Modulith boundary, checked by the existing module test). New `AuditAction` and `AuditEntityType` values: created, updated, deactivated, activated, deleted for each; the audit `changes` column lists field names only.

### 5.4 Frontend (`frontend/`, only after the backend contract is approved)
`features/businesses` and `features/contacts` with `*-api.ts`, `use*.ts` hooks (query keys include the tenant), pages, form dialogs with React Hook Form and Zod (same limits as the backend, same URL scheme rule), `DataTable`, `FormField`, `ConfirmDialog`, `PageHeader` from the kit. Routes `/businesses`, `/businesses/:id` (Overview and Contacts tabs), `/contacts`. Menu entries appear through the existing access registry; Write controls are hidden without Write and the server still enforces it. All strings in `en.json`. API types regenerate from the committed OpenAPI snapshot (`npm run api:gen`); CI (the new frontend workflow) runs the six gates.

## 6. Acceptance criteria
| ID | Criterion (Given / When / Then) | Basis | Planned test |
|---|---|---|---|
| BC-1 | Given a member with BUSINESSES write, when creating a valid business, then 201, the DTO has no internal fields, the row carries the tenant, `BUSINESS_CREATED` is audited with ids and field names only | Confirmed | `BusinessEndpointsTest.create_...` |
| BC-2 | Given tenant A's business id, when tenant B reads, patches, deactivates, deletes or lists it, then 404 and the list never contains it | Confirmed (convention: tenant-isolation test per endpoint) | `BusinessTenantIsolationTest` (one case per endpoint) |
| BC-3 | Given the same for contacts, including `GET /businesses/{id}/contacts` and creating a contact with tenant A's business id from tenant B | Confirmed | `ContactTenantIsolationTest` |
| BC-4 | Given Row-Level Security, when a query runs with no tenant set, then zero rows; when a SQL insert names another tenant's business, then the composite foreign key refuses | Confirmed (ADR-0002) | `BusinessContactRlsTest` |
| BC-5 | Given a role with no access, read only, or write on each page, when calling each endpoint, then 403 / 200 / 200 as the matrix says, and `GET /businesses/{id}/contacts` needs CONTACTS read | Confirmed | `BusinessContactAccessTest` |
| BC-6 | Given two edits from the same version, when the second is sent, then 409 `*_VERSION_CONFLICT` and the first edit stands | Confirmed | `...VersionConflictTest` |
| BC-7 | Given a business with a contact, when deleting it, then 409 `BUSINESS_HAS_CONTACTS`; after the contact is deleted, 204 and the row is soft-deleted (`status = 9`, `deleted_at`, `deleted_by`) and absent from lists | Confirmed (C-D3) | `BusinessDeleteTest` |
| BC-8 | Given an inactive business, when creating a contact under it, then 409 `BUSINESS_INACTIVE`; existing contacts stay readable | Confirmed (C-D3) | `ContactCreateTest` |
| BC-9 | Given invalid input (empty name, over-long text, bad email, `javascript:` or `ftp:` website or LinkedIn, unknown trait, only one working hour, end before start, unknown JSON field), then 400 `VALIDATION_FAILED` with field errors and nothing saved | Confirmed | `BusinessValidationTest`, `ContactValidationTest` |
| BC-10 | Given `businessId` in a contact PATCH that differs from the stored one, then 400 and the contact is unchanged | Confirmed (C-D5) | `ContactUpdateTest` |
| BC-11 | Given a list request, then paging, the allow-listed sort fields, the size cap of 100, `q` and each filter work; an unknown sort field is 400 | Confirmed (doc 05) | `BusinessListTest`, `ContactListTest` |
| BC-12 | Given contact email in mixed case, then it is stored lower-case and found by `q` in any case | Confirmed | `ContactListTest.search_...` |
| BC-13 | Given a create, update and delete of contacts, then captured logs and every audit row contain no email, phone or name | Confirmed (section 4) | `ContactPrivacyTest` |
| BC-14 | Given the limits, when the 5,001st business or 20,001st contact is created, then 409 `*_LIMIT_REACHED` | Assumption | `BusinessContactLimitsTest` |
| BC-15 | Given the new endpoints, then the OpenAPI snapshot in `frontend/openapi/openapi.json` is regenerated by `OpenApiDocumentTest` and the generated types match | Confirmed | existing `OpenApiDocumentTest`, `npm run api:check` |
| BC-16 | Given a member with Write on Contacts, when opening a business, then the Contacts tab lists its contacts and Add / Edit / Delete work; without Write those controls are absent | Confirmed | frontend component tests |
| BC-17 | Given a stored `javascript:` link (inserted through SQL), then the UI renders it as plain text, not a link | Confirmed (section 4) | frontend unit test |
| BC-18 | Given a switch of tenant, then no row of the previous tenant is shown, even briefly from cache | Confirmed | frontend test with two tenants |
| BC-19 | Given every screen, then keyboard use, visible focus, labelled fields and announced errors work, as in the shell | Confirmed (react-quality) | component tests; manual screen-reader check stays with the owner |
| BC-20 | Given the six frontend gates and the backend suite, then all pass | Confirmed | CI workflow for the frontend; `mvn test` with Docker on the owner's machine |

## 6a. Backend results (16-12-2026)
| ID | Result | Test |
|---|---|---|
| BC-1 | Pass | `BusinessEndpointsTest.create_whenInputIsValid_...` |
| BC-2 | Pass | `BusinessContactIsolationTest` (every business endpoint, 404 for another workspace) |
| BC-3 | Pass | `BusinessContactIsolationTest` (every contact endpoint, create under another workspace's business) |
| BC-4 | Pass | `BusinessContactRlsTest` (no tenant: zero rows; composite foreign key; no DELETE grant); the existing `RlsCatalogGuardTest` also covers both tables |
| BC-5 | Pass | `BusinessContactAccessTest` (none / read / write on each page; contacts of a business need CONTACTS; no token is 401) |
| BC-6 | Pass | `BusinessEndpointsTest.update_...`, `ContactEndpointsTest.update_...` |
| BC-7 | Pass | `BusinessEndpointsTest.delete_...` |
| BC-8 | Pass | `ContactEndpointsTest.create_whenBusinessIsInactiveOrUnknown_...` |
| BC-9 | Pass, with the deviation above | both `create_whenInputIsInvalid_...` tests, plus the extra-fields tests |
| BC-10 | Pass, with the deviation above | `ContactEndpointsTest.update_whenBusinessIdSentOrVersionOld_...` |
| BC-11 | Pass | list tests for both modules (paging, search with `%` escaped, filters, allow-listed sort, size cap) |
| BC-12 | Pass | `ContactEndpointsTest.create_whenInputIsValid_...` (email lower-case, traits ordered, no repeats) |
| BC-13 | Pass | `ContactPrivacyTest` (logs and audit rows hold no name, email, phone, address or remarks) |
| BC-14 | Pass | `BusinessContactLimitsTest` |
| BC-15 | Pass | `OpenApiDocumentTest` lists the 14 new operations; snapshot copied to `frontend/openapi/openapi.json`, types regenerated, `npm run api:check` passes |
| BC-16 | Pass | `businesses-page.test.tsx` (`gates Contacts tab Add, Edit, and Delete buttons on CONTACTS write permission (BC-16)`): Add/Edit/Delete work with Write and are absent without Write |
| BC-17 | Pass | `businesses-page.test.tsx` (`renders unsafe stored website schemes...`) and `contacts-page.test.tsx` (`renders unsafe LinkedIn URL...`): `toSafeHttpUrl` renders `javascript:` URLs as plain text, not `<a>` |
| BC-18 | Pass | `businesses-page.test.tsx` and `contacts-page.test.tsx` tenant-switch tests: switching tenant clears previous-tenant rows from screen under tenant-scoped query keys |
| BC-19 | Pass | `businesses-page.test.tsx` and `contacts-page.test.tsx` `axe-core` checks pass (`color-contrast` disabled in JSDOM), keyboard/label/alert checks pass; manual screen-reader check stays with the owner |
| BC-20 | Partly | Frontend `typecheck`, `lint`, `api:check`, `test` (`33` files, `197` tests), `build`, and `prettier --check` on changed `src/` files (`--end-of-line auto` on `e2e/smoke.spec.ts`) pass; repo-wide `format:check` warns only on untouched CRLF-checked-out files; `mvn test` with Docker and browser/smoke pass remain with the owner |

## 6b. Security review of the backend (16-12-2026, read-only review, then fixes)
No cross-tenant or access finding. Five findings, all fixed in code or documented; the sixth item is a decision for the owner.
| Finding | Severity | Resolution |
|---|---|---|
| Contact values could reach the logs through the database's error text (`Failing row contains (...)`) | Medium | `GlobalExceptionHandler` logs a database failure by class and SQLState only; `logging.level.org.hibernate.orm.jdbc.error=OFF`; test `GlobalExceptionHandlerDatabaseErrorTest` |
| A business could be deleted while a contact was added to it | Low | Shared row lock when adding a contact, exclusive row lock when deleting; test `BusinessContactConcurrencyTest` |
| The per-workspace limits could be overshot by parallel creates | Low | Per-workspace advisory lock at the limit check (`TenantAdvisoryLockRepository`); test `BusinessContactLimitsTest.create_whenManyRequestsRunTogether_...` |
| `https://user:secret@host` accepted as a web address | Low | `@HttpUrl` refuses user info; cases added to both validation tests |
| Search text in the URL query string | Low | Not changed in code (moving search to POST would change the API); the proxy rule is written in the module doc. Revisit with the frontend |
| Business name shown to a role with Contacts but not Businesses read, and the contact count the other way | Info, owner decision | Left as is; noted in the module doc |
Also noted: `emailUnsubscribed` is not enforced until the bulk-mail step; the frontend workflow's actions are pinned by tag, not by commit.

## 7. Build order (each step ends green before the next)
1. Owner answers section 2.
2. DONE. Backend Business: migration, entity, endpoints, tests BC-1, 2, 4 to 7, 9, 11, 14. Review and commit.
3. DONE. Backend Contact: migration part, endpoints, tests BC-3, 5, 8, 9 to 13, 14. Review and commit. Regenerate the OpenAPI snapshot.
4. DONE. Frontend: types, API layer, Businesses pages, Contacts pages, business Contacts tab, and tests BC-16 to 19.
5. Security and code review, module doc `docs/modules/business-and-contacts.md`, ADR-0014 (Proposed, then Accepted by the owner), handoff, completed-task log, AGENTS.md status line.
6. Next module: Inquiry (needs the master engine decision for query types, and the outbox for the notification email).

## 8. Verification plan
- Backend: `mvn test` (Docker). Without Docker in a cloud session I run the suite against a local PostgreSQL with the base test class temporarily repointed, say so in the handoff, and ask the owner to run it once with Docker.
- Frontend: the six gates (`typecheck`, `lint`, `format:check`, `api:check`, `test`, `build`), also run by CI.
- Not tested here, and said so in the handoff: real SMTP, a screen reader, Firefox and Safari, a multi-instance run.
