package com.gymdesk.authorization.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.HashSet;
import java.util.Set;

/**
 * A role: either a protected global default ({@code isProtected}, {@code defaultKey}
 * set, no organization) or a tenant custom role (org-scoped, editable). Permissions
 * are stored in the {@code role_permissions} join table, each keyed to the catalog.
 */
@Entity
@Table(name = "roles")
public class RoleEntity {

    @Id
    private String id;

    @Column(nullable = false)
    private String name;

    @Column(name = "is_protected", nullable = false)
    private boolean protectedRole;

    @Column(name = "default_key")
    private String defaultKey;

    @Column(name = "organization_id")
    private String organizationId;

    @Column(nullable = false)
    private String description = "";

    @Version
    private long version;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "role_permissions", joinColumns = @JoinColumn(name = "role_id"))
    @Column(name = "permission_key")
    private Set<String> permissions = new HashSet<>();

    protected RoleEntity() {}

    public RoleEntity(String id, String name, boolean protectedRole, String defaultKey,
                      String organizationId, String description, Set<String> permissions) {
        this.id = id;
        this.name = name;
        this.protectedRole = protectedRole;
        this.defaultKey = defaultKey;
        this.organizationId = organizationId;
        this.description = description == null ? "" : description;
        this.permissions = new HashSet<>(permissions);
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public boolean isProtectedRole() {
        return protectedRole;
    }

    public String getDefaultKey() {
        return defaultKey;
    }

    public String getOrganizationId() {
        return organizationId;
    }

    public String getDescription() {
        return description;
    }

    public long getVersion() {
        return version;
    }

    public Set<String> getPermissions() {
        return permissions;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setDescription(String description) {
        this.description = description == null ? "" : description;
    }

    public void setPermissions(Set<String> permissions) {
        this.permissions = new HashSet<>(permissions);
    }
}
