# upcraft-crm-platform — GP-1 and GP-2 Plan (Partial Index Predicate Repair & Master Backfill Runner Test)

- **Date:** 17-12-2026
- **Project:** `upcraft-crm-platform/backend`
- **Task level:** T1 (Bounded: one forward-only migration `V11` repairing six non-unique partial index predicates, one catalog/EXPLAIN guard test, and one unit test for `MasterBackfillRunner`)
- **Rules:** [17-12-2026 - upcraft-crm-platform_gemini-backend-common-rules.md](file:///d:/Upcraft/workspace/upcraft-crm-platform/docs/plans/17-12-2026%20-%20upcraft-crm-platform_gemini-backend-common-rules.md)

## 1. Confirmed Understanding & Pre-Checks

- **Migration number:** Highest existing migration in `backend/src/main/resources/db/migration/` is `V10__engagement_follow_up_and_communication.sql`; taking **`V11__repair_partial_indexes_status_predicate.sql`**.
- **Soft-delete invariant verified:** Inspected all soft-delete paths in `backend/src/main/java`:
  - `BusinessServiceImpl.deleteBusiness` sets `status = RecordStatus.DELETED`, `deletedAt`, and `deletedBy` together.
  - `ContactServiceImpl.deleteContact` sets `status = RecordStatus.DELETED`, `deletedAt`, and `deletedBy` together.
  - `MasterItemServiceImpl.deleteItem` sets `status = RecordStatus.DELETED`, `deletedAt`, and `deletedBy` together.
  - All other soft-deletes (`AssignmentServiceImpl`, `CommunicationLogServiceImpl`, `EngagementContactLinkWriter`, `RoleServiceImpl`) also set all three together; no path sets one without the other.
- **Unique indexes left untouched:** `uq_master_item_tenant_type_code` on `master_item` (`WHERE deleted_at IS NULL`) and unique indexes from `V1`–`V4` remain untouched per GP-1 rules.

## 2. Acceptance Criteria

### GP-1: Repair six partial indexes (`V11` + `PartialIndexPredicateGuardTest`)
- [x] **GP1-1** Given migrations have run, when `pg_indexes` / `pg_get_indexdef` is read, then each of `idx_business_tenant_name`, `idx_business_tenant_active_created`, `idx_contact_tenant_business`, `idx_contact_tenant_email`, `idx_contact_tenant_name`, and `idx_master_item_tenant_type_order` exists, contains `status <> 9`, and does not contain `deleted_at`. Verified by `PartialIndexPredicateGuardTest.repairedPartialIndexes_afterMigrations_useStatusPredicateWithoutDeletedAt`.
- [x] **GP1-2** Given the same database, then no index on `business`, `contact`, `master_item`, `follow_up`, `communication_log`, `note`, `assignment`, `history_event` has `deleted_at` in its predicate unless it is a `UNIQUE` index (`uq_master_item_tenant_type_code`). Verified by `PartialIndexPredicateGuardTest.guardedTables_whenCatalogChecked_haveNoNonUniqueDeletedAtPartialIndex`.
- [x] **GP1-3** Given a business, contacts, and master items, when the application's list query for each table runs through `EXPLAIN` inside a transaction with `SET LOCAL enable_seqscan = off`, then the plan uses the repaired index. Verified by `PartialIndexPredicateGuardTest.listQueries_withSeqScanOff_useRepairedPartialIndexes` (`idx_business_tenant_active_created`, `idx_contact_tenant_name` / `contact` repaired indexes, `idx_master_item_tenant_type_order`).
- [x] **GP1-4** Given the full backend suite, then `mvn test` passes with 0 failures (`Tests run: 312, Failures: 0, Errors: 0, Skipped: 0`).

### GP-2: Start-up master backfill runner test (`MasterBackfillRunnerTest`)
- [x] **GP2-1** Given `backfillOnStartup` is `true`, when `MasterBackfillRunner.run` executes, then `masterBackfillService.backfillAllBusinesses()` is called once. Verified by `MasterBackfillRunnerTest.run_whenBackfillOnStartupTrue_callsBackfillAllBusinessesOnce`.
- [x] **GP2-2** Given `backfillOnStartup` is `false`, when `MasterBackfillRunner.run` executes, then `masterBackfillService` is never called. Verified by `MasterBackfillRunnerTest.run_whenBackfillOnStartupFalse_neverCallsBackfillService`.
- [x] **GP2-3** Given `MasterBackfillRunner.class`, then it carries `@Profile("!provision")`. Verified by `MasterBackfillRunnerTest.classAnnotations_includeExcludedProvisionProfile`.

## 3. Files Created
- `backend/src/main/resources/db/migration/V11__repair_partial_indexes_status_predicate.sql`
- `backend/src/test/java/com/upcraft/crm/platform/tenancy/PartialIndexPredicateGuardTest.java`
- `backend/src/test/java/com/upcraft/crm/master/MasterBackfillRunnerTest.java`
- `docs/plans/17-12-2026 - upcraft-crm-platform_gemini-GP1-GP2_plan.md`
