package com.gymdesk.authorization.application;

import com.gymdesk.authorization.api.RoleAssignmentDto;
import com.gymdesk.authorization.domain.RoleEntity;
import com.gymdesk.authorization.domain.RoleJpaRepository;
import com.gymdesk.authorization.domain.UserRoleEntity;
import com.gymdesk.authorization.domain.UserRoleJpaRepository;
import com.gymdesk.shared.error.AccessDeniedAppException;
import com.gymdesk.shared.error.ErrorCode;
import com.gymdesk.shared.error.NotFoundException;
import com.gymdesk.shared.error.ValidationAppException;
import com.gymdesk.tenant.TenantSession;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Authorization-side rules for staff onboarding, so the {@code identity} module (which owns
 * the user store and the invitations table) can enforce grant policy and apply grants
 * without reaching into this module's repositories. Keeps the module graph acyclic:
 * {@code identity} depends on this application API; {@code authorization} never depends back.
 *
 * <p>Mirrors {@link RoleService#assign} but splits the two moments of a staff invitation:
 * <ul>
 *   <li>{@link #requireCanInvite} runs the <em>inviter's</em> checks when the invitation is
 *       created (permission, anti-escalation, tenant/branch scope, non-grantable roles);</li>
 *   <li>{@link #applyInvitedGrant} creates the grant when the invitee <em>accepts</em>. The
 *       invitee holds no prior permissions, so caller anti-escalation cannot apply — the
 *       authorization already happened at invite time — exactly as
 *       {@link RoleService#bootstrapOrganizationOwner} is a separate unchecked path. Role and
 *       branch are still revalidated as defence in depth.</li>
 * </ul>
 */
@Service
public class StaffRoleGrants {

    private static final Logger log = LoggerFactory.getLogger(StaffRoleGrants.class);
    private static final String PLATFORM_PREFIX = "platform.";
    private static final String OWNER_ROLE_ID = "role.default.gymOwner";
    private static final String PLATFORM_ROLE_ID = "role.default.platformAdministrator";
    private static final String MEMBER_ROLE_ID = "role.default.member";
    private static final String TRAINER_ROLE_ID = "role.default.trainer";

    private final RoleJpaRepository roles;
    private final UserRoleJpaRepository assignments;
    private final BranchDirectory branches;
    private final AccessService access;
    private final AuditService audit;
    private final TenantSession tenant;

    public StaffRoleGrants(RoleJpaRepository roles, UserRoleJpaRepository assignments,
                           BranchDirectory branches, AccessService access, AuditService audit,
                           TenantSession tenant) {
        this.roles = roles;
        this.assignments = assignments;
        this.branches = branches;
        this.access = access;
        this.audit = audit;
        this.tenant = tenant;
    }

    /**
     * Validates that the current caller may invite/grant {@code roleId} within
     * {@code organizationId} (optionally scoped to {@code branchId}). Throws on any
     * violation; returns normally when the invite is permitted. Call before storing an
     * invitation. Requires {@code staff.manage} (the staff-administration capability).
     */
    @Transactional
    public void requireCanInvite(String organizationId, String roleId, String branchId) {
        AccessContext ctx = access.forCurrentUserInOrg(organizationId);
        ctx.require("staff.manage");

        RoleEntity role = grantableRole(organizationId, roleId);

        String branch = blankToNull(branchId);
        if (branch == null) {
            if (!ctx.hasOrgWideReach()) {
                throw new AccessDeniedAppException("You cannot grant an organization-wide role");
            }
        } else {
            tenant.bind(organizationId);
            if (!branches.branchBelongsToOrganization(branch, organizationId)) {
                throw new ValidationAppException("Branch does not belong to this organization");
            }
            ctx.requireBranch(branch);
        }

        // Anti-escalation: the inviter may only confer capabilities it itself holds. Self-service
        // permissions act only on the grantee's own record, so delegating them is not escalation.
        for (String p : role.getPermissions()) {
            if (!isSelfScoped(p) && !ctx.can(p)) {
                throw new AccessDeniedAppException("You cannot grant a permission you do not hold: " + p);
            }
        }
    }

    /**
     * Creates the grant for an accepted invitation. Pre-authorized (the inviter was checked at
     * {@link #requireCanInvite}), so no caller anti-escalation — but the role must still be
     * grantable and a named branch must still belong to the organization. Idempotent: if the
     * same scoped grant already exists it is returned unchanged. Runs {@code MANDATORY} so it
     * commits atomically with the invitation being marked accepted.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public RoleAssignmentDto applyInvitedGrant(String userId, String roleId,
                                               String organizationId, String branchId) {
        grantableRole(organizationId, roleId);
        String branch = blankToNull(branchId);
        if (branch != null) {
            tenant.bind(organizationId);
            if (!branches.branchBelongsToOrganization(branch, organizationId)) {
                throw new ValidationAppException("Branch does not belong to this organization");
            }
        }

        UserRoleEntity existing = assignments.findByUserId(userId).stream()
                .filter(a -> a.getRoleId().equals(roleId)
                        && Objects.equals(organizationId, a.getOrganizationId())
                        && Objects.equals(branch, a.getBranchId()))
                .findFirst()
                .orElse(null);
        if (existing != null) {
            return RoleAssignmentDto.from(existing);
        }

        UserRoleEntity grant = new UserRoleEntity(
                "ur." + UUID.randomUUID(), userId, roleId, organizationId, branch);
        assignments.save(grant);
        audit.record(userId, "authorization.assignment.invited", "user_role", grant.getId(),
                organizationId, branch, "role=" + roleId + " subject=" + userId, "success");
        log.info("event=authorization.assignment.changed operation=invited organizationId={} outcome=success",
                organizationId);
        return RoleAssignmentDto.from(grant);
    }

    /**
     * Every staff (non-member, non-platform) role assignment in the organization, as wire DTOs.
     * Requires {@code staff.manage}. The {@code identity} module groups these by user and joins
     * the user profiles to build the staff directory.
     */
    @Transactional(readOnly = true)
    public List<RoleAssignmentDto> staffAssignmentsInOrg(String organizationId) {
        access.forCurrentUserInOrg(organizationId).require("staff.manage");
        return assignments.findByOrganizationIdOrderByUserId(organizationId).stream()
                .filter(a -> isStaffRole(a.getRoleId()))
                .map(RoleAssignmentDto::from)
                .toList();
    }

    /**
     * Assignments of the protected Trainer role in the organization, as wire DTOs. Requires only
     * {@code members.read} (not {@code staff.manage}), because anyone who manages members needs to
     * populate the "assign a trainer" picker — a receptionist assigns trainers without being a
     * staff administrator. The {@code identity} module resolves these to user profiles.
     */
    @Transactional(readOnly = true)
    public List<RoleAssignmentDto> trainerAssignmentsInOrg(String organizationId) {
        access.forCurrentUserInOrg(organizationId).require("members.read");
        return assignments.findByOrganizationIdOrderByUserId(organizationId).stream()
                .filter(a -> TRAINER_ROLE_ID.equals(a.getRoleId()))
                .map(RoleAssignmentDto::from)
                .toList();
    }

    /** A role that may be granted to staff: exists, is not the owner or a platform role. */
    private RoleEntity grantableRole(String organizationId, String roleId) {
        RoleEntity role = roles.findById(roleId)
                .orElseThrow(() -> new NotFoundException("Role not found"));
        boolean platform = PLATFORM_ROLE_ID.equals(role.getId())
                || "platformAdministrator".equals(role.getDefaultKey())
                || role.getPermissions().stream().anyMatch(p -> p.startsWith(PLATFORM_PREFIX));
        if (platform || OWNER_ROLE_ID.equals(role.getId())) {
            throw new AccessDeniedAppException(ErrorCode.ROLE_NOT_GRANTABLE,
                    "This role cannot be granted to staff");
        }
        // A custom role is usable only within its own organization; protected defaults are global.
        if (!role.isProtectedRole() && !organizationId.equals(role.getOrganizationId())) {
            throw new AccessDeniedAppException("Cannot assign a role from another organization");
        }
        return role;
    }

    private static boolean isStaffRole(String roleId) {
        return !MEMBER_ROLE_ID.equals(roleId) && !PLATFORM_ROLE_ID.equals(roleId);
    }

    private static boolean isSelfScoped(String permission) {
        return permission.startsWith("self.") || permission.equals("attendance.self");
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
