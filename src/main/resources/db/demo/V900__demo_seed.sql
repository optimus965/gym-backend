-- Demo seed mirroring the frontend's seed.dart, so the finished demo client
-- (two organizations, six sample accounts, varied membership status) works
-- against this backend. Applied only when the 'db/demo' Flyway location is on
-- the path (local and test profiles). Dates are relative to the seed day so
-- derived statuses (active / expiringSoon / expired) stay correct.
--
-- Runs as the privileged Flyway role (superuser / BYPASSRLS), so RLS does not
-- block these cross-organization inserts.

-- ---- Organizations & branches ---------------------------------------------
INSERT INTO organizations (id, name, attendance_policy) VALUES
    ('org.iron',  'Iron Harbour Fitness', 'both'),
    ('org.pulse', 'Pulse Studio',         'staffOnly');

INSERT INTO branches (id, organization_id, name, city) VALUES
    ('branch.iron.central', 'org.iron',  'Central',  'Bengaluru'),
    ('branch.iron.east',    'org.iron',  'Eastside', 'Bengaluru'),
    ('branch.pulse.main',   'org.pulse', 'Main',     'Mumbai');

-- ---- Plans -----------------------------------------------------------------
INSERT INTO plans (id, organization_id, name, duration_days, price_minor_units, price_currency) VALUES
    ('plan.iron.monthly',   'org.iron',  'Monthly',   30,  150000, 'INR'),
    ('plan.iron.quarterly', 'org.iron',  'Quarterly', 90,  400000, 'INR'),
    ('plan.iron.annual',    'org.iron',  'Annual',    365, 1400000, 'INR'),
    ('plan.pulse.monthly',  'org.pulse', 'Monthly',   30,  220000, 'INR');

-- ---- Users -----------------------------------------------------------------
INSERT INTO users (id, display_name, email, is_platform_admin, linked_member_id) VALUES
    ('user.admin',     'Priya (Platform Admin)',       'admin@demo.gymdesk',     TRUE,  NULL),
    ('user.owner',     'Arjun (Owner)',                'owner@demo.gymdesk',     FALSE, NULL),
    ('user.manager',   'Meera (Manager + Trainer)',    'manager@demo.gymdesk',   FALSE, NULL),
    ('user.reception', 'Sanjay (Receptionist)',        'reception@demo.gymdesk', FALSE, NULL),
    ('user.trainer',   'Dev (Trainer)',                'trainer@demo.gymdesk',   FALSE, NULL),
    ('user.member',    'Kavya (Member)',               'member@demo.gymdesk',    FALSE, 'member.kavya');

-- ---- Role assignments (scoped) --------------------------------------------
INSERT INTO user_roles (id, user_id, role_id, organization_id, branch_id) VALUES
    ('ur.admin',            'user.admin',     'role.default.platformAdministrator', NULL,       NULL),
    ('ur.owner',            'user.owner',     'role.default.gymOwner',              'org.iron', NULL),
    ('ur.manager.central',  'user.manager',   'role.default.branchManager',         'org.iron', 'branch.iron.central'),
    ('ur.manager.east',     'user.manager',   'role.default.trainer',               'org.iron', 'branch.iron.east'),
    ('ur.reception.central','user.reception', 'role.default.receptionist',          'org.iron', 'branch.iron.central'),
    ('ur.trainer.central',  'user.trainer',   'role.default.trainer',               'org.iron', 'branch.iron.central'),
    ('ur.member.central',   'user.member',    'role.default.member',                'org.iron', 'branch.iron.central');

-- ---- Members ---------------------------------------------------------------
INSERT INTO members
    (id, organization_id, branch_id, name, phone, email, notes, assigned_trainer_user_id, linked_user_id, archived, created_at_utc) VALUES
    ('member.kavya',  'org.iron', 'branch.iron.central', 'Kavya Nair',  '+91 90000 00001', NULL, NULL,                   'user.trainer', 'user.member', FALSE, now() - interval '120 day'),
    ('member.rohan',  'org.iron', 'branch.iron.central', 'Rohan Shah',  '+91 90000 00002', NULL, NULL,                   'user.trainer', NULL,          FALSE, now() - interval '120 day'),
    ('member.ananya', 'org.iron', 'branch.iron.central', 'Ananya Rao',  '+91 90000 00003', NULL, NULL,                   NULL,           NULL,          FALSE, now() - interval '120 day'),
    ('member.vikram', 'org.iron', 'branch.iron.central', 'Vikram Iyer', '+91 90000 00004', NULL, NULL,                   NULL,           NULL,          FALSE, now() - interval '120 day'),
    ('member.neha',   'org.iron', 'branch.iron.central', 'Neha Gupta',  '+91 90000 00005', NULL, 'Prefers morning slots', NULL,          NULL,          FALSE, now() - interval '120 day'),
    ('member.sameer', 'org.iron', 'branch.iron.east',    'Sameer Khan', '+91 90000 00006', NULL, NULL,                   NULL,           NULL,          FALSE, now() - interval '120 day'),
    ('member.divya',  'org.iron', 'branch.iron.east',    'Divya Menon', '+91 90000 00007', NULL, NULL,                   NULL,           NULL,          FALSE, now() - interval '120 day'),
    ('member.old',    'org.iron', 'branch.iron.central', 'Harish Das (archived)', '+91 90000 00008', NULL, NULL,         NULL,           NULL,          TRUE,  now() - interval '120 day');

-- ---- Memberships (varied status relative to the seed day) -----------------
-- expiry = today + expiresInDays ; start = expiry - (durationDays - 1)
INSERT INTO memberships
    (id, member_id, organization_id, branch_id, plan_id, plan_name, start_date, expiry_date, price_minor_units, price_currency, created_at_utc) VALUES
    ('ms.kavya',  'member.kavya',  'org.iron', 'branch.iron.central', 'plan.iron.monthly',   'Monthly',   (CURRENT_DATE + 20) - 29, CURRENT_DATE + 20, 150000, 'INR', now() - interval '10 day'),
    ('ms.rohan',  'member.rohan',  'org.iron', 'branch.iron.central', 'plan.iron.monthly',   'Monthly',   (CURRENT_DATE + 3)  - 29, CURRENT_DATE + 3,  150000, 'INR', now() - interval '27 day'),
    ('ms.ananya', 'member.ananya', 'org.iron', 'branch.iron.central', 'plan.iron.monthly',   'Monthly',   (CURRENT_DATE - 10) - 29, CURRENT_DATE - 10, 150000, 'INR', now() - interval '40 day'),
    ('ms.vikram', 'member.vikram', 'org.iron', 'branch.iron.central', 'plan.iron.quarterly', 'Quarterly', (CURRENT_DATE + 55) - 89, CURRENT_DATE + 55, 400000, 'INR', now() - interval '35 day'),
    ('ms.sameer', 'member.sameer', 'org.iron', 'branch.iron.east',    'plan.iron.monthly',   'Monthly',   (CURRENT_DATE + 12) - 29, CURRENT_DATE + 12, 150000, 'INR', now() - interval '18 day'),
    ('ms.divya',  'member.divya',  'org.iron', 'branch.iron.east',    'plan.iron.monthly',   'Monthly',   (CURRENT_DATE + 1)  - 29, CURRENT_DATE + 1,  150000, 'INR', now() - interval '29 day');

-- ---- Payments (some partial -> dues) --------------------------------------
INSERT INTO payments
    (id, member_id, membership_id, organization_id, branch_id, amount_minor_units, amount_currency, method, date, recorded_by_user_id, created_at_utc, note) VALUES
    ('pay.kavya',  'member.kavya',  'ms.kavya',  'org.iron', 'branch.iron.central', 150000, 'INR', 'upi',  CURRENT_DATE - 10, 'user.reception', now() - interval '10 day', NULL),
    ('pay.rohan',  'member.rohan',  'ms.rohan',  'org.iron', 'branch.iron.central', 100000, 'INR', 'cash', CURRENT_DATE - 27, 'user.reception', now() - interval '27 day', NULL),
    ('pay.ananya', 'member.ananya', 'ms.ananya', 'org.iron', 'branch.iron.central', 150000, 'INR', 'card', CURRENT_DATE - 40, 'user.reception', now() - interval '40 day', NULL),
    ('pay.vikram', 'member.vikram', 'ms.vikram', 'org.iron', 'branch.iron.central', 200000, 'INR', 'upi',  CURRENT_DATE - 35, 'user.reception', now() - interval '35 day', NULL),
    ('pay.sameer', 'member.sameer', 'ms.sameer', 'org.iron', 'branch.iron.east',    150000, 'INR', 'cash', CURRENT_DATE - 18, 'user.reception', now() - interval '18 day', NULL),
    ('pay.divya',  'member.divya',  'ms.divya',  'org.iron', 'branch.iron.east',    150000, 'INR', 'upi',  CURRENT_DATE - 29, 'user.reception', now() - interval '29 day', NULL);

-- ---- Attendance (today + recent days) -------------------------------------
-- timestamp_utc approximates DateTime.utc(date, hour) - 05:30 (gym-local hour).
INSERT INTO attendance
    (id, member_id, organization_id, branch_id, timestamp_utc, date, method, recorded_by_user_id) VALUES
    ('att.1',  'member.kavya',  'org.iron', 'branch.iron.central', (((CURRENT_DATE - 0)::timestamp + time '07:00') - interval '5 hours 30 minutes') AT TIME ZONE 'UTC', CURRENT_DATE - 0, 'selfCheckIn', 'user.member'),
    ('att.2',  'member.rohan',  'org.iron', 'branch.iron.central', (((CURRENT_DATE - 0)::timestamp + time '08:00') - interval '5 hours 30 minutes') AT TIME ZONE 'UTC', CURRENT_DATE - 0, 'staff',       'user.reception'),
    ('att.3',  'member.vikram', 'org.iron', 'branch.iron.central', (((CURRENT_DATE - 0)::timestamp + time '18:00') - interval '5 hours 30 minutes') AT TIME ZONE 'UTC', CURRENT_DATE - 0, 'staff',       'user.reception'),
    ('att.4',  'member.kavya',  'org.iron', 'branch.iron.central', (((CURRENT_DATE - 1)::timestamp + time '07:00') - interval '5 hours 30 minutes') AT TIME ZONE 'UTC', CURRENT_DATE - 1, 'selfCheckIn', 'user.member'),
    ('att.5',  'member.rohan',  'org.iron', 'branch.iron.central', (((CURRENT_DATE - 1)::timestamp + time '08:00') - interval '5 hours 30 minutes') AT TIME ZONE 'UTC', CURRENT_DATE - 1, 'staff',       'user.trainer'),
    ('att.6',  'member.kavya',  'org.iron', 'branch.iron.central', (((CURRENT_DATE - 2)::timestamp + time '07:00') - interval '5 hours 30 minutes') AT TIME ZONE 'UTC', CURRENT_DATE - 2, 'selfCheckIn', 'user.member'),
    ('att.7',  'member.sameer', 'org.iron', 'branch.iron.east',    (((CURRENT_DATE - 0)::timestamp + time '09:00') - interval '5 hours 30 minutes') AT TIME ZONE 'UTC', CURRENT_DATE - 0, 'staff',       'user.manager'),
    ('att.8',  'member.vikram', 'org.iron', 'branch.iron.central', (((CURRENT_DATE - 3)::timestamp + time '19:00') - interval '5 hours 30 minutes') AT TIME ZONE 'UTC', CURRENT_DATE - 3, 'staff',       'user.reception'),
    ('att.9',  'member.ananya', 'org.iron', 'branch.iron.central', (((CURRENT_DATE - 4)::timestamp + time '10:00') - interval '5 hours 30 minutes') AT TIME ZONE 'UTC', CURRENT_DATE - 4, 'staff',       'user.reception'),
    ('att.10', 'member.kavya',  'org.iron', 'branch.iron.central', (((CURRENT_DATE - 5)::timestamp + time '07:00') - interval '5 hours 30 minutes') AT TIME ZONE 'UTC', CURRENT_DATE - 5, 'selfCheckIn', 'user.member');
