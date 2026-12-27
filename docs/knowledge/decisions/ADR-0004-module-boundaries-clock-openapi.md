# ADR-0004: Acyclic module SPIs, injected Clock, generated OpenAPI

**Status: accepted (2026-12-27).**

## Context
Closing the test backlog surfaced three cross-cutting concerns: real dependency cycles
between feature modules (CLAUDE.md §3), direct wall-clock calls that could not be pinned in
tests (§8), and the lack of a machine-readable API contract (§9).

## Decision

1. **Break module cycles with inverted SPIs, not mutual references.** Where module A needs a
   fact from module B but B already depends on A, A declares a minimal SPI interface in its
   `application` package and B implements it. Introduced `UserDirectory` (authorization←identity)
   and `BranchDirectory` (authorization←organizations). An ArchUnit
   `slices().should().beFreeOfCycles()` rule now guards this. `/me` assignments are served via
   `AccessService.assignmentsForUser` instead of identity reaching into authorization's repo.
2. **Inject a `Clock`.** `shared/config/TimeConfig` provides `Clock.systemUTC()`; every service
   derives "now" from it (`clock.instant()`, `LocalDate.ofInstant(clock.instant(), zone)`), so
   event timestamps and business-timezone dates are deterministic and pinnable in tests.
3. **Generate the OpenAPI contract with springdoc.** Serve the spec at `/v3/api-docs`
   (`springdoc-openapi-starter-webmvc-api`, no Swagger UI — minimal surface), behind the same
   authentication as every other endpoint. The hand-written `docs/api/openapi.yaml` is kept as
   the curated contract; the generated doc is the always-current machine source.

## Consequences
Modules stay acyclic and the rule fails the build if that regresses. Tests can fix time
(`ClockInjectionTest`). The API contract is discoverable and diffable. **Not decided here:**
API path versioning (`/api/v1`) — a breaking contract change left to the product owner
(see [known issues](../known-issues.md#decisions-needed-from-the-product-owner)).

Related: [modular monolith](../architecture/modular-monolith.md) ·
[authorization](../architecture/authorization.md) · [testing](../operations/testing.md).
