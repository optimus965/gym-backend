package com.gymdesk.payments.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;

/**
 * A recorded payment: a business record only. It does NOT process or collect money,
 * and is never presented as a verified payment-provider transaction. History is
 * append-oriented.
 */
@Entity
@Table(name = "payments")
public class PaymentEntity {

    @Id
    private String id;

    @Column(name = "member_id", nullable = false)
    private String memberId;

    @Column(name = "membership_id")
    private String membershipId;

    @Column(name = "organization_id", nullable = false)
    private String organizationId;

    @Column(name = "branch_id", nullable = false)
    private String branchId;

    @Column(name = "amount_minor_units", nullable = false)
    private long amountMinorUnits;

    @Column(name = "amount_currency", nullable = false)
    private String amountCurrency;

    @Column(nullable = false)
    private String method;

    @Column(nullable = false)
    private LocalDate date;

    @Column(name = "recorded_by_user_id", nullable = false)
    private String recordedByUserId;

    @Column(name = "created_at_utc", nullable = false, updatable = false)
    private Instant createdAtUtc;

    private String note;

    protected PaymentEntity() {}

    public PaymentEntity(String id, String memberId, String membershipId, String organizationId, String branchId,
                         long amountMinorUnits, String amountCurrency, String method, LocalDate date,
                         String recordedByUserId, Instant createdAtUtc, String note) {
        this.id = id;
        this.memberId = memberId;
        this.membershipId = membershipId;
        this.organizationId = organizationId;
        this.branchId = branchId;
        this.amountMinorUnits = amountMinorUnits;
        this.amountCurrency = amountCurrency;
        this.method = method;
        this.date = date;
        this.recordedByUserId = recordedByUserId;
        this.createdAtUtc = createdAtUtc;
        this.note = note;
    }

    public String getId() {
        return id;
    }

    public String getMemberId() {
        return memberId;
    }

    public String getMembershipId() {
        return membershipId;
    }

    public String getOrganizationId() {
        return organizationId;
    }

    public String getBranchId() {
        return branchId;
    }

    public long getAmountMinorUnits() {
        return amountMinorUnits;
    }

    public String getAmountCurrency() {
        return amountCurrency;
    }

    public String getMethod() {
        return method;
    }

    public LocalDate getDate() {
        return date;
    }

    public String getRecordedByUserId() {
        return recordedByUserId;
    }

    public Instant getCreatedAtUtc() {
        return createdAtUtc;
    }

    public String getNote() {
        return note;
    }
}
