package com.gymdesk.identity.application;

import com.gymdesk.identity.domain.UserEntity;
import com.gymdesk.identity.domain.UserRepository;
import com.gymdesk.organizations.application.AccountProvisioning;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implements organizations' {@link AccountProvisioning} SPI from the identity module's user
 * store, so onboarding can create the account record without crossing into identity's
 * internals. Joins the caller's transaction ({@code MANDATORY}) so the new user commits
 * atomically with the organization and owner grant.
 */
@Component
public class IdentityAccountProvisioning implements AccountProvisioning {

    private final UserRepository users;

    public IdentityAccountProvisioning(UserRepository users) {
        this.users = users;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void ensureAccount(String userId, String email, String displayName) {
        if (users.existsById(userId)) {
            return;
        }
        String name = (displayName != null && !displayName.isBlank())
                ? displayName.trim()
                : (email != null && !email.isBlank() ? email.trim() : userId);
        String mail = (email != null && !email.isBlank()) ? email.trim() : userId;
        users.save(new UserEntity(userId, name, mail, false, null));
    }
}
