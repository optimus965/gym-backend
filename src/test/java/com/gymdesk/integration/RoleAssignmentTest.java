package com.gymdesk.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.gymdesk.support.AbstractApiTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * Role assignment and last-owner protection (CLAUDE.md §6). Exercises the grant
 * authority ({@code roles.assign}) as a capability distinct from role editing, the
 * tenant-isolation and anti-escalation guards, and the refusal to remove the last
 * owner of an organization. Each granting test cleans up its own assignment so other
 * suites see the seeded grant state unchanged.
 */
class RoleAssignmentTest extends AbstractApiTest {

    private static final String ASSIGN_URL = "/orgs/org.iron/assignments";

    @Test
    @DisplayName("owner grants a scoped role, it is listed, then revoked")
    void grantAndRevoke() throws Exception {
        String owner = login("owner@demo.gymdesk");

        ResponseEntity<String> created = post(ASSIGN_URL, owner,
                "{\"userId\":\"user.member\",\"roleId\":\"role.default.trainer\",\"branchId\":\"branch.iron.east\"}");
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode node = body(created);
        assertThat(node.get("userId").asText()).isEqualTo("user.member");
        assertThat(node.get("roleId").asText()).isEqualTo("role.default.trainer");
        assertThat(node.get("scope").get("branchId").asText()).isEqualTo("branch.iron.east");
        String assignmentId = node.get("id").asText();

        JsonNode listing = body(get(ASSIGN_URL, owner));
        assertThat(listing.findValuesAsText("id")).contains(assignmentId);

        ResponseEntity<String> revoked = delete("/assignments/" + assignmentId, owner);
        assertThat(revoked.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        JsonNode after = body(get(ASSIGN_URL, owner));
        assertThat(after.findValuesAsText("id")).doesNotContain(assignmentId);
    }

    @Test
    @DisplayName("a caller without roles.assign cannot assign (403)")
    void withoutAssignAuthorityDenied() throws Exception {
        String manager = login("manager@demo.gymdesk"); // branchManager + trainer, no roles.assign
        ResponseEntity<String> res = post(ASSIGN_URL, manager,
                "{\"userId\":\"user.trainer\",\"roleId\":\"role.default.receptionist\",\"branchId\":\"branch.iron.central\"}");
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(code(res)).isEqualTo("ACCESS_DENIED");
    }

    @Test
    @DisplayName("platform roles can never be assigned through the tenant API (403)")
    void platformRoleNotAssignable() throws Exception {
        String owner = login("owner@demo.gymdesk");
        ResponseEntity<String> res = post(ASSIGN_URL, owner,
                "{\"userId\":\"user.trainer\",\"roleId\":\"role.default.platformAdministrator\"}");
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(code(res)).isEqualTo("ACCESS_DENIED");
    }

    @Test
    @DisplayName("a branch outside the organization is rejected (400)")
    void crossTenantBranchRejected() throws Exception {
        String owner = login("owner@demo.gymdesk");
        ResponseEntity<String> res = post(ASSIGN_URL, owner,
                "{\"userId\":\"user.trainer\",\"roleId\":\"role.default.trainer\",\"branchId\":\"branch.pulse.main\"}");
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(code(res)).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    @DisplayName("assigning to an unknown user is rejected (400)")
    void unknownUserRejected() throws Exception {
        String owner = login("owner@demo.gymdesk");
        ResponseEntity<String> res = post(ASSIGN_URL, owner,
                "{\"userId\":\"user.ghost\",\"roleId\":\"role.default.trainer\",\"branchId\":\"branch.iron.central\"}");
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(code(res)).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    @DisplayName("an identical grant in the same scope conflicts (409)")
    void duplicateGrantConflicts() throws Exception {
        String owner = login("owner@demo.gymdesk");
        ResponseEntity<String> res = post(ASSIGN_URL, owner,
                "{\"userId\":\"user.reception\",\"roleId\":\"role.default.receptionist\",\"branchId\":\"branch.iron.central\"}");
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(code(res)).isEqualTo("ASSIGNMENT_EXISTS");
    }

    @Test
    @DisplayName("the last owner of an organization cannot be revoked (409)")
    void lastOwnerProtected() throws Exception {
        String owner = login("owner@demo.gymdesk");
        ResponseEntity<String> res = delete("/assignments/ur.owner", owner);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(code(res)).isEqualTo("OWNER_REQUIRED");

        // The owner grant is intact: the owner can still act.
        assertThat(get(ASSIGN_URL, owner).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("assignment endpoints require authentication (401)")
    void unauthenticated() {
        ResponseEntity<String> res = anonymous(HttpMethod.POST, ASSIGN_URL,
                "{\"userId\":\"user.trainer\",\"roleId\":\"role.default.trainer\"}");
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }
}
