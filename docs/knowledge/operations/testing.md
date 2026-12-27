# Testing

**Status: the full backlog is implemented (102 tests). The CLAUDE.md §12 regression matrix
is covered, including role assignment + last-owner protection, injected `Clock`, the broken
module cycle, forced transaction rollback, a true migration upgrade, and a generated OpenAPI
contract. The only remaining item is a product decision, not a test gap — see "Still open".**
This note is the source of truth for what is and isn't covered.

## Current suite (102 tests, all passing)

Run: `./gradlew test` (needs Docker — see [local development](local-development.md)).

### Unit (no Spring, no database)

- **`memberships/domain/MembershipPolicyTest`** (9) — inclusive expiry, early vs late
  renewal start-date policy, active-on-date, leap-year boundary.
- **`authorization/application/AccessContextTest`** (15) — the authoritative deny-by-default
  decisions in isolation: `can`/`canAny`/`require*`, `requireOrgMembership` (member vs
  outsider vs platform admin), `canActOnBranch`/`requireBranch` (org-wide vs branch-scoped),
  and `canSeeMember` across all four `MemberDataScope` values incl. branch-leak guards.
- **`authorization/application/AccessServiceTest`** (8, Mockito) — `forUserInOrg` policy
  resolution: unknown user → 401; org-wide owner reach; a grant in another org confers
  nothing; branch grants don't combine across branches; permission union + scope max across
  roles; custom role without `members.read` → NONE scope; platform grant ≠ org membership;
  `organizationsForUser` filtering/dedup.

### Integration (real PostgreSQL + RLS via Testcontainers, base `support/AbstractPostgresTest`)

- **`integration/GymApiIntegrationTest`** (11) — login + `/me` scoped assignments;
  cross-tenant read block (403); member data scope (all/assigned/self); enroll; renew; dues;
  idempotent payment replay **and different-payload 409**; attendance duplicate-day 409;
  role clone + protected-role guard + anti-escalation; reports summary.
- **`integration/RlsIsolationTest`** (7) — PostgreSQL row-level security as the restricted
  `gym_app` role, previously only hand-verified in psql: fail-closed read (unset context →
  0 rows) and insert; a bound tenant sees only its own rows; WITH CHECK rejects a
  cross-tenant INSERT and a cross-tenant UPDATE re-tag; a USING-hidden cross-tenant UPDATE
  affects 0 rows. Runs on raw, rolled-back JDBC transactions so the seed is untouched.
- **`integration/CrossTenantWriteTest`** (4) — tenant-scoped *write* negatives: create in a
  foreign org (403); create pointing at another org's branch (400); branch-scoped
  receptionist writing to a sibling branch (403); mutating an unreachable member (404).
- **`integration/ConcurrentRenewalTest`** (1) — two renewals racing the member
  `SELECT … FOR UPDATE` lock produce three contiguous, non-overlapping terms (no duplicate
  paid days).
- **`integration/NegativeAuthorizationTest`** (8) — per-module auth matrix: every protected
  endpoint rejects the unauthenticated (401) and a garbage token; under-privileged callers
  denied (403) for settings.manage, roles.read/manage, plans.read, reports.view,
  payments.record and self-only member data scope.
- **`integration/RequestValidationTest`** (7) — negative money (400), non-ISO currency (400),
  unknown payment/attendance method (400), malformed JSON body (stable 400 not 500), illegal
  Idempotency-Key (400, nothing recorded), and mass-assignment: update ignores id /
  organizationId / ownership.
- **`integration/MultiRoleScopeTest`** (2) — Meera (Branch Manager @central + Trainer @east):
  ALL-scope visibility only at central; `members.create` earned at central cannot be used at
  east (scopes combine within scope only).
- **`integration/RevocationTest`** (1) — deleting a grant denies the next request made with a
  token minted before revocation (permissions re-resolved per request, not from the JWT).
- **`integration/RoleAssignmentTest`** (8) — grant/revoke flow (`roles.assign`): owner grants
  a scoped role, it lists, then revokes; a caller without `roles.assign` denied (403); a
  platform role never assignable (403); a branch outside the org (400) and an unknown user
  (400); a duplicate grant in the same scope → 409 `ASSIGNMENT_EXISTS`; **last owner cannot
  be revoked** → 409 `OWNER_REQUIRED`; unauthenticated → 401.
- **`integration/AuditAtomicityTest`** (3) — audit joins the caller's tx (`MANDATORY`):
  commits with it, rolls back with it, and is refused outside a transaction.
- **`integration/ApiContractTest`** (5) — pins field names, nesting, money shape
  (`minorUnits`+`currencyCode`) and the five `MembershipStatus` tokens for the Flutter wire
  contract.
- **`integration/OpenApiContractTest`** (2) — the generated `/v3/api-docs` document is served
  only to an authenticated caller and still describes the key paths (`/auth/login`,
  `/orgs/{orgId}/members`, `/orgs/{orgId}/assignments`, `/assignments/{id}`, `/orgs/{orgId}/roles`)
  and DTO schemas (`MemberDto`, `RoleAssignmentDto`, `MoneyDto`).
- **`integration/ClockInjectionTest`** (2) — with a fixed `Clock` bean, a created member's
  `createdAtUtc` is pinned to the clock, and an attendance check-in's business `date` uses the
  gym's IST timezone (not the clock's UTC date) — proving the injected clock drives both event
  timestamps and calendar derivations.
- **`integration/TransactionRollbackTest`** (1) — a forced failure after a member row and its
  audit row are written in one transaction rolls back both (asserts the rows exist mid-tx, then
  are gone) — no partial state, single boundary.
- **`integration/MigrationUpgradeTest`** (1) — migrates an isolated database to V4, writes rows
  a running deployment would hold, then applies V5: the legacy rows survive and the new
  `roles.assign` permission/grant appear (data retention through a real upgrade, not a fresh install).
- **`integration/LogRedactionTest`** (1) — member/payment operations with PII log the safe
  business events but never the member name, phone, note or bearer token.

### Architecture (ArchUnit, no database)

- **`architecture/ArchitectureTest`** (6) — domain independent of web + api; no JPA in the
  api layer; `shared` depends on no feature module; controllers are depended on by no one; and
  **feature slices are free of cycles** (the `identity`↔`authorization` and
  `authorization`↔`organizations` cycles were broken by one-directional SPIs).

This covers the headline isolation/scope rules, the happy path, the highest-blast-radius
security & concurrency invariants, per-module negative auth, validation, multi-role scoping,
revocation, role assignment + last-owner protection, injected-clock timestamp/timezone
derivation, transaction rollback, migration upgrade, audit atomicity, log redaction, the wire
contract + generated OpenAPI, and acyclic module boundaries.

## Backlog status

### Phase 1 — security + concurrency — DONE
`AccessContextTest`, `AccessServiceTest`, `RlsIsolationTest`, `CrossTenantWriteTest`,
`ConcurrentRenewalTest`; idempotency-409 in `GymApiIntegrationTest`. Last-owner protection
now implemented and covered by `RoleAssignmentTest` (409 `OWNER_REQUIRED`, owner grants
locked `FOR UPDATE`).

### Phase 2 — per-module negative auth + boundaries — DONE
`NegativeAuthorizationTest` (401/403 across identity, authorization, organizations, plans,
payments, attendance, reports) and `ArchitectureTest` (ArchUnit).

### Phase 3 — remaining §12 edge cases — DONE
`MultiRoleScopeTest`, `RevocationTest`, `RequestValidationTest` (mass-assignment + invalid
money), `AuditAtomicityTest`, `LogRedactionTest`, `ApiContractTest`; leap-year/date boundaries
in `MembershipPolicyTest`.

### Phase 4 — feature + tooling completion — DONE
- Role assignment + last-owner protection — `RoleAssignmentTest`.
- Injected `Clock` across every service (`TimeConfig`) — `ClockInjectionTest`.
- Module cycle broken (`UserDirectory`, `BranchDirectory` SPIs) + free-of-cycles ArchUnit rule.
- Forced mid-transaction rollback — `TransactionRollbackTest`.
- True migration upgrade with existing data — `MigrationUpgradeTest`.
- Generated OpenAPI contract (springdoc) — `OpenApiContractTest`.

### Still open (product decision, not a test gap)

- **API path versioning.** CLAUDE.md §9 suggests starting under `/api/v1`; the endpoints are
  currently unversioned (`/orgs/...`, `/members/...`). Moving them is a breaking change to the
  published Flutter contract, so it needs product sign-off and a coordinated client change —
  not something to do silently. The generated OpenAPI document now makes the current contract
  explicit, and a schema-diff gate can be layered on once the versioning decision is made.

Related: [authorization](../architecture/authorization.md) ·
[tenant isolation](../architecture/tenant-isolation.md) ·
[membership lifecycle](../data/membership-lifecycle.md) · [known issues](../known-issues.md).
