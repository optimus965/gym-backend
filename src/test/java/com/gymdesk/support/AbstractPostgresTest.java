package com.gymdesk.support;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Base for integration tests: a real PostgreSQL via Testcontainers, so RLS, composite
 * constraints and Flyway behave exactly as in production. Flyway connects as the
 * container superuser (migration role); the application connects as the restricted
 * {@code gym_app} role created by the migrations, so row-level security is exercised too.
 */
public abstract class AbstractPostgresTest {

    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("gymdb")
            .withUsername("migrator")
            .withPassword("migrator_pw");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        // Flyway: privileged migration role (container superuser).
        registry.add("spring.flyway.url", POSTGRES::getJdbcUrl);
        registry.add("spring.flyway.user", POSTGRES::getUsername);
        registry.add("spring.flyway.password", POSTGRES::getPassword);
        registry.add("spring.flyway.placeholders.app_role", () -> "gym_app");
        registry.add("spring.flyway.placeholders.app_role_password", () -> "gym_app_pw");

        // Application runtime: restricted role created by V2 (RLS applies).
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", () -> "gym_app");
        registry.add("spring.datasource.password", () -> "gym_app_pw");
    }
}
