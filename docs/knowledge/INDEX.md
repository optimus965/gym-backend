# Knowledge index

Entry point for the backend knowledge graph. Follow only the links relevant to your task.
Documentation is a navigation aid; the code and migrations are the source of truth.

## Product map

Multi-tenant SaaS for gym organizations (tenants), each with branches. Serves the Flutter
app in `../FrontEnd`. Contract: [`FRONTEND_CONTRACT.md`](../../FRONTEND_CONTRACT.md).
Slices: identity/session, workspace (orgs/branches/settings), members, plans/memberships,
payments/dues, attendance, roles, reports.

## Build status

_Snapshot for a future session — details behind the links. Last updated 2026-12-28._

**Built & tested (104 tests, `./gradlew check` green).** All core slices are implemented end
to end: identity/`/me`, **self-service onboarding** (create org + first branch + atomic Gym
Owner grant, create more branches), org/branch/settings, members (scoped directory), plans,
memberships + renewal, payments + dues (idempotent), attendance (policy + one-per-day), roles
(clone/edit/delete), **role assignment + last-owner protection**, and scoped reports. Tenant
isolation is enforced by scoped queries **and** PostgreSQL RLS; authorization is a central
`AccessService`/`AccessContext` evaluator; an injected `Clock` drives all time; feature
modules are **acyclic** (ArchUnit-enforced); a generated OpenAPI doc is served at
`/v3/api-docs`. Full matrix: [testing](operations/testing.md).

**Authentication: AWS Cognito (OIDC).** The backend is a pure OAuth2 Resource Server — it
validates Cognito JWTs against the pool JWKS and issues no tokens. The demo any-password login
is removed. See [ADR-0005](decisions/ADR-0005-cognito-auth.md) and
[onboarding](features/onboarding.md). Requires `COGNITO_ISSUER_URI` (+ `COGNITO_CLIENT_ID`)
in every environment; the app fails fast without the issuer.

**Pending — needs a decision from the product owner (do not act without asking):** API path
versioning (`/api/v1`), the default unpaid-dues activation policy, and whether to add an
explicit ownership-transfer endpoint. See
[decisions needed](known-issues.md#decisions-needed-from-the-product-owner).

**Pending — understood work, no decision needed:** provision the Cognito user pool + infra
(AWS), rate limiting, staff invitations / member join-codes & QR (deferred onboarding slice),
tracing export, per-request summary logging/metrics, platform-admin surface. See
[known issues](known-issues.md).

## Architecture

- [Modular monolith](architecture/modular-monolith.md) — modules, boundaries, layering.
- [Tenant isolation](architecture/tenant-isolation.md) — org/branch scope, RLS, DB roles.
- [Authorization](architecture/authorization.md) — permissions, scope, data visibility.

## Features

- [Onboarding (self-service)](features/onboarding.md)
- [Organizations & workspace](features/organizations.md)
- [Members](features/members.md)
- [Memberships](features/memberships.md) → [membership lifecycle](data/membership-lifecycle.md)
- [Payments & dues](features/payments.md)
- [Attendance](features/attendance.md)
- [Roles](features/roles.md)
- [Reports](features/reports.md)

## Data & contracts

- [Schema](data/schema.md)
- [Data invariants & concurrency](data/invariants-and-concurrency.md) — optimistic locking, constraints, write-skew
- [Membership lifecycle](data/membership-lifecycle.md)
- [API conventions](contracts/api-conventions.md)
- [Error catalog](contracts/error-catalog.md)

## Operations

- [Observability](operations/observability.md)
- [Local development](operations/local-development.md)
- [Deployment (CI/CD → EC2 via SSM)](operations/deployment.md)
- [Testing](operations/testing.md) — current coverage + prioritised backlog

## Decisions

- [ADR-0001: Architecture & stack](decisions/ADR-0001-architecture.md)
- [ADR-0002: Demo auth, OIDC-ready](decisions/ADR-0002-auth.md) — superseded by ADR-0005
- [ADR-0003: Row-level security now](decisions/ADR-0003-row-level-security.md)
- [ADR-0004: Module SPIs, injected Clock, generated OpenAPI](decisions/ADR-0004-module-boundaries-clock-openapi.md)
- [ADR-0005: AWS Cognito auth + self-service onboarding](decisions/ADR-0005-cognito-auth.md)

## Status

- [Known issues & follow-ups](known-issues.md)
