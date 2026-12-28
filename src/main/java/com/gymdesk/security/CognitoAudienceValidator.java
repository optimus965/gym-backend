package com.gymdesk.security;

import java.util.List;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Validates that a Cognito JWT was minted for this application's app client.
 *
 * <p>Cognito puts the client id in different claims depending on token type: access
 * tokens carry {@code client_id}; id tokens carry it in {@code aud}. This validator
 * accepts either, so the Flutter client may send whichever token type it standardises
 * on. When no client id is configured (local/dev with an unset pool), the check is
 * skipped — the issuer + signature + expiry checks still apply.
 */
final class CognitoAudienceValidator implements OAuth2TokenValidator<Jwt> {

    private final String expectedClientId;

    CognitoAudienceValidator(String expectedClientId) {
        this.expectedClientId = expectedClientId;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt token) {
        if (expectedClientId == null || expectedClientId.isBlank()) {
            return OAuth2TokenValidatorResult.success();
        }
        String clientId = token.getClaimAsString("client_id");
        List<String> audience = token.getAudience();
        boolean matches = expectedClientId.equals(clientId)
                || (audience != null && audience.contains(expectedClientId));
        if (matches) {
            return OAuth2TokenValidatorResult.success();
        }
        return OAuth2TokenValidatorResult.failure(new OAuth2Error(
                "invalid_token", "The token was not issued for this application", null));
    }
}
