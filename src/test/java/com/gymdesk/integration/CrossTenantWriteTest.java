package com.gymdesk.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gymdesk.support.AbstractPostgresTest;
import org.junit.jupiter.api.DisplayName;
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
 * Mandatory negative-authorization regression cases for tenant-scoped <em>writes</em>
 * (CLAUDE.md §5, §12). The existing suite proves cross-tenant <em>reads</em> are blocked;
 * these prove a mutation never crosses an organization or a branch the caller is not
 * scoped to — neither via the org in the path nor via a cross-tenant foreign reference
 * in the body.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class CrossTenantWriteTest extends AbstractPostgresTest {

    @Autowired
    TestRestTemplate rest;

    @Autowired
    ObjectMapper mapper;

    @Test
    @DisplayName("creating a member in an organization the caller has no grant in is denied (403)")
    void createInForeignOrganizationDenied() throws Exception {
        String owner = login("owner@demo.gymdesk"); // scoped to org.iron only
        ResponseEntity<String> res = post("/orgs/org.pulse/members", owner,
                "{\"branchId\":\"branch.pulse.main\",\"name\":\"Intruder\",\"phone\":\"+91 90000 33333\"}");
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(code(res)).isEqualTo("ACCESS_DENIED");
    }

    @Test
    @DisplayName("creating a member in my org but pointing at another org's branch is rejected (400)")
    void createWithForeignBranchReferenceRejected() throws Exception {
        String owner = login("owner@demo.gymdesk");
        // org.iron path, but branch.pulse.main belongs to org.pulse: a cross-tenant relationship.
        ResponseEntity<String> res = post("/orgs/org.iron/members", owner,
                "{\"branchId\":\"branch.pulse.main\",\"name\":\"Mismatch\",\"phone\":\"+91 90000 44444\"}");
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(code(res)).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    @DisplayName("a branch-scoped receptionist cannot create a member in a sibling branch (403)")
    void createOutsideGrantedBranchDenied() throws Exception {
        // Sanjay is a receptionist scoped to branch.iron.central and holds members.create.
        String reception = login("reception@demo.gymdesk");
        ResponseEntity<String> res = post("/orgs/org.iron/members", reception,
                "{\"branchId\":\"branch.iron.east\",\"name\":\"Wrong Branch\",\"phone\":\"+91 90000 55555\"}");
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(code(res)).isEqualTo("ACCESS_DENIED");
    }

    @Test
    @DisplayName("renewing a membership for a member outside the caller's organizations is not found (404)")
    void mutateUnreachableMemberNotFound() throws Exception {
        String owner = login("owner@demo.gymdesk");
        // A member id the owner's orgs do not contain: the member locator never leaves org.iron,
        // so it is reported as not found rather than acted upon.
        ResponseEntity<String> res = post("/members/member.does.not.exist/memberships/renew", owner,
                "{\"planId\":\"plan.iron.monthly\",\"renewalDate\":\"2026-01-01\"}");
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    // --- helpers -----------------------------------------------------------

    private String login(String email) throws Exception {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        ResponseEntity<String> res = rest.postForEntity("/auth/login",
                new HttpEntity<>("{\"email\":\"" + email + "\",\"password\":\"any\"}", h), String.class);
        return mapper.readTree(res.getBody()).get("token").asText();
    }

    private ResponseEntity<String> post(String url, String token, String bodyJson) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        h.setBearerAuth(token);
        return rest.exchange(url, HttpMethod.POST, new HttpEntity<>(bodyJson, h), String.class);
    }

    private String code(ResponseEntity<String> res) throws Exception {
        JsonNode node = mapper.readTree(res.getBody());
        return node.has("code") ? node.get("code").asText() : null;
    }
}
