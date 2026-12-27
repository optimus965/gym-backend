package com.gymdesk.memberships.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

/** Renew a membership; the server applies the start-date policy (§6). */
public record RenewMembershipRequest(@NotBlank String planId, @NotNull LocalDate renewalDate) {
}
