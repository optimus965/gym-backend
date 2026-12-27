package com.gymdesk.organizations.api;

import com.gymdesk.organizations.domain.GymSettings;

/** GymSettings wire shape, matching the client's GymSettings.fromJson. */
public record GymSettingsDto(String attendancePolicy, String duesActivationPolicy,
                             boolean duesPolicyIsProvisional, int defaultPlanDurationDays,
                             String currencyCode, String timezone) {
    public static GymSettingsDto from(GymSettings s) {
        return new GymSettingsDto(s.getAttendancePolicy(), s.getDuesActivationPolicy(),
                s.isDuesPolicyIsProvisional(), s.getDefaultPlanDurationDays(),
                s.getCurrencyCode(), s.getTimezone());
    }
}
