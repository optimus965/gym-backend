package com.gymdesk.organizations.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A physical branch of an organization. */
@Entity
@Table(name = "branches")
public class BranchEntity {

    @Id
    private String id;

    @Column(name = "organization_id", nullable = false)
    private String organizationId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String city = "";

    protected BranchEntity() {}

    /** Creates a new branch of an organization. */
    public BranchEntity(String id, String organizationId, String name, String city) {
        this.id = id;
        this.organizationId = organizationId;
        this.name = name;
        this.city = city == null ? "" : city;
    }

    public String getId() {
        return id;
    }

    public String getOrganizationId() {
        return organizationId;
    }

    public String getName() {
        return name;
    }

    public String getCity() {
        return city;
    }
}
