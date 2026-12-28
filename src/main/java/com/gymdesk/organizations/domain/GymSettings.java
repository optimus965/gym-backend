package com.gymdesk.organizations.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * Gym-configurable settings, embedded in {@link OrganizationEntity}. Enum-like
 * fields store the exact camelCase tokens used on the wire.
 */
@Embeddable
public class GymSettings {

    @Column(name = "attendance_policy", nullable = false)
    private String attendancePolicy = "both";

    @Column(name = "dues_activation_policy", nullable = false)
    private String duesActivationPolicy = "allowWithDues";

    @Column(name = "dues_policy_is_provisional", nullable = false)
    private boolean duesPolicyIsProvisional = true;

    @Column(name = "default_plan_duration_days", nullable = false)
    private int defaultPlanDurationDays = 30;

    @Column(name = "currency_code", nullable = false)
    private String currencyCode = "INR";

    @Column(nullable = false)
    private String timezone = "Asia/Kolkata";

    public GymSettings() {}

    /**
     * Settings for a newly created organization: currency and timezone are fixed at
     * onboarding (organization invariants), the policy fields take their sensible
     * defaults and can be changed later via {@link #update}.
     */
    public GymSettings(String currencyCode, String timezone) {
        this.currencyCode = currencyCode;
        this.timezone = timezone;
    }

    public String getAttendancePolicy() {
        return attendancePolicy;
    }

    public String getDuesActivationPolicy() {
        return duesActivationPolicy;
    }

    public boolean isDuesPolicyIsProvisional() {
        return duesPolicyIsProvisional;
    }

    public int getDefaultPlanDurationDays() {
        return defaultPlanDurationDays;
    }

    public String getCurrencyCode() {
        return currencyCode;
    }

    public String getTimezone() {
        return timezone;
    }

    /**
     * Applies client-editable settings. Currency and timezone are NOT changed here;
     * they are organization invariants set at onboarding.
     */
    public void update(String attendancePolicy, String duesActivationPolicy,
                       boolean duesPolicyIsProvisional, int defaultPlanDurationDays) {
        this.attendancePolicy = attendancePolicy;
        this.duesActivationPolicy = duesActivationPolicy;
        this.duesPolicyIsProvisional = duesPolicyIsProvisional;
        this.defaultPlanDurationDays = defaultPlanDurationDays;
    }

    public boolean attendanceAllowsStaff() {
        return "both".equals(attendancePolicy) || "staffOnly".equals(attendancePolicy);
    }

    public boolean attendanceAllowsSelf() {
        return "both".equals(attendancePolicy) || "selfOnly".equals(attendancePolicy);
    }
}
