package com.gymdesk.identity.api;

import com.gymdesk.identity.domain.StaffInvitationEntity;

/**
 * Staff invitation wire shape (camelCase), matching the client's {@code StaffInvitation.fromJson}.
 * Timestamps are ISO-8601 UTC strings ({@link java.time.Instant#toString()} emits a trailing Z);
 * the token is never exposed to the client.
 */
public record StaffInvitationDto(
        String id,
        String email,
        String roleId,
        String branchId,
        String status,
        String invitedByUserId,
        String createdAtUtc,
        String expiresAtUtc) {

    public static StaffInvitationDto from(StaffInvitationEntity e) {
        return new StaffInvitationDto(
                e.getId(),
                e.getEmail(),
                e.getRoleId(),
                e.getBranchId(),
                e.getStatus(),
                e.getInvitedByUserId(),
                e.getCreatedAtUtc() == null ? null : e.getCreatedAtUtc().toString(),
                e.getExpiresAtUtc() == null ? null : e.getExpiresAtUtc().toString());
    }
}
