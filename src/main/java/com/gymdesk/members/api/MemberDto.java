package com.gymdesk.members.api;

import com.gymdesk.members.domain.MemberEntity;
import java.time.Instant;

/** Member wire shape, matching the client's Member.fromJson. */
public record MemberDto(String id, String organizationId, String branchId, String name, String phone,
                        String email, String notes, String assignedTrainerUserId, String linkedUserId,
                        boolean archived, Instant createdAtUtc) {
    public static MemberDto from(MemberEntity m) {
        return new MemberDto(m.getId(), m.getOrganizationId(), m.getBranchId(), m.getName(), m.getPhone(),
                m.getEmail(), m.getNotes(), m.getAssignedTrainerUserId(), m.getLinkedUserId(),
                m.isArchived(), m.getCreatedAtUtc());
    }
}
