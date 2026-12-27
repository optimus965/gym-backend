# Gym Management SaaS — Spring Boot Backend Instructions

## 1. Mission and working agreement

Build a secure, reliable, production-grade multi-tenant gym management backend for the Flutter Android/iOS application. Prioritize correctness, tenant isolation, extensibility, maintainability, operability, performance and predictable API contracts. A feature is not complete until it works, is tested, is observable, and is documented.

- Follow these instructions throughout every session, implementation, refactor and review. Inspect existing code, tooling, dependencies and repository rules before changing them.
- At session start, read the linked knowledge index described below; inspect only relevant source files and verify documentation against implementation.
- Define acceptance criteria, data ownership, authorization, transaction boundaries, failure cases and API impact before building a feature. Propose a short plan for significant changes.
- Prefer simple solutions over speculative abstractions. Implement vertical slices including data, domain rules, authorization, API, errors, observability and tests.
- Ask before changing approved product scope, persistence architecture, identity provider, payment behavior, public API contracts, production infrastructure or data-retention rules.
- Preserve unrelated user changes. Never suppress diagnostics, weaken tests, conceal failures or claim something passed without actually running it.
- Never commit/push/deploy, modify production resources, erase data or perform irreversible changes without explicit authorization.
- No claim of being bug-free. Design failures to be identifiable, contained and recoverable.

## 2. Product boundaries

The product serves multiple independent gym organizations (tenants), each with one or more branches. Gym owners manage their own organization, not the SaaS platform.

Core planned slices:
1. Identity, authentication, organization onboarding, branch management, staff invitations and permission-aware access.
2. Member directory, membership plans, enrollment, status, renewal history and manual payment/dues recording.
3. Attendance/check-ins, expiration reminders and actionable owner/branch reports.
4. Member self-service (own membership, dues/history, attendance and preferences).
5. Role administration and protected platform administration, with audited actions.

Confirm feature acceptance criteria and lifecycle rules before implementation. Trainers, scheduling, payroll, workout/meal plans, biometrics, payment collection, actual recurring billing and advanced analytics are separate approved features, not implied by the MVP.

Distinguish the gym's membership sold to a member from the gym organization's SaaS subscription paid to the platform. Keep separate models, permission boundaries and payment flows. Do not implement real payment processing without approval. Never pretend a manually recorded payment is a verified payment-provider transaction.

## Self-Service Onboarding & Organization Management

- The application must operate as a fully self-service,
  multi-tenant SaaS platform.
- Gym owners can independently register, verify their account,
  create an organization and configure their first branch.
- Automatically assign the protected Gym Owner role, scoped
  exclusively to their newly created organization.
- Organization creation and owner-role assignment must be atomic.
- Gym owners and authorized staff can invite employees, create
  custom roles and assign permissions within their authorized scope.
- Gym members can join through verified invitations, QR codes
  or secure gym joining codes.
- Users belonging to multiple organizations must be able to
  switch between authorized organizations and branches.
- Provide intuitive, resumable onboarding with clear validation,
  progress indicators and recoverable failure states.
- Platform administrators manage the SaaS platform, not routine
  gym operations or individual membership management.
- Platform administrator accounts must never be publicly
  self-registrable.
- Automate routine onboarding and organization provisioning.
  Do not require platform administrator intervention.
- Audit organization creation, invitations, role assignments,
  ownership transfers and access changes.
- Design for increasing numbers of organizations without requiring
  additional manual administrative work.

## 3. Stack and architecture

- Start with a modular monolith: one Spring Boot deployment and one PostgreSQL database with strong feature boundaries. This is an intentional starting architecture; do not start with distributed microservices, Kafka, Redis or Kubernetes without measured need.
- Java 21 LTS (or approved supported LTS), a supported compatible stable Spring Boot release, Gradle Wrapper, Spring MVC, Spring Security, Spring Data JPA, Bean Validation, PostgreSQL JDBC, Flyway, Actuator, Micrometer, JUnit 5 and Testcontainers. Use the existing build tool if already chosen. Pin compatible dependency versions through the Spring Boot BOM and review dependency licenses and vulnerabilities.
- Use Spring Modulith or ArchUnit to enforce module boundaries when appropriate; choose compatible versions and avoid redundant frameworks.
- Feature-first packages, with domain/application/API/infrastructure boundaries where useful. Controllers translate HTTP; application services orchestrate use cases, authorization and transactions; domain owns policies/invariants; persistence implements repositories. Keep domain logic independent of HTTP.
- Feature modules expose deliberate interfaces/public contracts and domain events; never reach into another module's internal repositories/entities. No circular dependencies. Use abstractions for actual variability or architectural boundaries, not an interface for every class.
- Avoid a generic shared module that becomes a dumping ground. Shared types must be minimal and have clear ownership. Reuse stable cross-cutting infrastructure without coupling unrelated business logic.
- Use constructor injection, explicit dependencies, readable names, immutable request/response DTOs (records when appropriate), narrowly scoped methods, clear contracts and comments explaining decisions/invariants. Do not expose JPA entities as API models.
- Keep business logic out of controllers, repositories, filters and ORM callbacks. No public mutable global state, field injection, unbounded concurrency or generic catch-all utilities.
- Do not force Lombok, MapStruct, CQRS, event sourcing or other libraries unless they solve a demonstrated problem. Avoid Lombok-generated equals/hashCode/toString pitfalls on entities.

Suggested package map (adapt to the existing project; create only when needed):

```text
src/main/java/com/example/gym/
  GymApplication.java
  identity/              # identities, sessions/invitations, access integration
  organizations/         # tenants, branches, tenant membership and onboarding
  authorization/         # role catalog, grants, permission evaluation
  members/               # member profiles and ownership
  memberships/           # plans, enrollment, lifecycle, renewal
  payments/              # recorded dues/payments, provider integration if approved
  attendance/            # check-ins
  reminders/             # reminder orchestration and delivery
  reporting/             # scoped read models and aggregations
  platform/              # isolated SaaS administration
  shared/                # narrowly owned error/observability/config primitives
src/main/resources/
  db/migration/
  application.yml
src/test/java/           # mirrors production features
docs/
  knowledge/
  api/
  operations/
```

Each feature can contain api/application/domain/infrastructure subpackages when complexity warrants it. Keep internal types internal. Module tests must run independently and as part of the whole suite.

## 4. Mandatory persistent linked knowledge graph

Maintain multiple small, interconnected Markdown notes under docs/knowledge/ instead of a single large architectural document. Use normal relative Markdown links that also work in Obsidian. Create links deliberately; Mermaid diagrams are optional supplementary visuals, not a substitute for linked notes.

- INDEX.md is the entry point. It links to a short product map and relevant sections, not every source file.
- Store separate notes for features, entities, modules, APIs, authorization, decisions, operational flows and known issues. Add a note per meaningful concept, not a note per trivial method.
- Each note records purpose, responsibilities, invariants, important source/test paths, public interfaces, dependencies and related notes. Label planned vs implemented facts and record significant decisions with rationale.
- Start every new session by reading INDEX.md, then follow only links relevant to the task. Check relevant current code before editing; documentation is a navigation aid, not the source of truth.
- After each material change, update the affected notes, their backlinks/index and decision records as appropriate. Remove stale or broken links; do not copy-paste the same information into many notes.
- Record known problems and unresolved decisions honestly; never record secrets, personal data or production credentials.
- Knowledge notes are version-controlled alongside code. Updating affected notes is mandatory in the definition of done.

Example knowledge structure:

```text
docs/knowledge/
  INDEX.md
  architecture/
    modular-monolith.md
    tenant-isolation.md
    authorization.md
  features/
    organizations.md
    members.md
    memberships.md
    payments.md
  data/
    schema.md
    membership-lifecycle.md
  contracts/
    api-conventions.md
    error-catalog.md
  operations/
    observability.md
    incident-troubleshooting.md
  decisions/
    ADR-0001-architecture.md
  known-issues.md
```

Example links: memberships.md → [membership lifecycle](../data/membership-lifecycle.md) → [tenant isolation](../architecture/tenant-isolation.md). Keep notes focused and traversable across sessions.

## 5. Multi-tenancy and data isolation — non-negotiable

- Use a tenant model with organization_id as the security boundary, and branch_id for branch-scoped business resources. Start with a shared schema, not a database per gym. Every tenant-owned table and operation must be scoped, including joins, reports, background jobs, events, exports, searches, pagination, aggregations and cache keys.
- User identity is global; organization/branch membership and permission grants are scoped. A user may belong to multiple organizations. Switching organizations is an explicit server-authorized action; never trust a client-selected tenant or branch ID without validating membership, scope and resource ownership.
- Derive a validated actor/security context from authenticated identity plus the requested and authorized organization/branch. Pass scope explicitly into service/repository operations; fail closed if absent. Never use unscoped findById/deleteById/findAll for tenant-owned data.
- Use composite unique constraints and foreign keys including organization_id where necessary to prohibit cross-tenant relationships. Ensure a branch belongs to the organization. Scope uniqueness to the business invariant, not accidentally global.
- For tenant-owned tables, design PostgreSQL row-level security (RLS) as defense in depth alongside explicit scoped queries. If enabled, use a non-owner, non-superuser runtime role without BYPASSRLS, migration/admin roles separately, FORCE RLS where appropriate, and transaction-local validated tenant context. Test pooling, context cleanup, missing scope and write policies. Do not rely on ORM filters alone. If RLS is deferred, document and review the risk explicitly before release.
- All cache keys, object storage keys, scheduled jobs and async messages must include the applicable tenant scope. Never send tenant data to another tenant even in a notification or error response.
- Platform administrators have separate platform-level privileges; no implicit unrestricted access to tenant records. Support access, if approved, is least-privilege, time-bound, purpose-limited and audited.
- Test with at least two organizations and multiple branches and identities in real PostgreSQL. Include deliberate cross-tenant identifiers, membership switches, joins, bulk writes, nested resources, reports, and all data paths.

## 6. Dynamic role-based authorization

Provide predefined protected defaults: Platform Administrator, Gym Owner, Branch Manager, Receptionist, Trainer and Member. Tenant users cannot modify/delete protected defaults or gain platform permissions; authorized users can clone default roles into custom tenant roles and choose permitted capabilities.

Suggested relational model (refine with constraints and migration tests):
- users, organizations, branches, organization_users (tenant membership), branch assignments.
- permissions: stable resource.action key plus metadata/category, scope type and grantability. Global catalog maintained in code/versioned migrations, not user-created executable policy.
- roles: globally protected templates or tenant-owned custom roles, with origin/version/status and unique scope-appropriate name.
- role_permissions: unique role + permission grants.
- user_roles: unique user + role assignment within an explicit organization/branch or platform scope. Do not allow undefined/null scope to mean unrestricted access; model platform/org/branch scopes explicitly and constrain them.
- authorization_audit: actor, target, operation, scope, timestamp, change and reference ID.

Permission examples: members.read, members.create, members.update, memberships.renew, payments.record, reports.view, roles.manage, roles.assign. Define stable semantics in the permission catalog and error documentation.

- Authentication establishes identity; authorization checks permission AND scope AND resource ownership/relationship. Use one centralized, testable policy evaluator integrated with Spring Security method/endpoint authorization. Do not scatter role-name checks or trust role claims supplied by clients.
- Multiple roles combine granted permissions within matching scope only. A grant in branch A cannot combine with branch B's scope to authorize an action. Organization-wide grants apply to that organization's branches only; individual self-service additionally requires ownership of the member record.
- Deny by default; missing, inactive, expired, unrecognized and revoked memberships/grants are denied. No role automatically inherits another merely from its name.
- The server controls permission keys and supported scope types. New endpoints/feature actions require registered permissions; unknown keys fail validation. New permission definitions do not silently grant access to any existing custom role. Default role changes are reviewed/versioned migrations with documented upgrade semantics.
- Grant authorization separately from use authorization: callers need explicit role-management/assignment authority and must not grant capabilities or scopes they are not permitted to delegate. Prevent self-escalation, cross-tenant role assignment, modifying protected roles and privilege escalation via clone/bulk endpoints.
- Prevent deleting/demoting the last authorized owner and unauthorized ownership transfer. Protect simultaneous grant/revocation and owner changes using transactions and necessary locks/version checks.
- Define revocation before caching. Start by checking current authoritative membership/grants per request (batch/memoize within request only). If caching later, implement scoped versioning, invalidation and bounded freshness; do not rely on long-lived JWT permission claims. Sensitive mutations recheck authorization where necessary to prevent time-of-check/time-of-use races.
- Expose current effective capabilities for Flutter navigation and actions; API authorization remains authoritative. Return 403 for denied actions or deliberately consistent 404 when hiding resource existence.
- Provide scoped role CRUD, clone, permission catalog, assignment, revocation and audit APIs with safe validation, pagination and optimistic concurrency where appropriate. Explicitly test all negative paths.

## 7. Authentication and security

- Use Spring Security with standards-based OIDC/OAuth2 for mobile (Authorization Code + PKCE via system browser, no embedded client secret). Integrate a vetted identity provider or separately approved Spring Authorization Server strategy; do not invent token issuance, crypto or password flows.
- Configure Resource Server to validate token signature, allowed algorithms, issuer, audience, expiry and appropriate claims. Use short-lived access tokens, secure refresh rotation/revocation at the identity provider and a documented session lifecycle. Resolve current account/membership state server-side.
- If native credential storage, recovery or MFA must be implemented, use vetted framework facilities and explicit security design. Rate-limit authentication, invitation, recovery, sensitive mutations and expensive endpoints based on risk; avoid account enumeration.
- Use TLS in deployed environments; secure secrets with environment/secret manager injection. Never log or commit credentials, signing keys, access/refresh tokens, passwords or payment secrets.
- Use restrictive CORS for any browser client; mobile apps do not need broad CORS. Apply CSRF protection for cookie/session-based browser endpoints; only disable for explicitly stateless bearer-token APIs after reviewing the scope.
- Validate request size, ranges, formats, identifiers, file uploads (if approved) and DTO fields using allowlists. Parameterize all SQL; avoid entity binding/mass assignment and unsafe deserialization. Use least-privilege database accounts and outbound network access.
- Respect privacy and minimum data collection; define retention, deletion, backups and audit requirements before production. Never build actual payment card storage. If real payment providers are approved, verify webhook authenticity, deduplication, event ordering/reconciliation and authorization.
- Security-sensitive changes require adversarial tests and review; no debug bypasses or permissive production defaults.

## 8. Domain correctness and persistence

- PostgreSQL is the authoritative store; Flyway owns all schema/data migrations. Disable automatic production schema creation/update. Use validate and explicit migration steps, test fresh installs and upgrades with existing data; never edit an already-applied migration or wipe data to fix it.
- Use database constraints for invariants: not-null, scope-aware unique keys/FKs, checks, and indexed access paths. UUID identifiers may be used; never treat a UUID as authorization.
- Define membership statuses and transitions centrally. Distinguish date-derived active/upcoming/expired from explicit cancellation/archive/pause. Confirm calendar-date inclusivity, business timezone, grace periods and renewal rules; inject Clock. Use LocalDate for calendar dates, Instant/UTC for events, IANA zone for organization calendar calculations.
- Store money as exact integer minor units or appropriately constrained BigDecimal plus ISO currency code. Never use float/double or aggregate different currencies without conversion rules. Define rounding and tax behavior explicitly.
- Membership renewal and linked payment record should be atomic when part of one use case; preserve history and amendments instead of silently rewriting financial records. Attendance/check-in, invitation and renewal operations resist duplicate submissions.
- Define transaction boundaries at application services. Use optimistic versioning for concurrent edits and explicit locking/constraints for critical races when required; handle conflicts with stable errors. Test actual concurrent writes where loss/duplication is possible.
- Keep transactions short; never perform slow network calls while holding database locks. If reliable asynchronous external deliveries are required, persist an outbox atomically with state change, retry with bounds/idempotency, and track delivery state. Do not equate at-least-once delivery with exactly-once execution.
- Review ORM query efficiency: lazy loading, N+1, projections, indexes, count queries, pagination and batch sizes. Disable Open Session in View for REST where applicable. Avoid unbounded loads and N+1 fixes that fetch cartesian explosions.
- Build backups and restore-drill instructions before production. Use backward-compatible expand/contract migrations when old and new deployments overlap.

## 9. REST API agreement with Flutter

- Design and maintain versioned OpenAPI specification (start with /api/v1). Document request/response schemas, auth, scopes, errors, pagination, examples and breaking changes. Use OpenAPI contract tests and generate client models only if agreed. Never silently change published contracts.
- Use consistent resource naming, HTTP methods/status semantics, ISO-8601 timestamps/dates, stable enum values, exact monetary representations and bounded pagination. Explicitly define filter/sort allowlists and deterministic sort order.
- Use validated request DTOs and explicit response DTO mapping. Never serialize internal entities, audit data, private fields or privileged views to unauthorized users.
- Return 201 for successful creation when applicable, 204 without body for no-content operations, 400 for invalid requests, 401 for unauthenticated, 403 for denied access, 404 for missing/concealed resources, 409 for conflicts and appropriate 429/5xx when needed.
- Mutating endpoints with meaningful duplicate risk accept an Idempotency-Key with bounded validated format and a tenant/actor/operation-scoped durable record tied to a request fingerprint. Same key/same payload returns the recorded result; same key/different payload conflicts. Ensure concurrent requests and retries cannot duplicate side effects; define expiry/retention policy.
- If Flutter uses local caching/offline queue, agree data ownership, invalidation, pending state, optimistic versions and conflict/reconciliation rules first. Client must never imply a failed server write succeeded.
- Correlation contract: accept a validated bounded client operation ID (e.g. X-Operation-ID), create/validate a separate server request ID, return X-Request-ID; preserve W3C trace context through trusted/configured boundaries. User-supplied IDs are not trusted authorization data. Document these header names with Flutter to align exactly.

## 10. Unified failure handling

- Use typed expected domain/application failures and a central @RestControllerAdvice mapped to RFC 9457-style ProblemDetail responses. Handle Spring Security filter failures separately via appropriate entry point/access-denied handlers; return the same error schema.
- Include stable machine-readable code, safe title/detail, HTTP status, requestId and fieldErrors when applicable. No raw SQL, stack trace, secrets, internal class names, or client-provided identifiers that leak other tenants.
- Preserve root cause and stack trace internally for unexpected failures. Map constraint violations and optimistic conflicts deliberately, not all to generic 500. Do not swallow exceptions or return success after failure; ensure transactions roll back correctly.
- Error code names are stable and documented in docs/knowledge/contracts/error-catalog.md with status, trigger, safe user wording and troubleshooting.
- Apply bounded timeouts to database/external calls, retry only safe transient failures with backoff/jitter and idempotency, do not retry authorization or validation failures. Avoid blanket circuit breakers; add where an actual dependency warrants it.
- Handle unavailable dependencies, connection-pool exhaustion, duplicate jobs, partial failures, cancellation and graceful shutdown. Do not leak busy threads or resources.

Example error contract (illustrative):

```json
{
  "type": "about:blank",
  "title": "Membership cannot be renewed",
  "status": 409,
  "code": "MEMBERSHIP_RENEWAL_CONFLICT",
  "detail": "The membership has changed. Refresh and try again.",
  "requestId": "req-example-82"
}
```

## 11. Observability, troubleshooting and audit

Observability is mandatory. A support ticket containing a request ID should enable developers to locate the relevant request, causal events and failing dependency without exposing personal information.

- Use SLF4J with a compatible structured JSON logging configuration (Spring Boot supported configuration or approved encoder), Micrometer Observation/Tracing and Actuator. Prefer standard integrations over homegrown tracing. Use OpenTelemetry-compatible propagation; add an approved collector, Prometheus/Grafana, or log/trace backend when needed.
- Use consistent log levels: DEBUG for development diagnostics, INFO for meaningful lifecycle/operation outcomes, WARN for recoverable abnormal conditions, ERROR for unexpected failures requiring investigation. Avoid arbitrary trace statements in every method.
- Stable structured event names, e.g. membership.renewal.started/completed/failed, authorization.assignment.changed, database.migration.failed, reminder.delivery.failed. Match client event concepts/error codes where applicable.
- Log fields: UTC timestamp, severity, service/environment/build version, event name, feature/component, requestId, clientOperationId, traceId/spanId, safe scoped opaque IDs where justified, operation, outcome, durationMs, stable errorCode, exception type and redacted stack trace on unexpected failures. Treat opaque identifiers as sensitive pseudonymous data and restrict access/retention.
- Log one request summary with HTTP method, route template (not raw query or path data), status, duration and safe request ID. Log business milestones and outcomes, not every getter/repository call. Log expected failures without noisy stack traces; unexpected exceptions once at the responsible reporting boundary, retaining cause.
- Use standard MDC/context propagation across web requests, async tasks, scheduled work and messages; clear context in finally-equivalent cleanup and test concurrent tenant/request isolation. Never trust incoming trace or request IDs for security; bound/sanitize them and control external propagation.
- Allowlist fields; redact before any sink/export. Never log raw bodies, Authorization/Cookie headers, tokens, passwords, phone/email/names, notes, health info, card data, secrets or untrusted SQL parameters. Disable verbose SQL/bind logs in production. Sanitize exception messages too.
- Logs must be structured, searchable, access-controlled, rotated/retained under explicit policy; use bounded resources and rate controls. A logging/export failure must not cause business logic to falsely succeed/fail.
- Define metrics: request error/latency rates (p50/p95/p99), throughput, DB pool saturation, slow queries, failed renewal/payment/reminder jobs and health. Use low-cardinality route/status/outcome labels; never add user IDs, request IDs or tenant IDs as metric labels. Profile before tuning.
- Actuator health/readiness/liveness exposed minimally; protect diagnostic endpoints, environment/config, heap dumps and detailed health. Define readiness dependencies deliberately; avoid liveness depending on remote services.
- Provide correlation ID in user-safe API errors and support a documented lookup workflow: requestId → trace → event/error code → dependencies → remediation. Keep operational runbooks, alert thresholds, restoration and rollback steps. Never fabricate measured service-level objectives.
- Separate security/business audit records from operational logs. Record permission/role assignments, ownership transfers, member/financial mutations and privileged access with actor, scope, timestamp, target, redacted change, outcome and request ID. Ensure critical change audit is transactionally durable (or explicitly designed fail-closed behavior), append-oriented, restricted and subject to approved retention. Never store secrets or excess member PII.
- Test event schema, redaction, correlation across client/server/async work, missing context, audit atomicity and concurrent requests. Do not add invasive tracing or device identifiers without approval.

Example backend event:

```json
{
  "level": "ERROR",
  "event": "membership.renewal.failed",
  "service": "gym-backend",
  "requestId": "req-example-82",
  "clientOperationId": "op-example-42",
  "errorCode": "MEMBERSHIP_STORAGE_WRITE_FAILED",
  "durationMs": 137,
  "outcome": "failed"
}
```

## 12. Testing strategy — independently testable features

- Unit tests: domain policies, permission/scope evaluation, state transitions, money/date rules, error mapping, retries and idempotency decisions. Use JUnit 5, AssertJ, Mockito/fakes only at boundaries, injected Clock and deterministic fixtures. Do not load Spring for pure domain tests.
- Slice tests: MVC validation/HTTP contract, controller security, data access as appropriate. Use Spring Security test support and test unauthenticated/denied/allowed cases. Do not disable security filters to make tests green.
- Repository/integration tests use Testcontainers PostgreSQL with applicable production constraints and Flyway migrations; do not substitute H2 to prove PostgreSQL-specific isolation/migration behavior. Exercise the actual restricted runtime role and tenant protections.
- Test each module independently with module/slice integration tests where practical; use ArchUnit or Spring Modulith verification to enforce dependencies. Full application tests cover cross-module transactions and workflows.
- E2E: onboarding → role assignment → invite/login → add member → enroll → renew → payment record → attendance → scoped reports. Verify owner/staff/member access; include second tenant and several branches.
- Mandatory regression cases: object-ID tampering, cross-tenant reads/writes/exports, multiple roles in differing scopes, protected defaults and custom role changes, last owner, revocation on active session, mass assignment, duplicate/idempotent requests and concurrent renewals, date boundary/leap year/timezone, invalid money, transaction rollback, migration retention, dependency failure, logging redaction and audit atomicity.
- Test API schema/backward compatibility against Flutter contract. Use synthetic data, independent tests, no real credentials, production resources, real charges or external network as a requirement for standard tests.
- Test names document behavior. Use Arrange/Act/Assert, focused assertions and meaningful edge cases; don't test implementation details or chase vanity coverage. Track coverage of critical paths and investigate gaps.
- Keep load/security/resilience tests under dedicated tasks or test suites (e.g. k6/Gatling later with approval), separate from fast unit tests. Establish measured budgets using realistic datasets; avoid arbitrary claims.

## 13. Local development, launch and delivery

- Provide reproducible Gradle Wrapper commands and README for setup, build, database migration, test, startup and troubleshooting on macOS/Linux/CI.
- Provide Docker Compose for PostgreSQL and any explicitly approved local dependencies only. Use separate development/test databases, health checks, named volumes, non-production secrets in ignored env files with an example template. Do not erase volumes on routine startup.
- One simple command to start prerequisites and the backend (e.g. documented Compose + bootRun or approved wrapper script). Allow individual feature tests and full tests. If services are extracted later, support both independent startup/testing and an orchestrated full local stack.
- Prefer development convenience without weakening production security; separate config/profiles for local/test/staging/prod as justified. Explicit startup checks fail fast on missing or invalid required production configuration.
- Container builds use reproducible dependencies, least-privilege non-root runtime, sensible memory limits, health checks and graceful shutdown. Externalize config/secrets; no secret baked into images.
- Establish CI checks for formatting, compilation, static analysis, unit/integration tests, architecture boundaries, migration validation and API contract changes, dependency/secret scanning as supported. Run actual build checks before release.
- Use Spotless with documented Checkstyle/static checks if selected; do not configure fragile Git baselines without creating and documenting the required refs. No automatic formatting of unrelated files.
- Example Gradle gates (confirm task names from the actual build):
  - ./gradlew spotlessCheck (if configured)
  - ./gradlew test
  - ./gradlew integrationTest (if separate task exists)
  - ./gradlew check
  - ./gradlew build
- Verify database startup/migration on fresh and supported upgrade schemas. Run key HTTP smoke tests in configured environment. Report anything not runnable (e.g. Docker unavailable).
- Consider Redis only for measured caching/rate-limit/distributed needs, Kafka only for justified async scale/integration. Define ownership, invalidation, delivery and failure semantics BEFORE adoption. No premature distributed architecture.

## 14. Definition of done

Before claiming any feature is complete:
1. Acceptance criteria and permissions are implemented; scoped queries and data constraints protect tenant boundaries.
2. Transaction, concurrency, idempotency and failure paths are exercised where relevant.
3. OpenAPI, error catalog and client-facing contracts are accurate; Flutter-impacting changes are clearly identified.
4. Structured sanitized logs and required audit trails are in place; release configuration does not expose secrets.
5. Relevant unit, integration, negative authorization, architecture and contract checks actually pass. Clearly state any unverified checks.
6. Linked knowledge notes, operational guidance and migration/README instructions are current.
7. Review diff for unrelated edits, unsafe defaults, duplicated logic, unnecessary dependencies and hidden errors.

Final implementation summaries must be concise: what changed, important decisions, tests/checks actually run, API/DB impacts, unresolved risks and any manual steps needed. Never hide a defect to meet a deadline.

## Official references

- Spring Boot observability: https://docs.spring.io/spring-boot/reference/actuator/observability.html
- Spring Security OAuth2: https://docs.spring.io/spring-security/reference/servlet/oauth2/
- Spring Modulith verification: https://docs.spring.io/spring-modulith/reference/verification.html
- PostgreSQL row-level security: https://www.postgresql.org/docs/current/ddl-rowsecurity.html
- Spring Boot testing: https://docs.spring.io/spring-boot/reference/testing/
