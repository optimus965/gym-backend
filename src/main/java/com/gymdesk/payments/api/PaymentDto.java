package com.gymdesk.payments.api;

import com.gymdesk.payments.domain.PaymentEntity;
import com.gymdesk.shared.money.MoneyDto;
import java.time.Instant;
import java.time.LocalDate;

/** Payment wire shape, matching the client's Payment.fromJson. */
public record PaymentDto(String id, String memberId, String membershipId, String organizationId, String branchId,
                         MoneyDto amount, String method, LocalDate date, String recordedByUserId,
                         Instant createdAtUtc, String note) {
    public static PaymentDto from(PaymentEntity p) {
        return new PaymentDto(p.getId(), p.getMemberId(), p.getMembershipId(), p.getOrganizationId(),
                p.getBranchId(), MoneyDto.of(p.getAmountMinorUnits(), p.getAmountCurrency()),
                p.getMethod(), p.getDate(), p.getRecordedByUserId(), p.getCreatedAtUtc(), p.getNote());
    }
}
