-- Security review finding 8 (15-12-2026). The two SECURITY DEFINER functions run with the rights of the
-- table owner, so they must not trust the caller's search_path. Both now use a search_path that holds
-- only pg_catalog and pg_temp, and every table name is qualified with its schema. Same signatures,
-- same behaviour; CREATE OR REPLACE keeps the owner and the existing EXECUTE grants.
-- Runs as the owner role app_migrator.

CREATE OR REPLACE FUNCTION resolve_api_key_tenant(p_key_hash varchar) RETURNS uuid
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT tenant_id
      FROM public.api_key
     WHERE key_hash = p_key_hash
       AND revoked_at IS NULL
       AND deleted_at IS NULL
       AND (expires_at IS NULL OR expires_at > pg_catalog.now())
$$;

CREATE OR REPLACE FUNCTION find_active_memberships(p_user_id uuid) RETURNS TABLE (tenant_id uuid, tenant_name varchar)
    LANGUAGE plpgsql VOLATILE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
BEGIN
    PERFORM pg_catalog.set_config('app.login_user_id', p_user_id::text, true);
    RETURN QUERY
        SELECT t.id, t.name
          FROM public.tenant_membership m
          JOIN public.tenant t ON t.id = m.tenant_id
         WHERE m.user_id = p_user_id
           AND m.status = 1
           AND m.deleted_at IS NULL
           AND t.status = 1
           AND t.deleted_at IS NULL
           AND t.lifecycle_status <> 'SUSPENDED'
         ORDER BY t.name, t.id;
    PERFORM pg_catalog.set_config('app.login_user_id', '', true);
    RETURN;
END
$$;
