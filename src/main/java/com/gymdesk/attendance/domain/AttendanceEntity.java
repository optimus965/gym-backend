package com.gymdesk.attendance.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;

/**
 * A single attendance check-in. {@code timestampUtc} is the UTC instant; {@code date}
 * is the gym-local calendar date used for "today" grouping and the one-per-day rule.
 */
@Entity
@Table(name = "attendance")
public class AttendanceEntity {

    @Id
    private String id;

    @Column(name = "member_id", nullable = false)
    private String memberId;

    @Column(name = "organization_id", nullable = false)
    private String organizationId;

    @Column(name = "branch_id", nullable = false)
    private String branchId;

    @Column(name = "timestamp_utc", nullable = false)
    private Instant timestampUtc;

    @Column(nullable = false)
    private LocalDate date;

    @Column(nullable = false)
    private String method;

    @Column(name = "recorded_by_user_id", nullable = false)
    private String recordedByUserId;

    protected AttendanceEntity() {}

    public AttendanceEntity(String id, String memberId, String organizationId, String branchId,
                            Instant timestampUtc, LocalDate date, String method, String recordedByUserId) {
        this.id = id;
        this.memberId = memberId;
        this.organizationId = organizationId;
        this.branchId = branchId;
        this.timestampUtc = timestampUtc;
        this.date = date;
        this.method = method;
        this.recordedByUserId = recordedByUserId;
    }

    public String getId() {
        return id;
    }

    public String getMemberId() {
        return memberId;
    }

    public String getOrganizationId() {
        return organizationId;
    }

    public String getBranchId() {
        return branchId;
    }

    public Instant getTimestampUtc() {
        return timestampUtc;
    }

    public LocalDate getDate() {
        return date;
    }

    public String getMethod() {
        return method;
    }

    public String getRecordedByUserId() {
        return recordedByUserId;
    }
}
