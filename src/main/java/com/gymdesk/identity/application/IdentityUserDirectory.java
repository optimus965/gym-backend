package com.gymdesk.identity.application;

import com.gymdesk.authorization.application.UserDirectory;
import com.gymdesk.identity.domain.UserRepository;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Supplies authorization with the identity projection it needs, backed by the global user
 * store. This adapter is the one place {@code identity} exposes to {@code authorization}'s
 * {@link UserDirectory} SPI, keeping the dependency one-directional (identity → authorization).
 */
@Component
public class IdentityUserDirectory implements UserDirectory {

    private final UserRepository users;

    public IdentityUserDirectory(UserRepository users) {
        this.users = users;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserIdentity> find(String userId) {
        return users.findById(userId)
                .map(u -> new UserIdentity(u.getId(), u.getLinkedMemberId(), u.isPlatformAdmin()));
    }
}
