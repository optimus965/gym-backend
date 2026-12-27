package com.gymdesk.authorization.application;

import com.gymdesk.authorization.domain.AuthorizationAuditEntity;
import com.gymdesk.authorization.domain.AuthorizationAuditJpaRepository;
import com.gymdesk.shared.web.RequestCorrelationFilter;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes security/business audit records. Joins the caller's transaction
 * ({@code MANDATORY}) so the audit entry commits atomically with the change it
 * describes; if the change rolls back, so does the audit.
 */
@Service
public class AuditService {

    private final AuthorizationAuditJpaRepository repository;
    private final Clock clock;

    public AuditService(AuthorizationAuditJpaRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(String actorUserId, String operation, String targetType, String targetId,
                       String organizationId, String branchId, String changeSummary, String outcome) {
        repository.save(new AuthorizationAuditEntity(
                "audit." + UUID.randomUUID(),
                actorUserId, operation, targetType, targetId, organizationId, branchId,
                changeSummary, outcome, RequestCorrelationFilter.currentRequestId(), clock.instant()));
    }
}
