package com.gymdesk.authorization.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * An append-oriented audit record for sensitive changes (role/permission/assignment
 * changes, member and financial mutations, ownership and access changes). Written in
 * the same transaction as the change so the trail is durable. Holds no secrets and no
 * excess member PII — only actor, scope, target, a redacted change summary and outcome.
 */
@Entity
@Table(name = "authorization_audit")
public class AuthorizationAuditEntity {

    @Id
    private String id;

    @Column(name = "actor_user_id", nullable = false)
    private String actorUserId;

    @Column(nullable = false)
    private String operation;

    @Column(name = "target_type", nullable = false)
    private String targetType;

    @Column(name = "target_id")
    private String targetId;

    @Column(name = "organization_id")
    private String organizationId;

    @Column(name = "branch_id")
    private String branchId;

    @Column(name = "change_summary")
    private String changeSummary;

    @Column(nullable = false)
    private String outcome;

    @Column(name = "request_id")
    private String requestId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AuthorizationAuditEntity() {}

    public AuthorizationAuditEntity(String id, String actorUserId, String operation, String targetType,
                                    String targetId, String organizationId, String branchId,
                                    String changeSummary, String outcome, String requestId, Instant createdAt) {
        this.id = id;
        this.actorUserId = actorUserId;
        this.operation = operation;
        this.targetType = targetType;
        this.targetId = targetId;
        this.organizationId = organizationId;
        this.branchId = branchId;
        this.changeSummary = changeSummary;
        this.outcome = outcome;
        this.requestId = requestId;
        this.createdAt = createdAt;
    }

    public String getId() {
        return id;
    }
}
