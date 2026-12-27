# Frontend contract — what the backend must provide

**Read this with `CLAUDE.md` (your Spring Boot instructions).** `CLAUDE.md` says *how*
to build (tenancy, security, modules, tests). This note says *what* to build so the
existing Flutter frontend can connect with no UI changes. Where they overlap,
`CLAUDE.md` wins on engineering practice; this note is the source of truth for data
shapes, the permission vocabulary, endpoints and business rules the client already
assumes.

The frontend (`../FrontEnd`) is a finished, runnable demo today: simulated sign-in
over persistent local sample data, behind repository interfaces. It talks to storage
only through those interfaces, so your job is to stand up an API that matches the
contract below; the client then swaps its local repositories for HTTP ones. The
exact, authoritative shapes live in the frontend source files listed at the end —
when in doubt, read them.

---

## 1. First milestone (suggested build order)

Vertical slices, each with data + domain rules + authorization + API + tests:

1. **Identity & session** — `POST /auth/login`, `POST /auth/logout`, `GET /me`
   (user + scoped role assignments). Seed the two demo orgs and six sample users so
   the frontend's sign-in works against you.
2. **Workspace** — orgs, branches, gym settings.
3. **Members** — list (scoped + searchable), create, update, archive.
4. **Plans + memberships** — list plans; create & renew terms (server owns the date
   policy in §6).
5. **Payments & dues** — record payment (idempotent); compute dues.
6. **Attendance** — check-in with eligibility + one-per-day guard.
7. **Roles** — list defaults/custom, clone-to-custom, edit custom permissions.
8. **Reports** — the few aggregates in §5.

Enforce tenant/branch scope and permissions from slice 1; it is not a later pass.

---

## 2. Wire formats (non-negotiable)

- **Money**: `{"minorUnits": 150000, "currencyCode": "INR"}` — integer smallest unit
  (paise). Never floats. Never mix currencies without an explicit conversion policy.
- **Calendar dates** (membership start/expiry, payment date): `"YYYY-MM-DD"`, no time,
  no zone. These are gym-local calendar dates.
- **Event timestamps** (attendance, createdAt): UTC ISO-8601, e.g.
  `"2026-12-27T06:00:00.000Z"`. The client displays them in the gym timezone.
- JSON field names are **camelCase**, matching the client DTOs (map DB columns however
  you like). Defaults: currency `INR`, timezone `Asia/Kolkata`.

---

## 3. Data model (JSON as the client expects it)

```jsonc
// AppUser
{ "id": "user.owner", "displayName": "Arjun", "email": "owner@...",
  "isPlatformAdmin": false, "linkedMemberId": null }   // linkedMemberId set for member accounts

// Organization
{ "id": "org.iron", "name": "Iron Harbour Fitness", "settings": { /* GymSettings */ } }

// GymSettings
{ "attendancePolicy": "both",            // both | staffOnly | selfOnly
  "duesActivationPolicy": "allowWithDues",// allowWithDues | requireFullPayment
  "duesPolicyIsProvisional": true,        // true until a human confirms the real default
  "defaultPlanDurationDays": 30,
  "currencyCode": "INR", "timezone": "Asia/Kolkata" }

// Branch
{ "id": "branch.iron.central", "organizationId": "org.iron", "name": "Central", "city": "Bengaluru" }

// Plan
{ "id": "plan.iron.monthly", "organizationId": "org.iron", "name": "Monthly",
  "durationDays": 30, "price": { "minorUnits": 150000, "currencyCode": "INR" }, "isActive": true }

// Member
{ "id": "member.kavya", "organizationId": "org.iron", "branchId": "branch.iron.central",
  "name": "Kavya Nair", "phone": "+91 ...", "email": null, "notes": null,
  "assignedTrainerUserId": "user.trainer",  // scopes a trainer's visibility
  "linkedUserId": "user.member",            // the user account that owns this record
  "archived": false, "createdAtUtc": "2026-08-28T...Z" }

// Membership (a renewal creates a NEW record; never mutate history)
{ "id": "ms.kavya", "memberId": "member.kavya", "organizationId": "...", "branchId": "...",
  "planId": "plan.iron.monthly", "planName": "Monthly",   // snapshot at purchase
  "startDate": "2026-12-27", "expiryDate": "2027-01-15",  // inclusive
  "priceCharged": { "minorUnits": 150000, "currencyCode": "INR" }, "createdAtUtc": "...Z" }

// Payment (a business record; does NOT process money)
{ "id": "pay.kavya", "memberId": "member.kavya", "membershipId": "ms.kavya",
  "organizationId": "...", "branchId": "...",
  "amount": { "minorUnits": 150000, "currencyCode": "INR" },
  "method": "upi",                         // cash | card | upi | bankTransfer
  "date": "2026-12-17", "recordedByUserId": "user.reception", "createdAtUtc": "...Z", "note": null }

// AttendanceRecord
{ "id": "att.1", "memberId": "member.kavya", "organizationId": "...", "branchId": "...",
  "timestampUtc": "2026-12-27T01:30:00Z", "date": "2026-12-27",
  "method": "selfCheckIn",                 // staff | selfCheckIn
  "recordedByUserId": "user.member" }

// Role
{ "id": "role.default.gymOwner", "name": "Gym Owner", "permissions": ["members.read", ...],
  "isProtected": true, "defaultKey": "gymOwner", "organizationId": null, "description": "..." }

// RoleAssignment (binds user -> role within a scope)
{ "userId": "user.manager", "roleId": "role.default.branchManager",
  "scope": { "organizationId": "org.iron", "branchId": "branch.iron.central" } }
//  scope.organizationId null => platform-global; branchId null => organization-wide
```

---

## 4. Authorization model (must be enforced server-side)

Frontend permission checks are a **UI convenience only, not a security boundary.**
Enforce every rule independently: authenticate identity, then check **permission AND
scope AND resource ownership**. Deny by default. Never trust a client-supplied
org/branch id — validate membership and scope.

### Permission catalog (`resource.action`)
```
members.read  members.create  members.update  members.archive
memberships.read  memberships.create  memberships.renew
payments.read  payments.record  payments.correct  dues.read
attendance.read  attendance.record  attendance.self
plans.read  plans.manage
reports.view
staff.manage  roles.read  roles.manage  branches.manage  settings.manage
self.profile.read  self.membership.read  self.payments.read  self.attendance.read
platform.organizations.manage  platform.settings.manage
```
Keep this registry version-controlled (Flyway). **New permissions must NOT auto-grant
to existing custom roles.**

### Default-role → permissions
| Role | Permissions |
| --- | --- |
| **Platform Administrator** | `platform.organizations.manage`, `platform.settings.manage` (no routine member/financial access; not self-registrable) |
| **Gym Owner** | all `members.*`, all `memberships.*`, `payments.read/record/correct`, `dues.read`, `attendance.read/record`, `plans.read/manage`, `reports.view`, `staff.manage`, `roles.read/manage`, `branches.manage`, `settings.manage` |
| **Branch Manager** | `members.read/create/update/archive`, `memberships.read/create/renew`, `payments.read/record`, `dues.read`, `attendance.read/record`, `plans.read`, `reports.view` (**no** `payments.correct`, settings, roles, staff, branches) |
| **Receptionist** | `members.read/create/update`, `memberships.read/create/renew`, `payments.read/record`, `dues.read`, `attendance.read/record`, `plans.read` (**no** archive, reports, corrections) |
| **Trainer** | `members.read`, `memberships.read`, `attendance.read`, `attendance.record` |
| **Member** | `self.profile.read`, `self.membership.read`, `self.payments.read`, `self.attendance.read`, `attendance.self` |

Any action not listed for a role is denied. (Corrections are owner-only by design.)

### Scope & record visibility
- Permissions combine **only within the scope each role was granted in.** Branch-A
  manager + Branch-B trainer ⇒ manager actions at A, only trainer actions at B. An
  org-wide grant applies to all branches of that org; a grant in another org confers
  nothing here.
- **Member data scope** (independent of action perms):
  `none` (platform admin) · `all` (owner/manager/reception; branch-scoped grants see
  only their branch, org-wide sees all) · `assigned` (trainer sees only members whose
  `assignedTrainerUserId` == them) · `selfOnly` (member sees only the member whose
  `linkedUserId` == them). Apply this to list/detail/search/history, not just buttons.
- Protected default roles cannot be edited/deleted by tenants; they can be **cloned**
  into custom roles (org-scoped). Tenants can never obtain platform permissions or
  grant capabilities/scopes they don't hold. Audit all role/permission/assignment
  changes (actor, time, org, scope, before/after).

---

## 5. Endpoints the frontend expects

All responses are scoped to the caller's effective access. Error mapping the client
already handles: **400/422 → validation, 401/403 → permission, 404 → not found,
409 → conflict, 5xx/timeout → storage/unexpected.**

```
POST   /auth/login                  {email,password} -> {user, token}   // demo accepts any pw; replace with real auth
POST   /auth/logout                 -> 204
GET    /me                          -> {user, assignments:[RoleAssignment]}

GET    /orgs/{orgId}                 -> Organization (incl. settings)
PUT    /orgs/{orgId}/settings        GymSettings -> Organization
GET    /orgs/{orgId}/branches        -> [Branch]
GET    /orgs/{orgId}/plans?activeOnly=true -> [Plan]

GET    /orgs/{orgId}/members?branchId=&q=&includeArchived=  -> [Member]   // server filters by scope
POST   /orgs/{orgId}/members         Member(create) -> Member
PUT    /members/{id}                  Member -> Member
POST   /members/{id}/archive          {archived:bool} -> 204

GET    /members/{id}/memberships      -> [Membership]   // most recent first
POST   /members/{id}/memberships      {planId, startDate} -> Membership        // create
POST   /members/{id}/memberships/renew{planId, renewalDate} -> Membership      // server applies §6 policy

GET    /members/{id}/payments         -> [Payment]
GET    /members/{id}/dues             -> Money
POST   /members/{id}/payments         {amount, method, date, membershipId?, note?}
                                       header: Idempotency-Key -> Payment   // 409 on replay

GET    /orgs/{orgId}/attendance?date=&branchId= -> [AttendanceRecord]
POST   /members/{id}/attendance       {method} -> AttendanceRecord          // 409 if already today; 422 if not eligible

GET    /orgs/{orgId}/roles            -> [Role]        // protected defaults + org custom
POST   /orgs/{orgId}/roles            {sourceRoleId, name} -> Role           // clone default -> custom
PUT    /roles/{id}/permissions        {permissions:[...]} -> Role            // custom only; 403 on protected
DELETE /roles/{id}                     -> 204                                 // custom only

GET    /orgs/{orgId}/reports/summary  -> { membersByStatus:{active,expiringSoon,expired,noMembership,archived},
                                           recordedThisMonth: Money,
                                           checkinsLast7Days:[int x7] }
```

---

## 6. Business rules the server must own

The client previews these with the same rules, but the **server is authoritative**.

- **Inclusive expiry:** `expiryDate = startDate + (durationDays - 1)`. A 30-day term
  from Jan 1 expires **Jan 30**; the member may attend on the expiry day.
  `active on date ⇔ startDate ≤ date ≤ expiryDate`.
- **Renewal start:** if `renewalDate ≤ currentExpiry` → new start = `currentExpiry + 1`
  (early/on-time: no paid days lost); else → new start = `renewalDate` (late: do **not**
  back-bill the gap). Example: expiry Jan 10, return Jan 20 → start **Jan 20**. With no
  current term, start on the given date. **Renewal appends a new Membership row**;
  never rewrite history. Snapshot `planName` and `priceCharged` on the term so later
  plan edits don't change past terms.
- **Status** (derive, don't store): `archived` (member archived) > `expired`
  (today > expiry) > `expiringSoon` (0–6 days to expiry, i.e. within 7 inclusive) >
  `active`; `noMembership` when none.
- **Dues** = Σ`priceCharged` over the member's terms − Σ`payments`, clamped at 0.
- **Attendance:** method must be allowed by the gym's `attendancePolicy`
  (`both`/`staffOnly`/`selfOnly`); membership must be active today; **one check-in per
  member per day** (409 on duplicate); self check-in only by the member themselves.
- **Plan duration** is configurable (default 30 days); it is *days*, not calendar months.
- **Unpaid-dues activation** is a per-gym setting (`allowWithDues` | `requireFullPayment`).
  It is currently **provisional** (`duesPolicyIsProvisional: true`) — expose it, do NOT
  hardcode a global rule; the real default is an open product decision pending the owner.
- India defaults: INR, Asia/Kolkata.

---

## 7. Source of truth (read these in `../FrontEnd`)

- Entities & JSON: `lib/features/*/domain/*.dart` (each has `toJson`/`fromJson`).
- Permissions + default roles: `lib/features/access/domain/permissions.dart`,
  `role.dart`, `access_controller.dart`, `scope.dart`.
- Date/dues/attendance rules: `lib/features/memberships/domain/membership_policy.dart`,
  `lib/data/repositories/local_repositories.dart`.
- Money/time value objects: `lib/core/money/money.dart`, `lib/core/time/`.
- Seed data (mirror it so the demo client works against you):
  `lib/data/seed.dart` — orgs `org.iron`/`org.pulse`, six users
  (`user.admin/owner/manager/reception/trainer/member`), plans, members.
- The client-side wiring guide (how it swaps to HTTP): `../FrontEnd/docs/backend-integration.md`.
- Product decisions & policies: `../FrontEnd/docs/knowledge/`.
