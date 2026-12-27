package com.gymdesk.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gymdesk.support.AbstractPostgresTest;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

/**
 * End-to-end API tests against a real PostgreSQL (Testcontainers) with RLS active and
 * the demo seed loaded. Covers the sign-in → scope → member → enrol → renew → pay →
 * attend → roles → reports journey plus the mandatory negative-authorization cases.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class GymApiIntegrationTest extends AbstractPostgresTest {

    @Autowired
    TestRestTemplate rest;

    @Autowired
    ObjectMapper mapper;

    // --- helpers -----------------------------------------------------------

    private String login(String email) throws Exception {
        ResponseEntity<String> res = rest.postForEntity("/auth/login",
                json("{\"email\":\"" + email + "\",\"password\":\"any\"}"), String.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        return mapper.readTree(res.getBody()).get("token").asText();
    }

    private HttpEntity<String> json(String body) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        return new HttpEntity<>(body, h);
    }

    private HttpEntity<String> auth(String token, String body, String... extraHeaders) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        h.setBearerAuth(token);
        for (int i = 0; i + 1 < extraHeaders.length; i += 2) {
            h.add(extraHeaders[i], extraHeaders[i + 1]);
        }
        return new HttpEntity<>(body, h);
    }

    private ResponseEntity<String> get(String url, String token) {
        return rest.exchange(url, HttpMethod.GET, auth(token, null), String.class);
    }

    private ResponseEntity<String> post(String url, String token, String body, String... extraHeaders) {
        return rest.exchange(url, HttpMethod.POST, auth(token, body, extraHeaders), String.class);
    }

    private JsonNode body(ResponseEntity<String> res) throws Exception {
        return mapper.readTree(res.getBody());
    }

    private List<String> names(ResponseEntity<String> res) throws Exception {
        JsonNode arr = body(res);
        return java.util.stream.StreamSupport.stream(arr.spliterator(), false)
                .map(n -> n.get("name").asText()).sorted().toList();
    }

    // --- identity & session ------------------------------------------------

    @Test
    void unauthenticatedRequestIsRejected() {
        assertThat(get("/me", "not-a-token").getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void meReturnsUserAndScopedAssignments() throws Exception {
        String owner = login("owner@demo.gymdesk");
        JsonNode me = body(get("/me", owner));
        assertThat(me.get("user").get("id").asText()).isEqualTo("user.owner");
        assertThat(me.get("assignments").get(0).get("roleId").asText()).isEqualTo("role.default.gymOwner");
    }

    // --- tenant isolation & data scope -------------------------------------

    @Test
    void ownerCannotReachAnotherOrganization() throws Exception {
        String owner = login("owner@demo.gymdesk");
        assertThat(get("/orgs/org.pulse/members", owner).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void trainerSeesOnlyAssignedMembers() throws Exception {
        String trainer = login("trainer@demo.gymdesk");
        assertThat(names(get("/orgs/org.iron/members", trainer)))
                .containsExactly("Kavya Nair", "Rohan Shah");
    }

    @Test
    void memberSeesOnlyThemselves() throws Exception {
        String member = login("member@demo.gymdesk");
        assertThat(names(get("/orgs/org.iron/members", member))).containsExactly("Kavya Nair");
    }

    @Test
    void receptionistIsDeniedArchiveAndReports() throws Exception {
        String reception = login("reception@demo.gymdesk");
        assertThat(post("/members/member.rohan/archive", reception, "{\"archived\":true}").getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(get("/orgs/org.iron/reports/summary", reception).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    // --- member -> enrol -> renew -> dues -> pay ---------------------------

    @Test
    void enrollmentRenewalDuesAndIdempotentPayment() throws Exception {
        String owner = login("owner@demo.gymdesk");
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"));

        // create member
        ResponseEntity<String> created = post("/orgs/org.iron/members", owner,
                "{\"branchId\":\"branch.iron.central\",\"name\":\"IT Test\",\"phone\":\"+91 90000 11111\"}");
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        String memberId = body(created).get("id").asText();

        // enrol: inclusive expiry = start + (30 - 1)
        ResponseEntity<String> term = post("/members/" + memberId + "/memberships", owner,
                "{\"planId\":\"plan.iron.monthly\",\"startDate\":\"" + today + "\"}");
        assertThat(term.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(body(term).get("expiryDate").asText()).isEqualTo(today.plusDays(29).toString());

        // dues before payment = plan price
        assertThat(body(get("/members/" + memberId + "/dues", owner)).get("minorUnits").asLong()).isEqualTo(150000L);

        // idempotent payment: first call creates
        ResponseEntity<String> pay1 = post("/members/" + memberId + "/payments", owner,
                "{\"amount\":{\"minorUnits\":150000,\"currencyCode\":\"INR\"},\"method\":\"upi\",\"date\":\"" + today + "\"}",
                "Idempotency-Key", "it-key-1");
        assertThat(pay1.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        String payId = body(pay1).get("id").asText();

        // replay same key + payload returns the SAME payment
        ResponseEntity<String> replay = post("/members/" + memberId + "/payments", owner,
                "{\"amount\":{\"minorUnits\":150000,\"currencyCode\":\"INR\"},\"method\":\"upi\",\"date\":\"" + today + "\"}",
                "Idempotency-Key", "it-key-1");
        assertThat(body(replay).get("id").asText()).isEqualTo(payId);

        // same key + different payload conflicts
        ResponseEntity<String> conflict = post("/members/" + memberId + "/payments", owner,
                "{\"amount\":{\"minorUnits\":999,\"currencyCode\":\"INR\"},\"method\":\"cash\",\"date\":\"" + today + "\"}",
                "Idempotency-Key", "it-key-1");
        assertThat(conflict.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        // dues now zero
        assertThat(body(get("/members/" + memberId + "/dues", owner)).get("minorUnits").asLong()).isZero();

        // late renewal (member expires today+29; renew far in the future -> starts that date)
        LocalDate farFuture = today.plusDays(100);
        ResponseEntity<String> renew = post("/members/" + memberId + "/memberships/renew", owner,
                "{\"planId\":\"plan.iron.monthly\",\"renewalDate\":\"" + farFuture + "\"}");
        assertThat(body(renew).get("startDate").asText()).isEqualTo(farFuture.toString());
    }

    // --- attendance --------------------------------------------------------

    @Test
    void attendanceEnforcesOnePerDayAndEligibility() throws Exception {
        String owner = login("owner@demo.gymdesk");
        // Rohan is active and already checked in today in the seed -> duplicate 409.
        assertThat(post("/members/member.rohan/attendance", owner, "{\"method\":\"staff\"}").getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
        // Neha has no membership -> not eligible 422.
        assertThat(post("/members/member.neha/attendance", owner, "{\"method\":\"staff\"}").getStatusCode())
                .isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @Test
    void memberCannotRecordStaffCheckIn() throws Exception {
        String member = login("member@demo.gymdesk");
        assertThat(post("/members/member.kavya/attendance", member, "{\"method\":\"staff\"}").getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    // --- roles -------------------------------------------------------------

    @Test
    void rolesCloneImmutabilityAndAntiEscalation() throws Exception {
        String owner = login("owner@demo.gymdesk");

        ResponseEntity<String> clone = post("/orgs/org.iron/roles", owner,
                "{\"sourceRoleId\":\"role.default.trainer\",\"name\":\"Floor Coach\"}");
        assertThat(clone.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        String customId = body(clone).get("id").asText();
        assertThat(body(clone).get("isProtected").asBoolean()).isFalse();

        // protected default cannot be edited
        assertThat(rest.exchange("/roles/role.default.gymOwner/permissions", HttpMethod.PUT,
                auth(owner, "{\"permissions\":[\"members.read\"]}"), String.class).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);

        // cannot grant a platform permission to a tenant role
        assertThat(rest.exchange("/roles/" + customId + "/permissions", HttpMethod.PUT,
                auth(owner, "{\"permissions\":[\"members.read\",\"platform.settings.manage\"]}"), String.class)
                .getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        // valid subset succeeds
        assertThat(rest.exchange("/roles/" + customId + "/permissions", HttpMethod.PUT,
                auth(owner, "{\"permissions\":[\"members.read\",\"attendance.read\"]}"), String.class)
                .getStatusCode()).isEqualTo(HttpStatus.OK);

        // delete custom role
        assertThat(rest.exchange("/roles/" + customId, HttpMethod.DELETE, auth(owner, null), String.class)
                .getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }

    // --- reports -----------------------------------------------------------

    @Test
    void reportsSummaryReturnsExpectedShape() throws Exception {
        String owner = login("owner@demo.gymdesk");
        JsonNode summary = body(get("/orgs/org.iron/reports/summary", owner));
        assertThat(summary.get("membersByStatus").has("active")).isTrue();
        assertThat(summary.get("membersByStatus").has("expiringSoon")).isTrue();
        assertThat(summary.get("recordedThisMonth").get("currencyCode").asText()).isEqualTo("INR");
        assertThat(summary.get("checkinsLast7Days").size()).isEqualTo(7);
    }
}
