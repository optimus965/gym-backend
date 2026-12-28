package com.gymdesk.authorization.application;

import com.gymdesk.authorization.api.AssignRoleRequest;
import com.gymdesk.authorization.api.RoleAssignmentDto;
import com.gymdesk.authorization.api.RoleDto;
import com.gymdesk.authorization.domain.PermissionJpaRepository;
import com.gymdesk.authorization.domain.RoleEntity;
import com.gymdesk.authorization.domain.RoleJpaRepository;
import com.gymdesk.authorization.domain.UserRoleEntity;
import com.gymdesk.authorization.domain.UserRoleJpaRepository;
import com.gymdesk.shared.error.AccessDeniedAppException;
import com.gymdesk.shared.error.ConflictException;
import com.gymdesk.shared.error.ErrorCode;
import com.gymdesk.shared.error.NotFoundException;
import com.gymdesk.shared.error.ValidationAppException;
import com.gymdesk.tenant.TenantSession;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Scoped role administration: list defaults + org custom roles, clone a default into a
 * custom role, edit custom permissions, delete custom roles. Enforces that tenants can
 * never modify protected defaults, obtain platform permissions, or grant capabilities
 * they do not themselves hold (anti-escalation). Every change is audited.
 */
@Service
public class RoleService {

    private static final Logger log = LoggerFactory.getLogger(RoleService.class);
    private static final String PLATFORM_PREFIX = "platform.";
    private static final String OWNER_ROLE_ID = "role.default.gymOwner";

    private final RoleJpaRepository roles;
    private final UserRoleJpaRepository assignments;
    private final PermissionJpaRepository permissions;
    private final BranchDirectory branches;
    private final UserDirectory users;
    private final AccessService access;
    private final AuditService audit;
    private final TenantSession tenant;

    public RoleService(RoleJpaRepository roles, UserRoleJpaRepository assignments,
                       PermissionJpaRepository permissions, BranchDirectory branches,
                       UserDirectory users, AccessService access, AuditService audit,
                       TenantSession tenant) {
        this.roles = roles;
        this.assignments = assignments;
        this.permissions = permissions;
        this.branches = branches;
        this.users = users;
        this.access = access;
        this.audit = audit;
        this.tenant = tenant;
    }

    @Transactional(readOnly = true)
    public List<RoleDto> list(String organizationId) {
        access.forCurrentUserInOrg(organizationId).require("roles.read");
        List<RoleDto> result = new ArrayList<>();
        roles.findByProtectedRoleTrue().stream()
                .sorted(java.util.Comparator.comparing(RoleEntity::getName))
                .forEach(r -> result.add(RoleDto.from(r)));
        roles.findByOrganizationId(organizationId).stream()
                .sorted(java.util.Comparator.comparing(RoleEntity::getName))
                .forEach(r -> result.add(RoleDto.from(r)));
        return result;
    }

    @Transactional
    public RoleDto clone(String organizationId, String sourceRoleId, String name) {
        AccessContext ctx = access.forCurrentUserInOrg(organizationId);
        ctx.require("roles.manage");

        RoleEntity source = roles.findById(sourceRoleId)
                .orElseThrow(() -> new NotFoundException("Source role not found"));
        // Source must be a global protected default or a custom role of this org.
        if (!source.isProtectedRole()
                && !organizationId.equals(source.getOrganizationId())) {
            throw new AccessDeniedAppException("Cannot clone a role from another organization");
        }
        String trimmedName = name.trim();
        if (roles.existsByOrganizationIdAndNameIgnoreCase(organizationId, trimmedName)) {
            throw new ConflictException("A role with this name already exists");
        }

        // Anti-escalation: the clone may only carry permissions the caller holds, and
        // never platform permissions.
        Set<String> grantable = source.getPermissions().stream()
                .filter(p -> !p.startsWith(PLATFORM_PREFIX))
                .filter(ctx::can)
                .collect(Collectors.toCollection(LinkedHashSet::new));

        RoleEntity custom = new RoleEntity(
                "role.custom." + UUID.randomUUID(),
                trimmedName,
                false,
                null,
                organizationId,
                "Cloned from " + source.getName(),
                grantable);
        roles.save(custom);
        audit.record(ctx.userId(), "role.cloned", "role", custom.getId(), organizationId, null,
                "from=" + source.getId(), "success");
        log.info("event=authorization.role.cloned organizationId={} outcome=success", organizationId);
        return RoleDto.from(custom);
    }

    @Transactional
    public RoleDto updatePermissions(String roleId, List<String> requestedPermissions) {
        RoleEntity role = roles.findById(roleId)
                .orElseThrow(() -> new NotFoundException("Role not found"));
        if (role.isProtectedRole() || role.getOrganizationId() == null) {
            throw new AccessDeniedAppException(ErrorCode.PROTECTED_ROLE_IMMUTABLE,
                    "Protected roles cannot be modified");
        }
        AccessContext ctx = access.forCurrentUserInOrg(role.getOrganizationId());
        ctx.require("roles.manage");

        Set<String> catalog = permissions.findAll().stream()
                .map(p -> p.getKey())
                .collect(Collectors.toSet());
        Set<String> requested = new LinkedHashSet<>(requestedPermissions);
        for (String p : requested) {
            if (!catalog.contains(p)) {
                throw new ValidationAppException("Unknown permission: " + p);
            }
            if (p.startsWith(PLATFORM_PREFIX)) {
                throw new AccessDeniedAppException("Platform permissions cannot be granted to a tenant role");
            }
            if (!ctx.can(p)) {
                throw new AccessDeniedAppException("You cannot grant a permission you do not hold: " + p);
            }
        }
        role.setPermissions(requested);
        roles.save(role);
        audit.record(ctx.userId(), "role.permissions.updated", "role", role.getId(),
                role.getOrganizationId(), null, "permissions=" + requested.size(), "success");
        log.info("event=authorization.role.permissions_updated organizationId={} outcome=success",
                role.getOrganizationId());
        return RoleDto.from(role);
    }

    @Transactional
    public void delete(String roleId) {
        RoleEntity role = roles.findById(roleId)
                .orElseThrow(() -> new NotFoundException("Role not found"));
        if (role.isProtectedRole() || role.getOrganizationId() == null) {
            throw new AccessDeniedAppException(ErrorCode.PROTECTED_ROLE_IMMUTABLE,
                    "Protected roles cannot be deleted");
        }
        AccessContext ctx = access.forCurrentUserInOrg(role.getOrganizationId());
        ctx.require("roles.manage");
        if (assignments.existsByRoleId(roleId)) {
            throw new ConflictException(ErrorCode.ROLE_IN_USE, "Role is assigned to users and cannot be deleted");
        }
        roles.delete(role);
        audit.record(ctx.userId(), "role.deleted", "role", roleId, role.getOrganizationId(), null, null, "success");
        log.info("event=authorization.role.deleted organizationId={} outcome=success", role.getOrganizationId());
    }

    // --- Onboarding bootstrap -------------------------------------------------

    /**
     * Grants the founding owner the protected Gym Owner role, organization-wide, for a
     * newly created organization.
     *
     * <p>Unlike {@link #assign}, this is NOT a delegated grant: a self-onboarding user holds
     * no prior permissions, so the anti-escalation and {@code roles.assign} checks cannot and
     * must not apply — they would make self-service onboarding impossible. It is therefore
     * deliberately unchecked and must be called ONLY from the atomic org-creation use case,
     * for an organization the same transaction just created (never from a request-driven
     * assignment path). Runs {@code MANDATORY} so it commits atomically with that org.
     */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void bootstrapOrganizationOwner(String userId, String organizationId) {
        UserRoleEntity grant = new UserRoleEntity(
                "ur." + UUID.randomUUID(), userId, OWNER_ROLE_ID, organizationId, null);
        assignments.save(grant);
        audit.record(userId, "organization.owner.bootstrapped", "user_role", grant.getId(),
                organizationId, null, "role=" + OWNER_ROLE_ID + " subject=" + userId, "success");
        log.info("event=authorization.assignment.changed operation=bootstrap organizationId={} outcome=success",
                organizationId);
    }

    // --- Role assignment (grant authorization) -------------------------------

    /** Scoped assignments within the organization. Requires permission to view roles. */
    @Transactional(readOnly = true)
    public List<RoleAssignmentDto> listAssignments(String organizationId) {
        access.forCurrentUserInOrg(organizationId).require("roles.read");
        return assignments.findByOrganizationIdOrderByUserId(organizationId).stream()
                .map(RoleAssignmentDto::from)
                .toList();
    }

    /**
     * Grants a role to a user within a scope. Enforces separate grant authority
     * ({@code roles.assign}), anti-escalation (the caller may grant only capabilities
     * and scopes it itself holds), tenant isolation (no cross-org role, no platform
     * role, branch must belong to the org) and deny-by-default.
     */
    @Transactional
    public RoleAssignmentDto assign(String organizationId, AssignRoleRequest req) {
        AccessContext ctx = access.forCurrentUserInOrg(organizationId);
        ctx.require("roles.assign");

        RoleEntity role = roles.findById(req.roleId())
                .orElseThrow(() -> new NotFoundException("Role not found"));
        // Platform roles are never assignable through the tenant API.
        if ("platformAdministrator".equals(role.getDefaultKey())
                || role.getPermissions().stream().anyMatch(p -> p.startsWith(PLATFORM_PREFIX))) {
            throw new AccessDeniedAppException("Platform roles cannot be assigned");
        }
        // A custom role is usable only within the organization that owns it; protected
        // defaults are global templates and assignable in any org.
        if (!role.isProtectedRole() && !organizationId.equals(role.getOrganizationId())) {
            throw new AccessDeniedAppException("Cannot assign a role from another organization");
        }
        if (users.find(req.userId()).isEmpty()) {
            throw new ValidationAppException("Unknown user");
        }

        String branchId = blankToNull(req.branchId());
        if (branchId == null) {
            // Org-wide grants may be delegated only by an org-wide administrator.
            if (!ctx.hasOrgWideReach()) {
                throw new AccessDeniedAppException("You cannot grant an organization-wide role");
            }
        } else {
            tenant.bind(organizationId);
            if (!branches.branchBelongsToOrganization(branchId, organizationId)) {
                throw new ValidationAppException("Branch does not belong to this organization");
            }
            ctx.requireBranch(branchId);
        }

        // Anti-escalation: every capability granted must be one the caller holds in this
        // org. Self-service permissions act only on the grantee's own record (ownership
        // gated), so delegating them is not an escalation and is exempt.
        for (String p : role.getPermissions()) {
            if (!isSelfScoped(p) && !ctx.can(p)) {
                throw new AccessDeniedAppException("You cannot grant a permission you do not hold: " + p);
            }
        }

        boolean duplicate = assignments.findByUserId(req.userId()).stream()
                .anyMatch(a -> a.getRoleId().equals(req.roleId())
                        && Objects.equals(organizationId, a.getOrganizationId())
                        && Objects.equals(branchId, a.getBranchId()));
        if (duplicate) {
            throw new ConflictException(ErrorCode.ASSIGNMENT_EXISTS, "This role is already assigned in the same scope");
        }

        UserRoleEntity assignment = new UserRoleEntity(
                "ur." + UUID.randomUUID(), req.userId(), req.roleId(), organizationId, branchId);
        assignments.save(assignment);
        audit.record(ctx.userId(), "authorization.assignment.granted", "user_role", assignment.getId(),
                organizationId, branchId, "role=" + req.roleId() + " subject=" + req.userId(), "success");
        log.info("event=authorization.assignment.changed operation=granted organizationId={} outcome=success",
                organizationId);
        return RoleAssignmentDto.from(assignment);
    }

    /**
     * Revokes an assignment. Requires {@code roles.assign} and the authority to act on
     * the assignment's scope. Refuses to remove the last owner of an organization: the
     * owner grants are locked for update to block a concurrent double-revoke race.
     */
    @Transactional
    public void revoke(String assignmentId) {
        UserRoleEntity assignment = assignments.findById(assignmentId)
                .orElseThrow(() -> new NotFoundException("Assignment not found"));
        String organizationId = assignment.getOrganizationId();
        if (organizationId == null) {
            // Platform-global grants are not managed through the tenant API.
            throw new AccessDeniedAppException("Platform grants cannot be revoked here");
        }
        AccessContext ctx = access.forCurrentUserInOrg(organizationId);
        ctx.require("roles.assign");

        if (assignment.getBranchId() == null) {
            if (!ctx.hasOrgWideReach()) {
                throw new AccessDeniedAppException("You cannot revoke an organization-wide grant");
            }
        } else {
            ctx.requireBranch(assignment.getBranchId());
        }

        if (OWNER_ROLE_ID.equals(assignment.getRoleId())) {
            List<UserRoleEntity> ownerGrants = assignments.lockByRoleIdAndOrganizationId(OWNER_ROLE_ID, organizationId);
            long remainingOwners = ownerGrants.stream()
                    .filter(a -> !a.getId().equals(assignmentId))
                    .map(UserRoleEntity::getUserId)
                    .distinct()
                    .count();
            if (remainingOwners == 0) {
                throw new ConflictException(ErrorCode.OWNER_REQUIRED,
                        "The organization must keep at least one owner");
            }
        }

        assignments.delete(assignment);
        audit.record(ctx.userId(), "authorization.assignment.revoked", "user_role", assignmentId,
                organizationId, assignment.getBranchId(),
                "role=" + assignment.getRoleId() + " subject=" + assignment.getUserId(), "success");
        log.info("event=authorization.assignment.changed operation=revoked organizationId={} outcome=success",
                organizationId);
    }

    /** Self-service permissions act only on the holder's own linked record. */
    private static boolean isSelfScoped(String permission) {
        return permission.startsWith("self.") || permission.equals("attendance.self");
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
