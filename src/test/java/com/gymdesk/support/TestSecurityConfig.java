package com.gymdesk.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.oauth2.jwt.JwtDecoder;

/**
 * Supplies the {@link JwtDecoder} for integration tests. The production Cognito decoder is
 * {@code @Profile("!test")}, so under the {@code test} profile this bean takes its place and
 * validates the locally-signed tokens from {@link TestJwt}. Imported by
 * {@link AbstractPostgresTest}, so every full-context test inherits it.
 */
@TestConfiguration
public class TestSecurityConfig {

    @Bean
    public JwtDecoder jwtDecoder() {
        return TestJwt.decoder();
    }
}
