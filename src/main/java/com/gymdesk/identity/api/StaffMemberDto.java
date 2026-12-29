package com.gymdesk.identity.api;

import com.gymdesk.authorization.api.RoleAssignmentDto;
import java.util.List;

/**
 * A person who holds one or more staff role assignments in an organization, with their account
 * profile and the grants that place them there. Matches the client's {@code StaffMember.fromJson}.
 * Each assignment carries its {@code id} so a single grant can be revoked.
 */
public record StaffMemberDto(UserDto user, List<RoleAssignmentDto> assignments) {
}
