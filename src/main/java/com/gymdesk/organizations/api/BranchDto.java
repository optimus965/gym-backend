package com.gymdesk.organizations.api;

import com.gymdesk.organizations.domain.BranchEntity;

/** Branch wire shape, matching the client's Branch.fromJson. */
public record BranchDto(String id, String organizationId, String name, String city) {
    public static BranchDto from(BranchEntity b) {
        return new BranchDto(b.getId(), b.getOrganizationId(), b.getName(), b.getCity());
    }
}
