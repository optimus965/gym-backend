-- Row-level security as defense in depth, alongside the explicit scoped queries
-- the application always issues.
--
-- The application connects as a RESTRICTED role (${app_role}) that is neither a
-- superuser nor a table owner and does NOT have BYPASSRLS, so every statement it
-- runs is filtered by the policies below. Flyway connects as a privileged role
-- (superuser or BYPASSRLS) so migrations and demo seeds are not blocked.
--
-- Tenant context is carried in the transaction-local GUC `app.current_org_id`,
-- set via set_config(...,true) at the start of each tenant-scoped transaction.
-- When unset, current_setting('app.current_org_id', true) is NULL, so every
-- policy predicate is false: access fails closed.

-- --- Restricted runtime role -----------------------------------------------
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = '${app_role}') THEN
        CREATE ROLE ${app_role} LOGIN PASSWORD '${app_role_password}'
            NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;
    END IF;
END
$$;

GRANT USAGE ON SCHEMA public TO ${app_role};

-- Business + global tables the app reads/writes.
GRANT SELECT, INSERT, UPDATE, DELETE ON
    organizations, branches, plans, members, memberships, payments, attendance,
    idempotency_records, users, roles, role_permissions, user_roles, authorization_audit
    TO ${app_role};

-- The permission catalog is reference data owned by migrations.
GRANT SELECT ON permissions TO ${app_role};

-- Future tables created by later migrations inherit sensible defaults.
ALTER DEFAULT PRIVILEGES IN SCHEMA public
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO ${app_role};

-- --- Helper: current tenant from the transaction-local GUC -----------------
CREATE OR REPLACE FUNCTION app_current_org() RETURNS text
    LANGUAGE sql STABLE AS
$$ SELECT current_setting('app.current_org_id', true) $$;

-- --- Enable + FORCE RLS on tenant-owned tables and attach policies ---------
DO $$
DECLARE
    tbl   text;
    col   text;
    tables text[] := ARRAY[
        'organizations','branches','plans','members','memberships',
        'payments','attendance','idempotency_records'
    ];
BEGIN
    FOREACH tbl IN ARRAY tables LOOP
        -- organizations is keyed on its own id; the rest on organization_id.
        col := CASE WHEN tbl = 'organizations' THEN 'id' ELSE 'organization_id' END;

        EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY', tbl);
        EXECUTE format('ALTER TABLE %I FORCE ROW LEVEL SECURITY', tbl);
        EXECUTE format(
            'CREATE POLICY tenant_isolation ON %I USING (%I = app_current_org()) '
            || 'WITH CHECK (%I = app_current_org())', tbl, col, col);
    END LOOP;
END
$$;
