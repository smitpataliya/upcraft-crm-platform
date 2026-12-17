# Prompt GP-1 and GP-2: repair six partial indexes, and test the start-up master backfill (paste everything under the line into a new Antigravity chat)

**Before you paste this (owner steps):** Docker Desktop must be running. Nothing else. The migration number in this prompt is `V11`; if Claude has already added a `V11` file, the prompt tells the model to take the next free number.

---

## ROLE
You are a senior backend engineer working on **Upcraft CRM** (Java 21, Spring Boot 4, PostgreSQL 16, Flyway, multi-tenant with Row-Level Security). You write small, careful changes and tell the truth about what you ran.

## READ FIRST
1. `upcraft-crm-platform\docs\plans\17-12-2026 - upcraft-crm-platform_gemini-backend-common-rules.md`. **It is binding: where you may work, git and command limits, code rules, and the report you must end with.**
2. `backend\src\main\java\com\upcraft\crm\common\entity\AuditableEntity.java` (the `@SQLRestriction("status <> 9")` and the soft-delete fields).
3. `backend\src\main\resources\db\migration\V9__engagement_core_history_notes_assignments.sql` and `V10__engagement_follow_up_and_communication.sql`: see how their partial indexes are written and the comment that explains why.
4. `V7__business_and_contact.sql` and `V8__master_data.sql` (the indexes to repair).
5. Existing tests to copy the style of: `backend\src\test\java\com\upcraft\crm\master\MasterGrantsTest.java`, `master\support\AbstractMasterIntegrationTest.java`, and the test that checks Row-Level Security of the catalog (`RlsCatalogGuardTest`, find it with a search).
6. For GP-2: `master\listener\MasterBackfillRunner.java`, `master\service\MasterBackfillService.java`, `master\service\impl\MasterBackfillServiceImpl.java`, `master\config\CrmMasterProperties.java`, `master\MasterSeedTest.java` and how the test base class switches the start-up backfill off.

Write a short plan file first (`upcraft-crm-platform\docs\plans\<today> - upcraft-crm-platform_gemini-GP1-GP2_plan.md`) with the acceptance criteria below and tick them as you go.

## GP-1: why this matters
Every entity that extends `AuditableEntity` gets `status <> 9` added to every query (soft delete). PostgreSQL uses a partial index only when it can prove the query's condition implies the index's condition. Six indexes were written as `WHERE deleted_at IS NULL`. The planner cannot prove `status <> 9` implies `deleted_at IS NULL`, so those indexes are never used by application queries. `V9` and `V10` already use `WHERE status <> 9`. This was found in a review on 17-12-2026 and recorded in `docs\plans\17-12-2026 - upcraft-crm-platform_inquiry-vertical-slice_plan.md` (checklist item M2.2).

### What to build: one new migration
File: `backend\src\main\resources\db\migration\V11__repair_partial_indexes_status_predicate.sql` (use the next free number if `V11` exists; say which you used). It must, for each index below, `DROP INDEX` the old one and `CREATE INDEX` the same name with the **same columns and the same sort order**, changing only the predicate to `WHERE status <> 9`:

| Table | Index | Columns (unchanged) |
|---|---|---|
| `business` | `idx_business_tenant_name` | `(tenant_id, lower(name))` |
| `business` | `idx_business_tenant_active_created` | `(tenant_id, is_active, created_at DESC)` |
| `contact` | `idx_contact_tenant_business` | `(tenant_id, business_id)` |
| `contact` | `idx_contact_tenant_email` | `(tenant_id, lower(email))` |
| `contact` | `idx_contact_tenant_name` | `(tenant_id, lower(full_name))` |
| `master_item` | `idx_master_item_tenant_type_order` | `(tenant_id, type_code, sort_order, code)` |

Copy the exact definitions from `V7` and `V8`; do not retype from this table. Begin the file with a comment in the style of `V10`: what it repairs and why.

**Do NOT change** any `UNIQUE` index (`uq_master_item_tenant_type_code`, `uq_app_user_email`, `uq_tenant_slug`, `uq_role_*`, `uq_tenant_membership_tenant_user`, and so on). They enforce rules ("one live item per code") and their predicate is a business decision, not a planning one. If you think one is wrong, say so in your report; do not change it. Do not touch `V1` to `V6`, `V9`, `V10`, or any existing file.

Before you write the file, check in the code (and say what you found) that a soft delete sets **both** `deleted_at` and `status = 9`, because the repair is only safe if the two always change together. Look at the services that delete a business, a contact and a master item. If you find a path that sets one without the other, **stop and report**.

### GP-1 acceptance (tests; run on Docker)
| # | Given / when / then |
|---|---|
| GP1-1 | Given the migrations have run, when the catalog is read (`pg_indexes` or `pg_catalog.pg_get_indexdef`), then each of the six indexes exists, its definition contains `status <> 9` and does not contain `deleted_at` |
| GP1-2 | Given the same database, when the catalog is read, then no index of the tables `business`, `contact`, `master_item`, `follow_up`, `communication_log`, `note`, `assignment`, `history_event` has `deleted_at` in its predicate **unless** it is a `UNIQUE` index (this guards against the mistake coming back for non-unique indexes; list the unique ones you allow by name) |
| GP1-3 | Given a business and its contacts and master items, when the application's list query for each is run through `EXPLAIN` with sequential scans switched off for that test session (`SET LOCAL enable_seqscan = off` inside a transaction), then the plan uses the repaired index. One test per table is enough; use the real query shape of the repository or specification (read how `BusinessRepository`, `ContactRepository`, `MasterItemRepository` build it). If a query shape cannot use the index for another reason (for example a function on the column), report it, do not force it |
| GP1-4 | Given the full suite, then `mvn test` still passes with 0 failures |

Put the new test class beside the related ones (for example `backend\src\test\java\com\upcraft\crm\platform\` or the existing catalog-guard package; choose by looking at where `RlsCatalogGuardTest` lives) and name it `PartialIndexPredicateGuardTest`.

## GP-2: test for the start-up master backfill
`MasterBackfillRunner` runs `masterBackfillService.backfillAllBusinesses()` at start-up when `crm.master.backfill-on-startup` is true. The service is tested (`MasterSeedTest`), but the runner has **no test** because the test base class switches the backfill off. Add `MasterBackfillRunnerTest` in `backend\src\test\java\com\upcraft\crm\master\` (it may be a plain unit test with a mock of `MasterBackfillService` and a real `CrmMasterProperties`; it does not need the database if it does not need it).

| # | Given / when / then |
|---|---|
| GP2-1 | Given `backfillOnStartup` is true, when the runner runs, then `backfillAllBusinesses()` is called exactly once |
| GP2-2 | Given `backfillOnStartup` is false, when the runner runs, then the service is never called |
| GP2-3 | Given the runner class, then it is annotated so it does not run under the `provision` profile (assert the `@Profile("!provision")` annotation, because a backfill during the one-off provisioning command would be a regression) |

Mocking a collaborator inside a unit test is fine here; this project's rule against mocking is for integration tests. Do not change `MasterBackfillRunner` or any production code for GP-2. If a test needs a production change, stop and report.

## ORDER AND COMMITS
Do GP-1 first, then GP-2. Do not commit; the owner commits each as its own commit. Keep the two parts in separate files so they can be committed separately.

## HARD RULES (recap; the common rules file has the full list)
- Allowed files: the new `V11` (or next) migration, the two new test classes, any new test support class you need under `backend\src\test`, and your plan file. Nothing else.
- Never edit an existing migration. Never run a migration by hand.
- Git read-only; no deletes; no terminal file writes; one command per call; Docker must be running for `mvn test`.
- Quote real test counts. List what you did not run.

## DEFINITION OF DONE
`mvn test` run on the whole backend with the real counts quoted; GP1-1 to GP1-4 and GP2-1 to GP2-3 each mapped to the test that proves them; the report in the format of the common rules file.
