# Modular monolith

**Status: implemented.**

One Spring Boot deployment over one PostgreSQL database, organised into feature modules
under `com.gymdesk.*`. No distributed infrastructure (no Kafka/Redis/K8s) — deliberate
starting architecture.

## Modules

| Module | Package | Responsibility |
| --- | --- | --- |
| identity | `com.gymdesk.identity` | users, sign-in/session (`/auth`, `/me`) |
| authorization | `com.gymdesk.authorization` | permission catalog, roles, assignments, policy evaluation, audit |
| organizations | `com.gymdesk.organizations` | orgs, branches, gym settings |
| plans | `com.gymdesk.plans` | membership plans (read) |
| members | `com.gymdesk.members` | member directory |
| memberships | `com.gymdesk.memberships` | terms, renewal, date policy |
| payments | `com.gymdesk.payments` | payment records, dues, idempotency |
| attendance | `com.gymdesk.attendance` | check-ins |
| reports | `com.gymdesk.reports` | scoped read-model aggregations |
| shared | `com.gymdesk.shared` | error handling, money DTO, correlation, config |
| security | `com.gymdesk.security` | JWT issue/validate, principal |
| tenant | `com.gymdesk.tenant` | RLS tenant-context binding |

## Layering within a module

`api` (controllers + DTOs) → `application` (services: orchestration, authorization,
transactions) → `domain` (entities, repositories, policies). Controllers only translate
HTTP; business logic never lives in controllers, repositories or filters. JPA entities are
never exposed as API models — every response is an explicit DTO.

## Cross-module boundaries

Modules call each other only through published application services, never another
module's repositories/entities:

- `members` exposes [`MemberLocator`](../features/members.md) (resolve a member by id +
  bind tenant) and `MemberQueries` (report projections).
- `memberships` exposes `MembershipQueries` (dues totals, active-on-date, report expiries).
- `organizations` exposes `OrganizationQueries` (settings view).
- `payments` exposes `PaymentQueries`; `attendance` exposes `AttendanceQueries`.
- `reports` consumes those query services; it does not touch other modules' repositories.

### Inverted dependencies (SPIs) to stay acyclic

When module A needs a fact from module B but B already depends on A, A declares a small
**SPI interface** and B implements it — so the compile-time edge runs one way only:

- `authorization` declares `UserDirectory` (user's linked member + platform flag);
  `identity` implements it. This removed the old `authorization → identity` edge (identity
  already depends on authorization for access checks).
- `authorization` declares `BranchDirectory` (does a branch belong to an org?);
  `organizations` implements it. Keeps role-assignment branch validation from creating an
  `authorization → organizations` cycle.

`ArchitectureTest.featureSlicesAreFreeOfCycles` (ArchUnit) enforces that no feature slices
form a cycle. See [testing](../operations/testing.md).

Related: [tenant isolation](tenant-isolation.md) · [authorization](authorization.md).
