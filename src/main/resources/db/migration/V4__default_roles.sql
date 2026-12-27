-- The six protected default roles and their permission grants. These are global
-- (organization_id NULL) and cannot be edited or deleted by tenants; tenants may
-- clone them into org-scoped custom roles. Changes to defaults are versioned
-- migrations with documented upgrade semantics.
INSERT INTO roles (id, name, is_protected, default_key, organization_id, description) VALUES
    ('role.default.platformAdministrator', 'Platform Administrator', TRUE, 'platformAdministrator', NULL,
        'Manages organizations and platform settings. No routine access to gym members or financial records. Cannot self-register.'),
    ('role.default.gymOwner', 'Gym Owner', TRUE, 'gymOwner', NULL,
        'Full management of their organization: branches, members, plans, memberships, payments, dues, attendance, reports, staff, custom roles and settings.'),
    ('role.default.branchManager', 'Branch Manager', TRUE, 'branchManager', NULL,
        'Manages members, memberships, renewals, payments, dues, attendance and reports within assigned branches.'),
    ('role.default.receptionist', 'Receptionist', TRUE, 'receptionist', NULL,
        'Adds and edits members, creates and renews memberships, records payments, views dues and manages attendance within assigned branches.'),
    ('role.default.trainer', 'Trainer', TRUE, 'trainer', NULL,
        'Views assigned members, their membership eligibility and attendance; records attendance.'),
    ('role.default.member', 'Member', TRUE, 'member', NULL,
        'Views their own profile, membership, payments, dues and attendance; checks in when enabled.');

-- Platform Administrator
INSERT INTO role_permissions (role_id, permission_key) VALUES
    ('role.default.platformAdministrator', 'platform.organizations.manage'),
    ('role.default.platformAdministrator', 'platform.settings.manage');

-- Gym Owner (everything within the organization; corrections are owner-only)
INSERT INTO role_permissions (role_id, permission_key) VALUES
    ('role.default.gymOwner', 'members.read'),
    ('role.default.gymOwner', 'members.create'),
    ('role.default.gymOwner', 'members.update'),
    ('role.default.gymOwner', 'members.archive'),
    ('role.default.gymOwner', 'memberships.read'),
    ('role.default.gymOwner', 'memberships.create'),
    ('role.default.gymOwner', 'memberships.renew'),
    ('role.default.gymOwner', 'payments.read'),
    ('role.default.gymOwner', 'payments.record'),
    ('role.default.gymOwner', 'payments.correct'),
    ('role.default.gymOwner', 'dues.read'),
    ('role.default.gymOwner', 'attendance.read'),
    ('role.default.gymOwner', 'attendance.record'),
    ('role.default.gymOwner', 'plans.read'),
    ('role.default.gymOwner', 'plans.manage'),
    ('role.default.gymOwner', 'reports.view'),
    ('role.default.gymOwner', 'staff.manage'),
    ('role.default.gymOwner', 'roles.read'),
    ('role.default.gymOwner', 'roles.manage'),
    ('role.default.gymOwner', 'branches.manage'),
    ('role.default.gymOwner', 'settings.manage');

-- Branch Manager (no corrections, settings, roles, staff, branches)
INSERT INTO role_permissions (role_id, permission_key) VALUES
    ('role.default.branchManager', 'members.read'),
    ('role.default.branchManager', 'members.create'),
    ('role.default.branchManager', 'members.update'),
    ('role.default.branchManager', 'members.archive'),
    ('role.default.branchManager', 'memberships.read'),
    ('role.default.branchManager', 'memberships.create'),
    ('role.default.branchManager', 'memberships.renew'),
    ('role.default.branchManager', 'payments.read'),
    ('role.default.branchManager', 'payments.record'),
    ('role.default.branchManager', 'dues.read'),
    ('role.default.branchManager', 'attendance.read'),
    ('role.default.branchManager', 'attendance.record'),
    ('role.default.branchManager', 'plans.read'),
    ('role.default.branchManager', 'reports.view');

-- Receptionist (no archive, reports, corrections)
INSERT INTO role_permissions (role_id, permission_key) VALUES
    ('role.default.receptionist', 'members.read'),
    ('role.default.receptionist', 'members.create'),
    ('role.default.receptionist', 'members.update'),
    ('role.default.receptionist', 'memberships.read'),
    ('role.default.receptionist', 'memberships.create'),
    ('role.default.receptionist', 'memberships.renew'),
    ('role.default.receptionist', 'payments.read'),
    ('role.default.receptionist', 'payments.record'),
    ('role.default.receptionist', 'dues.read'),
    ('role.default.receptionist', 'attendance.read'),
    ('role.default.receptionist', 'attendance.record'),
    ('role.default.receptionist', 'plans.read');

-- Trainer
INSERT INTO role_permissions (role_id, permission_key) VALUES
    ('role.default.trainer', 'members.read'),
    ('role.default.trainer', 'memberships.read'),
    ('role.default.trainer', 'attendance.read'),
    ('role.default.trainer', 'attendance.record');

-- Member (self-service only)
INSERT INTO role_permissions (role_id, permission_key) VALUES
    ('role.default.member', 'self.profile.read'),
    ('role.default.member', 'self.membership.read'),
    ('role.default.member', 'self.payments.read'),
    ('role.default.member', 'self.attendance.read'),
    ('role.default.member', 'attendance.self');
