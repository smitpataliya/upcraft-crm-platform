# ADR-0008: How the tenant is bound to the database transaction

- **Status:** Accepted by the owner, 14-12-2026 (after the Phase 0 spike: S1 library checks, virtual-thread test and S8 measurement all done). The "Not yet verified" items below stay open.
- **Date:** 14-12-2026
- **Deciders:** Owner (to confirm), Architect

## Context
ADR-0002 requires two isolation layers: Hibernate `@TenantId` and PostgreSQL Row-Level Security with the tenant set per transaction. It did not say how the tenant reaches the transaction. Connections are pooled, so a setting that lives on the connection can leak to the next tenant.

## Decision Drivers
- The setting must disappear on commit or rollback without extra code.
- Every `@Transactional` path must be covered, including ones that make no repository call.
- A missing tenant must never return another tenant's data.

## Options Considered
1. **Aspect around `@Transactional` services.** Rejected: easy to bypass (self-invocation, paths without the annotation) and ordering against the transaction advice is fragile.
2. **Connection-level setting on pool borrow, reset on return.** Rejected: the setting lives on the connection, which is the exact leak the design forbids.
3. **Custom `JpaTransactionManager` that runs `select set_config('app.tenant_id', :tenant, true)` right after the transaction begins (Selected).**

## Decision
Option 3. `TenantAwareJpaTransactionManager.doBegin` calls the parent, then runs `set_config(..., true)` (transaction-local) with the tenant held in `TenantContextHolder`. If the statement fails, the half-started transaction is rolled back and cleaned up. Background work gets its tenant as an explicit parameter through `TenantTaskRunner`, which restores the thread afterwards.

Policy convention for every tenant table (RLS enabled and forced):
`USING / WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)`.
`NULLIF` is needed because after a transaction-local setting ends, the setting reads as an empty string on that connection, not as NULL.

**Finding that changed the design:** the Hibernate tenant resolver cannot throw when no tenant is bound, because Spring Data JPA opens a session at startup to validate query methods. The resolver returns a **no-tenant sentinel** (the nil UUID) instead. It matches no tenant, so Hibernate queries return nothing, inserts violate the tenant foreign key, and no database setting is made, so Row-Level Security returns zero rows too.

API keys: the key table is hidden from the runtime role. A `SECURITY DEFINER` function `resolve_api_key_tenant(hash)` answers for one hash at a time; the tenant is then bound as usual.

## Consequences
- **Positive:** one hook, no per-service code; the setting cannot outlive the transaction; the runtime role cannot list API keys; the database blocks forgotten filters, native SQL and wrong-tenant writes.
- **Negative / trade-offs:** a request that reaches a repository with no tenant gets an empty result at the Hibernate layer, not an exception, so a bug that forgets to bind the tenant looks like "no data". Mitigation to decide: make the web filter reject an authenticated request that has no tenant, and give tasks that legitimately run without a tenant an explicit marker, so the transaction manager can refuse the rest.
- Every table with `tenant_id` needs the policy; a catalog test fails the build otherwise.
- Tests must connect as the non-owner role; the container's default user is a superuser and would make them pass for the wrong reason.

## Follow-up & Verification
- Spike result (14-12-2026): 29 tests, 0 failures, covering AC-1 to AC-10, UUIDv7 generation and virtual threads (the plain `ThreadLocal` holder works on virtual threads, including across a mid-transaction yield, and is not inherited by child threads). Library probe: 7 tests, 0 failures (Modulith, springdoc, JobRunr, ArchUnit on Boot 4.0.10). See the plan, section 13.
- S8 (14-12-2026, 1 million rows, 100 tenants): indexes stay in use under RLS and results match; no query-level slowdown was measurable. The tenant binding itself costs one extra database round trip per transaction: median 4.4 ms against 2.9 ms for an empty transaction in the Docker test setup (about 1.4 ms). In production this cost follows the network latency to the database. If it matters, options are to set the tenant in the same round trip as the first statement or to skip the binding for pure global-table work; neither is needed now.
- Not yet verified: JobRunr with PostgreSQL storage; nested or joined transactions with a different tenant; performance at several tenants at once or on production hardware.
- Re-run the same tests as the harness for every new endpoint in Phase 1.
