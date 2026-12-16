-- V6: the Users step (docs/plans/16-12-2026 - upcraft-crm-platform_iam-users-invitations_plan.md, ADR-0013).
--
--   create_invited_account(...)           creates the password-less INVITED login account of a new member, or finds the
--                                         existing account of that email. The runtime role has no INSERT on app_user;
--                                         this is the only way it creates one. Refuses to run with no business bound.
--   trg_tenant_membership_keep_admin      a business must keep at least one ACTIVE Admin (doc 10 rule 3). Takes the
--                                         business's Admin-role row lock, so two simultaneous changes are serialised.
--   column-limited UPDATE                 the runtime role may change only the membership columns the application
--                                         changes (never tenant_id or user_id).
--   idx_invitation_tenant_created         serves the per-business "invitations in the last 24 hours" count.

-- Creates the account of an invited member, or returns the existing one. Returns the account id, whether this call
-- created it, and its status, so the caller can pick the right email. The caller must have a business bound (it is
-- only ever called from the member service, inside a tenant-bound transaction).
CREATE FUNCTION create_invited_account(p_user_id uuid, p_email varchar, p_full_name varchar)
    RETURNS TABLE (user_id uuid, was_created boolean, account_status varchar)
    LANGUAGE plpgsql VOLATILE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
DECLARE
    v_email varchar := pg_catalog.lower(p_email);
BEGIN
    IF NULLIF(pg_catalog.current_setting('app.tenant_id', true), '') IS NULL THEN
        RAISE EXCEPTION 'create_invited_account needs a business bound to the transaction'
            USING ERRCODE = 'insufficient_privilege';
    END IF;
    BEGIN
        INSERT INTO public.app_user (id, email, full_name, account_status, created_by, updated_by)
        VALUES (p_user_id, v_email, p_full_name, 'INVITED', 'member-invitation', 'member-invitation');
        RETURN QUERY SELECT p_user_id, true, 'INVITED'::varchar;
        RETURN;
    EXCEPTION WHEN unique_violation THEN
        -- The email already has an account: hand back that account, change nothing on it.
        NULL;
    END;
    RETURN QUERY
        SELECT u.id, false, u.account_status::varchar
          FROM public.app_user u
         WHERE pg_catalog.lower(u.email) = v_email AND u.deleted_at IS NULL;
    RETURN;
END
$$;
REVOKE ALL ON FUNCTION create_invited_account(uuid, varchar, varchar) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION create_invited_account(uuid, varchar, varchar) TO app_runtime;

-- Last-admin guard. Runs after a membership row changed. When the old row was an ACTIVE membership holding the system
-- Admin role and the new row no longer is one (disabled, another role, soft-deleted), the business must still have an
-- ACTIVE Admin membership. The first statement locks the business's Admin role row, so a second change that arrives at
-- the same moment waits for this one to finish and then sees its result. An ordinary trigger (not SECURITY DEFINER): it
-- runs with the caller's rights under Row-Level Security, so it only ever looks at the caller's business.
CREATE FUNCTION enforce_keep_active_admin() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path = pg_catalog, pg_temp
AS $$
DECLARE
    v_admin_role_id uuid;
BEGIN
    IF OLD.membership_status = 'ACTIVE' AND OLD.status = 1 AND OLD.deleted_at IS NULL
       AND (NEW.membership_status <> 'ACTIVE' OR NEW.role_id <> OLD.role_id OR NEW.status <> 1
            OR NEW.deleted_at IS NOT NULL) THEN
        SELECT r.id INTO v_admin_role_id
          FROM public.role r
         WHERE r.tenant_id = OLD.tenant_id AND r.is_system AND r.deleted_at IS NULL
           AND r.id = OLD.role_id
           FOR UPDATE;
        IF v_admin_role_id IS NOT NULL AND NOT EXISTS (
               SELECT 1 FROM public.tenant_membership m
                WHERE m.tenant_id = OLD.tenant_id AND m.role_id = v_admin_role_id
                  AND m.membership_status = 'ACTIVE' AND m.status = 1 AND m.deleted_at IS NULL) THEN
            RAISE EXCEPTION 'a business must keep at least one active Admin'
                USING ERRCODE = 'check_violation';
        END IF;
    END IF;
    RETURN NULL;
END
$$;

CREATE TRIGGER trg_tenant_membership_keep_admin
    AFTER UPDATE ON tenant_membership
    FOR EACH ROW EXECUTE FUNCTION enforce_keep_active_admin();

-- Least privilege: V4 granted UPDATE on every column of tenant_membership. The application changes only these.
REVOKE UPDATE ON tenant_membership FROM app_runtime;
GRANT UPDATE (role_id, membership_status, last_login_at, status, deleted_at, deleted_by, updated_at, updated_by,
              audit_tracker_id, version)
    ON tenant_membership TO app_runtime;

CREATE INDEX idx_invitation_tenant_created ON invitation (tenant_id, created_at);
