package com.gymdesk.organizations.api;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * Editable gym settings. currencyCode/timezone are organization invariants and are
 * accepted but ignored (the server does not change them here).
 */
public record UpdateSettingsRequest(
        @NotNull @Pattern(regexp = "both|staffOnly|selfOnly") String attendancePolicy,
        @NotNull @Pattern(regexp = "allowWithDues|requireFullPayment") String duesActivationPolicy,
        @NotNull Boolean duesPolicyIsProvisional,
        @NotNull @Min(1) Integer defaultPlanDurationDays,
        String currencyCode,
        String timezone) {
}
