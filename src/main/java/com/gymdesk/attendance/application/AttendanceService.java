package com.gymdesk.attendance.application;

import com.gymdesk.attendance.api.AttendanceDto;
import com.gymdesk.attendance.domain.AttendanceEntity;
import com.gymdesk.attendance.domain.AttendanceJpaRepository;
import com.gymdesk.authorization.application.AccessContext;
import com.gymdesk.authorization.application.AccessService;
import com.gymdesk.authorization.application.AuditService;
import com.gymdesk.members.application.MemberLocator;
import com.gymdesk.members.domain.MemberEntity;
import com.gymdesk.memberships.application.MembershipQueries;
import com.gymdesk.organizations.application.OrganizationQueries;
import com.gymdesk.security.CurrentUser;
import com.gymdesk.shared.error.AccessDeniedAppException;
import com.gymdesk.shared.error.ConflictException;
import com.gymdesk.shared.error.DomainRuleException;
import com.gymdesk.shared.error.ErrorCode;
import com.gymdesk.tenant.TenantSession;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Attendance check-ins with policy, eligibility and one-per-day enforcement. */
@Service
public class AttendanceService {

    private static final Logger log = LoggerFactory.getLogger(AttendanceService.class);

    private final AttendanceJpaRepository attendance;
    private final MembershipQueries membershipQueries;
    private final OrganizationQueries organizationQueries;
    private final AccessService access;
    private final MemberLocator locator;
    private final TenantSession tenant;
    private final AuditService audit;
    private final CurrentUser currentUser;
    private final Clock clock;

    public AttendanceService(AttendanceJpaRepository attendance, MembershipQueries membershipQueries,
                             OrganizationQueries organizationQueries, AccessService access,
                             MemberLocator locator, TenantSession tenant, AuditService audit,
                             CurrentUser currentUser, Clock clock) {
        this.attendance = attendance;
        this.membershipQueries = membershipQueries;
        this.organizationQueries = organizationQueries;
        this.access = access;
        this.locator = locator;
        this.tenant = tenant;
        this.audit = audit;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<AttendanceDto> onDate(String organizationId, LocalDate date, String branchId) {
        AccessContext ctx = access.forCurrentUserInOrg(organizationId);
        ctx.require("attendance.read");
        tenant.bind(organizationId);
        LocalDate effectiveDate = date != null ? date : LocalDate.ofInstant(clock.instant(), zoneOf(organizationId));
        return attendance.onDate(organizationId, effectiveDate, emptyToNull(branchId)).stream()
                .filter(a -> ctx.canActOnBranch(a.getBranchId()))
                .map(AttendanceDto::from)
                .toList();
    }

    @Transactional
    public AttendanceDto checkIn(String memberId, String method) {
        MemberLocator.Located located = locator.locate(memberId);
        AccessContext ctx = located.access();
        MemberEntity member = located.member();
        String userId = currentUser.requireUserId();

        boolean self = "selfCheckIn".equals(method);
        if (self) {
            // Only the member themselves may self check in.
            if (!ctx.can("attendance.self") || !userId.equals(member.getLinkedUserId())) {
                throw new AccessDeniedAppException("Self check-in is only allowed by the member");
            }
        } else {
            ctx.require("attendance.record");
            ctx.requireBranch(member.getBranchId());
        }

        OrganizationQueries.SettingsView settings = organizationQueries.settingsFor(located.organizationId());
        boolean methodAllowed = self ? settings.attendanceAllowsSelf() : settings.attendanceAllowsStaff();
        if (!methodAllowed) {
            throw new DomainRuleException(ErrorCode.ATTENDANCE_NOT_ELIGIBLE,
                    "This check-in method is not permitted by the gym's attendance policy");
        }

        LocalDate today = LocalDate.ofInstant(clock.instant(), ZoneId.of(settings.timezone()));
        if (!membershipQueries.isActiveOn(memberId, today)) {
            throw new DomainRuleException(ErrorCode.ATTENDANCE_NOT_ELIGIBLE,
                    "Membership is not active today");
        }
        if (attendance.existsByMemberIdAndDate(memberId, today)) {
            throw new ConflictException(ErrorCode.ATTENDANCE_ALREADY_RECORDED,
                    "Attendance already recorded for today");
        }

        AttendanceEntity record = new AttendanceEntity(
                "att." + UUID.randomUUID(),
                memberId,
                located.organizationId(),
                member.getBranchId(),
                clock.instant(),
                today,
                method,
                userId);
        attendance.save(record);
        audit.record(userId, "attendance.recorded", "attendance", record.getId(),
                located.organizationId(), member.getBranchId(), "method=" + method, "success");
        log.info("event=attendance.recorded organizationId={} method={} outcome=success",
                located.organizationId(), method);
        return AttendanceDto.from(record);
    }

    private ZoneId zoneOf(String organizationId) {
        return ZoneId.of(organizationQueries.settingsFor(organizationId).timezone());
    }

    private static String emptyToNull(String s) {
        return (s == null || s.isBlank()) ? null : s;
    }
}
