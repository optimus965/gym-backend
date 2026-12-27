package com.gymdesk.reports.application;

import com.gymdesk.attendance.application.AttendanceQueries;
import com.gymdesk.authorization.application.AccessContext;
import com.gymdesk.authorization.application.AccessService;
import com.gymdesk.members.application.MemberQueries;
import com.gymdesk.memberships.application.MembershipQueries;
import com.gymdesk.memberships.domain.MembershipPolicy;
import com.gymdesk.memberships.domain.MembershipStatus;
import com.gymdesk.organizations.application.OrganizationQueries;
import com.gymdesk.payments.application.PaymentQueries;
import com.gymdesk.reports.api.ReportSummaryDto;
import com.gymdesk.shared.money.MoneyDto;
import com.gymdesk.tenant.TenantSession;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Scoped read-model aggregations for the owner/branch reports screen. */
@Service
public class ReportService {

    private static final int CHECKIN_WINDOW_DAYS = 7;

    private final AccessService access;
    private final TenantSession tenant;
    private final MemberQueries memberQueries;
    private final MembershipQueries membershipQueries;
    private final PaymentQueries paymentQueries;
    private final AttendanceQueries attendanceQueries;
    private final OrganizationQueries organizationQueries;
    private final MembershipPolicy policy;
    private final Clock clock;

    public ReportService(AccessService access, TenantSession tenant, MemberQueries memberQueries,
                         MembershipQueries membershipQueries, PaymentQueries paymentQueries,
                         AttendanceQueries attendanceQueries, OrganizationQueries organizationQueries,
                         MembershipPolicy policy, Clock clock) {
        this.access = access;
        this.tenant = tenant;
        this.memberQueries = memberQueries;
        this.membershipQueries = membershipQueries;
        this.paymentQueries = paymentQueries;
        this.attendanceQueries = attendanceQueries;
        this.organizationQueries = organizationQueries;
        this.policy = policy;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public ReportSummaryDto summary(String organizationId) {
        AccessContext ctx = access.forCurrentUserInOrg(organizationId);
        ctx.require("reports.view");
        tenant.bind(organizationId);

        OrganizationQueries.SettingsView settings = organizationQueries.settingsFor(organizationId);
        LocalDate today = LocalDate.ofInstant(clock.instant(), ZoneId.of(settings.timezone()));

        ReportSummaryDto.MembersByStatus byStatus = membersByStatus(organizationId, ctx, today);
        MoneyDto recordedThisMonth = recordedThisMonth(organizationId, ctx, today, settings.currencyCode());
        List<Integer> checkins = checkinsLast7Days(organizationId, ctx, today);
        return new ReportSummaryDto(byStatus, recordedThisMonth, checkins);
    }

    private ReportSummaryDto.MembersByStatus membersByStatus(String orgId, AccessContext ctx, LocalDate today) {
        Map<String, LocalDate> latestExpiry = membershipQueries.latestExpiryByMember(orgId);
        int active = 0;
        int expiringSoon = 0;
        int expired = 0;
        int noMembership = 0;
        int archived = 0;
        for (MemberQueries.ReportMember m : memberQueries.membersForReport(orgId)) {
            if (!ctx.canSeeMember(m.branchId(), m.assignedTrainerUserId(), m.linkedUserId())) {
                continue;
            }
            MembershipStatus status = policy.statusOf(latestExpiry.get(m.id()), today, m.archived());
            switch (status) {
                case active -> active++;
                case expiringSoon -> expiringSoon++;
                case expired -> expired++;
                case noMembership -> noMembership++;
                case archived -> archived++;
            }
        }
        return new ReportSummaryDto.MembersByStatus(active, expiringSoon, expired, noMembership, archived);
    }

    private MoneyDto recordedThisMonth(String orgId, AccessContext ctx, LocalDate today, String currency) {
        LocalDate from = today.withDayOfMonth(1);
        long total = paymentQueries.inRange(orgId, from, today).stream()
                .filter(p -> ctx.canActOnBranch(p.branchId()))
                .mapToLong(PaymentQueries.PaymentAmount::amountMinorUnits)
                .sum();
        return MoneyDto.of(total, currency);
    }

    private List<Integer> checkinsLast7Days(String orgId, AccessContext ctx, LocalDate today) {
        LocalDate from = today.minusDays(CHECKIN_WINDOW_DAYS - 1L);
        int[] counts = new int[CHECKIN_WINDOW_DAYS];
        for (AttendanceQueries.CheckInPoint p : attendanceQueries.inRange(orgId, from, today)) {
            if (!ctx.canActOnBranch(p.branchId())) {
                continue;
            }
            int index = (int) (p.date().toEpochDay() - from.toEpochDay());
            if (index >= 0 && index < CHECKIN_WINDOW_DAYS) {
                counts[index]++;
            }
        }
        return java.util.stream.IntStream.of(counts).boxed().toList();
    }
}
