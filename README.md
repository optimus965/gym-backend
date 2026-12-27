# Gym Management SaaS — Backend

Multi-tenant Spring Boot backend for the Flutter gym-management app (`../FrontEnd`).
It implements the data shapes, permission vocabulary, endpoints and business rules in
[`FRONTEND_CONTRACT.md`](FRONTEND_CONTRACT.md), following the engineering practices in
[`CLAUDE.md`](CLAUDE.md).

- **Stack:** Java 21, Spring Boot 3.4 (MVC, Security, Data JPA, Validation, Actuator),
  PostgreSQL 16, Flyway, Gradle (wrapper), JUnit 5 + Testcontainers.
- **Architecture:** modular monolith; one database; tenant isolation via scoped queries,
  composite constraints **and** PostgreSQL row-level security (RLS).
- **Docs:** start at [`docs/knowledge/INDEX.md`](docs/knowledge/INDEX.md) — its *Build status*
  section lists what's built, what's pending, and the decisions awaiting the product owner.
  Curated API surface in [`docs/api/openapi.yaml`](docs/api/openapi.yaml); a generated,
  always-current OpenAPI document is served at `/v3/api-docs` (behind auth). Errors in
  [`docs/knowledge/contracts/error-catalog.md`](docs/knowledge/contracts/error-catalog.md).

## Prerequisites

- JDK 21 (`java -version` → 21)
- Docker + Docker Compose (for PostgreSQL and the Testcontainers integration tests)

## Quick start

```bash
# 1. Start PostgreSQL (non-production credentials from docker-compose defaults)
docker compose up -d

# 2. Run the backend with the local profile (applies demo seed: 2 orgs, 6 sample users)
SPRING_PROFILES_ACTIVE=local ./gradlew bootRun

# 3. Smoke test
curl -s localhost:8080/actuator/health
curl -s -X POST localhost:8080/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"owner@demo.gymdesk","password":"anything"}'
```

The `local` profile adds the demo seed migrations (`classpath:db/demo`). Without it (the
default profile) only reference data (permission catalog, default roles) is created.

### Sample accounts (demo, any password accepted)

| Email | Role (scope) |
| --- | --- |
| `admin@demo.gymdesk` | Platform Administrator (platform) |
| `owner@demo.gymdesk` | Gym Owner (org.iron, org-wide) |
| `manager@demo.gymdesk` | Branch Manager (Central) + Trainer (Eastside) |
| `reception@demo.gymdesk` | Receptionist (Central) |
| `trainer@demo.gymdesk` | Trainer (Central) |
| `member@demo.gymdesk` | Member (linked to member.kavya) |

## Build & test

```bash
./gradlew test       # unit + Testcontainers integration tests (needs Docker)
./gradlew check      # tests + verification
./gradlew build      # full build + executable jar in build/libs/
./gradlew bootRun    # run locally
```

> **Docker note (local):** `build.gradle` auto-detects the Docker Desktop/Colima socket
> when `DOCKER_HOST` is unset and pins a Docker Engine API version (`api.version=1.44`)
> so Testcontainers negotiates with recent Docker Engines (29+). On standard CI this is a
> no-op.

## Database roles

Two PostgreSQL roles, by design (see
[tenant-isolation](docs/knowledge/architecture/tenant-isolation.md)):

- **migration role** (`postgres` locally) — runs Flyway; owns the schema; may bypass RLS.
- **runtime role** (`gym_app`) — created by migration `V2`; restricted, **not** a superuser,
  **no** `BYPASSRLS`. The application connects as this role, so every statement is filtered
  by the RLS policies.

## Authentication (demo)

`/auth/login` accepts any password for a known account and returns a signed JWT (HS256).
This is **demo authentication**, isolated in `TokenService` + `SecurityConfig` so it can be
replaced by an external OIDC provider without touching controllers. Set
`app.security.demo-accept-any-password=false` and wire a real flow before production.

## Configuration

Key properties (env overrides in brackets) — see `src/main/resources/application.yml` and
`.env.example`:

- `APP_DB_URL` / `APP_DB_USER` / `APP_DB_PASSWORD` — runtime datasource (restricted role)
- `MIGRATION_DB_URL` / `MIGRATION_DB_USER` / `MIGRATION_DB_PASSWORD` — Flyway datasource
- `JWT_SECRET` (**must** be overridden outside local), `JWT_ISSUER`, `JWT_TTL_MINUTES`
- `AUTH_DEMO_ANY_PASSWORD`
