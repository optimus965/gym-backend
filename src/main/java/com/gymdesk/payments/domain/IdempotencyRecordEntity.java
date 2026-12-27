package com.gymdesk.payments.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Durable record binding an Idempotency-Key to the result of a mutation, scoped to
 * tenant + actor + operation. The unique constraint on those four columns makes
 * concurrent retries with the same key collapse to a single side effect.
 */
@Entity
@Table(name = "idempotency_records")
public class IdempotencyRecordEntity {

    @Id
    private String id;

    @Column(name = "idempotency_key", nullable = false)
    private String idempotencyKey;

    @Column(name = "organization_id", nullable = false)
    private String organizationId;

    @Column(name = "actor_user_id", nullable = false)
    private String actorUserId;

    @Column(nullable = false)
    private String operation;

    @Column(name = "request_fingerprint", nullable = false)
    private String requestFingerprint;

    @Column(name = "response_entity_id")
    private String responseEntityId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected IdempotencyRecordEntity() {}

    public IdempotencyRecordEntity(String id, String idempotencyKey, String organizationId, String actorUserId,
                                   String operation, String requestFingerprint, String responseEntityId,
                                   Instant createdAt) {
        this.id = id;
        this.idempotencyKey = idempotencyKey;
        this.organizationId = organizationId;
        this.actorUserId = actorUserId;
        this.operation = operation;
        this.requestFingerprint = requestFingerprint;
        this.responseEntityId = responseEntityId;
        this.createdAt = createdAt;
    }

    public String getRequestFingerprint() {
        return requestFingerprint;
    }

    public String getResponseEntityId() {
        return responseEntityId;
    }
}
