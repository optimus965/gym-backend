# Onboarding (self-service)

**Status: implemented (owner spine).** `com.gymdesk.organizations` (orchestration),
with an `identity` SPI implementation and an `authorization` bootstrap. CLAUDE.md slice #1.

Any Cognito-authenticated user can bring a new gym into existence with no platform-admin
involvement. See [ADR-0005](../decisions/ADR-0005-cognito-auth.md) for the decision.

## Endpoints
- `POST /orgs` — create an organization and become its owner. Body: `name`,
  `ownerDisplayName`, `ownerEmail`, `firstBranchName`, `firstBranchCity?`, `currencyCode?`
  (ISO, defaults INR), `timezone?` (IANA, defaults Asia/Kolkata). `201` → `OrganizationDto`.
  Any authenticated user may call it (no prior grant needed).
- `POST /orgs/{orgId}/branches` — add a branch; requires `branches.manage`. `201` → `BranchDto`.
- `GET /me` — tolerates a not-yet-onboarded caller: returns the token identity (id = Cognito
  `sub`) and an **empty** `assignments` list, so the client routes into onboarding.

## Atomicity (the important invariant)
`OnboardingService.createOrganization` runs in **one transaction** (CLAUDE.md: "organization
creation and owner-role assignment must be atomic"):
1. `AccountProvisioning.ensureAccount(sub, email, name)` — JIT-create the global user row
   (idempotent).
2. `TenantSession.bind(newOrgId)` **before** inserting — the `organizations`/`branches` tables
   enforce RLS `WITH CHECK (org id = current tenant)`, so the bound context must match.
3. Create `OrganizationEntity` + `GymSettings` (currency/timezone fixed here) + first branch.
4. `RoleService.bootstrapOrganizationOwner(sub, orgId)` — grant the protected Gym Owner role
   org-wide. This is **not** a delegated grant: it deliberately skips the
   `roles.assign`/anti-escalation checks (a self-onboarding user has nothing to delegate),
   and is onboarding-only. See [authorization](../architecture/authorization.md).
5. Audit `organization.created` + `organization.owner.bootstrapped`.

Any failure rolls the whole thing back — no half-created tenant.

## Module boundaries
Onboarding lives in `organizations` but must create a user (identity) and a grant
(authorization). It provisions the user through the `AccountProvisioning` SPI **declared in
organizations, implemented by `identity.IdentityAccountProvisioning`** — mirroring
[`BranchDirectory`/`UserDirectory`](../architecture/modular-monolith.md). The owner grant goes
through `authorization`. Dependency edges stay a DAG (`identity → organizations →
authorization`), ArchUnit-enforced.

## Tested
`OnboardingTest`: unprovisioned `/me` is empty; create-org makes the caller owner org-wide and
lets them add branches; a different fresh user is denied (403) — onboarding is tenant-isolated.

## Deferred (later slices)
Staff invitations, member join-codes / QR, resumable multi-step wizard state + progress,
explicit ownership-transfer endpoint. See [known issues](../known-issues.md).

Related: [organizations & workspace](organizations.md), [roles](roles.md),
[tenant isolation](../architecture/tenant-isolation.md).
