package com.gymdesk.organizations.domain;

import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/** A gym organization (tenant). Owns branches, members, plans and settings. */
@Entity
@Table(name = "organizations")
public class OrganizationEntity {

    @Id
    private String id;

    private String name;

    @Embedded
    private GymSettings settings = new GymSettings();

    @Version
    private long version;

    protected OrganizationEntity() {}

    /** Creates a new organization with its onboarding settings. */
    public OrganizationEntity(String id, String name, GymSettings settings) {
        this.id = id;
        this.name = name;
        this.settings = settings;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public GymSettings getSettings() {
        return settings;
    }

    public long getVersion() {
        return version;
    }
}
