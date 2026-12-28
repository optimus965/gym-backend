package com.gymdesk.identity.application;

import com.gymdesk.authorization.api.RoleAssignmentDto;
import com.gymdesk.authorization.application.AccessService;
import com.gymdesk.identity.api.MeResponse;
import com.gymdesk.identity.api.UserDto;
import com.gymdesk.identity.domain.UserEntity;
import com.gymdesk.identity.domain.UserRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Session use cases for an already-authenticated caller.
 *
 * <p>Authentication itself is delegated to AWS Cognito (the backend is a pure OAuth2
 * Resource Server); there is no password or token issuance here. The only session
 * endpoint is {@code /me}, which reports the caller's account and scoped grants.
 */
@Service
public class AuthService {

    private final UserRepository users;
    private final AccessService access;

    public AuthService(UserRepository users, AccessService access) {
        this.users = users;
        this.access = access;
    }

    /**
     * The current session. A provisioned account returns its stored profile and every
     * scoped grant it holds. A caller authenticated by Cognito but not yet onboarded
     * (no account row) returns a profile synthesised from the validated token claims and
     * an empty grant list, so the client can route into onboarding ({@code POST /orgs})
     * without a spurious error.
     */
    @Transactional(readOnly = true)
    public MeResponse me(String userId, String tokenEmail, String tokenDisplayName) {
        UserEntity user = users.findById(userId).orElse(null);
        if (user == null) {
            UserDto unprovisioned = new UserDto(
                    userId,
                    tokenDisplayName != null ? tokenDisplayName : "",
                    tokenEmail != null ? tokenEmail : "",
                    false,
                    null);
            return new MeResponse(unprovisioned, List.of());
        }
        List<RoleAssignmentDto> grants = access.assignmentsForUser(userId);
        return new MeResponse(UserDto.from(user), grants);
    }
}
