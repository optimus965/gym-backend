package com.gymdesk.shared.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Strongly-typed application configuration (the {@code app.*} tree).
 *
 * @param security authentication / token settings
 * @param tenant   tenant defaults
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(Security security, Tenant tenant) {

    public record Security(Jwt jwt, boolean demoAcceptAnyPassword) {
        public record Jwt(String secret, String issuer, long ttlMinutes) {}
    }

    public record Tenant(String defaultCurrency, String defaultTimezone) {}
}
