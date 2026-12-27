package com.gymdesk.attendance.api;

import com.gymdesk.attendance.application.AttendanceService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Attendance endpoints: org-scoped day listing and member check-in. */
@RestController
public class AttendanceController {

    private final AttendanceService attendanceService;

    public AttendanceController(AttendanceService attendanceService) {
        this.attendanceService = attendanceService;
    }

    @GetMapping("/orgs/{orgId}/attendance")
    public List<AttendanceDto> onDate(@PathVariable("orgId") String orgId,
                                      @RequestParam(name = "date", required = false)
                                      @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                      @RequestParam(name = "branchId", required = false) String branchId) {
        return attendanceService.onDate(orgId, date, branchId);
    }

    @PostMapping("/members/{id}/attendance")
    @ResponseStatus(HttpStatus.CREATED)
    public AttendanceDto checkIn(@PathVariable("id") String memberId,
                                 @Valid @RequestBody CheckInRequest request) {
        return attendanceService.checkIn(memberId, request.method());
    }
}
