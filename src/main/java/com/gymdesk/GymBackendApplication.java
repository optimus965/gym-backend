package com.gymdesk;

import com.gymdesk.shared.config.AppProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * Entry point for the Gym Management SaaS backend.
 *
 * <p>Modular monolith: a single Spring Boot deployment over one PostgreSQL database,
 * organised into feature modules under {@code com.gymdesk.*}. Tenant isolation is
 * enforced by scoped queries, composite constraints and PostgreSQL row-level security.
 */
@SpringBootApplication
@EnableConfigurationProperties(AppProperties.class)
public class GymBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(GymBackendApplication.class, args);
    }
}
