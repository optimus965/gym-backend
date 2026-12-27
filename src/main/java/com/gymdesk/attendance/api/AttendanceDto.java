package com.gymdesk.attendance.api;

import com.gymdesk.attendance.domain.AttendanceEntity;
import java.time.Instant;
import java.time.LocalDate;

/** Attendance wire shape, matching the client's AttendanceRecord.fromJson. */
public record AttendanceDto(String id, String memberId, String organizationId, String branchId,
                            Instant timestampUtc, LocalDate date, String method, String recordedByUserId) {
    public static AttendanceDto from(AttendanceEntity a) {
        return new AttendanceDto(a.getId(), a.getMemberId(), a.getOrganizationId(), a.getBranchId(),
                a.getTimestampUtc(), a.getDate(), a.getMethod(), a.getRecordedByUserId());
    }
}
