package com.gymdesk.authorization.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.gymdesk.shared.error.AccessDeniedAppException;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Pure-unit tests for the authoritative permission/scope decisions in {@link AccessContext}.
 * No Spring, no database: the context is constructed directly so every branch of the
 * deny-by-default policy is exercised in isolation (CLAUDE.md §6, §12).
 */
class AccessContextTest {

    private static final String USER = "user.alice";
    private static final String ORG = "org.iron";

    /** Builder-style factory so each test only states the fields it cares about. */
    private AccessContext ctx(boolean platformAdmin, boolean orgMember, Set<String> permissions,
                              MemberDataScope scope, boolean orgWideReach, Set<String> branches,
                              String linkedMemberId) {
        return new AccessContext(USER, linkedMemberId, platformAdmin, ORG, orgMember,
                permissions, scope, orgWideReach, branches);
    }

    private AccessContext member(Set<String> permissions, MemberDataScope scope,
                                 boolean orgWideReach, Set<String> branches) {
        return ctx(false, true, permissions, scope, orgWideReach, branches, null);
    }

    // --- permission checks -------------------------------------------------

    @Test
    @DisplayName("can() reflects only the granted permission set")
    void canReflectsGrantedPermissions() {
        AccessContext c = member(Set.of("members.read", "members.create"), MemberDataScope.ALL, true, Set.of());
        assertThat(c.can("members.read")).isTrue();
        assertThat(c.can("members.create")).isTrue();
        assertThat(c.can("members.delete")).isFalse();
        assertThat(c.can("payments.record")).isFalse();
    }

    @Test
    @DisplayName("canAny() is true when at least one of the listed permissions is held")
    void canAnyRequiresOneMatch() {
        AccessContext c = member(Set.of("reports.view"), MemberDataScope.ALL, true, Set.of());
        assertThat(c.canAny("members.read", "reports.view")).isTrue();
        assertThat(c.canAny("members.read", "payments.record")).isFalse();
        assertThat(c.canAny()).isFalse();
    }

    @Test
    @DisplayName("require() throws 403 with the missing key when absent, passes when present")
    void requireThrowsWhenMissing() {
        AccessContext c = member(Set.of("members.read"), MemberDataScope.ALL, true, Set.of());
        assertThatCode(() -> c.require("members.read")).doesNotThrowAnyException();
        assertThatThrownBy(() -> c.require("members.delete"))
                .isInstanceOf(AccessDeniedAppException.class)
                .hasMessageContaining("members.delete");
    }

    @Test
    @DisplayName("requireAny() passes on one match and throws otherwise")
    void requireAnySemantics() {
        AccessContext c = member(Set.of("reports.view"), MemberDataScope.ALL, true, Set.of());
        assertThatCode(() -> c.requireAny("members.read", "reports.view")).doesNotThrowAnyException();
        assertThatThrownBy(() -> c.requireAny("members.read", "payments.record"))
                .isInstanceOf(AccessDeniedAppException.class);
    }

    // --- org membership ----------------------------------------------------

    @Nested
    @DisplayName("requireOrgMembership")
    class OrgMembership {

        @Test
        @DisplayName("passes for an org member")
        void passesForOrgMember() {
            assertThatCode(() -> member(Set.of(), MemberDataScope.NONE, false, Set.of()).requireOrgMembership())
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("throws for a non-member who is not a platform admin")
        void throwsForOutsider() {
            AccessContext outsider = ctx(false, false, Set.of(), MemberDataScope.NONE, false, Set.of(), null);
            assertThatThrownBy(outsider::requireOrgMembership)
                    .isInstanceOf(AccessDeniedAppException.class);
        }

        @Test
        @DisplayName("passes for a platform admin even without an org grant")
        void passesForPlatformAdmin() {
            AccessContext admin = ctx(true, false, Set.of(), MemberDataScope.NONE, false, Set.of(), null);
            assertThatCode(admin::requireOrgMembership).doesNotThrowAnyException();
        }
    }

    // --- branch scope ------------------------------------------------------

    @Test
    @DisplayName("org-wide reach may act on any branch")
    void orgWideReachActsOnAnyBranch() {
        AccessContext c = member(Set.of(), MemberDataScope.ALL, true, Set.of());
        assertThat(c.canActOnBranch("branch.iron.central")).isTrue();
        assertThat(c.canActOnBranch("branch.iron.east")).isTrue();
        assertThatCode(() -> c.requireBranch("branch.iron.anywhere")).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("branch-scoped grant acts only on its own branch, not a sibling")
    void branchScopedActsOnlyOnGrantedBranch() {
        AccessContext c = member(Set.of(), MemberDataScope.ALL, false, Set.of("branch.iron.central"));
        assertThat(c.canActOnBranch("branch.iron.central")).isTrue();
        assertThat(c.canActOnBranch("branch.iron.east")).isFalse();
        assertThatThrownBy(() -> c.requireBranch("branch.iron.east"))
                .isInstanceOf(AccessDeniedAppException.class);
    }

    // --- member data scope -------------------------------------------------

    @Nested
    @DisplayName("canSeeMember")
    class CanSeeMember {

        @Test
        @DisplayName("NONE scope never sees any member")
        void noneSeesNobody() {
            AccessContext c = member(Set.of(), MemberDataScope.NONE, true, Set.of("branch.iron.central"));
            assertThat(c.canSeeMember("branch.iron.central", USER, USER)).isFalse();
        }

        @Test
        @DisplayName("SELF_ONLY sees only the member linked to this very user")
        void selfOnlySeesOnlyOwnRecord() {
            AccessContext c = ctx(false, true, Set.of(), MemberDataScope.SELF_ONLY, false, Set.of(), "member.alice");
            // own linked record
            assertThat(c.canSeeMember("branch.iron.central", "trainer.x", USER)).isTrue();
            // a different user's record
            assertThat(c.canSeeMember("branch.iron.central", "trainer.x", "user.bob")).isFalse();
        }

        @Test
        @DisplayName("SELF_ONLY sees nothing when the user has no linked member record")
        void selfOnlyWithoutLinkSeesNobody() {
            AccessContext c = ctx(false, true, Set.of(), MemberDataScope.SELF_ONLY, false, Set.of(), null);
            assertThat(c.canSeeMember("branch.iron.central", "trainer.x", USER)).isFalse();
        }

        @Test
        @DisplayName("ASSIGNED sees only members whose assigned trainer is this user")
        void assignedSeesOnlyAssignedMembers() {
            AccessContext c = ctx(false, true, Set.of(), MemberDataScope.ASSIGNED, false, Set.of(), null);
            assertThat(c.canSeeMember("branch.iron.central", USER, "user.member")).isTrue();
            assertThat(c.canSeeMember("branch.iron.central", "trainer.other", "user.member")).isFalse();
            assertThat(c.canSeeMember("branch.iron.central", null, "user.member")).isFalse();
        }

        @Test
        @DisplayName("ALL with org-wide reach sees members in any branch")
        void allOrgWideSeesEveryBranch() {
            AccessContext c = member(Set.of(), MemberDataScope.ALL, true, Set.of());
            assertThat(c.canSeeMember("branch.iron.central", "trainer.x", "user.member")).isTrue();
            assertThat(c.canSeeMember("branch.iron.east", "trainer.x", "user.member")).isTrue();
        }

        @Test
        @DisplayName("ALL scoped to a branch does not leak a sibling branch's members")
        void allBranchScopedDoesNotLeakSibling() {
            AccessContext c = member(Set.of(), MemberDataScope.ALL, false, Set.of("branch.iron.central"));
            assertThat(c.canSeeMember("branch.iron.central", "trainer.x", "user.member")).isTrue();
            assertThat(c.canSeeMember("branch.iron.east", "trainer.x", "user.member")).isFalse();
        }
    }
}
