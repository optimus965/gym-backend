package com.gymdesk.attendance.application;

import com.gymdesk.attendance.domain.AttendanceEntity;
import com.gymdesk.attendance.domain.AttendanceJpaRepository;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read-only attendance views for sibling modules (e.g. reporting). Caller must have
 * bound the tenant context; RLS confines results to the organization.
 */
@Service
public class AttendanceQueries {

    private final AttendanceJpaRepository attendance;

    public AttendanceQueries(AttendanceJpaRepository attendance) {
        this.attendance = attendance;
    }

    /** One check-in's date and branch, for scope-aware daily counts. */
    public record CheckInPoint(LocalDate date, String branchId) {}

    @Transactional(propagation = Propagation.MANDATORY, readOnly = true)
    public List<CheckInPoint> inRange(String organizationId, LocalDate from, LocalDate to) {
        List<CheckInPoint> points = new java.util.ArrayList<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            for (AttendanceEntity a : attendance.onDate(organizationId, d, null)) {
                points.add(new CheckInPoint(a.getDate(), a.getBranchId()));
            }
        }
        return points;
    }
}
