package com.gymdesk.authorization.application;

import java.util.Optional;

/**
 * The minimal view of a global user identity that authorization needs to evaluate access
 * (the user's linked member record and platform-admin flag). Declared here and implemented
 * by the {@code identity} module, so authorization does not depend on identity's internals.
 *
 * <p>This is the deliberate boundary that keeps the two modules acyclic: {@code identity}
 * depends on {@code authorization} (it implements this SPI and reads assignments), while
 * {@code authorization} depends only on this interface, never back on {@code identity}.
 */
public interface UserDirectory {

    Optional<UserIdentity> find(String userId);

    /** Identity facts authorization needs; a projection, not identity's entity. */
    record UserIdentity(String userId, String linkedMemberId, boolean platformAdmin) {}
}
