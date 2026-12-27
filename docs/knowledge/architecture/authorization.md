# Authorization

**Status: implemented.** Central, testable policy evaluation. Feature code checks
permissions + scope through `AccessContext`, never role names.

## Model

- **Permission catalog** (`resource.action`) — versioned in migrations `V3` (+ `V5` added
  `roles.assign`), mirrors the client's `permissions.dart`. New permissions never auto-grant
  to existing custom roles.
- **Roles** — six protected global defaults (migration `V4`) + org-scoped custom roles.
- **Assignments** (`user_roles`) — bind a user to a role within a scope:
  `organization_id` null ⇒ platform-global; `branch_id` null (org set) ⇒ org-wide; both set
  ⇒ branch-scoped.

## Effective access (`AccessService` → `AccessContext`)

Computed per request from authoritative grant state (never from token claims). For a given
org, the caller's applicable assignments (platform-global + those in that org) are combined:

- **Permissions** = union of the roles' permissions, **within matching scope only**. A
  grant in branch A never combines with branch B's scope.
- **Member data scope** = max over roles: `none` < `selfOnly` < `assigned` < `all`.
  Defaults map: owner/manager/reception → `all`, trainer → `assigned`, member → `selfOnly`,
  platform admin → `none`. A custom role gets `all` only if it has `members.read`, else `none`.
- **Branch reach** — `grantedBranchIds` (branch-scoped `all` grants) and `orgWideReach`
  (any org-wide grant). `canActOnBranch` = org-wide or branch in set.
- **`canSeeMember`** mirrors the client: `selfOnly` → linked member is the caller;
  `assigned` → member's trainer is the caller; `all` → org-wide or member's branch granted.

## Rules enforced

- Deny by default; missing/other-org grants confer nothing.
- Reads support a staff path (scoped permission + visible member) **or** a self path
  (member's `linkedUserId` is the caller + the `self.*` permission).
- Corrections (`payments.correct`) are owner-only by catalog design.
- **Grant vs use** separation (anti-escalation): cloning or editing a custom role may only
  include permissions the caller themselves holds, and never `platform.*`. Protected roles
  cannot be edited/deleted (403 `PROTECTED_ROLE_IMMUTABLE`). Unknown permission keys → 400.
- **Assignment** (`RoleService.assign` / `revoke`, permission `roles.assign`): grant a role
  to a user only within a scope the caller can reach (org-wide reach to grant org-wide,
  branch reach to grant to a branch), only carrying capabilities the caller holds (`self.*`
  and `attendance.self` exempt — they act on the grantee's own record), never a platform
  role or a cross-org custom role. See [roles](../features/roles.md).
- **Last-owner protection**: revoking the only remaining Gym Owner grant in an org → 409
  `OWNER_REQUIRED`. The owner grants are locked `FOR UPDATE` during the count so concurrent
  revokes cannot together strand the org with zero owners.
- Filter/HTTP failures and application denials both return the same ProblemDetail schema
  (401 unauthenticated, 403 denied).

## Audit

`AuditService` writes `authorization_audit` in the **same transaction** as the change
(`MANDATORY` propagation) for member/financial mutations and role/assignment changes:
actor, operation, target, org/branch, redacted summary, outcome, requestId. No secrets,
no excess PII.

Related: [tenant isolation](tenant-isolation.md) · [roles](../features/roles.md) ·
[error catalog](../contracts/error-catalog.md).
