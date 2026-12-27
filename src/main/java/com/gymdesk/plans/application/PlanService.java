package com.gymdesk.plans.application;

import com.gymdesk.authorization.application.AccessService;
import com.gymdesk.plans.api.PlanDto;
import com.gymdesk.plans.domain.PlanJpaRepository;
import com.gymdesk.tenant.TenantSession;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads membership plans for an organization, tenant-scoped. */
@Service
public class PlanService {

    private final PlanJpaRepository plans;
    private final AccessService access;
    private final TenantSession tenant;

    public PlanService(PlanJpaRepository plans, AccessService access, TenantSession tenant) {
        this.plans = plans;
        this.access = access;
        this.tenant = tenant;
    }

    @Transactional(readOnly = true)
    public List<PlanDto> listPlans(String organizationId, boolean activeOnly) {
        access.forCurrentUserInOrg(organizationId).require("plans.read");
        tenant.bind(organizationId);
        List<com.gymdesk.plans.domain.PlanEntity> result = activeOnly
                ? plans.findByOrganizationIdAndActiveTrueOrderByName(organizationId)
                : plans.findByOrganizationIdOrderByName(organizationId);
        return result.stream().map(PlanDto::from).toList();
    }
}
