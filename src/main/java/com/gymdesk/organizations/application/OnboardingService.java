package com.gymdesk.organizations.application;

import com.gymdesk.authorization.application.AuditService;
import com.gymdesk.authorization.application.RoleService;
import com.gymdesk.organizations.api.CreateOrganizationRequest;
import com.gymdesk.organizations.api.OrganizationDto;
import com.gymdesk.organizations.domain.BranchEntity;
import com.gymdesk.organizations.domain.BranchJpaRepository;
import com.gymdesk.organizations.domain.GymSettings;
import com.gymdesk.organizations.domain.OrganizationEntity;
import com.gymdesk.organizations.domain.OrganizationJpaRepository;
import com.gymdesk.security.CurrentUser;
import com.gymdesk.shared.config.AppProperties;
import com.gymdesk.tenant.TenantSession;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Self-service organization onboarding (CLAUDE.md slice #1). Any authenticated user may
 * create an organization and becomes its owner — no platform-administrator intervention.
 *
 * <p>The whole operation is atomic (CLAUDE.md "organization creation and owner-role
 * assignment must be atomic"): in one transaction it provisions the owner's account,
 * creates the organization + its first branch (under the new tenant's row-level-security
 * context) and assigns the protected Gym Owner role organization-wide. Any failure rolls
 * the entire thing back, leaving no half-created tenant.
 */
@Service
public class OnboardingService {

    private static final Logger log = LoggerFactory.getLogger(OnboardingService.class);

    private final OrganizationJpaRepository organizations;
    private final BranchJpaRepository branches;
    private final AccountProvisioning accounts;
    private final RoleService roles;
    private final AuditService audit;
    private final TenantSession tenant;
    private final CurrentUser currentUser;
    private final AppProperties props;

    public OnboardingService(OrganizationJpaRepository organizations, BranchJpaRepository branches,
                             AccountProvisioning accounts, RoleService roles, AuditService audit,
                             TenantSession tenant, CurrentUser currentUser, AppProperties props) {
        this.organizations = organizations;
        this.branches = branches;
        this.accounts = accounts;
        this.roles = roles;
        this.audit = audit;
        this.tenant = tenant;
        this.currentUser = currentUser;
        this.props = props;
    }

    @Transactional
    public OrganizationDto createOrganization(CreateOrganizationRequest req) {
        String userId = currentUser.requireUserId();
        accounts.ensureAccount(userId, req.ownerEmail(), req.ownerDisplayName());

        String orgId = "org." + UUID.randomUUID();
        // Bind the new tenant BEFORE inserting: the organizations/branches tables enforce RLS
        // WITH CHECK (org id = current tenant), so the context must match the rows written.
        tenant.bind(orgId);

        String currency = firstNonBlank(req.currencyCode(), props.tenant().defaultCurrency());
        String timezone = firstNonBlank(req.timezone(), props.tenant().defaultTimezone());
        OrganizationEntity org = new OrganizationEntity(orgId, req.name().trim(),
                new GymSettings(currency, timezone));
        organizations.save(org);

        BranchEntity branch = new BranchEntity("branch." + UUID.randomUUID(), orgId,
                req.firstBranchName().trim(), req.firstBranchCity());
        branches.save(branch);

        roles.bootstrapOrganizationOwner(userId, orgId);

        audit.record(userId, "organization.created", "organization", orgId, orgId, null,
                "name=" + org.getName(), "success");
        log.info("event=organization.created organizationId={} outcome=success", orgId);
        return OrganizationDto.from(org);
    }

    private static String firstNonBlank(String value, String fallback) {
        return (value != null && !value.isBlank()) ? value.trim() : fallback;
    }
}
