package com.gymdesk.memberships.api;

import com.gymdesk.memberships.domain.MembershipEntity;
import com.gymdesk.shared.money.MoneyDto;
import java.time.Instant;
import java.time.LocalDate;

/** Membership term wire shape, matching the client's Membership.fromJson. */
public record MembershipDto(String id, String memberId, String organizationId, String branchId,
                            String planId, String planName, LocalDate startDate, LocalDate expiryDate,
                            MoneyDto priceCharged, Instant createdAtUtc) {
    public static MembershipDto from(MembershipEntity m) {
        return new MembershipDto(m.getId(), m.getMemberId(), m.getOrganizationId(), m.getBranchId(),
                m.getPlanId(), m.getPlanName(), m.getStartDate(), m.getExpiryDate(),
                MoneyDto.of(m.getPriceMinorUnits(), m.getPriceCurrency()), m.getCreatedAtUtc());
    }
}
