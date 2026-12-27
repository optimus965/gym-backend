package com.gymdesk.tenant;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Binds the current transaction to a tenant for PostgreSQL row-level security.
 *
 * <p>Application services call {@link #bind(String)} at the start of each
 * tenant-scoped {@code @Transactional} method, after authorization has validated
 * that the caller may act in that organization. It sets the transaction-local GUC
 * {@code app.current_org_id} (via {@code set_config(..., true)}) on the connection
 * backing the active transaction; the RLS policies then filter every subsequent
 * statement. Because the setting is transaction-local it is automatically cleared
 * when the transaction ends, so pooled connections never leak tenant context.
 *
 * <p>This is defense in depth: repositories still issue explicitly scoped queries.
 */
@Component
public class TenantSession {

    @PersistenceContext
    private EntityManager entityManager;

    /**
     * Binds the active transaction to {@code organizationId}. Must be called within
     * an existing transaction (the EntityManager must have a joined connection).
     */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void bind(String organizationId) {
        if (organizationId == null || organizationId.isBlank()) {
            throw new IllegalArgumentException("Cannot bind an empty tenant context");
        }
        entityManager
                .createNativeQuery("SELECT set_config('app.current_org_id', :org, true)")
                .setParameter("org", organizationId)
                .getSingleResult();
    }
}
