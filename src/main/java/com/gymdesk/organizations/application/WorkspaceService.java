package com.gymdesk.organizations.application;

import com.gymdesk.authorization.application.AccessContext;
import com.gymdesk.authorization.application.AccessService;
import com.gymdesk.organizations.api.BranchDto;
import com.gymdesk.organizations.api.CreateBranchRequest;
import com.gymdesk.organizations.api.OrganizationDto;
import com.gymdesk.organizations.api.UpdateSettingsRequest;
import com.gymdesk.organizations.domain.BranchEntity;
import com.gymdesk.organizations.domain.BranchJpaRepository;
import com.gymdesk.organizations.domain.OrganizationEntity;
import com.gymdesk.organizations.domain.OrganizationJpaRepository;
import com.gymdesk.shared.error.NotFoundException;
import com.gymdesk.tenant.TenantSession;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads organizations/branches and updates gym settings, all tenant-scoped. */
@Service
public class WorkspaceService {

    private static final Logger log = LoggerFactory.getLogger(WorkspaceService.class);

    private final OrganizationJpaRepository organizations;
    private final BranchJpaRepository branches;
    private final AccessService access;
    private final TenantSession tenant;

    public WorkspaceService(OrganizationJpaRepository organizations, BranchJpaRepository branches,
                            AccessService access, TenantSession tenant) {
        this.organizations = organizations;
        this.branches = branches;
        this.access = access;
        this.tenant = tenant;
    }

    @Transactional(readOnly = true)
    public OrganizationDto getOrganization(String organizationId) {
        access.forCurrentUserInOrg(organizationId).requireOrgMembership();
        tenant.bind(organizationId);
        return OrganizationDto.from(loadOrg(organizationId));
    }

    @Transactional(readOnly = true)
    public List<BranchDto> listBranches(String organizationId) {
        access.forCurrentUserInOrg(organizationId).requireOrgMembership();
        tenant.bind(organizationId);
        return branches.findByOrganizationIdOrderByName(organizationId).stream()
                .map(BranchDto::from)
                .toList();
    }

    @Transactional
    public BranchDto createBranch(String organizationId, CreateBranchRequest request) {
        AccessContext ctx = access.forCurrentUserInOrg(organizationId);
        ctx.require("branches.manage");
        tenant.bind(organizationId);
        loadOrg(organizationId); // 404 if the organization does not exist (RLS-scoped)
        BranchEntity branch = new BranchEntity("branch." + UUID.randomUUID(), organizationId,
                request.name().trim(), request.city());
        branches.save(branch);
        log.info("event=branch.created organizationId={} outcome=success", organizationId);
        return BranchDto.from(branch);
    }

    @Transactional
    public OrganizationDto updateSettings(String organizationId, UpdateSettingsRequest request) {
        AccessContext ctx = access.forCurrentUserInOrg(organizationId);
        ctx.require("settings.manage");
        tenant.bind(organizationId);
        OrganizationEntity org = loadOrg(organizationId);
        org.getSettings().update(
                request.attendancePolicy(),
                request.duesActivationPolicy(),
                request.duesPolicyIsProvisional(),
                request.defaultPlanDurationDays());
        organizations.save(org);
        log.info("event=settings.updated organizationId={} outcome=success", organizationId);
        return OrganizationDto.from(org);
    }

    private OrganizationEntity loadOrg(String organizationId) {
        return organizations.findById(organizationId)
                .orElseThrow(() -> new NotFoundException("Organization not found"));
    }
}
