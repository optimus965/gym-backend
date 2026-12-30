# Known issues & follow-ups

Honest record of gaps and deferred decisions. No secrets or PII here. For the overall
build status snapshot, see [INDEX](INDEX.md#build-status). This note separates **decisions
that need the product owner** from **work that is understood but deferred**.

## Decisions needed from the product owner

These are blocked on a call from you, not on engineering — a future session should ask
before acting on any of them (they change approved scope or a published contract, CLAUDE.md §1).

1. **API path versioning.** Endpoints are currently unversioned (`/orgs/...`, `/members/...`)
   rather than under `/api/v1` (CLAUDE.md §9). Adding a version prefix is a **breaking change**
   to the published Flutter contract and needs a coordinated client change. The generated
   OpenAPI document (`/v3/api-docs`) now makes the current contract explicit. Decide: version
   now (before more clients ship) or stay unversioned for the demo.
2. **Unpaid-dues activation policy default** (`duesPolicyIsProvisional=true`). Whether a new
   member with outstanding dues counts as active is exposed per-gym and not hardcoded; the
   sensible global default for a new org is still your call.
3. **Dedicated ownership-transfer endpoint?** Transfer is currently implicit (assign Gym Owner
   to another user, then revoke the old owner — the last-owner guard permits this safely). A
   single atomic "transfer ownership" operation is an optional refinement — build it only if
   the product wants one explicit action.

_Resolved: authentication productionization — decided AWS Cognito (OIDC),
[ADR-0005](decisions/ADR-0005-cognito-auth.md). Self-service onboarding (create org + first
branch + atomic owner grant) is now implemented, see [onboarding](features/onboarding.md)._

## Pre-production hardening (work understood; no decision needed)

- **Provision the Cognito user pool + AWS infra.** The app validates `COGNITO_ISSUER_URI`
  tokens and fails fast without it; create the pool + app client (PKCE, no secret), set the
  env vars, and build the deploy (container, RDS with the restricted RLS role, secrets in SSM
  Parameter Store). Refresh-token rotation/revocation is handled by Cognito; `/auth/logout` is a
  client-side token discard. Deploy target is a single EC2 instance via SSM — see
  [deployment](operations/deployment.md).
- **TLS termination — DONE (Caddy).** HTTPS is terminated by a Caddy container on the instance
  (automatic Let's Encrypt), proxying to the app on `localhost:8080`; the app no longer exposes 8080
  publicly. Hostname defaults to a free `<ip>.sslip.io` and is swappable to an owned domain via SSM
  `/gym-backend/DOMAIN`. See [deployment → TLS/HTTPS](operations/deployment.md). **Follow-up:** move
  off sslip.io to an owned domain before a public App Store / Play Store launch.
- **Remove temporary deploy diagnostics.** The CI/CD workflow has a temporary "Debug OIDC claims"
  step and `deploy/deploy.sh` has names-only Parameter Store echo lines, added while debugging the
  first deploy (see [deployment troubleshooting log](operations/deployment.md)). Remove both once
  the deploy is stable.
- **Rate limiting** on sensitive/expensive endpoints is not yet implemented (CLAUDE.md §7).
- **Deferred onboarding slices:** staff invitations, member join-codes / QR, resumable
  multi-step wizard state, explicit ownership-transfer endpoint. See
  [onboarding](features/onboarding.md).

## Deferred engineering (roadmap)

- **Tracing export.** Micrometer Observation + Actuator are in; the OTLP bridge was removed
  to avoid exporting to a non-existent collector. Wire a collector + exporter when available.
  See [observability](operations/observability.md).
- **Request-summary logging & metrics.** Business events are logged; add a per-request
  summary (method, route template, status, duration) and latency/pool metrics.
- **Platform admin surface.** Platform administration endpoints are out of the current
  frontend contract; only the role + identity exist. No routine tenant access by design.
- **`MEMBERSHIP_RENEWAL_CONFLICT`** code is defined and renewals are serialized with a
  pessimistic lock; an explicit optimistic-conflict path is reserved but not surfaced.

## Resolved (previously open)

- **Module cycle `identity` ↔ `authorization`** — broken via the `UserDirectory` SPI (declared
  in authorization, implemented by identity). The later `authorization` ↔ `organizations` edge
  (role-assignment branch validation) was broken the same way with `BranchDirectory`. A
  free-of-cycles ArchUnit rule now enforces this.
- **Injected `Clock`** — `TimeConfig` provides a `Clock` bean (`systemUTC`); every service uses
  it instead of `Instant.now()` / `LocalDate.now(zone)`. Pinned in `ClockInjectionTest`.
- **Role assignment / revocation + last-owner protection** — implemented (`roles.assign`,
  assignment endpoints, 409 `OWNER_REQUIRED` with owner-row locking).

## Test coverage

The current suite (104 tests) covers the critical path and the full §12 matrix, plus
self-service onboarding (`OnboardingTest`): the
`AccessService`/`AccessContext` evaluator, RLS fail-closed + WITH CHECK, cross-tenant writes,
concurrent renewal, idempotency 409, per-module negative auth, acyclic ArchUnit module
boundaries, multi-role scoping, revocation on an active session, role assignment + last-owner
protection, injected-clock timestamp/timezone derivation, forced transaction rollback,
migration upgrade with existing data, input/money validation, mass-assignment resistance,
audit atomicity, log redaction, the Flutter wire contract and the generated OpenAPI document.
The one remaining item (API path versioning) is a product decision, not a test gap — see
"Still open" in [testing](operations/testing.md).

## Environment notes

- Requires Docker Engine whose API supports `1.44`+. `build.gradle` pins `api.version=1.44`
  and auto-detects the Docker Desktop/Colima socket so Testcontainers works on Docker 29+.
