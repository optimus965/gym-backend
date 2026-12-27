# Tenant isolation

**Status: implemented (scoped queries + composite constraints + PostgreSQL RLS).**

`organization_id` is the security boundary; `branch_id` scopes branch-owned resources.
Isolation is enforced at three layers, defense in depth:

## 1. Explicit scoped queries

Every tenant-owned query takes an organization (and often branch) and never uses an
unscoped `findById`/`findAll` for tenant data. `/members/{id}` endpoints resolve the
member's org via [`MemberLocator`](../features/members.md), which searches **only the
caller's own org memberships** — so a member outside the caller's orgs is simply 404, and
RLS is never bypassed.

## 2. Database constraints

- `organization_id` foreign keys on every tenant table.
- Composite FKs `(organization_id, branch_id) → branches(organization_id, id)` guarantee a
  branch belongs to the row's organization (no cross-tenant branch references).
- Scope-appropriate unique constraints (e.g. one attendance row per member per day;
  idempotency unique per org+actor+operation+key; custom role name unique per org).

## 3. Row-level security (RLS)

See [ADR-0003](../decisions/ADR-0003-row-level-security.md). Implemented in migration
`V2__row_level_security.sql`.

- **Two roles.** Flyway runs as a privileged migration role (superuser/`BYPASSRLS`). The
  application connects as `gym_app` — `NOSUPERUSER`, `NOBYPASSRLS`, not a table owner — so
  every statement it issues is filtered by policies.
- **Policies.** `ENABLE` + `FORCE ROW LEVEL SECURITY` on `organizations, branches, plans,
  members, memberships, payments, attendance, idempotency_records`. Policy predicate:
  `organization_id = current_setting('app.current_org_id', true)` (for `organizations`,
  keyed on `id`), in both `USING` and `WITH CHECK`.
- **Fail closed.** When the GUC is unset, `current_setting(...,true)` is NULL, so every
  predicate is false: no tenant rows are readable and writes are rejected.
- **Context binding.** [`TenantSession.bind(orgId)`](../../..) runs
  `set_config('app.current_org_id', :org, true)` (transaction-local) at the start of each
  tenant-scoped `@Transactional` service method, after authorization validates the caller
  may act in that org. Transaction-local means pooled connections never leak context.

Authorization tables (`users, roles, role_permissions, user_roles, permissions,
authorization_audit`) are **not** under RLS: they are global reference/grant data that
session bootstrap (`/me`) must read across all organizations, and they hold no tenant
business data. They are protected by application scoping instead. See
[authorization](authorization.md).

## Verified

Integration tests (`GymApiIntegrationTest`, real PostgreSQL via Testcontainers) assert an
org-A owner cannot reach org B (403), trainers see only assigned members, members see only
themselves. Manual JDBC checks confirmed fail-closed behaviour and `WITH CHECK` blocking
cross-tenant inserts as the restricted role.

Related: [authorization](authorization.md) · [schema](../data/schema.md).
