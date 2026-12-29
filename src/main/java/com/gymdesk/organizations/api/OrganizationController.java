package com.gymdesk.organizations.api;

import com.gymdesk.organizations.application.WorkspaceService;
import com.gymdesk.plans.api.CreatePlanRequest;
import com.gymdesk.plans.api.PlanDto;
import com.gymdesk.plans.api.UpdatePlanRequest;
import com.gymdesk.plans.application.PlanService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Workspace endpoints: organization, settings, branches, plans. */
@RestController
@RequestMapping("/orgs/{orgId}")
public class OrganizationController {

    private final WorkspaceService workspace;
    private final PlanService plans;

    public OrganizationController(WorkspaceService workspace, PlanService plans) {
        this.workspace = workspace;
        this.plans = plans;
    }

    @GetMapping
    public OrganizationDto getOrganization(@PathVariable("orgId") String orgId) {
        return workspace.getOrganization(orgId);
    }

    @PutMapping("/settings")
    public OrganizationDto updateSettings(@PathVariable("orgId") String orgId,
                                          @Valid @RequestBody UpdateSettingsRequest request) {
        return workspace.updateSettings(orgId, request);
    }

    @GetMapping("/branches")
    public List<BranchDto> branches(@PathVariable("orgId") String orgId) {
        return workspace.listBranches(orgId);
    }

    @PostMapping("/branches")
    public ResponseEntity<BranchDto> createBranch(@PathVariable("orgId") String orgId,
                                                  @Valid @RequestBody CreateBranchRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(workspace.createBranch(orgId, request));
    }

    @GetMapping("/plans")
    public List<PlanDto> plansList(@PathVariable("orgId") String orgId,
                                   @RequestParam(name = "activeOnly", defaultValue = "true") boolean activeOnly) {
        return plans.listPlans(orgId, activeOnly);
    }

    @PostMapping("/plans")
    public ResponseEntity<PlanDto> createPlan(@PathVariable("orgId") String orgId,
                                              @Valid @RequestBody CreatePlanRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(plans.createPlan(orgId, request));
    }

    @PutMapping("/plans/{planId}")
    public PlanDto updatePlan(@PathVariable("orgId") String orgId,
                              @PathVariable("planId") String planId,
                              @Valid @RequestBody UpdatePlanRequest request) {
        return plans.updatePlan(orgId, planId, request);
    }
}
