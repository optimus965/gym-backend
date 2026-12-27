package com.gymdesk.payments.domain;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IdempotencyRecordJpaRepository extends JpaRepository<IdempotencyRecordEntity, String> {

    Optional<IdempotencyRecordEntity> findByOrganizationIdAndActorUserIdAndOperationAndIdempotencyKey(
            String organizationId, String actorUserId, String operation, String idempotencyKey);
}
