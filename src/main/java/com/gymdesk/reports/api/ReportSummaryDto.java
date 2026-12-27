package com.gymdesk.reports.api;

import com.gymdesk.shared.money.MoneyDto;
import java.util.List;

/** Reports summary, matching the client's reports screen expectations. */
public record ReportSummaryDto(MembersByStatus membersByStatus, MoneyDto recordedThisMonth,
                               List<Integer> checkinsLast7Days) {

    public record MembersByStatus(int active, int expiringSoon, int expired, int noMembership, int archived) {}
}
