package com.gymdesk.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.gymdesk.identity.domain.StaffInvitationEntity;
import com.gymdesk.identity.domain.StaffInvitationJpaRepository;
import com.gymdesk.identity.domain.UserRepository;
import com.gymdesk.authorization.domain.UserRoleJpaRepository;
import com.gymdesk.support.AbstractApiTest;
import com.gymdesk.support.TestJwt;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

/**
 * Staff directory, invitations and self-signup acceptance (Variant B), plus the authorization
 * boundaries the UI must never be trusted to enforce: only {@code staff.manage} holders may
 * manage staff, the owner/platform roles are never grantable, and no cross-organization access.
 */
class StaffInvitationTest extends AbstractApiTest {

    private static final String ORG = "org.iron";
    private static final String BRANCH = "branch.iron.central";
    private static final String OWNER = "owner@demo.gymdesk";       // user.owner, gym owner (staff.manage)
    private static final String RECEPTION = "reception@demo.gymdesk"; // user.reception, no staff.manage

    private static final String INVITEE_EMAIL = "newstaff@demo.gymdesk";
    private static final String INVITEE_ID = "user.newstaff";

    @Autowired
    StaffInvitationJpaRepository invitations;

    @Autowired
    UserRoleJpaRepository grants;

    @Autowired
    UserRepository users;

    @AfterEach
    void cleanup() {
        // Invitations and acceptance side effects are the only state this suite writes.
        invitations.deleteAll(invitations.findByOrganizationIdOrderByCreatedAtUtcDesc(ORG));
        grants.findByUserId(INVITEE_ID).forEach(g -> grants.deleteById(g.getId()));
        users.findById(INVITEE_ID).ifPresent(u -> users.deleteById(INVITEE_ID));
    }

    @Test
    @DisplayName("owner sees the staff directory; plain members are excluded")
    void directoryExcludesMembers() throws Exception {
        var res = get("/orgs/" + ORG + "/staff", login(OWNER));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode arr = body(res);
        List<String> userIds = arr.findValuesAsText("id");
        // The owner, a manager, a receptionist and a trainer are staff; the seeded member is not.
        assertThat(arr.size()).isGreaterThanOrEqualTo(3);
        assertThat(userIds).contains("user.owner").doesNotContain("user.member");
    }

    @Test
    @DisplayName("invite → appears as pending → invitee self-signs-up → linked role + listed in staff")
    void inviteThenSelfSignupAccepts() throws Exception {
        String owner = login(OWNER);

        // 1. Owner invites a receptionist at the central branch.
        var created = post("/orgs/" + ORG + "/invitations", owner,
                body(INVITEE_EMAIL, "role.default.receptionist", BRANCH));
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(body(created).get("status").asText()).isEqualTo("pending");

        // 2. It shows up in the pending list.
        var pending = get("/orgs/" + ORG + "/invitations?status=pending", owner);
        assertThat(body(pending).findValuesAsText("email")).contains(INVITEE_EMAIL);

        // 3. The invitee signs up (brand-new Cognito subject, verified email) and calls /me.
        String inviteeToken = TestJwt.mint(INVITEE_ID, INVITEE_EMAIL, "New Staff");
        var me = get("/me", inviteeToken);
        assertThat(me.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode assignments = body(me).get("assignments");
        assertThat(assignments.size()).isEqualTo(1);
        assertThat(assignments.get(0).get("roleId").asText()).isEqualTo("role.default.receptionist");
        assertThat(assignments.get(0).get("scope").get("branchId").asText()).isEqualTo(BRANCH);

        // 4. They now appear in the staff directory and the invitation is accepted.
        var staff = get("/orgs/" + ORG + "/staff", owner);
        assertThat(body(staff).findValuesAsText("id")).contains(INVITEE_ID);
        assertThat(invitations.findByEmailIgnoreCaseAndStatus(INVITEE_EMAIL, "pending")).isEmpty();
    }

    @Test
    @DisplayName("acceptance is idempotent: a second /me does not create a duplicate grant")
    void acceptanceIsIdempotent() throws Exception {
        post("/orgs/" + ORG + "/invitations", login(OWNER),
                body(INVITEE_EMAIL, "role.default.receptionist", BRANCH));
        String inviteeToken = TestJwt.mint(INVITEE_ID, INVITEE_EMAIL, "New Staff");
        get("/me", inviteeToken);
        get("/me", inviteeToken);
        assertThat(grants.findByUserId(INVITEE_ID)).hasSize(1);
    }

    @Test
    @DisplayName("a second pending invite for the same email is rejected (409)")
    void duplicatePendingRejected() throws Exception {
        String owner = login(OWNER);
        post("/orgs/" + ORG + "/invitations", owner, body(INVITEE_EMAIL, "role.default.trainer", null));
        var dup = post("/orgs/" + ORG + "/invitations", owner, body(INVITEE_EMAIL, "role.default.trainer", null));
        assertThat(dup.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(code(dup)).isEqualTo("INVITE_ALREADY_PENDING");
    }

    @Test
    @DisplayName("the owner and platform roles can never be granted through an invite (403)")
    void ownerAndPlatformRolesNotGrantable() throws Exception {
        String owner = login(OWNER);
        var asOwner = post("/orgs/" + ORG + "/invitations", owner,
                body("founder@demo.gymdesk", "role.default.gymOwner", null));
        assertThat(asOwner.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(code(asOwner)).isEqualTo("ROLE_NOT_GRANTABLE");

        var asPlatform = post("/orgs/" + ORG + "/invitations", owner,
                body("admin@demo.gymdesk", "role.default.platformAdministrator", null));
        assertThat(asPlatform.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(code(asPlatform)).isEqualTo("ROLE_NOT_GRANTABLE");
    }

    @Test
    @DisplayName("a caller without staff.manage cannot read or create staff (403)")
    void withoutStaffManageDenied() throws Exception {
        String reception = login(RECEPTION);
        assertThat(get("/orgs/" + ORG + "/staff", reception).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(post("/orgs/" + ORG + "/invitations", reception,
                body(INVITEE_EMAIL, "role.default.trainer", BRANCH)).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    @DisplayName("an owner cannot manage staff in an organization they do not belong to (403)")
    void crossOrganizationDenied() throws Exception {
        assertThat(get("/orgs/org.other/staff", login(OWNER)).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    @DisplayName("the trainers list returns only trainer-role users, to anyone with members.read")
    void trainersListForMemberForm() throws Exception {
        // Owner sees every trainer in the org (seed: user.trainer @central, user.manager @east),
        // and no non-trainers (owner, receptionist).
        var asOwner = get("/orgs/" + ORG + "/trainers", login(OWNER));
        assertThat(asOwner.getStatusCode()).isEqualTo(HttpStatus.OK);
        List<String> ids = body(asOwner).findValuesAsText("id");
        assertThat(ids).contains("user.trainer", "user.manager")
                .doesNotContain("user.owner", "user.reception");

        // A receptionist (has members.read, not staff.manage) can also load the picker.
        var asReception = get("/orgs/" + ORG + "/trainers", login(RECEPTION));
        assertThat(asReception.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(body(asReception).findValuesAsText("id")).contains("user.trainer");

        // A plain member (no members.read) cannot.
        assertThat(get("/orgs/" + ORG + "/trainers", login("member@demo.gymdesk")).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    @DisplayName("a pending invitation can be revoked and then no longer accepts")
    void revokeInvitation() throws Exception {
        String owner = login(OWNER);
        var created = post("/orgs/" + ORG + "/invitations", owner,
                body(INVITEE_EMAIL, "role.default.receptionist", BRANCH));
        String id = body(created).get("id").asText();

        assertThat(delete("/invitations/" + id, owner).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(invitations.findById(id)).map(StaffInvitationEntity::getStatus).contains("revoked");

        // The invitee signing up now gets no grant from the revoked invitation.
        get("/me", TestJwt.mint(INVITEE_ID, INVITEE_EMAIL, "New Staff"));
        assertThat(grants.findByUserId(INVITEE_ID)).isEmpty();
    }

    private String body(String email, String roleId, String branchId) {
        String branch = branchId == null ? "" : ",\"branchId\":\"" + branchId + "\"";
        return "{\"email\":\"" + email + "\",\"roleId\":\"" + roleId + "\"" + branch + "}";
    }
}
