package com.gymdesk.shared.money;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * Money on the wire: integer minor units (e.g. paise) plus an ISO 4217 code.
 * Never floating point; currencies are never silently combined.
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record MoneyDto(
        @NotNull @Min(0) Long minorUnits,
        @NotNull @Pattern(regexp = "[A-Z]{3}", message = "currencyCode must be a 3-letter ISO code") String currencyCode) {

    public static MoneyDto of(long minorUnits, String currencyCode) {
        return new MoneyDto(minorUnits, currencyCode);
    }

    public static MoneyDto zero(String currencyCode) {
        return new MoneyDto(0L, currencyCode);
    }
}
