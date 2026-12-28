package com.gymdesk.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.gymdesk.authorization.domain.UserRoleEntity;
import com.gymdesk.authorization.domain.UserRoleJpaRepository;
import com.gymdesk.identity.domain.UserEntity;
import com.gymdesk.identity.domain.UserRepository;
import com.gymdesk.support.AbstractApiTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

/**
 * Phase 3: revocation takes effect on an already-issued token (CLAUDE.md §6). Effective
 * permissions are resolved from authoritative grant state on every request, never from
 * claims baked into the JWT — so revoking a grant denies the very next call made with a
 * token minted while the grant still existed.
 */
class RevocationTest extends AbstractApiTest {

    private static final String USER_ID = "user.revoke.test";
    private static final String GRANT_ID = "ur.revoke.test";
    private static final String EMAIL = "revoke@demo.gymdesk";

    @Autowired
    UserRepository users;

    @Autowired
    UserRoleJpaRepository grants;

    @AfterEach
    void cleanup() {
        grants.findByUserId(USER_ID).forEach(g -> grants.deleteById(g.getId()));
        users.findById(USER_ID).ifPresent(u -> users.deleteById(USER_ID));
    }

    @Test
    @DisplayName("deleting a grant denies the next request made with a token minted before revocation")
    void revocationAppliesToActiveSession() throws Exception {
        // Seed a fresh user with a Receptionist grant at branch.iron.central.
        users.save(new UserEntity(USER_ID, "Revoke Test", EMAIL, false, null));
        grants.save(new UserRoleEntity(GRANT_ID, USER_ID, "role.default.receptionist",
                "org.iron", "branch.iron.central"));

        // Token minted (subject = the seeded user id) while the grant is live.
        String token = com.gymdesk.support.TestJwt.mint(USER_ID, EMAIL, "Revoke Test");
        assertThat(get("/orgs/org.iron/members", token).getStatusCode())
                .as("allowed while the grant exists")
                .isEqualTo(HttpStatus.OK);

        // Revoke the grant out from under the still-valid token.
        grants.deleteById(GRANT_ID);

        // Same token, next request: denied, because permissions are re-resolved per request.
        assertThat(get("/orgs/org.iron/members", token).getStatusCode())
                .as("denied after revocation, same token")
                .isEqualTo(HttpStatus.FORBIDDEN);
    }
}
