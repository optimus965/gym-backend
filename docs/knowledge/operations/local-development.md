# Local development

**Status: implemented.** Full setup in [`README.md`](../../../README.md).

- `docker compose up -d` starts PostgreSQL 16 (non-production credentials; named volume;
  healthcheck). Not wiped on routine startup.
- `SPRING_PROFILES_ACTIVE=local ./gradlew bootRun` runs the app and applies the demo seed.
- `./gradlew test` runs unit + Testcontainers integration tests (needs Docker).
- `build.gradle` auto-detects the Docker Desktop/Colima socket and pins Docker Engine
  `api.version=1.44` so Testcontainers works with Docker Engine 29+.
- Two DB roles: migration (`postgres`) and restricted runtime (`gym_app`, created by `V2`).
- Secrets via env / `.env` (see `.env.example`); never committed.

Related: [ADR-0003](../decisions/ADR-0003-row-level-security.md).
