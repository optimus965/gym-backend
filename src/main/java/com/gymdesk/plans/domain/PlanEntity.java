package com.gymdesk.plans.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A membership plan. Duration is in days (not calendar months). */
@Entity
@Table(name = "plans")
public class PlanEntity {

    @Id
    private String id;

    @Column(name = "organization_id", nullable = false)
    private String organizationId;

    @Column(nullable = false)
    private String name;

    @Column(name = "duration_days", nullable = false)
    private int durationDays;

    @Column(name = "price_minor_units", nullable = false)
    private long priceMinorUnits;

    @Column(name = "price_currency", nullable = false)
    private String priceCurrency;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    protected PlanEntity() {}

    public String getId() {
        return id;
    }

    public String getOrganizationId() {
        return organizationId;
    }

    public String getName() {
        return name;
    }

    public int getDurationDays() {
        return durationDays;
    }

    public long getPriceMinorUnits() {
        return priceMinorUnits;
    }

    public String getPriceCurrency() {
        return priceCurrency;
    }

    public boolean isActive() {
        return active;
    }
}
