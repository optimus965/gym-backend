package com.gymdesk.members.application;

import com.gymdesk.authorization.application.AccessContext;
import com.gymdesk.authorization.application.AccessService;
import com.gymdesk.members.domain.MemberEntity;
import com.gymdesk.members.domain.MemberJpaRepository;
import com.gymdesk.security.CurrentUser;
import com.gymdesk.shared.error.NotFoundException;
import com.gymdesk.tenant.TenantSession;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Resolves a member referenced by id alone (the {@code /members/{id}} endpoints carry
 * no organization). The member's organization is discovered by searching only the
 * organizations the caller belongs to — so RLS is never bypassed and a member outside
 * the caller's orgs is simply not found. On success the tenant context is bound to the
 * member's organization for the rest of the transaction.
 *
 * <p>Public to sibling feature modules (memberships, payments, attendance) as a
 * deliberate members-module interface.
 */
@Service
public class MemberLocator {

    private final MemberJpaRepository members;
    private final AccessService access;
    private final TenantSession tenant;
    private final CurrentUser currentUser;

    public MemberLocator(MemberJpaRepository members, AccessService access,
                         TenantSession tenant, CurrentUser currentUser) {
        this.members = members;
        this.access = access;
        this.tenant = tenant;
        this.currentUser = currentUser;
    }

    public record Located(MemberEntity member, String organizationId, AccessContext access) {}

    /** Must be called within a transaction (it binds the RLS tenant context). */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public Located locate(String memberId) {
        String userId = currentUser.requireUserId();
        for (String orgId : access.organizationsForUser(userId)) {
            tenant.bind(orgId);
            Optional<MemberEntity> found = members.findByIdAndOrganizationId(memberId, orgId);
            if (found.isPresent()) {
                return new Located(found.get(), orgId, access.forUserInOrg(userId, orgId));
            }
        }
        throw new NotFoundException("Member not found");
    }
}
