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
 * The generated OpenAPI document (CLAUDE.md §9) is the machine-readable contract for the
 * Flutter client. This test pins that the document is produced, stays behind authentication
 * like every other endpoint, and continues to describe the key paths and schemas — so an
 * accidental removal or an un-mapped controller fails here. It complements {@link ApiContractTest},
 * which pins concrete response field names from live responses.
 */
class OpenApiContractTest extends AbstractApiTest {

    @Test
    @DisplayName("the OpenAPI document is served only to an authenticated caller")
    void specRequiresAuthentication() {
        ResponseEntity<String> res = anonymous(HttpMethod.GET, "/v3/api-docs", null);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    @DisplayName("the OpenAPI document describes the key paths and DTO schemas")
    void specDescribesPathsAndSchemas() throws Exception {
        String owner = login("owner@demo.gymdesk");
        ResponseEntity<String> res = get("/v3/api-docs", owner);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);

        JsonNode doc = body(res);
        assertThat(doc.get("openapi").asText()).startsWith("3.");

        JsonNode paths = doc.get("paths");
        assertThat(paths.has("/orgs")).as("onboarding (create organization) path").isTrue();
        assertThat(paths.has("/me")).as("session path").isTrue();
        assertThat(paths.has("/orgs/{orgId}/members")).as("members path").isTrue();
        assertThat(paths.has("/orgs/{orgId}/assignments")).as("assignments path").isTrue();
        assertThat(paths.has("/assignments/{id}")).as("revoke path").isTrue();
        assertThat(paths.has("/orgs/{orgId}/roles")).as("roles path").isTrue();

        JsonNode schemas = doc.get("components").get("schemas");
        assertThat(schemas.has("MemberDto")).as("MemberDto schema").isTrue();
        assertThat(schemas.has("RoleAssignmentDto")).as("RoleAssignmentDto schema").isTrue();
        assertThat(schemas.has("MoneyDto")).as("MoneyDto schema").isTrue();
    }
}
