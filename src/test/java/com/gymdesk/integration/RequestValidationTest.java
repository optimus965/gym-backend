package com.gymdesk.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.gymdesk.support.AbstractApiTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * Phase 3 input-validation and mass-assignment regression cases (CLAUDE.md §7, §8, §9):
 * money must be non-negative integer minor units with an ISO currency; enum-like fields
 * are allowlisted; malformed bodies and idempotency keys are rejected with a stable 400;
 * and privileged fields (identity, tenancy, ownership) cannot be set through update DTOs.
 */
class RequestValidationTest extends AbstractApiTest {

    private String freshMember(String owner, String name) throws Exception {
        return body(post("/orgs/org.iron/members", owner,
                "{\"branchId\":\"branch.iron.central\",\"name\":\"" + name + "\",\"phone\":\"+91 90000 70000\"}"))
                .get("id").asText();
    }

    // --- money -------------------------------------------------------------

    @Test
    @DisplayName("a negative payment amount is rejected (400), never recorded")
    void negativeMoneyRejected() throws Exception {
        String owner = login("owner@demo.gymdesk");
        String member = freshMember(owner, "Money Neg");
        ResponseEntity<String> res = post("/members/" + member + "/payments", owner,
                "{\"amount\":{\"minorUnits\":-500,\"currencyCode\":\"INR\"},\"method\":\"cash\",\"date\":\"2026-01-01\"}");
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(code(res)).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    @DisplayName("a non-ISO currency code is rejected (400)")
    void badCurrencyRejected() throws Exception {
        String owner = login("owner@demo.gymdesk");
        String member = freshMember(owner, "Money Cur");
        ResponseEntity<String> res = post("/members/" + member + "/payments", owner,
                "{\"amount\":{\"minorUnits\":1000,\"currencyCode\":\"inr\"},\"method\":\"cash\",\"date\":\"2026-01-01\"}");
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(code(res)).isEqualTo("VALIDATION_FAILED");
    }

    // --- allowlisted enums -------------------------------------------------

    @Test
    @DisplayName("an unknown payment method is rejected (400)")
    void badPaymentMethodRejected() throws Exception {
        String owner = login("owner@demo.gymdesk");
        String member = freshMember(owner, "Method Bad");
        ResponseEntity<String> res = post("/members/" + member + "/payments", owner,
                "{\"amount\":{\"minorUnits\":1000,\"currencyCode\":\"INR\"},\"method\":\"bitcoin\",\"date\":\"2026-01-01\"}");
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    @DisplayName("an unknown attendance method is rejected (400)")
    void badAttendanceMethodRejected() throws Exception {
        String owner = login("owner@demo.gymdesk");
        ResponseEntity<String> res = post("/members/member.kavya/attendance", owner, "{\"method\":\"teleport\"}");
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    // --- malformed body & headers -----------------------------------------

    @Test
    @DisplayName("a malformed JSON body is rejected with a stable 400, not a 500")
    void malformedBodyRejected() throws Exception {
        String owner = login("owner@demo.gymdesk");
        ResponseEntity<String> res = post("/orgs/org.iron/members", owner, "{not valid json");
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(code(res)).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    @DisplayName("an Idempotency-Key with illegal characters is rejected (400), nothing recorded")
    void badIdempotencyKeyRejected() throws Exception {
        String owner = login("owner@demo.gymdesk");
        String member = freshMember(owner, "Idem Bad");
        ResponseEntity<String> res = post("/members/" + member + "/payments", owner,
                "{\"amount\":{\"minorUnits\":1000,\"currencyCode\":\"INR\"},\"method\":\"cash\",\"date\":\"2026-01-01\"}",
                "Idempotency-Key", "bad key with spaces!");
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(code(res)).isEqualTo("VALIDATION_FAILED");
        // and dues remain zero (no payment slipped through)
        assertThat(body(get("/members/" + member + "/dues", owner)).get("minorUnits").asLong()).isZero();
    }

    // --- mass assignment ---------------------------------------------------

    @Test
    @DisplayName("update ignores privileged fields: id, organizationId and ownership are not reassignable")
    void updateCannotReassignTenancyOrOwnership() throws Exception {
        String owner = login("owner@demo.gymdesk");
        String memberId = freshMember(owner, "Mass Assign");

        // A full-member PUT that smuggles identity/tenancy/ownership fields.
        ResponseEntity<String> res = put("/members/" + memberId, owner,
                "{\"id\":\"member.hijacked\",\"organizationId\":\"org.pulse\",\"linkedUserId\":\"user.owner\","
                        + "\"branchId\":\"branch.iron.central\",\"name\":\"Mass Assign\",\"phone\":\"+91 90000 70000\"}");
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);

        JsonNode after = body(get("/members/" + memberId, owner));
        assertThat(after.get("id").asText()).isEqualTo(memberId);            // not "member.hijacked"
        assertThat(after.get("organizationId").asText()).isEqualTo("org.iron"); // not "org.pulse"
        assertThat(after.get("linkedUserId").isNull()).isTrue();             // ownership not granted
    }
}
