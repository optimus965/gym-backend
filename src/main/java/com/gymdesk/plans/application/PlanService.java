package com.gymdesk.plans.application;

import com.gymdesk.authorization.application.AccessService;
import com.gymdesk.plans.api.CreatePlanRequest;
import com.gymdesk.plans.api.PlanDto;
import com.gymdesk.plans.api.UpdatePlanRequest;
import com.gymdesk.plans.domain.PlanEntity;
import com.gymdesk.plans.domain.PlanJpaRepository;
import com.gymdesk.shared.error.NotFoundException;
import com.gymdesk.tenant.TenantSession;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads and manages membership plans for an organization, tenant-scoped.
 * Reading requires {@code plans.read}; creating/editing requires
 * {@code plans.manage}. Writes bind the tenant session so RLS confines them to
 * the caller's organization.
 */
@Service
public class PlanService {

    private static final Logger log = LoggerFactory.getLogger(PlanService.class);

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
        List<PlanEntity> result = activeOnly
                ? plans.findByOrganizationIdAndActiveTrueOrderByName(organizationId)
                : plans.findByOrganizationIdOrderByName(organizationId);
        return result.stream().map(PlanDto::from).toList();
    }

    @Transactional
    public PlanDto createPlan(String organizationId, CreatePlanRequest request) {
        access.forCurrentUserInOrg(organizationId).require("plans.manage");
        tenant.bind(organizationId);
        PlanEntity plan = new PlanEntity(
                "plan." + UUID.randomUUID(),
                organizationId,
                request.name().trim(),
                request.durationDays(),
                request.price().minorUnits(),
                request.price().currencyCode());
        plans.save(plan);
        log.info("event=plan.created organizationId={} planId={} outcome=success",
                organizationId, plan.getId());
        return PlanDto.from(plan);
    }

    @Transactional
    public PlanDto updatePlan(String organizationId, String planId, UpdatePlanRequest request) {
        access.forCurrentUserInOrg(organizationId).require("plans.manage");
        tenant.bind(organizationId);
        PlanEntity plan = plans.findByIdAndOrganizationId(planId, organizationId)
                .orElseThrow(() -> new NotFoundException("Plan not found"));
        plan.update(
                request.name().trim(),
                request.durationDays(),
                request.price().minorUnits(),
                request.price().currencyCode(),
                request.isActive());
        plans.save(plan);
        log.info("event=plan.updated organizationId={} planId={} active={} outcome=success",
                organizationId, plan.getId(), plan.isActive());
        return PlanDto.from(plan);
    }
}
