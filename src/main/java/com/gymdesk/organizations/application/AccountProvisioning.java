package com.gymdesk.organizations.application;

/**
 * Just-in-time provisioning of the global user account backing an authenticated identity.
 *
 * <p>Declared here and implemented by the {@code identity} module (which owns the user
 * store), so onboarding can ensure a user record exists without {@code organizations}
 * reaching into identity's internals. This mirrors the one-directional SPI pattern used by
 * {@code BranchDirectory} / {@code UserDirectory} and keeps the module graph acyclic:
 * {@code identity} already depends on {@code authorization}; implementing this adds an
 * {@code identity → organizations} edge with no reverse edge.
 */
public interface AccountProvisioning {

    /**
     * Ensures a user row exists for {@code userId} (the Cognito {@code sub}). Idempotent:
     * a no-op if the account already exists. {@code email} and {@code displayName} seed a
     * new record only. Must run inside the caller's transaction so it commits atomically
     * with the organization being created.
     */
    void ensureAccount(String userId, String email, String displayName);
}
