package com.gymdesk.plans.api;

import com.gymdesk.plans.domain.PlanEntity;
import com.gymdesk.shared.money.MoneyDto;

/** Plan wire shape, matching the client's Plan.fromJson. */
public record PlanDto(String id, String organizationId, String name, int durationDays,
                      MoneyDto price, boolean isActive) {
    public static PlanDto from(PlanEntity p) {
        return new PlanDto(p.getId(), p.getOrganizationId(), p.getName(), p.getDurationDays(),
                MoneyDto.of(p.getPriceMinorUnits(), p.getPriceCurrency()), p.isActive());
    }
}
