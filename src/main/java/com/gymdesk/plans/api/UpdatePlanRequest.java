package com.gymdesk.plans.api;

import com.gymdesk.shared.money.MoneyDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Payload to update a membership plan. Existing membership terms keep the price
 * and duration captured when they were created, so editing a plan never
 * rewrites history. Deactivating ({@code isActive=false}) hides the plan from
 * new enrolments while leaving it referenceable by past terms.
 */
public record UpdatePlanRequest(
        @NotBlank @Size(max = 200) String name,
        @Min(1) int durationDays,
        @NotNull @Valid MoneyDto price,
        boolean isActive) {
}
