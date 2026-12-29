package com.gymdesk.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.gymdesk.support.AbstractApiTest;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * Plan management (create/update) authorization, tenant isolation and validation.
 * Reading requires {@code plans.read}; writing requires {@code plans.manage}. A
 * Gym Owner holds both; a Receptionist holds only {@code plans.read}. RLS and the
 * org-scoped access check together confine writes to the caller's organization.
 *
 * <p>The suite shares one database across test classes (a single Testcontainers
 * instance), and other tests assert on the seeded plan set. So this test only ever
 * creates and mutates plans it owns, never the seeded rows, and an {@code @AfterEach}
 * removes any plan it created in {@code org.iron} to restore the seeded baseline.
 */
class PlanManagementTest extends AbstractApiTest {

    private static final String CREATE_BODY =
            "{\"name\":\"Weekly Pass\",\"durationDays\":7,"
            + "\"price\":{\"minorUnits\":50000,\"currencyCode\":\"INR\"}}";

    @Autowired
    DataSource dataSource;

    /** Remove any plan this test created in org.iron, keeping the three seeded ones. */
    @AfterEach
    void restoreSeededPlans() throws SQLException {
        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement bind =
                         conn.prepareStatement("SELECT set_config('app.current_org_id', 'org.iron', true)")) {
                bind.execute();
            }
            try (PreparedStatement del = conn.prepareStatement(
                    "DELETE FROM plans WHERE organization_id = 'org.iron' "
                    + "AND id NOT IN ('plan.iron.monthly', 'plan.iron.quarterly', 'plan.iron.annual')")) {
                del.executeUpdate();
            }
            conn.commit();
        }
    }

    @Test
    @DisplayName("an owner creates a plan; it appears in the list and can be edited and deactivated")
    void ownerCreatesEditsAndDeactivatesPlan() throws Exception {
        String owner = login("owner@demo.gymdesk");

        ResponseEntity<String> created = post("/orgs/org.iron/plans", owner, CREATE_BODY);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode plan = body(created);
        String planId = plan.get("id").asText();
        assertThat(planId).startsWith("plan.");
        assertThat(plan.get("organizationId").asText()).isEqualTo("org.iron");
        assertThat(plan.get("durationDays").asInt()).isEqualTo(7);
        assertThat(plan.get("price").get("minorUnits").asLong()).isEqualTo(50000L);
        assertThat(plan.get("price").get("currencyCode").asText()).isEqualTo("INR");
        assertThat(plan.get("isActive").asBoolean()).isTrue();

        // the new plan is visible in the active list
        assertThat(planIds(get("/orgs/org.iron/plans", owner))).contains(planId);

        // edit the plan we created (never a seeded row): rename, reprice and deactivate
        ResponseEntity<String> updated = put("/orgs/org.iron/plans/" + planId, owner,
                "{\"name\":\"Weekly Pass (paused)\",\"durationDays\":7,"
                + "\"price\":{\"minorUnits\":60000,\"currencyCode\":\"INR\"},\"isActive\":false}");
        assertThat(updated.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(body(updated).get("name").asText()).isEqualTo("Weekly Pass (paused)");
        assertThat(body(updated).get("price").get("minorUnits").asLong()).isEqualTo(60000L);
        assertThat(body(updated).get("isActive").asBoolean()).isFalse();

        // deactivated: excluded from the default (active-only) list, present when activeOnly=false
        assertThat(planIds(get("/orgs/org.iron/plans", owner))).doesNotContain(planId);
        assertThat(planIds(get("/orgs/org.iron/plans?activeOnly=false", owner))).contains(planId);
    }

    @Test
    @DisplayName("a receptionist (plans.read only) cannot create or edit a plan")
    void receptionistCannotManagePlans() throws Exception {
        String reception = login("reception@demo.gymdesk");
        assertThat(post("/orgs/org.iron/plans", reception, CREATE_BODY).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        // Denied before any write, so the seeded plan is left untouched.
        assertThat(put("/orgs/org.iron/plans/plan.iron.monthly", reception,
                "{\"name\":\"Hacked\",\"durationDays\":30,"
                + "\"price\":{\"minorUnits\":1,\"currencyCode\":\"INR\"},\"isActive\":true}")
                .getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    @DisplayName("an owner cannot create a plan in another organization")
    void crossTenantPlanCreateDenied() throws Exception {
        String owner = login("owner@demo.gymdesk"); // owner of org.iron only
        assertThat(post("/orgs/org.pulse/plans", owner, CREATE_BODY).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    @DisplayName("an owner cannot edit a plan belonging to another organization (404, not cross-tenant write)")
    void crossTenantPlanUpdateDenied() throws Exception {
        String owner = login("owner@demo.gymdesk");
        // plan.pulse.monthly exists but in org.pulse; reached via org.iron it is not found.
        ResponseEntity<String> res = put("/orgs/org.iron/plans/plan.pulse.monthly", owner,
                "{\"name\":\"Steal\",\"durationDays\":30,"
                + "\"price\":{\"minorUnits\":1,\"currencyCode\":\"INR\"},\"isActive\":true}");
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    @DisplayName("invalid plan fields are rejected with a stable 400, nothing created")
    void validationRejectsBadPlan() throws Exception {
        String owner = login("owner@demo.gymdesk");

        // zero duration
        ResponseEntity<String> zeroDuration = post("/orgs/org.iron/plans", owner,
                "{\"name\":\"Bad\",\"durationDays\":0,"
                + "\"price\":{\"minorUnits\":1000,\"currencyCode\":\"INR\"}}");
        assertThat(zeroDuration.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(code(zeroDuration)).isEqualTo("VALIDATION_FAILED");

        // blank name
        assertThat(post("/orgs/org.iron/plans", owner,
                "{\"name\":\"  \",\"durationDays\":30,"
                + "\"price\":{\"minorUnits\":1000,\"currencyCode\":\"INR\"}}").getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        // negative price
        assertThat(post("/orgs/org.iron/plans", owner,
                "{\"name\":\"Bad\",\"durationDays\":30,"
                + "\"price\":{\"minorUnits\":-1,\"currencyCode\":\"INR\"}}").getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        // non-ISO currency
        assertThat(post("/orgs/org.iron/plans", owner,
                "{\"name\":\"Bad\",\"durationDays\":30,"
                + "\"price\":{\"minorUnits\":1000,\"currencyCode\":\"rupees\"}}").getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    private java.util.List<String> planIds(ResponseEntity<String> res) throws Exception {
        JsonNode arr = body(res);
        return java.util.stream.StreamSupport.stream(arr.spliterator(), false)
                .map(n -> n.get("id").asText()).toList();
    }
}
