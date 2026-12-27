# ADR-0003: Row-level security now

**Status: accepted.**

## Context
Tenant isolation is non-negotiable. Scoped queries alone can be defeated by a missed filter.

## Decision
Enable PostgreSQL RLS as defense in depth from the start, alongside scoped queries and
composite constraints. Restricted runtime role `gym_app` (no superuser, no BYPASSRLS, not
owner); Flyway runs as a privileged migration role. `ENABLE`+`FORCE` RLS on tenant tables;
policies compare `organization_id` to the transaction-local GUC `app.current_org_id`, set
via `set_config(...,true)` in each tenant-scoped service after authorization. Unset context
fails closed. Authorization grant/catalog tables stay global (needed cross-org for session
bootstrap) and are protected by application scoping.

## Consequences
Two DB roles to provision. A forgotten tenant filter still cannot leak across tenants.
Verified by Testcontainers integration tests and manual JDBC checks.

Related: [tenant isolation](../architecture/tenant-isolation.md).
