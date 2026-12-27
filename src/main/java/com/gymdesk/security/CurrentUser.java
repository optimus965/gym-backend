package com.gymdesk.security;

import com.gymdesk.shared.error.ApiException;
import com.gymdesk.shared.error.ErrorCode;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * Reads the authenticated identity from the security context. The user id is the
 * validated JWT subject; it is the only identity the server trusts. Effective
 * permissions and scope are resolved separately from authoritative state.
 */
@Component
public class CurrentUser {

    /** The authenticated user id (JWT subject), or throws 401 if unauthenticated. */
    public String requireUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Jwt jwt) {
            return jwt.getSubject();
        }
        throw new ApiException(ErrorCode.UNAUTHENTICATED, "Authentication required");
    }
}
