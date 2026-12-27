package com.gymdesk.memberships.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

/** Create a first/new term starting on the given calendar date. */
public record CreateMembershipRequest(@NotBlank String planId, @NotNull LocalDate startDate) {
}
