package com.gymdesk.authorization.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Assigns a role to a user within a scope. A null/blank {@code branchId} requests an
 * organization-wide grant; a value scopes the grant to that branch. Platform-global
 * grants are never created through the tenant API.
 */
public record AssignRoleRequest(
        @NotBlank @Size(max = 128) String userId,
        @NotBlank @Size(max = 128) String roleId,
        @Size(max = 128) String branchId) {
}
