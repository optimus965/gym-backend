package com.gymdesk.identity.api;

import com.gymdesk.identity.domain.UserEntity;

/** AppUser wire shape (camelCase), matching the client's AppUser.fromJson. */
public record UserDto(String id, String displayName, String email, boolean isPlatformAdmin, String linkedMemberId) {
    public static UserDto from(UserEntity u) {
        return new UserDto(u.getId(), u.getDisplayName(), u.getEmail(), u.isPlatformAdmin(), u.getLinkedMemberId());
    }
}
