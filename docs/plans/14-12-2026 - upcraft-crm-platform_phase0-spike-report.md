# Phase 0 spike report (14-12-2026)

Spike items S0 to S9 from the Phase 0 plan. Code: `spike/` (isolation) and `spike-libraries/` (library probe). Both are throwaway and are not the production backend.

## Gate result (plan section 7.1): PASS, confirmed by the owner 14-12-2026
Spring Boot 4.0.10 passes every spike item. No fallback to Spring Boot 3.5 and no change to the `@TenantId` plus Row-Level Security design is needed. ADR-0002 stands. ADR-0008 (tenant binding) is Accepted by the owner, 14-12-2026.

## What was tested and the result
| Item | Result | Evidence |
|---|---|---|
| S0 environment | Java 21.0.10, Docker Desktop 4.92.0, Node 24.11.0, Maven 3.9.12 | read-only checks |
| S1 libraries | Passed: Boot 4.0.10, Hibernate 7.2.25, Spring Data JPA 4.0.9, Testcontainers 2.0.5, Flyway, Spring Modulith 2.2.0, springdoc 3.3.0, JobRunr 9.1.0, ArchUnit 1.5.1 | 29 isolation tests plus 7 probe tests (the probe's JobRunr check used in-memory storage) |
| S2 roles | Passed: Flyway as owner role, app as non-owner role without superuser or BYPASSRLS | AC-1 tests |
| S3, S4 tenant binding and isolation | Passed: custom transaction manager with transaction-local `set_config`; repository, native SQL, JDBC, fail-closed, wrong-tenant write, pooled connection reuse and rollback cases | AC-2 to AC-7 tests |
| S5 async and virtual threads | Passed: 200 interleaved virtual-thread tasks with a mid-transaction yield; child threads do not inherit the tenant | AC-8 tests |
| S6 UUIDv7 | Passed: Hibernate `UuidGenerator.Style.VERSION_7` gives version 7, current time, non-decreasing | UuidVersionSevenTest |
| S7 API key lookup | Passed: key table hidden from the runtime role, resolved only through a SECURITY DEFINER function | AC-10 tests |
| S8 RLS speed | Indexes used under RLS, results identical, no measurable query-level slowdown; tenant binding costs about 1.4 ms per transaction in the test setup | `spike/target/rls-overhead-report.txt` |
| S9 catalog guard | Passed, including a negative control that creates an unprotected table and checks the guard catches it | AC-9 tests |

## Findings that changed or add to the design
1. **Resolver cannot throw when no tenant is bound.** Spring Data JPA opens a Hibernate session at startup. The resolver returns a no-tenant sentinel (nil UUID) that matches nothing. Trade-off and proposed mitigation (reject authenticated requests with no tenant at the web filter) are in ADR-0008.
2. **JobRunr needs an explicit `StorageProvider` bean** and runs jobs on virtual threads.
3. **After a transaction-local setting ends, the setting reads as an empty string**, so every policy uses `NULLIF(current_setting('app.tenant_id', true), '')::uuid`.
4. **Testcontainers' default database user is a superuser.** Tests must connect as the non-owner role; the role-privilege test guards this.
5. **Two weak tests found by review and fixed:** an async assertion that passed on an empty result, and a Modulith negative control that accepted any `RuntimeException`.
6. **Spring Boot 4.2.0 exists** and is newer than the 4.0.x named in the ADRs. It was not tried.

## Rule conflicts waiting for the owner (not spike blockers)
- (Settled 14-12-2026) Password hashing: Argon2id through `DelegatingPasswordEncoder`, BCrypt accepted for verification; see ADR-0009.
- (Settled 14-12-2026) Error shape: plain DTOs on success and RFC 9457 problem-details for errors, with `PageResponseDTO` for lists; see ADR-0010.

## Not verified
- JobRunr with PostgreSQL storage, and jobs under row-level security.
- Nested or joined transactions that switch tenant.
- RLS speed with many tenants at once, on production hardware, or with version 7 primary keys (the S8 data used random UUIDs and one measured tenant).
- The S8 query-level comparison is not strictly like for like (baseline in autocommit, RLS variants inside one transaction); treat ratios between about 0.9 and 1.1 as noise.
- db-scheduler as an alternative to JobRunr; Spring Boot 4.2.0.
- (Closed 14-12-2026) The default suite was re-run after the surefire "performance" group setting was added: 29 tests, 0 failures, and the S8 test was skipped as intended.

## Deviations from workspace rules in spike code (spike only)
Spike entity maps only the columns the tests need; only two spike tables carry the eight audit columns; tests use `TransactionTemplate` and repositories without service layers; the probe controller returns a plain DTO without the response wrapper.

## Stray file to remove
`D:\Upcraft\workspace\build\generated-spring-modulith\javadoc.json` was written by Modulith's annotation processor because Maven was started from the workspace root. Remove the `build` folder by hand.
