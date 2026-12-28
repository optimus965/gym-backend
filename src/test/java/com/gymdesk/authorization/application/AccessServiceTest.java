package com.gymdesk.authorization.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.gymdesk.authorization.domain.RoleEntity;
import com.gymdesk.authorization.domain.RoleJpaRepository;
import com.gymdesk.authorization.domain.UserRoleEntity;
import com.gymdesk.authorization.domain.UserRoleJpaRepository;
import com.gymdesk.security.CurrentUser;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Unit tests for {@link AccessService#forUserInOrg}, the central policy evaluator.
 * Repositories are mocked so each scoping rule is asserted in isolation: permissions
 * combine only within the org a grant was made in, scope is the max across applicable
 * grants, org-wide vs branch reach is derived correctly, and grants in another org (or
 * platform-global grants) do not confer org membership here (CLAUDE.md §5, §6).
 */
@ExtendWith(MockitoExtension.class)
class AccessServiceTest {

    private static final String USER = "user.alice";
    private static final String ORG = "org.iron";
    private static final String OTHER_ORG = "org.pulse";

    @Mock
    UserDirectory users;

    @Mock
    UserRoleJpaRepository assignments;

    @Mock
    RoleJpaRepository roles;

    @Mock
    CurrentUser currentUser;

    AccessService service;

    @BeforeEach
    void setUp() {
        service = new AccessService(users, assignments, roles, currentUser);
    }

    // --- test fixtures -----------------------------------------------------

    private void existingUser(String linkedMemberId, boolean platformAdmin) {
        when(users.find(USER))
                .thenReturn(Optional.of(new UserDirectory.UserIdentity(USER, linkedMemberId, platformAdmin)));
    }

    private UserRoleEntity grant(String roleId, String orgId, String branchId) {
        return new UserRoleEntity("ur." + roleId + "." + orgId + "." + branchId, USER, roleId, orgId, branchId);
    }

    private void withGrantsAndRoles(List<UserRoleEntity> grants, List<RoleEntity> roleList) {
        when(assignments.findByUserId(USER)).thenReturn(grants);
        when(roles.findAllById(org.mockito.ArgumentMatchers.anySet())).thenReturn(roleList);
    }

    // --- not-yet-onboarded user --------------------------------------------

    @Test
    @DisplayName("an authenticated user with no account row yields an empty, deny-by-default context")
    void unprovisionedUserGetsEmptyContext() {
        // A valid Cognito token whose subject has not onboarded yet (no user row, no grants):
        // not an authentication failure — just no membership, no permissions, no platform admin.
        when(users.find(USER)).thenReturn(Optional.empty());
        when(assignments.findByUserId(USER)).thenReturn(List.of());
        when(roles.findAllById(org.mockito.ArgumentMatchers.anySet())).thenReturn(List.of());

        AccessContext ctx = service.forUserInOrg(USER, ORG);

        assertThat(ctx.isPlatformAdmin()).isFalse();
        assertThat(ctx.can("members.read")).isFalse();
        assertThatThrownBy(ctx::requireOrgMembership)
                .isInstanceOf(com.gymdesk.shared.error.AccessDeniedAppException.class);
    }

    // --- org-wide owner ----------------------------------------------------

    @Test
    @DisplayName("an org-wide owner grant yields org membership, org-wide reach and ALL member scope")
    void orgWideOwnerGrant() {
        existingUser(null, false);
        RoleEntity owner = new RoleEntity("role.owner", "Owner", true, "gymOwner", null, "",
                Set.of("members.read", "members.create", "reports.view"));
        withGrantsAndRoles(List.of(grant("role.owner", ORG, null)), List.of(owner));

        AccessContext ctx = service.forUserInOrg(USER, ORG);

        assertThat(ctx.can("members.read")).isTrue();
        assertThat(ctx.can("reports.view")).isTrue();
        assertThat(ctx.memberScope()).isEqualTo(MemberDataScope.ALL);
        assertThat(ctx.canActOnBranch("branch.anything")).isTrue();
        assertThat(ctx.canSeeMember("branch.anything", "t", "u")).isTrue();
    }

    // --- cross-org isolation ----------------------------------------------

    @Test
    @DisplayName("a grant in another org confers nothing: no permissions, no membership, no scope")
    void grantInAnotherOrgConfersNothing() {
        existingUser(null, false);
        RoleEntity owner = new RoleEntity("role.owner", "Owner", true, "gymOwner", null, "",
                Set.of("members.read", "members.create"));
        // The only grant is for a different organization.
        withGrantsAndRoles(List.of(grant("role.owner", OTHER_ORG, null)), List.of(owner));

        AccessContext ctx = service.forUserInOrg(USER, ORG);

        assertThat(ctx.can("members.read")).isFalse();
        assertThat(ctx.memberScope()).isEqualTo(MemberDataScope.NONE);
        assertThat(ctx.canActOnBranch("branch.anything")).isFalse();
        assertThatThrownBy(ctx::requireOrgMembership)
                .isInstanceOf(com.gymdesk.shared.error.AccessDeniedAppException.class);
    }

    // --- branch scoping does not combine across branches -------------------

    @Test
    @DisplayName("a branch-A manager plus a branch-B grant can act on A and B but not a third branch")
    void branchGrantsDoNotLeakToOtherBranches() {
        existingUser(null, false);
        RoleEntity manager = new RoleEntity("role.mgr", "Manager", true, "branchManager", null, "",
                Set.of("members.read", "members.update"));
        withGrantsAndRoles(
                List.of(grant("role.mgr", ORG, "branch.a"), grant("role.mgr", ORG, "branch.b")),
                List.of(manager));

        AccessContext ctx = service.forUserInOrg(USER, ORG);

        assertThat(ctx.canActOnBranch("branch.a")).isTrue();
        assertThat(ctx.canActOnBranch("branch.b")).isTrue();
        assertThat(ctx.canActOnBranch("branch.c")).isFalse();
        // branch-scoped (not org-wide) ALL scope sees only members homed at a granted branch
        assertThat(ctx.canSeeMember("branch.a", "t", "u")).isTrue();
        assertThat(ctx.canSeeMember("branch.c", "t", "u")).isFalse();
    }

    // --- permission union + scope max across roles -------------------------

    @Test
    @DisplayName("multiple applicable roles union permissions and take the maximum member scope")
    void multipleRolesUnionPermissionsAndMaxScope() {
        existingUser(null, false);
        // Trainer (ASSIGNED scope) org-wide + a custom read-only role org-wide (ALL scope).
        RoleEntity trainer = new RoleEntity("role.trainer", "Trainer", true, "trainer", null, "",
                Set.of("attendance.read"));
        RoleEntity custom = new RoleEntity("role.custom", "Front Desk", false, null, ORG, "",
                Set.of("members.read", "payments.record"));
        withGrantsAndRoles(
                List.of(grant("role.trainer", ORG, null), grant("role.custom", ORG, null)),
                List.of(trainer, custom));

        AccessContext ctx = service.forUserInOrg(USER, ORG);

        assertThat(ctx.can("attendance.read")).isTrue();
        assertThat(ctx.can("members.read")).isTrue();
        assertThat(ctx.can("payments.record")).isTrue();
        // custom role has members.read -> ALL, which beats trainer's ASSIGNED
        assertThat(ctx.memberScope()).isEqualTo(MemberDataScope.ALL);
    }

    // --- custom role without members.read gets no member visibility --------

    @Test
    @DisplayName("a custom role without members.read confers NONE member scope")
    void customRoleWithoutMembersReadHasNoScope() {
        existingUser(null, false);
        RoleEntity custom = new RoleEntity("role.custom", "Reports Only", false, null, ORG, "",
                Set.of("reports.view"));
        withGrantsAndRoles(List.of(grant("role.custom", ORG, null)), List.of(custom));

        AccessContext ctx = service.forUserInOrg(USER, ORG);

        assertThat(ctx.can("reports.view")).isTrue();
        assertThat(ctx.memberScope()).isEqualTo(MemberDataScope.NONE);
    }

    // --- platform grant does not make an org member ------------------------

    @Test
    @DisplayName("a platform-global grant adds permissions but does not confer org membership or branch reach")
    void platformGrantIsNotOrgMembership() {
        existingUser(null, true);
        RoleEntity platform = new RoleEntity("role.platform", "Platform Admin", true, "platformAdministrator",
                null, "", Set.of("platform.settings.manage"));
        // organizationId null => platform-global grant
        withGrantsAndRoles(List.of(grant("role.platform", null, null)), List.of(platform));

        AccessContext ctx = service.forUserInOrg(USER, ORG);

        assertThat(ctx.can("platform.settings.manage")).isTrue();
        // platform grant alone does not grant branch reach within this org
        assertThat(ctx.canActOnBranch("branch.anything")).isFalse();
        // but platform admins pass the org-membership gate by the platform flag
        assertThat(ctx.isPlatformAdmin()).isTrue();
    }

    // --- organizationsForUser ---------------------------------------------

    @Test
    @DisplayName("organizationsForUser lists distinct scoped orgs and drops platform-global grants")
    void organizationsForUserFiltersAndDeduplicates() {
        when(assignments.findByUserId(USER)).thenReturn(List.of(
                grant("role.a", ORG, "branch.1"),
                grant("role.b", ORG, "branch.2"),
                grant("role.c", OTHER_ORG, null),
                grant("role.platform", null, null)));

        assertThat(service.organizationsForUser(USER)).containsExactlyInAnyOrder(ORG, OTHER_ORG);
    }
}
