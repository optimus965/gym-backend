# Roles

**Status: implemented.** `com.gymdesk.authorization` (role administration).

- `GET /orgs/{orgId}/roles` — protected defaults + org custom roles; requires `roles.read`.
- `POST /orgs/{orgId}/roles` — clone a default (or accessible role) into an org custom role;
  requires `roles.manage`. Cloned permissions are intersected with the caller's own
  permissions and stripped of `platform.*` (anti-escalation). Name unique per org.
- `PUT /roles/{id}/permissions` — custom roles only (protected → 403
  `PROTECTED_ROLE_IMMUTABLE`); unknown key → 400; platform perm or a perm the caller lacks
  → 403; optimistic `version`.
- `DELETE /roles/{id}` — custom only; 409 `ROLE_IN_USE` if still assigned.

## Assignment (grant authorization)

Assigning a user to a role is a capability (`roles.assign`) separate from editing role
definitions (`roles.manage`) — CLAUDE.md §6 "grant authorization separately from use
authorization". Only the protected Gym Owner default holds `roles.assign` (added in
`V5__roles_assign_permission.sql`).

- `GET /orgs/{orgId}/assignments` — scoped assignments in the org; requires `roles.read`.
- `POST /orgs/{orgId}/assignments` — grant `{userId, roleId, branchId?}`; requires
  `roles.assign`. `201` with the created `RoleAssignmentDto` (now carries an `id`).
  Guards:
  - platform roles are never assignable here → 403;
  - a custom role of another org → 403 (protected defaults are global templates);
  - unknown `userId` → 400; branch not in the org → 400 `VALIDATION_FAILED`;
  - anti-escalation: every non-self permission of the role must be held by the caller → 403;
  - org-wide grant (no `branchId`) requires org-wide reach; branch grant requires reach to
    that branch;
  - an identical grant in the same scope → 409 `ASSIGNMENT_EXISTS`.
- `DELETE /assignments/{id}` — revoke; requires `roles.assign` and reach to the grant's
  scope. **Last-owner protection:** revoking the only remaining Gym Owner grant in an org
  → 409 `OWNER_REQUIRED`. Owner grants are locked `FOR UPDATE` during the check so two
  concurrent revokes cannot together drop the org to zero owners. Platform-global grants
  cannot be revoked through the tenant API → 403.

Tests: `RoleAssignmentTest` (HTTP, 8 cases). All changes audited
(`authorization.assignment.granted` / `.revoked`). Self-service permissions (`self.*`,
`attendance.self`) are exempt from anti-escalation because they act only on the grantee's
own linked record. See [authorization](../architecture/authorization.md).
