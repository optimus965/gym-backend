package com.gymdesk.authorization.api;

import com.gymdesk.authorization.domain.UserRoleEntity;

/**
 * Binds a user to a role within a scope, matching the client's RoleAssignment.
 * scope.organizationId null =&gt; platform-global; scope.branchId null =&gt; org-wide.
 */
public record RoleAssignmentDto(String id, String userId, String roleId, Scope scope) {

    public record Scope(String organizationId, String branchId) {}

    public static RoleAssignmentDto from(UserRoleEntity a) {
        return new RoleAssignmentDto(a.getId(), a.getUserId(), a.getRoleId(),
                new Scope(a.getOrganizationId(), a.getBranchId()));
    }
}
