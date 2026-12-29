package com.gymdesk.security;

import com.gymdesk.shared.error.ApiException;
import com.gymdesk.shared.error.ErrorCode;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * Reads the authenticated identity from the security context. The user id is the
 * validated Cognito token subject ({@code sub}); it is the only identity the server
 * trusts. Effective permissions and scope are resolved separately from authoritative
 * state, never from token claims.
 *
 * <p>The profile claims ({@link #email()}, {@link #displayName()}) are advisory: they
 * seed the user record at onboarding when present, but are not required and are never
 * used for authorization.
 */
@Component
public class CurrentUser {

    /** The authenticated user id (Cognito {@code sub}), or throws 401 if unauthenticated. */
    public String requireUserId() {
        return requireJwt().getSubject();
    }

    /** The {@code email} claim if the token carries one (id tokens do), else {@code null}. */
    public String email() {
        return requireJwt().getClaimAsString("email");
    }

    /**
     * Whether the token asserts the email is verified ({@code email_verified} claim, present on
     * Cognito id tokens). Staff-invitation acceptance links a role only when this is true, so an
     * unverified address can never claim someone else's invited role. Absent/false claim ⇒ false.
     */
    public boolean emailVerified() {
        Object claim = requireJwt().getClaim("email_verified");
        return Boolean.TRUE.equals(claim) || "true".equalsIgnoreCase(String.valueOf(claim));
    }

    /**
     * A human-readable name from the token, trying {@code name} then Cognito's
     * {@code cognito:username}, else {@code null}.
     */
    public String displayName() {
        Jwt jwt = requireJwt();
        String name = jwt.getClaimAsString("name");
        return name != null ? name : jwt.getClaimAsString("cognito:username");
    }

    private Jwt requireJwt() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Jwt jwt) {
            return jwt;
        }
        throw new ApiException(ErrorCode.UNAUTHENTICATED, "Authentication required");
    }
}
