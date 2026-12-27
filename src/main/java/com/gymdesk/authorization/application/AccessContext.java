package com.gymdesk.authorization.application;

import com.gymdesk.shared.error.AccessDeniedAppException;
import java.util.Set;

/**
 * The caller's effective access within one organization, computed from authoritative
 * grant state on each request (never from token claims). Mirrors the client's
 * AccessController so UI gating and server enforcement agree — but this is the
 * authoritative boundary.
 *
 * <p>Permissions combine only within the scope each grant was given in: a branch-A
 * manager plus a branch-B trainer yields manager actions at A and only trainer actions
 * at B. Org-wide grants apply to every branch of the org; grants in another org confer
 * nothing here.
 */
public final class AccessContext {

    private final String userId;
    private final String linkedMemberId;
    private final boolean platformAdmin;
    private final String organizationId;
    private final boolean orgMember;
    private final Set<String> permissions;
    private final MemberDataScope memberScope;
    private final boolean orgWideReach;
    private final Set<String> grantedBranchIds;

    AccessContext(String userId, String linkedMemberId, boolean platformAdmin, String organizationId,
                  boolean orgMember, Set<String> permissions, MemberDataScope memberScope,
                  boolean orgWideReach, Set<String> grantedBranchIds) {
        this.userId = userId;
        this.linkedMemberId = linkedMemberId;
        this.platformAdmin = platformAdmin;
        this.organizationId = organizationId;
        this.orgMember = orgMember;
        this.permissions = Set.copyOf(permissions);
        this.memberScope = memberScope;
        this.orgWideReach = orgWideReach;
        this.grantedBranchIds = Set.copyOf(grantedBranchIds);
    }

    public String userId() {
        return userId;
    }

    public String linkedMemberId() {
        return linkedMemberId;
    }

    public boolean isPlatformAdmin() {
        return platformAdmin;
    }

    public String organizationId() {
        return organizationId;
    }

    public MemberDataScope memberScope() {
        return memberScope;
    }

    public boolean can(String permission) {
        return permissions.contains(permission);
    }

    public boolean canAny(String... perms) {
        for (String p : perms) {
            if (permissions.contains(p)) {
                return true;
            }
        }
        return false;
    }

    // --- Requirements (throw 403 when unmet) -------------------------------

    /** The caller must hold at least one grant scoped to this organization. */
    public void requireOrgMembership() {
        if (!orgMember && !platformAdmin) {
            throw new AccessDeniedAppException("You are not a member of this organization");
        }
    }

    public void require(String permission) {
        if (!can(permission)) {
            throw new AccessDeniedAppException("Missing permission: " + permission);
        }
    }

    public void requireAny(String... perms) {
        if (!canAny(perms)) {
            throw new AccessDeniedAppException("Missing required permission");
        }
    }

    /**
     * Whether the caller holds an organization-wide grant (as opposed to only
     * branch-scoped grants). Required to delegate or revoke an org-wide assignment:
     * a branch-scoped administrator cannot grant across the whole organization.
     */
    public boolean hasOrgWideReach() {
        return orgWideReach;
    }

    /** Whether the caller may act on resources homed at {@code branchId}. */
    public boolean canActOnBranch(String branchId) {
        return orgWideReach || grantedBranchIds.contains(branchId);
    }

    public void requireBranch(String branchId) {
        if (!canActOnBranch(branchId)) {
            throw new AccessDeniedAppException("Not permitted to act on this branch");
        }
    }

    /**
     * Whether a given member record is visible under the caller's data scope.
     * Applied to lists, detail, search and history — not just buttons.
     */
    public boolean canSeeMember(String memberBranchId, String assignedTrainerUserId, String linkedUserId) {
        return switch (memberScope) {
            case NONE -> false;
            case SELF_ONLY -> linkedMemberId != null && userId.equals(linkedUserId);
            case ASSIGNED -> userId.equals(assignedTrainerUserId);
            case ALL -> orgWideReach || grantedBranchIds.contains(memberBranchId);
        };
    }
}
