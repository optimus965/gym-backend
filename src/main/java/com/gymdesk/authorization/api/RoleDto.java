package com.gymdesk.authorization.api;

import com.gymdesk.authorization.domain.RoleEntity;
import java.util.List;

/** Role wire shape, matching the client's Role.fromJson. */
public record RoleDto(String id, String name, List<String> permissions, boolean isProtected,
                      String defaultKey, String organizationId, String description) {
    public static RoleDto from(RoleEntity r) {
        return new RoleDto(r.getId(), r.getName(),
                r.getPermissions().stream().sorted().toList(),
                r.isProtectedRole(), r.getDefaultKey(), r.getOrganizationId(), r.getDescription());
    }
}
