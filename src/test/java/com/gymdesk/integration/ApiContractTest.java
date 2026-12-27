package com.gymdesk.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.gymdesk.support.AbstractApiTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Phase 3: the published wire contract with the Flutter client must stay backward
 * compatible (CLAUDE.md §9). These assertions pin the field names, nesting and stable
 * enum tokens of the main responses, so an accidental rename or shape change fails here
 * instead of silently breaking the app. (A generated OpenAPI contract test is a separate,
 * still-open follow-up — see docs/knowledge/operations/testing.md.)
 */
class ApiContractTest extends AbstractApiTest {

    private void assertHas(JsonNode node, String... fields) {
        for (String f : fields) {
            assertThat(node.has(f)).as("expected field '%s' in %s", f, node).isTrue();
        }
    }

    @Test
    @DisplayName("login and /me keep their user + scoped-assignment shape")
    void identityContract() throws Exception {
        JsonNode login = body(rest.postForEntity("/auth/login",
                entity(null, "{\"email\":\"owner@demo.gymdesk\",\"password\":\"any\"}"), String.class));
        assertHas(login, "user", "token");
        assertHas(login.get("user"), "id", "displayName", "email", "isPlatformAdmin", "linkedMemberId");

        String owner = login.get("token").asText();
        JsonNode me = body(get("/me", owner));
        assertHas(me, "user", "assignments");
        JsonNode assignment = me.get("assignments").get(0);
        assertHas(assignment, "userId", "roleId", "scope");
        assertHas(assignment.get("scope"), "organizationId", "branchId");
    }

    @Test
    @DisplayName("plan and organization/settings keep their shape and money as minorUnits+currencyCode")
    void workspaceContract() throws Exception {
        String owner = login("owner@demo.gymdesk");

        JsonNode plan = body(get("/orgs/org.iron/plans", owner)).get(0);
        assertHas(plan, "id", "organizationId", "name", "durationDays", "price", "isActive");
        assertHas(plan.get("price"), "minorUnits", "currencyCode");

        JsonNode org = body(get("/orgs/org.iron", owner));
        assertHas(org, "id", "name", "settings");
        assertHas(org.get("settings"), "attendancePolicy", "duesActivationPolicy",
                "duesPolicyIsProvisional", "defaultPlanDurationDays", "currencyCode", "timezone");
    }

    @Test
    @DisplayName("membership, payment and dues keep their shape and money representation")
    void memberFinancialContract() throws Exception {
        String owner = login("owner@demo.gymdesk");

        JsonNode membership = body(get("/members/member.kavya/memberships", owner)).get(0);
        assertHas(membership, "id", "memberId", "organizationId", "branchId", "planId", "planName",
                "startDate", "expiryDate", "priceCharged", "createdAtUtc");
        assertHas(membership.get("priceCharged"), "minorUnits", "currencyCode");

        JsonNode payment = body(get("/members/member.kavya/payments", owner)).get(0);
        assertHas(payment, "id", "memberId", "membershipId", "organizationId", "branchId",
                "amount", "method", "date", "recordedByUserId", "createdAtUtc", "note");
        assertHas(payment.get("amount"), "minorUnits", "currencyCode");

        JsonNode dues = body(get("/members/member.kavya/dues", owner));
        assertHas(dues, "minorUnits", "currencyCode");
    }

    @Test
    @DisplayName("attendance keeps its shape with UTC event timestamp and local date")
    void attendanceContract() throws Exception {
        String owner = login("owner@demo.gymdesk");
        JsonNode attendance = body(get("/orgs/org.iron/attendance", owner)).get(0);
        assertHas(attendance, "id", "memberId", "organizationId", "branchId",
                "timestampUtc", "date", "method", "recordedByUserId");
    }

    @Test
    @DisplayName("reports summary keeps its shape and the full set of stable membership-status tokens")
    void reportsContract() throws Exception {
        String owner = login("owner@demo.gymdesk");
        JsonNode summary = body(get("/orgs/org.iron/reports/summary", owner));
        assertHas(summary, "membersByStatus", "recordedThisMonth", "checkinsLast7Days");
        // The five stable MembershipStatus tokens the client switches on.
        assertHas(summary.get("membersByStatus"), "active", "expiringSoon", "expired", "noMembership", "archived");
        assertHas(summary.get("recordedThisMonth"), "minorUnits", "currencyCode");
        assertThat(summary.get("checkinsLast7Days").isArray()).isTrue();
        assertThat(summary.get("checkinsLast7Days").size()).isEqualTo(7);
    }
}
