# Attendance

**Status: implemented.** `com.gymdesk.attendance`.

- `GET /orgs/{orgId}/attendance?date=&branchId=` — requires `attendance.read`; records
  filtered to branches the caller can act on; `date` defaults to gym-local today.
- `POST /members/{id}/attendance` — check-in with `method` (`staff`|`selfCheckIn`).
  - self check-in: requires `attendance.self` and the caller is the member themselves;
  - staff check-in: requires `attendance.record` + branch reach.
  - method must be allowed by the gym's `attendancePolicy`; else 422 `ATTENDANCE_NOT_ELIGIBLE`.
  - membership must be active today (any covering term) else 422.
  - one check-in per member per calendar day (DB unique) else 409 `ATTENDANCE_ALREADY_RECORDED`.

Timestamps stored UTC; `date` is the gym-local calendar day (org timezone).
