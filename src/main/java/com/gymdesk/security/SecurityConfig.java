package com.gymdesk.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gymdesk.shared.config.AppProperties;
import com.gymdesk.shared.error.ErrorCode;
import com.gymdesk.shared.web.RequestCorrelationFilter;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Stateless bearer-token security for the mobile client.
 *
 * <ul>
 *   <li>The backend is a pure OAuth2 Resource Server: it validates AWS Cognito JWTs against
 *       the user pool's JWKS (asymmetric, discovered from the issuer URI) and never issues
 *       tokens itself. Sign-in, refresh and revocation live at Cognito.</li>
 *   <li>Only the health/info probes are public; every other endpoint needs a valid token.
 *       A brand-new (authenticated) user with no organization yet can still call {@code /me}
 *       and {@code POST /orgs} to self-onboard.</li>
 *   <li>CSRF is disabled because the API is a stateless bearer-token API (no cookies/sessions).</li>
 *   <li>CORS is restrictive (native mobile clients need none; configured narrowly for tooling).</li>
 *   <li>Authentication/authorization failures return the same RFC 9457 ProblemDetail schema
 *       the application layer uses, so the client parses one error shape everywhere.</li>
 * </ul>
 */
@Configuration
public class SecurityConfig {

    private final AppProperties props;

    public SecurityConfig(AppProperties props) {
        this.props = props;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, ObjectMapper objectMapper) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth -> oauth
                        .jwt(jwt -> {})
                        .authenticationEntryPoint((req, res, ex) ->
                                writeProblem(res, objectMapper, ErrorCode.UNAUTHENTICATED))
                        .accessDeniedHandler((req, res, ex) ->
                                writeProblem(res, objectMapper, ErrorCode.ACCESS_DENIED)))
                .exceptionHandling(eh -> eh
                        .authenticationEntryPoint((req, res, ex) ->
                                writeProblem(res, objectMapper, ErrorCode.UNAUTHENTICATED))
                        .accessDeniedHandler((req, res, ex) ->
                                writeProblem(res, objectMapper, ErrorCode.ACCESS_DENIED)));
        return http.build();
    }

    /**
     * Validates Cognito JWTs: signature against the pool JWKS (discovered from the issuer),
     * plus issuer, expiry and app-client audience. Absent under the {@code test} profile,
     * where a local test decoder is supplied so the suite needs no live Cognito pool.
     */
    @Bean
    @Profile("!test")
    public JwtDecoder jwtDecoder() {
        String issuerUri = props.security().cognito().issuerUri();
        if (issuerUri == null || issuerUri.isBlank()) {
            throw new IllegalStateException(
                    "app.security.cognito.issuer-uri (env COGNITO_ISSUER_URI) must be set: "
                    + "the backend validates AWS Cognito tokens and cannot start without the user-pool issuer.");
        }
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withIssuerLocation(issuerUri).build();
        OAuth2TokenValidator<Jwt> validator = new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(issuerUri),
                new CognitoAudienceValidator(props.security().cognito().clientId()));
        decoder.setJwtValidator(validator);
        return decoder;
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(List.of("http://localhost:3000", "http://localhost:8081"));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key",
                RequestCorrelationFilter.OPERATION_ID_HEADER));
        config.setExposedHeaders(List.of(RequestCorrelationFilter.REQUEST_ID_HEADER));
        config.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    private static void writeProblem(HttpServletResponse res, ObjectMapper mapper, ErrorCode code) throws java.io.IOException {
        res.setStatus(code.status().value());
        res.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        Map<String, Object> body = Map.of(
                "type", "about:blank",
                "title", code.defaultTitle(),
                "status", code.status().value(),
                "code", code.name(),
                "requestId", RequestCorrelationFilter.currentRequestId());
        mapper.writeValue(res.getWriter(), body);
    }
}
