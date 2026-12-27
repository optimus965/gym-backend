package com.gymdesk.organizations.api;

import com.gymdesk.organizations.domain.OrganizationEntity;

/** Organization wire shape (includes settings), matching Organization.fromJson. */
public record OrganizationDto(String id, String name, GymSettingsDto settings) {
    public static OrganizationDto from(OrganizationEntity o) {
        return new OrganizationDto(o.getId(), o.getName(), GymSettingsDto.from(o.getSettings()));
    }
}
