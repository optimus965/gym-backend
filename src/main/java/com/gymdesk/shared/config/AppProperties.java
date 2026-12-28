package com.gymdesk.shared.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Strongly-typed application configuration (the {@code app.*} tree).
 *
 * @param security authentication settings (external OIDC resource-server validation)
 * @param tenant   tenant defaults applied at organization onboarding
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(Security security, Tenant tenant) {

    public record Security(Cognito cognito) {

        /**
         * AWS Cognito as the OIDC identity provider. The backend is a pure OAuth2
         * Resource Server: it validates Cognito-issued JWTs against the pool's JWKS and
         * never issues tokens itself.
         *
         * @param issuerUri the Cognito user-pool issuer, e.g.
         *                  {@code https://cognito-idp.<region>.amazonaws.com/<userPoolId>};
         *                  the JWKS is discovered from it. Required in every deployed profile.
         * @param clientId  the app client id expected in the token's {@code client_id}
         *                  (access token) or {@code aud} (id token) claim; validated when set.
         */
        public record Cognito(String issuerUri, String clientId) {}
    }

    public record Tenant(String defaultCurrency, String defaultTimezone) {}
}
