-- Adds the grant-authorization permission `roles.assign`, distinct from
-- `roles.manage` (which edits role *definitions*). Assigning or revoking a user's
-- role is a separate capability (CLAUDE.md §6: "Grant authorization separately
-- from use authorization"). Per the catalog contract, adding a permission here
-- does NOT auto-grant it to any existing custom role; only the protected Gym
-- Owner default receives it, matching the owner's existing full-management scope.
INSERT INTO permissions (key, label, category) VALUES
    ('roles.assign', 'Assign and revoke roles', 'Administration');

INSERT INTO role_permissions (role_id, permission_key) VALUES
    ('role.default.gymOwner', 'roles.assign');
