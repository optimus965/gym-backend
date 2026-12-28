package com.gymdesk.identity.api;

import com.gymdesk.identity.application.AuthService;
import com.gymdesk.security.CurrentUser;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Session endpoints. Sign-in, refresh and sign-out happen at AWS Cognito via the mobile
 * client (Authorization Code + PKCE); the backend only reports the current session
 * ({@code /me}) and offers a symmetric {@code /auth/logout} for the client contract.
 */
@RestController
public class AuthController {

    private final AuthService authService;
    private final CurrentUser currentUser;

    public AuthController(AuthService authService, CurrentUser currentUser) {
        this.authService = authService;
        this.currentUser = currentUser;
    }

    @PostMapping("/auth/logout")
    public ResponseEntity<Void> logout() {
        // Bearer tokens are stateless here: the client discards its tokens and should also
        // revoke the refresh token at Cognito. Returned for symmetry with the client contract.
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    public MeResponse me() {
        return authService.me(currentUser.requireUserId(), currentUser.email(), currentUser.displayName());
    }
}
