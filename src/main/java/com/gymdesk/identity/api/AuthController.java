package com.gymdesk.identity.api;

import com.gymdesk.identity.application.AuthService;
import com.gymdesk.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Identity &amp; session endpoints: {@code /auth/login}, {@code /auth/logout}, {@code /me}. */
@RestController
public class AuthController {

    private final AuthService authService;
    private final CurrentUser currentUser;

    public AuthController(AuthService authService, CurrentUser currentUser) {
        this.authService = authService;
        this.currentUser = currentUser;
    }

    @PostMapping("/auth/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request.email(), request.password());
    }

    @PostMapping("/auth/logout")
    public ResponseEntity<Void> logout() {
        // Stateless bearer tokens: the client discards the token. Returned for symmetry
        // with the client contract; token revocation would live at the identity provider.
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    public MeResponse me() {
        return authService.me(currentUser.requireUserId());
    }
}
