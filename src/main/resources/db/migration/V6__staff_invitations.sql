-- Staff invitations (self-service onboarding, "Variant B": invitee self-signs-up).
--
-- A gym owner / authorized staff invites a person by email + role (+ optional branch).
-- The row stays `pending` until the invitee self-registers through the normal Cognito
-- flow; on their first authenticated /me the backend matches a pending, non-expired
-- invitation by verified email, creates the role assignment and marks it `accepted`.
--
-- Global (NOT row-level-security scoped), deliberately like user_roles and the other
-- authorization tables (see V1 §Authorization). The acceptance lookup in /me runs with
-- NO tenant context bound -- it is keyed by the caller's email across organizations --
-- so an RLS policy would filter it to zero rows (fail closed) and acceptance could never
-- work. Tenant isolation is instead enforced in the application layer: every org-scoped
-- read/write checks `staff.manage` in that organization and filters by organization_id.
CREATE TABLE staff_invitations (
    id                   VARCHAR(128) PRIMARY KEY,
    organization_id      VARCHAR(128) NOT NULL REFERENCES organizations(id),
    email                VARCHAR(320) NOT NULL,
    role_id              VARCHAR(128) NOT NULL REFERENCES roles(id),
    -- NULL branch_id => organization-wide grant on acceptance.
    branch_id            VARCHAR(128),
    status               VARCHAR(16)  NOT NULL DEFAULT 'pending'
        CHECK (status IN ('pending','accepted','revoked','expired')),
    -- Opaque token for a future email-link flow (SES). Unused by Variant B match-by-email,
    -- but stored now so adding the email link later needs no schema change.
    token                VARCHAR(128) NOT NULL,
    invited_by_user_id   VARCHAR(128) REFERENCES users(id),
    accepted_by_user_id  VARCHAR(128) REFERENCES users(id),
    created_at_utc       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    expires_at_utc       TIMESTAMPTZ,
    accepted_at_utc      TIMESTAMPTZ,
    -- A branch-scoped invite must name a branch of the SAME organization. With a NULL
    -- branch_id (org-wide) this composite FK is not enforced (SQL MATCH SIMPLE), which
    -- is exactly the intended behaviour.
    CONSTRAINT fk_staff_inv_branch_in_org
        FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id)
);

-- At most one PENDING invitation per (organization, email). Accepted / revoked / expired
-- rows are history and never block a fresh invite. Case-insensitive on email.
CREATE UNIQUE INDEX ux_staff_inv_pending
    ON staff_invitations (organization_id, lower(email))
    WHERE status = 'pending';

-- Acceptance looks up pending invitations by lowercased email across organizations.
CREATE INDEX ix_staff_inv_pending_email
    ON staff_invitations (lower(email))
    WHERE status = 'pending';

CREATE INDEX ix_staff_inv_org ON staff_invitations (organization_id);

-- The restricted runtime role (created in V2) needs DML on the new table. V2's
-- ALTER DEFAULT PRIVILEGES already covers tables created by later migrations, so this is
-- usually redundant -- granted explicitly for clarity and defence in depth.
GRANT SELECT, INSERT, UPDATE, DELETE ON staff_invitations TO ${app_role};
