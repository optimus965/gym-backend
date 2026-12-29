package com.gymdesk.plans.api;

import com.gymdesk.shared.money.MoneyDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Payload to create a membership plan. Duration is in days (not calendar
 * months); price is integer minor units plus an ISO currency code.
 */
public record CreatePlanRequest(
        @NotBlank @Size(max = 200) String name,
        @Min(1) int durationDays,
        @NotNull @Valid MoneyDto price) {
}
