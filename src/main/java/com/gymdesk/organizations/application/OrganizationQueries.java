package com.gymdesk.organizations.application;

import com.gymdesk.organizations.domain.GymSettings;
import com.gymdesk.organizations.domain.OrganizationJpaRepository;
import com.gymdesk.shared.error.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read-only organization settings exposed to sibling modules (e.g. attendance),
 * as a deliberate public interface. Callers must have bound the tenant context.
 */
@Service
public class OrganizationQueries {

    private final OrganizationJpaRepository organizations;

    public OrganizationQueries(OrganizationJpaRepository organizations) {
        this.organizations = organizations;
    }

    public record SettingsView(boolean attendanceAllowsStaff, boolean attendanceAllowsSelf,
                               String duesActivationPolicy, String currencyCode, String timezone) {}

    @Transactional(propagation = Propagation.MANDATORY, readOnly = true)
    public SettingsView settingsFor(String organizationId) {
        GymSettings s = organizations.findById(organizationId)
                .orElseThrow(() -> new NotFoundException("Organization not found"))
                .getSettings();
        return new SettingsView(s.attendanceAllowsStaff(), s.attendanceAllowsSelf(),
                s.getDuesActivationPolicy(), s.getCurrencyCode(), s.getTimezone());
    }
}
