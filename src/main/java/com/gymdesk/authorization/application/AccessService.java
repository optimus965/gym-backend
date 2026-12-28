package com.gymdesk.authorization.application;

import com.gymdesk.authorization.api.RoleAssignmentDto;
import com.gymdesk.authorization.domain.RoleEntity;
import com.gymdesk.authorization.domain.UserRoleEntity;
import com.gymdesk.authorization.domain.RoleJpaRepository;
import com.gymdesk.authorization.domain.UserRoleJpaRepository;
import com.gymdesk.security.CurrentUser;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Resolves effective access from authoritative grant state. Central, testable
 * policy evaluation shared by every feature; feature code checks permissions and
 * scope through {@link AccessContext} rather than inspecting role names.
 */
@Service
public class AccessService {

    private final UserDirectory users;
    private final UserRoleJpaRepository assignments;
    private final RoleJpaRepository roles;
    private final CurrentUser currentUser;

    public AccessService(UserDirectory users, UserRoleJpaRepository assignments,
                         RoleJpaRepository roles, CurrentUser currentUser) {
        this.users = users;
        this.assignments = assignments;
        this.roles = roles;
        this.currentUser = currentUser;
    }

    @Transactional(readOnly = true)
    public AccessContext forCurrentUserInOrg(String organizationId) {
        return forUserInOrg(currentUser.requireUserId(), organizationId);
    }

    /**
     * Every scoped assignment a user holds, as wire DTOs. Exposed so the {@code identity}
     * module can build its {@code /me} response without reaching into authorization's
     * repositories (keeps the module boundary clean and acyclic).
     */
    @Transactional(readOnly = true)
    public List<RoleAssignmentDto> assignmentsForUser(String userId) {
        return assignments.findByUserId(userId).stream()
                .map(RoleAssignmentDto::from)
                .toList();
    }

    /**
     * Distinct organizations the user holds a scoped grant in (platform-global grants
     * excluded). Used to resolve a member's organization for {@code /members/{id}}
     * endpoints without bypassing RLS: only orgs the caller belongs to are searched.
     */
    @Transactional(readOnly = true)
    public List<String> organizationsForUser(String userId) {
        return assignments.findByUserId(userId).stream()
                .map(UserRoleEntity::getOrganizationId)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .toList();
    }

    @Transactional(readOnly = true)
    public AccessContext forUserInOrg(String userId, String organizationId) {
        // A valid token may belong to a Cognito-authenticated user who has not onboarded yet
        // (no account row). That is not an authentication failure: they simply hold no grants,
        // so every scoped check denies by default (403), while /me and onboarding still work.
        UserDirectory.UserIdentity user = users.find(userId).orElse(null);
        String linkedMemberId = user != null ? user.linkedMemberId() : null;
        boolean platformAdmin = user != null && user.platformAdmin();
        List<UserRoleEntity> userAssignments = assignments.findByUserId(userId);
        Map<String, RoleEntity> rolesById = loadRoles(userAssignments);

        Set<String> permissions = new HashSet<>();
        MemberDataScope memberScope = MemberDataScope.NONE;
        boolean orgMember = false;
        boolean orgWideReach = false;
        Set<String> grantedBranchIds = new HashSet<>();

        for (UserRoleEntity a : userAssignments) {
            boolean platformGrant = a.getOrganizationId() == null;
            boolean appliesToOrg = organizationId != null && organizationId.equals(a.getOrganizationId());
            if (!platformGrant && !appliesToOrg) {
                continue; // a grant in another org confers nothing here
            }
            RoleEntity role = rolesById.get(a.getRoleId());
            if (role == null) {
                continue;
            }
            permissions.addAll(role.getPermissions());
            memberScope = memberScope.max(dataScopeOf(role));

            if (appliesToOrg) {
                orgMember = true;
                if (a.getBranchId() == null) {
                    orgWideReach = true;
                } else if (dataScopeOf(role) == MemberDataScope.ALL) {
                    grantedBranchIds.add(a.getBranchId());
                }
            }
        }

        return new AccessContext(userId, linkedMemberId, platformAdmin, organizationId,
                orgMember, permissions, memberScope, orgWideReach, grantedBranchIds);
    }

    private Map<String, RoleEntity> loadRoles(List<UserRoleEntity> userAssignments) {
        Set<String> roleIds = userAssignments.stream()
                .map(UserRoleEntity::getRoleId)
                .collect(Collectors.toSet());
        return roles.findAllById(roleIds).stream()
                .collect(Collectors.toMap(RoleEntity::getId, Function.identity()));
    }

    /**
     * Data scope of a role. Protected defaults use their canonical mapping; a custom
     * role gains management ("all") visibility only if it can read members, else none.
     */
    private MemberDataScope dataScopeOf(RoleEntity role) {
        if (role.getDefaultKey() != null) {
            return switch (role.getDefaultKey()) {
                case "gymOwner", "branchManager", "receptionist" -> MemberDataScope.ALL;
                case "trainer" -> MemberDataScope.ASSIGNED;
                case "member" -> MemberDataScope.SELF_ONLY;
                default -> MemberDataScope.NONE; // platformAdministrator
            };
        }
        return role.getPermissions().contains("members.read") ? MemberDataScope.ALL : MemberDataScope.NONE;
    }
}
