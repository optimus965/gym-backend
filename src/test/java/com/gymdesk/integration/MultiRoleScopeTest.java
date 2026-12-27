package com.gymdesk.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.gymdesk.support.AbstractApiTest;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * Phase 3: multiple roles in differing scopes combine within scope only (CLAUDE.md §6).
 * The demo's Meera is a Branch Manager at {@code branch.iron.central} AND a Trainer at
 * {@code branch.iron.east}. Her permissions are the union of both roles, but a permission
 * earned at one branch cannot be exercised at the other, and her ALL-scope member
 * visibility applies only to the branch whose grant conferred it.
 */
class MultiRoleScopeTest extends AbstractApiTest {

    private List<String> memberNames(ResponseEntity<String> res) throws Exception {
        return java.util.stream.StreamSupport.stream(body(res).spliterator(), false)
                .map(n -> n.get("name").asText())
                .toList();
    }

    @Test
    @DisplayName("ALL-scope visibility applies only to the branch that granted it, not the trainer branch")
    void visibilityIsScopedToTheGrantingBranch() throws Exception {
        String meera = login("manager@demo.gymdesk");
        List<String> visible = memberNames(get("/orgs/org.iron/members", meera));

        // Central members (Branch Manager = ALL scope at central) are visible.
        assertThat(visible).contains("Kavya Nair", "Rohan Shah", "Ananya Rao", "Vikram Iyer", "Neha Gupta");
        // East members are NOT visible: at east she is only a Trainer (assigned-only), and
        // no east member is assigned to her — her ALL scope does not reach east.
        assertThat(visible).doesNotContain("Sameer Khan", "Divya Menon");
    }

    @Test
    @DisplayName("a permission earned at the manager branch cannot be exercised at the trainer branch")
    void permissionDoesNotCrossBranches() throws Exception {
        String meera = login("manager@demo.gymdesk");

        // members.create comes from her Branch Manager role; she may use it at central...
        ResponseEntity<String> atCentral = post("/orgs/org.iron/members", meera,
                "{\"branchId\":\"branch.iron.central\",\"name\":\"Meera Central\",\"phone\":\"+91 90000 88888\"}");
        assertThat(atCentral.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        // ...but NOT at east, where she is only a Trainer — the grant does not combine across branches.
        ResponseEntity<String> atEast = post("/orgs/org.iron/members", meera,
                "{\"branchId\":\"branch.iron.east\",\"name\":\"Meera East\",\"phone\":\"+91 90000 99999\"}");
        assertThat(atEast.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(code(atEast)).isEqualTo("ACCESS_DENIED");
    }
}
