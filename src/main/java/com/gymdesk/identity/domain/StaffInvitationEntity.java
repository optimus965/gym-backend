package com.gymdesk.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * A staff invitation: a pending (or historical) request for a person to join an organization
 * as staff with a specific role and optional branch scope. The invitee self-registers through
 * the normal Cognito flow; acceptance is matched by verified email at {@code /me}.
 *
 * <p>Global table (not RLS-scoped) — see {@code V6__staff_invitations.sql}. Tenant isolation is
 * enforced in the application layer. Status transitions are owned by the application service;
 * the string values match the client's {@code InvitationStatus} enum on the wire.
 */
@Entity
@Table(name = "staff_invitations")
public class StaffInvitationEntity {

    @Id
    private String id;

    @Column(name = "organization_id", nullable = false)
    private String organizationId;

    @Column(nullable = false)
    private String email;

    @Column(name = "role_id", nullable = false)
    private String roleId;

    @Column(name = "branch_id")
    private String branchId;

    @Column(nullable = false)
    private String status;

    @Column(nullable = false)
    private String token;

    @Column(name = "invited_by_user_id")
    private String invitedByUserId;

    @Column(name = "accepted_by_user_id")
    private String acceptedByUserId;

    @Column(name = "created_at_utc", nullable = false)
    private Instant createdAtUtc;

    @Column(name = "expires_at_utc")
    private Instant expiresAtUtc;

    @Column(name = "accepted_at_utc")
    private Instant acceptedAtUtc;

    protected StaffInvitationEntity() {}

    public StaffInvitationEntity(String id, String organizationId, String email, String roleId,
                                 String branchId, String status, String token, String invitedByUserId,
                                 Instant createdAtUtc, Instant expiresAtUtc) {
        this.id = id;
        this.organizationId = organizationId;
        this.email = email;
        this.roleId = roleId;
        this.branchId = branchId;
        this.status = status;
        this.token = token;
        this.invitedByUserId = invitedByUserId;
        this.createdAtUtc = createdAtUtc;
        this.expiresAtUtc = expiresAtUtc;
    }

    public String getId() {
        return id;
    }

    public String getOrganizationId() {
        return organizationId;
    }

    public String getEmail() {
        return email;
    }

    public String getRoleId() {
        return roleId;
    }

    public String getBranchId() {
        return branchId;
    }

    public String getStatus() {
        return status;
    }

    public String getToken() {
        return token;
    }

    public String getInvitedByUserId() {
        return invitedByUserId;
    }

    public String getAcceptedByUserId() {
        return acceptedByUserId;
    }

    public Instant getCreatedAtUtc() {
        return createdAtUtc;
    }

    public Instant getExpiresAtUtc() {
        return expiresAtUtc;
    }

    public Instant getAcceptedAtUtc() {
        return acceptedAtUtc;
    }

    public boolean isPending() {
        return "pending".equals(status);
    }

    /** Pushes the expiry out (resend). Only meaningful while pending. */
    public void extendExpiry(Instant newExpiry) {
        this.expiresAtUtc = newExpiry;
    }

    public void markAccepted(String userId, Instant at) {
        this.status = "accepted";
        this.acceptedByUserId = userId;
        this.acceptedAtUtc = at;
    }

    public void markRevoked() {
        this.status = "revoked";
    }

    public void markExpired() {
        this.status = "expired";
    }
}
