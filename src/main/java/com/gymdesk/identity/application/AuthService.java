package com.gymdesk.identity.application;

import com.gymdesk.authorization.api.RoleAssignmentDto;
import com.gymdesk.authorization.application.AccessService;
import com.gymdesk.identity.api.LoginResponse;
import com.gymdesk.identity.api.MeResponse;
import com.gymdesk.identity.api.UserDto;
import com.gymdesk.identity.domain.UserEntity;
import com.gymdesk.identity.domain.UserRepository;
import com.gymdesk.shared.config.AppProperties;
import com.gymdesk.shared.error.ApiException;
import com.gymdesk.shared.error.ErrorCode;
import com.gymdesk.security.TokenService;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sign-in / session use cases.
 *
 * <p><strong>Demo authentication.</strong> When {@code app.security.demo-accept-any-password}
 * is true, any password is accepted for a known account; this is NOT real
 * authentication and must be replaced (external OIDC, or a real credential flow)
 * before production. Token minting is isolated in {@link TokenService} so the
 * swap does not ripple through the app. Failures are deliberately generic to
 * avoid account enumeration.
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository users;
    private final AccessService access;
    private final TokenService tokens;
    private final AppProperties props;

    public AuthService(UserRepository users, AccessService access,
                       TokenService tokens, AppProperties props) {
        this.users = users;
        this.access = access;
        this.tokens = tokens;
        this.props = props;
    }

    @Transactional(readOnly = true)
    public LoginResponse login(String email, String password) {
        UserEntity user = users.findByEmailIgnoreCase(email).orElse(null);
        if (user == null || !passwordAccepted(password)) {
            // Uniform failure; never reveal whether the email exists.
            log.info("event=auth.login.failed outcome=denied");
            throw new ApiException(ErrorCode.UNAUTHENTICATED, "Invalid email or password");
        }
        var minted = tokens.mint(user.getId(), user.getEmail(), user.isPlatformAdmin());
        log.info("event=auth.login.succeeded outcome=success");
        return new LoginResponse(UserDto.from(user), minted.token());
    }

    @Transactional(readOnly = true)
    public MeResponse me(String userId) {
        UserEntity user = users.findById(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHENTICATED, "Unknown account"));
        List<RoleAssignmentDto> grants = access.assignmentsForUser(userId);
        return new MeResponse(UserDto.from(user), grants);
    }

    private boolean passwordAccepted(String password) {
        if (props.security().demoAcceptAnyPassword()) {
            return password != null && !password.isBlank();
        }
        // Real credential verification is intentionally not implemented in the demo.
        throw new ApiException(ErrorCode.UNEXPECTED, "Password authentication is not configured");
    }
}
