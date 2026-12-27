package com.gymdesk.authorization.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A catalog permission (resource.action). Reference data owned by migrations. */
@Entity
@Table(name = "permissions")
public class PermissionEntity {

    @Id
    @Column(name = "key")
    private String key;

    @Column(nullable = false)
    private String label;

    @Column(nullable = false)
    private String category;

    protected PermissionEntity() {}

    public String getKey() {
        return key;
    }

    public String getLabel() {
        return label;
    }

    public String getCategory() {
        return category;
    }
}
