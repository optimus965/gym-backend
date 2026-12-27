# ADR-0001: Architecture & stack

**Status: accepted.**

## Context
Multi-tenant gym SaaS backend for an existing Flutter client, per `FRONTEND_CONTRACT.md`
and `CLAUDE.md`.

## Decision
Modular monolith: one Spring Boot 3.4 (Java 21) deployment, one PostgreSQL 16 database,
Flyway migrations, Spring MVC/Security/Data JPA/Validation, Actuator, Gradle wrapper,
JUnit 5 + Testcontainers. Feature-first packages with api/application/domain layering.
No Kafka/Redis/K8s/microservices at the start.

## Consequences
Simple to run and reason about; strong module boundaries keep later extraction possible.
Cross-module access only via published application services. Revisit distribution only on
measured need.

Related: [modular monolith](../architecture/modular-monolith.md).
