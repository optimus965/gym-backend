package com.gymdesk.authorization.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A role assignment: binds a user to a role within a scope. A null
 * {@code organizationId} is a platform-global grant; a null {@code branchId}
 * (with an org set) is organization-wide; both set is branch-scoped.
 */
@Entity
@Table(name = "user_roles")
public class UserRoleEntity {

    @Id
    private String id;

    @Column(name = "user_id", nullable = false)
    private String userId;

    @Column(name = "role_id", nullable = false)
    private String roleId;

    @Column(name = "organization_id")
    private String organizationId;

    @Column(name = "branch_id")
    private String branchId;

    protected UserRoleEntity() {}

    public UserRoleEntity(String id, String userId, String roleId, String organizationId, String branchId) {
        this.id = id;
        this.userId = userId;
        this.roleId = roleId;
        this.organizationId = organizationId;
        this.branchId = branchId;
    }

    public String getId() {
        return id;
    }

    public String getUserId() {
        return userId;
    }

    public String getRoleId() {
        return roleId;
    }

    public String getOrganizationId() {
        return organizationId;
    }

    public String getBranchId() {
        return branchId;
    }
}
