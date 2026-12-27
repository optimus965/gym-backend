-- Baseline schema for the Gym Management SaaS backend.
--
-- Identifiers are text (the client uses readable ids such as "org.iron",
-- "member.kavya"); the server generates opaque ids for records it creates.
-- Money is stored as integer minor units + ISO currency code (never float).
-- Calendar dates use DATE; event timestamps use TIMESTAMPTZ (stored UTC).
-- Enum-like columns store the exact camelCase tokens the client sends on the wire.

-- ---------------------------------------------------------------------------
-- Identity (global; not tenant-scoped)
-- ---------------------------------------------------------------------------
CREATE TABLE users (
    id                 VARCHAR(128) PRIMARY KEY,
    display_name       VARCHAR(200) NOT NULL,
    email              VARCHAR(320) NOT NULL,
    is_platform_admin  BOOLEAN      NOT NULL DEFAULT FALSE,
    -- Soft reference to members.id (the member record this account owns, if any).
    -- Deliberately not a hard FK to avoid a cycle with members.linked_user_id.
    linked_member_id   VARCHAR(128),
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX ux_users_email_lower ON users (lower(email));

-- ---------------------------------------------------------------------------
-- Organizations & branches (tenant roots)
-- ---------------------------------------------------------------------------
CREATE TABLE organizations (
    id                          VARCHAR(128) PRIMARY KEY,
    name                        VARCHAR(200) NOT NULL,
    attendance_policy           VARCHAR(32)  NOT NULL DEFAULT 'both'
        CHECK (attendance_policy IN ('both','staffOnly','selfOnly')),
    dues_activation_policy      VARCHAR(32)  NOT NULL DEFAULT 'allowWithDues'
        CHECK (dues_activation_policy IN ('allowWithDues','requireFullPayment')),
    dues_policy_is_provisional  BOOLEAN      NOT NULL DEFAULT TRUE,
    default_plan_duration_days  INTEGER      NOT NULL DEFAULT 30
        CHECK (default_plan_duration_days > 0),
    currency_code               VARCHAR(3)      NOT NULL DEFAULT 'INR',
    timezone                    VARCHAR(64)  NOT NULL DEFAULT 'Asia/Kolkata',
    created_at                  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    version                     BIGINT       NOT NULL DEFAULT 0
);

CREATE TABLE branches (
    id               VARCHAR(128) PRIMARY KEY,
    organization_id  VARCHAR(128) NOT NULL REFERENCES organizations(id),
    name             VARCHAR(200) NOT NULL,
    city             VARCHAR(120) NOT NULL DEFAULT '',
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    -- Enables composite FKs that pin a branch to its organization.
    CONSTRAINT ux_branches_org_id UNIQUE (organization_id, id)
);
CREATE INDEX ix_branches_org ON branches (organization_id);

-- ---------------------------------------------------------------------------
-- Plans
-- ---------------------------------------------------------------------------
CREATE TABLE plans (
    id                 VARCHAR(128) PRIMARY KEY,
    organization_id    VARCHAR(128) NOT NULL REFERENCES organizations(id),
    name               VARCHAR(200) NOT NULL,
    duration_days      INTEGER      NOT NULL CHECK (duration_days > 0),
    price_minor_units  BIGINT       NOT NULL CHECK (price_minor_units >= 0),
    price_currency     VARCHAR(3)      NOT NULL,
    is_active          BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_plans_org ON plans (organization_id);

-- ---------------------------------------------------------------------------
-- Members
-- ---------------------------------------------------------------------------
CREATE TABLE members (
    id                       VARCHAR(128) PRIMARY KEY,
    organization_id          VARCHAR(128) NOT NULL REFERENCES organizations(id),
    branch_id                VARCHAR(128) NOT NULL,
    name                     VARCHAR(200) NOT NULL,
    phone                    VARCHAR(40)  NOT NULL,
    email                    VARCHAR(320),
    notes                    TEXT,
    assigned_trainer_user_id VARCHAR(128) REFERENCES users(id),
    linked_user_id           VARCHAR(128) REFERENCES users(id),
    archived                 BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at_utc           TIMESTAMPTZ  NOT NULL DEFAULT now(),
    version                  BIGINT       NOT NULL DEFAULT 0,
    -- The member's branch must belong to the member's organization.
    CONSTRAINT fk_members_branch_in_org
        FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id)
);
CREATE INDEX ix_members_org ON members (organization_id);
CREATE INDEX ix_members_org_branch ON members (organization_id, branch_id);
CREATE INDEX ix_members_trainer ON members (assigned_trainer_user_id);
CREATE INDEX ix_members_linked_user ON members (linked_user_id);

-- ---------------------------------------------------------------------------
-- Memberships (append-only term history; a renewal inserts a new row)
-- ---------------------------------------------------------------------------
CREATE TABLE memberships (
    id                 VARCHAR(128) PRIMARY KEY,
    member_id          VARCHAR(128) NOT NULL REFERENCES members(id),
    organization_id    VARCHAR(128) NOT NULL REFERENCES organizations(id),
    branch_id          VARCHAR(128) NOT NULL,
    plan_id            VARCHAR(128) NOT NULL REFERENCES plans(id),
    plan_name          VARCHAR(200) NOT NULL,          -- snapshot at purchase
    start_date         DATE         NOT NULL,
    expiry_date        DATE         NOT NULL,
    price_minor_units  BIGINT       NOT NULL CHECK (price_minor_units >= 0),
    price_currency     VARCHAR(3)      NOT NULL,
    created_at_utc     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_memberships_dates CHECK (expiry_date >= start_date),
    CONSTRAINT fk_memberships_branch_in_org
        FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id)
);
CREATE INDEX ix_memberships_member ON memberships (member_id, start_date DESC);
CREATE INDEX ix_memberships_org ON memberships (organization_id);

-- ---------------------------------------------------------------------------
-- Payments (business records; do not process money)
-- ---------------------------------------------------------------------------
CREATE TABLE payments (
    id                 VARCHAR(128) PRIMARY KEY,
    member_id          VARCHAR(128) NOT NULL REFERENCES members(id),
    membership_id      VARCHAR(128) REFERENCES memberships(id),
    organization_id    VARCHAR(128) NOT NULL REFERENCES organizations(id),
    branch_id          VARCHAR(128) NOT NULL,
    amount_minor_units BIGINT       NOT NULL CHECK (amount_minor_units >= 0),
    amount_currency    VARCHAR(3)      NOT NULL,
    method             VARCHAR(32)  NOT NULL
        CHECK (method IN ('cash','card','upi','bankTransfer')),
    date               DATE         NOT NULL,
    recorded_by_user_id VARCHAR(128) NOT NULL REFERENCES users(id),
    created_at_utc     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    note               TEXT,
    CONSTRAINT fk_payments_branch_in_org
        FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id)
);
CREATE INDEX ix_payments_member ON payments (member_id, date DESC);
CREATE INDEX ix_payments_org ON payments (organization_id);

-- ---------------------------------------------------------------------------
-- Attendance (one check-in per member per calendar day)
-- ---------------------------------------------------------------------------
CREATE TABLE attendance (
    id                  VARCHAR(128) PRIMARY KEY,
    member_id           VARCHAR(128) NOT NULL REFERENCES members(id),
    organization_id     VARCHAR(128) NOT NULL REFERENCES organizations(id),
    branch_id           VARCHAR(128) NOT NULL,
    timestamp_utc       TIMESTAMPTZ  NOT NULL,
    date                DATE         NOT NULL,
    method              VARCHAR(32)  NOT NULL
        CHECK (method IN ('staff','selfCheckIn')),
    recorded_by_user_id VARCHAR(128) NOT NULL REFERENCES users(id),
    CONSTRAINT ux_attendance_member_day UNIQUE (member_id, date),
    CONSTRAINT fk_attendance_branch_in_org
        FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id)
);
CREATE INDEX ix_attendance_org_date ON attendance (organization_id, date);
CREATE INDEX ix_attendance_org_branch_date ON attendance (organization_id, branch_id, date);

-- ---------------------------------------------------------------------------
-- Idempotency records (payments and other at-most-once mutations)
-- ---------------------------------------------------------------------------
CREATE TABLE idempotency_records (
    id                  VARCHAR(128) PRIMARY KEY,
    idempotency_key     VARCHAR(200) NOT NULL,
    organization_id     VARCHAR(128) NOT NULL REFERENCES organizations(id),
    actor_user_id       VARCHAR(128) NOT NULL REFERENCES users(id),
    operation           VARCHAR(80)  NOT NULL,
    request_fingerprint VARCHAR(128) NOT NULL,
    response_entity_id  VARCHAR(128),
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ux_idempotency UNIQUE (organization_id, actor_user_id, operation, idempotency_key)
);
CREATE INDEX ix_idempotency_created ON idempotency_records (created_at);

-- ---------------------------------------------------------------------------
-- Authorization: permission catalog, roles, grants, assignments, audit
-- (global reference tables; protected by application scoping, not RLS, because
--  session bootstrap must read a user's assignments across all organizations)
-- ---------------------------------------------------------------------------
CREATE TABLE permissions (
    key        VARCHAR(80)  PRIMARY KEY,
    label      VARCHAR(120) NOT NULL,
    category   VARCHAR(60)  NOT NULL
);

CREATE TABLE roles (
    id               VARCHAR(128) PRIMARY KEY,
    name             VARCHAR(120) NOT NULL,
    is_protected     BOOLEAN      NOT NULL DEFAULT FALSE,
    default_key      VARCHAR(40)
        CHECK (default_key IN ('platformAdministrator','gymOwner','branchManager',
                               'receptionist','trainer','member')),
    organization_id  VARCHAR(128) REFERENCES organizations(id),
    description      TEXT         NOT NULL DEFAULT '',
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    version          BIGINT       NOT NULL DEFAULT 0,
    -- Protected defaults are global (no org); custom roles belong to an org.
    CONSTRAINT ck_roles_scope CHECK (
        (is_protected = TRUE  AND organization_id IS NULL AND default_key IS NOT NULL) OR
        (is_protected = FALSE AND organization_id IS NOT NULL AND default_key IS NULL)
    )
);
-- Custom role names are unique within an organization.
CREATE UNIQUE INDEX ux_roles_custom_name ON roles (organization_id, lower(name))
    WHERE organization_id IS NOT NULL;

CREATE TABLE role_permissions (
    role_id        VARCHAR(128) NOT NULL REFERENCES roles(id) ON DELETE CASCADE,
    permission_key VARCHAR(80)  NOT NULL REFERENCES permissions(key),
    PRIMARY KEY (role_id, permission_key)
);

CREATE TABLE user_roles (
    id               VARCHAR(128) PRIMARY KEY,
    user_id          VARCHAR(128) NOT NULL REFERENCES users(id),
    role_id          VARCHAR(128) NOT NULL REFERENCES roles(id),
    -- NULL organization_id => platform-global; NULL branch_id => organization-wide.
    organization_id  VARCHAR(128) REFERENCES organizations(id),
    branch_id        VARCHAR(128),
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now()
);
-- Uniqueness across nullable scope columns (NULLs normalized to '').
CREATE UNIQUE INDEX ux_user_roles_grant ON user_roles
    (user_id, role_id, COALESCE(organization_id,''), COALESCE(branch_id,''));
CREATE INDEX ix_user_roles_user ON user_roles (user_id);
CREATE INDEX ix_user_roles_org ON user_roles (organization_id);

CREATE TABLE authorization_audit (
    id              VARCHAR(128) PRIMARY KEY,
    actor_user_id   VARCHAR(128) NOT NULL,
    operation       VARCHAR(80)  NOT NULL,
    target_type     VARCHAR(60)  NOT NULL,
    target_id       VARCHAR(128),
    organization_id VARCHAR(128),
    branch_id       VARCHAR(128),
    change_summary  TEXT,
    outcome         VARCHAR(20)  NOT NULL,
    request_id      VARCHAR(80),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_auth_audit_org ON authorization_audit (organization_id, created_at);
CREATE INDEX ix_auth_audit_actor ON authorization_audit (actor_user_id, created_at);
