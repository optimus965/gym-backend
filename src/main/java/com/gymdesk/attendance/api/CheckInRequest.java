package com.gymdesk.attendance.api;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Check-in payload: the method must be allowed by the gym's attendance policy. */
public record CheckInRequest(@NotNull @Pattern(regexp = "staff|selfCheckIn") String method) {
}
