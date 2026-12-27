package com.gymdesk.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** A global user identity. Membership and grants are scoped separately. */
@Entity
@Table(name = "users")
public class UserEntity {

    @Id
    private String id;

    @Column(name = "display_name", nullable = false)
    private String displayName;

    @Column(nullable = false)
    private String email;

    @Column(name = "is_platform_admin", nullable = false)
    private boolean platformAdmin;

    @Column(name = "linked_member_id")
    private String linkedMemberId;

    @Column(name = "created_at", nullable = false, updatable = false, insertable = false)
    private Instant createdAt;

    protected UserEntity() {}

    public UserEntity(String id, String displayName, String email, boolean platformAdmin, String linkedMemberId) {
        this.id = id;
        this.displayName = displayName;
        this.email = email;
        this.platformAdmin = platformAdmin;
        this.linkedMemberId = linkedMemberId;
    }

    public String getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getEmail() {
        return email;
    }

    public boolean isPlatformAdmin() {
        return platformAdmin;
    }

    public String getLinkedMemberId() {
        return linkedMemberId;
    }

    public void setLinkedMemberId(String linkedMemberId) {
        this.linkedMemberId = linkedMemberId;
    }
}
