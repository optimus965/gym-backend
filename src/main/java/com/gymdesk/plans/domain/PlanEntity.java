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

    /** Creates a new plan for an organization. New plans are active. */
    public PlanEntity(String id, String organizationId, String name, int durationDays,
                      long priceMinorUnits, String priceCurrency) {
        this.id = id;
        this.organizationId = organizationId;
        this.name = name;
        this.durationDays = durationDays;
        this.priceMinorUnits = priceMinorUnits;
        this.priceCurrency = priceCurrency;
        this.active = true;
    }

    /**
     * Applies an edit in place. Name, duration, price and the active flag are
     * mutable; identity and owning organization are not. Callers persist the
     * entity; existing membership terms are unaffected (they captured their own
     * price and duration at creation).
     */
    public void update(String name, int durationDays, long priceMinorUnits,
                       String priceCurrency, boolean active) {
        this.name = name;
        this.durationDays = durationDays;
        this.priceMinorUnits = priceMinorUnits;
        this.priceCurrency = priceCurrency;
        this.active = active;
    }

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
