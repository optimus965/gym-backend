package com.gymdesk.members.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;

/** A gym member record, owned by an organization and homed at a branch. */
@Entity
@Table(name = "members")
public class MemberEntity {

    @Id
    private String id;

    @Column(name = "organization_id", nullable = false)
    private String organizationId;

    @Column(name = "branch_id", nullable = false)
    private String branchId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String phone;

    private String email;

    private String notes;

    @Column(name = "assigned_trainer_user_id")
    private String assignedTrainerUserId;

    @Column(name = "linked_user_id")
    private String linkedUserId;

    @Column(nullable = false)
    private boolean archived;

    @Column(name = "created_at_utc", nullable = false, updatable = false)
    private Instant createdAtUtc;

    @Version
    private long version;

    protected MemberEntity() {}

    public MemberEntity(String id, String organizationId, String branchId, String name, String phone,
                        String email, String notes, String assignedTrainerUserId, String linkedUserId,
                        Instant createdAtUtc) {
        this.id = id;
        this.organizationId = organizationId;
        this.branchId = branchId;
        this.name = name;
        this.phone = phone;
        this.email = email;
        this.notes = notes;
        this.assignedTrainerUserId = assignedTrainerUserId;
        this.linkedUserId = linkedUserId;
        this.archived = false;
        this.createdAtUtc = createdAtUtc;
    }

    public String getId() {
        return id;
    }

    public String getOrganizationId() {
        return organizationId;
    }

    public String getBranchId() {
        return branchId;
    }

    public String getName() {
        return name;
    }

    public String getPhone() {
        return phone;
    }

    public String getEmail() {
        return email;
    }

    public String getNotes() {
        return notes;
    }

    public String getAssignedTrainerUserId() {
        return assignedTrainerUserId;
    }

    public String getLinkedUserId() {
        return linkedUserId;
    }

    public boolean isArchived() {
        return archived;
    }

    public Instant getCreatedAtUtc() {
        return createdAtUtc;
    }

    public long getVersion() {
        return version;
    }

    // --- mutators for the update use case (identity, org, links stay fixed) ---

    public void setBranchId(String branchId) {
        this.branchId = branchId;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public void setAssignedTrainerUserId(String assignedTrainerUserId) {
        this.assignedTrainerUserId = assignedTrainerUserId;
    }

    public void setArchived(boolean archived) {
        this.archived = archived;
    }
}
