package com.gymdesk.memberships.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;

/**
 * One membership term. A renewal inserts a NEW row (never mutates an old one), so
 * financial and term history is preserved. {@code planName} and price are snapshots
 * taken at purchase, so later plan edits do not rewrite past terms.
 */
@Entity
@Table(name = "memberships")
public class MembershipEntity {

    @Id
    private String id;

    @Column(name = "member_id", nullable = false)
    private String memberId;

    @Column(name = "organization_id", nullable = false)
    private String organizationId;

    @Column(name = "branch_id", nullable = false)
    private String branchId;

    @Column(name = "plan_id", nullable = false)
    private String planId;

    @Column(name = "plan_name", nullable = false)
    private String planName;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "expiry_date", nullable = false)
    private LocalDate expiryDate;

    @Column(name = "price_minor_units", nullable = false)
    private long priceMinorUnits;

    @Column(name = "price_currency", nullable = false)
    private String priceCurrency;

    @Column(name = "created_at_utc", nullable = false, updatable = false)
    private Instant createdAtUtc;

    protected MembershipEntity() {}

    public MembershipEntity(String id, String memberId, String organizationId, String branchId,
                            String planId, String planName, LocalDate startDate, LocalDate expiryDate,
                            long priceMinorUnits, String priceCurrency, Instant createdAtUtc) {
        this.id = id;
        this.memberId = memberId;
        this.organizationId = organizationId;
        this.branchId = branchId;
        this.planId = planId;
        this.planName = planName;
        this.startDate = startDate;
        this.expiryDate = expiryDate;
        this.priceMinorUnits = priceMinorUnits;
        this.priceCurrency = priceCurrency;
        this.createdAtUtc = createdAtUtc;
    }

    public String getId() {
        return id;
    }

    public String getMemberId() {
        return memberId;
    }

    public String getOrganizationId() {
        return organizationId;
    }

    public String getBranchId() {
        return branchId;
    }

    public String getPlanId() {
        return planId;
    }

    public String getPlanName() {
        return planName;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public LocalDate getExpiryDate() {
        return expiryDate;
    }

    public long getPriceMinorUnits() {
        return priceMinorUnits;
    }

    public String getPriceCurrency() {
        return priceCurrency;
    }

    public Instant getCreatedAtUtc() {
        return createdAtUtc;
    }
}
