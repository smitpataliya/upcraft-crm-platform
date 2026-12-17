-- V11: repair six partial indexes on business, contact and master_item (M2.2 review finding, plan GP-1). Runs as
-- the owner role app_migrator; the application runs as app_runtime.
--
-- AuditableEntity adds @SQLRestriction("status <> 9") to every entity query, and soft deletes in BusinessServiceImpl,
-- ContactServiceImpl and MasterItemServiceImpl always set status = 9 together with deleted_at and deleted_by.
-- PostgreSQL uses a partial index only when it can prove the query's predicate implies the index's predicate: it
-- cannot prove "status <> 9" implies "deleted_at IS NULL", so these six indexes from V7 and V8 could not be matched
-- by application queries (V9 and V10 already use "WHERE status <> 9").
--
-- Each index is recreated with the exact columns and sort order from V7/V8, changing only the predicate to
-- "WHERE status <> 9". Unique indexes (such as uq_master_item_tenant_type_code) are intentionally left untouched.

DROP INDEX idx_business_tenant_name;
CREATE INDEX idx_business_tenant_name ON business (tenant_id, lower(name)) WHERE status <> 9;

DROP INDEX idx_business_tenant_active_created;
CREATE INDEX idx_business_tenant_active_created ON business (tenant_id, is_active, created_at DESC)
    WHERE status <> 9;

DROP INDEX idx_contact_tenant_business;
CREATE INDEX idx_contact_tenant_business ON contact (tenant_id, business_id) WHERE status <> 9;

DROP INDEX idx_contact_tenant_email;
CREATE INDEX idx_contact_tenant_email ON contact (tenant_id, lower(email)) WHERE status <> 9;

DROP INDEX idx_contact_tenant_name;
CREATE INDEX idx_contact_tenant_name ON contact (tenant_id, lower(full_name)) WHERE status <> 9;

DROP INDEX idx_master_item_tenant_type_order;
CREATE INDEX idx_master_item_tenant_type_order ON master_item (tenant_id, type_code, sort_order, code)
    WHERE status <> 9;
