# ADR-0012: Page-level access matrix and its enforcement

- **Status:** Accepted (16-12-2026). The owner decided D1 to D4 as recommended and approved the plan with "Approve, build it".
- **Date:** 16-12-2026
- **Deciders:** Owner, Architect

## Context
Doc 10 requires per-business roles with Read / Write per page. Provisioning (ADR-0011) already created the `role` table, the system ADMIN role and `tenant_membership.role_id`. Nothing yet decides what a member may do: every signed-in member can call every endpoint.

## Decision Drivers
Tenant isolation must stay independent of roles. The server is the only authority. A forgotten annotation must not open an endpoint. A changed matrix must take effect quickly. No new library without approval.

## Options Considered
1. **String expressions in `@PreAuthorize`:** rejected, page names are not checked by the compiler.
2. **Own typed annotation with Spring Security method security (selected):** one component, typed page codes, works beyond HTTP.
3. **MVC interceptor reading an annotation:** rejected, HTTP only and a second mechanism later.

Matrix storage: rows per (role, page) with the system ADMIN role implicit (no rows) so future pages need no data change for Admin. Rejected: a JSON matrix column (no foreign keys, no database-level rule that write implies read or that admin-only pages stay admin-only).

## Decision
- Pages live in code (`PageCode`) and in the `page` table (foreign-key target); a test keeps them equal.
- The check runs on controller methods, fails closed through a start-up check, and answers 403 `ACCESS_DENIED`.
- As built, the check is `@RequiresAccess(page, level)`, a meta-annotation of `@PreAuthorize("@accessGuard.isAllowed('{page}', '{level}')")` using Spring Security annotation templates; no new library.
- A member's rights are cached per (business, user) for 15 seconds by default (D2, setting `crm.security.access-cache-ttl`, `0s` turns it off); every matrix write bumps `access_version` in the same transaction and this server forgets the whole business's cache after the commit. Another server instance sees the change after at most the lifetime.
- The system ADMIN role has no matrix rows and passes every check, including pages added later.
- Admin-only pages (Roles and access, Users, API keys) cannot be granted to non-system roles, in the service and by a database trigger (decision D3). Only the ADMIN role can call the role endpoints.
- Role writes are soft deletes and column-limited updates; the runtime role keeps no DELETE. A role held by any membership, even a disabled one, cannot be deleted.
- Concurrent edits: role edit and matrix save carry the role `version`; a mismatch is 409 `ROLE_VERSION_CONFLICT`.
- Audit (D4): append-only `audit_log`; the runtime role has INSERT and SELECT only. **Deviation from the workspace rule of eight audit columns on every table:** the log has no `updated_*`, `deleted_*`, `status` or `version` columns because a row never changes. Changes are JSON with ids, names and NONE / READ / WRITE levels; never passwords, tokens or email addresses.
- Fail closed: the application does not start if any of its web endpoints lacks `@RequiresAccess`, `@AnyAuthenticated` or `@PublicEndpoint`.

## Consequences
- **Positive:** typed, fail-closed, database-enforced invariants, Admin needs no upkeep.
- **Negative:** pages exist in two places; controllers are proxied; a matrix change is not instant across instances (bounded by D2); matrix cells for unbuilt pages do nothing until the page is built; method security runs after the body is validated, so an unauthorized caller with an invalid body may see 400 instead of 403 (no data exposed).

## Follow-up and verification
Tests A-1 to A-17 in the plan (115 tests pass); the endpoint-by-level table test grows with every new controller. Revisit when API keys with scopes and own-records-only access are designed.
