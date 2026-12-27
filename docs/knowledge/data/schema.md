# Schema

**Status: implemented** in Flyway migrations under `src/main/resources/db/migration`
(reference data) and `src/main/resources/db/demo` (demo seed, local/test only).

| Migration | Contents |
| --- | --- |
| `V1__baseline_schema.sql` | all tables, constraints, indexes |
| `V2__row_level_security.sql` | `gym_app` role, grants, RLS enable/force + policies |
| `V3__permission_catalog.sql` | 28 permission rows |
| `V4__default_roles.sql` | six protected default roles + their permission grants |
| `db/demo/V900__demo_seed.sql` | 2 orgs, 3 branches, 4 plans, 6 users, assignments, members, terms, payments, attendance |

## Conventions

- **Ids**: `VARCHAR` (the client uses readable ids like `org.iron`); the server generates
  `member.<uuid>`, `ms.<uuid>`, `pay.<uuid>`, `att.<uuid>`, `role.custom.<uuid>`.
- **Money**: integer minor units (`*_minor_units BIGINT`) + ISO `*_currency VARCHAR(3)`.
  Never float.
- **Dates**: calendar dates (`start_date`, `expiry_date`, payment/attendance `date`) as
  `DATE`; event timestamps (`created_at_utc`, `timestamp_utc`) as `TIMESTAMPTZ` (UTC).
- **Enum-like columns** store the exact camelCase wire tokens (`both`/`staffOnly`/`selfOnly`,
  `cash`/`card`/`upi`/`bankTransfer`, `staff`/`selfCheckIn`, etc.) with CHECK constraints.
- **Optimistic locking**: `version` on `organizations`, `members`, `roles`.

## Tables

Tenant-owned (RLS): `organizations`, `branches`, `plans`, `members`, `memberships`,
`payments`, `attendance`, `idempotency_records`.
Global (no RLS): `users`, `permissions`, `roles`, `role_permissions`, `user_roles`,
`authorization_audit`.

Key constraints: composite FKs pinning branch→org; `ux_attendance_member_day`
(one check-in/day); `ux_idempotency` (org+actor+operation+key); `ux_roles_custom_name`
(custom role name unique per org); `ux_users_email_lower`.

Related: [tenant isolation](../architecture/tenant-isolation.md) ·
[membership lifecycle](membership-lifecycle.md).
