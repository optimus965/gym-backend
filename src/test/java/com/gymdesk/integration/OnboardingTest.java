package com.gymdesk.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.gymdesk.support.AbstractApiTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * Self-service onboarding (CLAUDE.md slice #1): a Cognito-authenticated user with no account
 * yet creates an organization, is atomically made its owner, and can then manage branches —
 * with no platform-administrator involvement. Also pins that onboarding is tenant-isolated:
 * a different fresh user cannot see the organization just created.
 */
class OnboardingTest extends AbstractApiTest {

    private static final String FOUNDER = "founder@newgym.test";   // → sub user.founder (not seeded)
    private static final String INTRUDER = "intruder@other.test";  // → sub user.intruder (not seeded)

    @Test
    @DisplayName("a brand-new authenticated user is not yet onboarded: /me has no assignments")
    void unprovisionedUserHasEmptySession() throws Exception {
        JsonNode me = body(get("/me", login(FOUNDER)));
        assertThat(me.get("user").get("id").asText()).isEqualTo("user.founder");
        assertThat(me.get("assignments")).isEmpty();
    }

    @Test
    @DisplayName("create organization: becomes owner atomically, can add branches; other users are excluded")
    void selfServiceOnboarding() throws Exception {
        String founder = login(FOUNDER);

        String createBody = """
                {"name":"New Gym","ownerDisplayName":"Fin Founder","ownerEmail":"founder@newgym.test",
                 "firstBranchName":"Downtown","firstBranchCity":"Austin",
                 "currencyCode":"USD","timezone":"America/Chicago"}""";
        ResponseEntity<String> created = post("/orgs", founder, createBody);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode org = body(created);
        String orgId = org.get("id").asText();
        assertThat(orgId).startsWith("org.");
        assertThat(org.get("name").asText()).isEqualTo("New Gym");
        assertThat(org.get("settings").get("currencyCode").asText()).isEqualTo("USD");
        assertThat(org.get("settings").get("timezone").asText()).isEqualTo("America/Chicago");

        // Owner grant is now visible on /me, organization-wide (no branch scope).
        JsonNode me = body(get("/me", founder));
        JsonNode grant = me.get("assignments").get(0);
        assertThat(grant.get("roleId").asText()).isEqualTo("role.default.gymOwner");
        assertThat(grant.get("scope").get("organizationId").asText()).isEqualTo(orgId);
        assertThat(grant.get("scope").get("branchId").isNull()).isTrue();

        // The owner can read the org and its first branch, and add another branch.
        assertThat(get("/orgs/" + orgId, founder).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(body(get("/orgs/" + orgId + "/branches", founder))).hasSize(1);

        ResponseEntity<String> newBranch = post("/orgs/" + orgId + "/branches", founder,
                "{\"name\":\"Uptown\",\"city\":\"Austin\"}");
        assertThat(newBranch.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(body(get("/orgs/" + orgId + "/branches", founder))).hasSize(2);

        // A different fresh user is not a member and cannot read the organization.
        assertThat(get("/orgs/" + orgId, login(INTRUDER)).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }
}
