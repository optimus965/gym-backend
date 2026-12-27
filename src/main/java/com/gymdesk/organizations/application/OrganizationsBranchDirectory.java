package com.gymdesk.organizations.application;

import com.gymdesk.authorization.application.BranchDirectory;
import com.gymdesk.organizations.domain.BranchJpaRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implements authorization's {@link BranchDirectory} SPI from the organizations module's
 * branch store. Runs inside the caller's transaction ({@code MANDATORY}) so the tenant
 * context the caller bound applies to the row-level-security-protected {@code branches} read.
 */
@Component
public class OrganizationsBranchDirectory implements BranchDirectory {

    private final BranchJpaRepository branches;

    public OrganizationsBranchDirectory(BranchJpaRepository branches) {
        this.branches = branches;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY, readOnly = true)
    public boolean branchBelongsToOrganization(String branchId, String organizationId) {
        return branches.findByIdAndOrganizationId(branchId, organizationId).isPresent();
    }
}
