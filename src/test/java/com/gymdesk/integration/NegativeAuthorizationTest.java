package com.gymdesk.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.gymdesk.support.AbstractApiTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;

/**
 * Phase 2 per-module negative-authorization matrix (CLAUDE.md §6, §12): every tenant
 * endpoint rejects the unauthenticated (401), and a caller who is authenticated but lacks
 * the required permission for that module is denied (403). Complements the happy-path and
 * data-scope coverage in {@link GymApiIntegrationTest}.
 */
class NegativeAuthorizationTest extends AbstractApiTest {

    // --- 401: no bearer token anywhere -------------------------------------

    @Test
    @DisplayName("every protected endpoint rejects an unauthenticated caller with 401")
    void protectedEndpointsRequireAuthentication() {
        assertThat(anonymous(HttpMethod.GET, "/me", null).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(anonymous(HttpMethod.GET, "/orgs/org.iron/members", null).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(anonymous(HttpMethod.GET, "/orgs/org.iron/plans", null).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(anonymous(HttpMethod.GET, "/orgs/org.iron/reports/summary", null).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(anonymous(HttpMethod.PUT, "/orgs/org.iron/settings",
                "{\"attendancePolicy\":\"both\",\"duesActivationPolicy\":\"allowWithDues\","
                        + "\"duesPolicyIsProvisional\":true,\"defaultPlanDurationDays\":30}").getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(anonymous(HttpMethod.POST, "/members/member.kavya/attendance",
                "{\"method\":\"staff\"}").getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    @DisplayName("a malformed/garbage token is rejected with 401, not accepted")
    void garbageTokenRejected() {
        assertThat(get("/me", "not-a-real-jwt").getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    // --- 403: authenticated but under-privileged ---------------------------

    @Test
    @DisplayName("settings.manage: only the owner may update settings; staff are denied")
    void onlyOwnerUpdatesSettings() throws Exception {
        String body = "{\"attendancePolicy\":\"both\",\"duesActivationPolicy\":\"allowWithDues\","
                + "\"duesPolicyIsProvisional\":true,\"defaultPlanDurationDays\":30}";
        // Receptionist, manager and trainer lack settings.manage.
        for (String email : new String[] {"reception@demo.gymdesk", "manager@demo.gymdesk", "trainer@demo.gymdesk"}) {
            String token = login(email);
            assertThat(put("/orgs/org.iron/settings", token, body).getStatusCode())
                    .as("settings update by %s", email)
                    .isEqualTo(HttpStatus.FORBIDDEN);
        }
    }

    @Test
    @DisplayName("roles.read / roles.manage: a receptionist cannot list or clone roles")
    void receptionistCannotAdministerRoles() throws Exception {
        String reception = login("reception@demo.gymdesk");
        assertThat(get("/orgs/org.iron/roles", reception).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(post("/orgs/org.iron/roles", reception,
                "{\"sourceRoleId\":\"role.default.trainer\",\"name\":\"Nope\"}").getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    @DisplayName("plans.read: a self-service member cannot list plans")
    void memberCannotListPlans() throws Exception {
        String member = login("member@demo.gymdesk"); // member role has no plans.read
        assertThat(get("/orgs/org.iron/plans", member).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    @DisplayName("reports.view: a trainer cannot view reports")
    void trainerCannotViewReports() throws Exception {
        String trainer = login("trainer@demo.gymdesk");
        assertThat(get("/orgs/org.iron/reports/summary", trainer).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    @DisplayName("payments.record: a trainer cannot record a payment")
    void trainerCannotRecordPayment() throws Exception {
        String trainer = login("trainer@demo.gymdesk");
        // Kavya is assigned to this trainer, so this is a scope hit, not a data-visibility miss:
        // the denial is specifically the missing payments.record permission.
        assertThat(post("/members/member.kavya/payments", trainer,
                "{\"amount\":{\"minorUnits\":1000,\"currencyCode\":\"INR\"},\"method\":\"cash\",\"date\":\"2026-01-01\"}")
                .getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    @DisplayName("a member reading another member's record is denied (self-only data scope)")
    void memberCannotReadAnotherMember() throws Exception {
        String member = login("member@demo.gymdesk"); // linked to member.kavya
        assertThat(get("/members/member.rohan", member).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }
}
