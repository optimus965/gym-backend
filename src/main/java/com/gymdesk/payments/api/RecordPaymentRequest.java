package com.gymdesk.payments.api;

import com.gymdesk.shared.money.MoneyDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** Record-payment payload. Recording keeps a business record; it does not collect money. */
public record RecordPaymentRequest(
        @NotNull @Valid MoneyDto amount,
        @NotNull @Pattern(regexp = "cash|card|upi|bankTransfer") String method,
        @NotNull LocalDate date,
        @Size(max = 128) String membershipId,
        @Size(max = 2000) String note) {
}
