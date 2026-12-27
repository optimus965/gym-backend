package com.gymdesk.authorization.application;

/**
 * The single branch fact authorization needs when scoping a role assignment: whether a
 * branch belongs to a given organization. Declared here and implemented by the
 * {@code organizations} module, so authorization does not depend on organizations'
 * internals — keeping the two modules acyclic (organizations already depends on
 * authorization for access checks; this avoids the reverse edge).
 *
 * <p>Callers must have bound the tenant context for the organization first (the
 * implementation reads a row-level-security-protected table).
 */
public interface BranchDirectory {

    boolean branchBelongsToOrganization(String branchId, String organizationId);
}
