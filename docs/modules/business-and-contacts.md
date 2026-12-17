# Business and Contacts

Status: backend and frontend built and verified locally 17-12-2026 (`9018d3f` pushed plus frontend completion fixes; Docker `mvn test` run 17-12-2026: 199 tests, 0 failures; `npm run smoke` and the `C-D1` workspace rename remain). Plans: `docs/plans/16-12-2026 - upcraft-crm-platform_business-and-contacts_plan.md`, `docs/plans/16-12-2026 - upcraft-crm-platform_business-and-contacts-frontend-completion_plan.md`. Decision: `docs/decisions/ADR-0014-business-and-contact.md` (Accepted 17-12-2026).

**Glossary.** *Tenant* or *workspace* is the buyer's own company (the sign-in "business"). *Business* here is a CRM organization the workspace sells to. A *contact* is a person at one business.

## Code map (`backend/src/main/java/com/upcraft/crm/`)
| Package | Content |
|---|---|
| `business/controller`, `service`, `service/impl`, `repository`, `entity`, `dto`, `mapper`, `config` | Business endpoints and logic. `BusinessReferenceService` is what other modules may ask; `BusinessDependents` is what the business module asks them. |
| `contact/...` | Contact endpoints and logic; `ContactBusinessDependents` answers the business module's counts; `ContactTrait` is the fixed list of eight. |
| `common/validation` | `@PlainText` (no control characters), `@HttpUrl` (http and https only). |
| `common/util` | `ListQuerySupport` (page size cap, sort allow-list, `like` escaping), `TextCleaner`. |
| `common/dto/PageResponseDTO` | The list envelope (ADR-0010). |
| `db/migration/V7__business_and_contact.sql` | Both tables, Row-Level Security, composite foreign key, checks, grants. |

## Endpoints (`/api/v1`)
Page rights: Businesses endpoints need `BUSINESSES`, Contacts endpoints (including a business's contact list) need `CONTACTS`; Read for GET, Write for everything else.

| Method and path | Notes |
|---|---|
| `GET /businesses` | `q` (name, city, email, code), `active`, `page`, `size` (1 to 100), `sortBy` (name, city, createdAt), `sortDirection` |
| `POST /businesses`, `GET/PATCH/DELETE /businesses/{id}` | `PATCH` takes all editable fields plus `version`; `DELETE` is refused while the business has contacts |
| `POST /businesses/{id}/deactivate`, `/activate` | idempotent |
| `GET /businesses/{id}/summary` | `{ contactCount }` |
| `GET /businesses/{id}/contacts` | up to 200 contacts in name order |
| `GET /contacts` | `q` (name, email, phone), `businessId`, `active`, `emailUnsubscribed`, paging, `sortBy` (fullName, title, createdAt) |
| `POST /contacts`, `GET/PATCH/DELETE /contacts/{id}` | `businessId` is required on create and cannot be changed |

Errors: `VALIDATION_FAILED` (400), `RESOURCE_NOT_FOUND` (404, also for another workspace's id), `BUSINESS_VERSION_CONFLICT`, `CONTACT_VERSION_CONFLICT`, `BUSINESS_HAS_CONTACTS`, `BUSINESS_INACTIVE`, `BUSINESS_LIMIT_REACHED`, `CONTACT_LIMIT_REACHED` (409).

## Settings
`crm.business.max-businesses-per-tenant` (default 5000), `crm.contact.max-contacts-per-tenant` (default 20000).

## Known limits
- Unknown fields in a request body are ignored (global application behaviour), never bound.
- Working hours are plain times without a time zone; phone numbers are stored as typed.
- No business type, owner, custom fields, duplicate detection, import or export yet.
- Search uses `ILIKE`; add a trigram index when measurements ask for it.
- The search text `q` travels in the URL query string, so it can hold a name, email or phone. Responses are `no-store` and this application writes no access log, but the proxy or load balancer in front must not log query strings of `/api/v1/contacts` and `/api/v1/businesses`.
- Database errors are logged by exception class and SQLState only (the database's text holds the row's values, which are personal data); Hibernate's own SQL error log is off. The detail is in the database's own log, found by trace id.
- Adding a contact holds a shared lock on its business, and deleting a business holds an exclusive one; creates take a per-workspace advisory lock at the limit check. Both last until the transaction ends.
- Contact answers carry the business name, and the business summary carries the contact count, so a role with only one of the two pages sees that much of the other.
- `emailUnsubscribed` is stored and editable but nothing enforces it yet; the bulk-mail step must.
- Backend tests: the first runs (16-12-2026) used a local PostgreSQL; the full suite then ran on Docker (Testcontainers, `postgres:16-alpine`) on 17-12-2026 with 199 tests and 0 failures. The module boundary of business and contact is checked by `ModularityTest` (ADR-0015).

## Frontend (`frontend/src/`)

| Path | Content |
|---|---|
| `features/businesses/` | `businesses-api.ts` (Zod schemas + API calls), `business-form-schema.ts` (OpenAPI-aligned form limits), `useBusinesses.ts` (tenant-scoped queries & mutations, invalidating contact list scopes on update), `BusinessesPage.tsx` (`/businesses`), `BusinessDetailPage.tsx` (`/businesses/$businessId`, Overview + Contacts tabs with WAI-ARIA keyboard nav and cap notice), `BusinessFormDialog.tsx`, `BusinessPicker.tsx` (debounced search picker, 50 matches per page), `__tests__/businesses-page.test.tsx`. |
| `features/contacts/` | `contact-traits.ts` (`CONTACT_TRAITS` single source of truth), `contact-form-schema.ts` (OpenAPI-aligned form limits), `contacts-api.ts` (Zod schemas with tolerant trait string parse + API calls), `useContacts.ts`, `ContactsPage.tsx` (`/contacts`), `ContactFormDialog.tsx` (`BusinessPicker` on create, locked business on edit per `C-D5`, working-hours pair/order check, 8 traits + raw unknown-trait badges), `__tests__/contacts-page.test.tsx`. |
| `lib/safe-url.ts` | `toSafeHttpUrl` restricts external links (`website`, `linkedinUrl`) to credential-free `http://` / `https://`; unsafe values render as plain text. |
| `app/RouteGuards.tsx`, `app/router.tsx`, `lib/permissions.ts` | Registers `BUSINESSES` and `CONTACTS` in `BUILT_FEATURE_REGISTRY` and gates routes with `<RequireAccess>`. |
| `e2e/smoke.spec.ts` | Owner-run Playwright smoke scenario (`Business and Contacts` serial suite) covering create business, add/edit/delete contact, deactivate/activate, delete business, and no browser token storage. |

- Business picker on `/contacts` and Contact create uses `BusinessPicker.tsx`: debounced server search (`q`) capped at `50` matches per query (`size=50`), active-only when creating a contact, and requires `BUSINESSES` read access (`New contact` on `/contacts` is hidden without `BUSINESSES` read).
- The Business detail `Contacts` tab shows at most 200 contacts from `GET /businesses/{id}/contacts`; when `summary.contactCount` exceeds the loaded list, an inline status notice shows `Showing {{shown}} of {{total}} contacts.` while the tab label keeps the full total.
- Unknown server contact traits are accepted at runtime in `contacts-api.ts` and displayed as raw-text badges in `ContactFormDialog.tsx` without failing page load; only the 8 known `CONTACT_TRAITS` can be toggled/submitted.
- Run frontend checks in `frontend/`: `npm run typecheck`, `npm run lint`, `npm run api:check`, `npm test` (`33` files, `197` tests), `npm run build`, and `prettier --check` on changed files (leaving untouched CRLF files unformatted).
