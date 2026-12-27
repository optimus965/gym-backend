package com.gymdesk.identity.api;

import com.gymdesk.authorization.api.RoleAssignmentDto;
import java.util.List;

/** The current user plus every scoped role assignment they hold (across all orgs). */
public record MeResponse(UserDto user, List<RoleAssignmentDto> assignments) {
}
