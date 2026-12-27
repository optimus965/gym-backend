package com.gymdesk.memberships.application;

import com.gymdesk.authorization.application.AccessContext;
import com.gymdesk.authorization.application.AuditService;
import com.gymdesk.members.application.MemberLocator;
import com.gymdesk.members.domain.MemberEntity;
import com.gymdesk.members.domain.MemberJpaRepository;
import com.gymdesk.memberships.api.MembershipDto;
import com.gymdesk.memberships.domain.MembershipEntity;
import com.gymdesk.memberships.domain.MembershipJpaRepository;
import com.gymdesk.memberships.domain.MembershipPolicy;
import com.gymdesk.plans.domain.PlanEntity;
import com.gymdesk.plans.domain.PlanJpaRepository;
import com.gymdesk.security.CurrentUser;
import com.gymdesk.shared.error.AccessDeniedAppException;
import com.gymdesk.shared.error.ValidationAppException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Membership term creation, renewal and history, with the authoritative date policy. */
@Service
public class MembershipService {

    private static final Logger log = LoggerFactory.getLogger(MembershipService.class);

    private final MembershipJpaRepository memberships;
    private final MemberJpaRepository members;
    private final PlanJpaRepository plans;
    private final MemberLocator locator;
    private final MembershipPolicy policy;
    private final AuditService audit;
    private final CurrentUser currentUser;
    private final Clock clock;

    public MembershipService(MembershipJpaRepository memberships, MemberJpaRepository members,
                             PlanJpaRepository plans, MemberLocator locator, MembershipPolicy policy,
                             AuditService audit, CurrentUser currentUser, Clock clock) {
        this.memberships = memberships;
        this.members = members;
        this.plans = plans;
        this.locator = locator;
        this.policy = policy;
        this.audit = audit;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<MembershipDto> history(String memberId) {
        MemberLocator.Located located = locator.locate(memberId);
        authorizeRead(located);
        return memberships.findByMemberIdOrderByStartDateDescCreatedAtUtcDesc(memberId).stream()
                .map(MembershipDto::from)
                .toList();
    }

    @Transactional
    public MembershipDto create(String memberId, String planId, LocalDate startDate) {
        MemberLocator.Located located = locator.locate(memberId);
        AccessContext ctx = located.access();
        ctx.require("memberships.create");
        ctx.requireBranch(located.member().getBranchId());
        MemberEntity member = lockMember(memberId, located.organizationId());
        PlanEntity plan = loadPlan(planId, located.organizationId());

        LocalDate expiry = policy.computeExpiry(startDate, plan.getDurationDays());
        MembershipEntity term = buildTerm(member, plan, startDate, expiry);
        memberships.save(term);
        audit.record(ctx.userId(), "membership.created", "membership", term.getId(),
                located.organizationId(), member.getBranchId(), "plan=" + plan.getName(), "success");
        log.info("event=membership.created organizationId={} outcome=success", located.organizationId());
        return MembershipDto.from(term);
    }

    @Transactional
    public MembershipDto renew(String memberId, String planId, LocalDate renewalDate) {
        MemberLocator.Located located = locator.locate(memberId);
        AccessContext ctx = located.access();
        ctx.require("memberships.renew");
        ctx.requireBranch(located.member().getBranchId());
        MemberEntity member = lockMember(memberId, located.organizationId());
        PlanEntity plan = loadPlan(planId, located.organizationId());

        List<MembershipEntity> history =
                memberships.findByMemberIdOrderByStartDateDescCreatedAtUtcDesc(memberId);
        MembershipEntity current = history.isEmpty() ? null : history.get(0);
        LocalDate newStart = current == null
                ? renewalDate
                : policy.computeRenewalStart(current.getExpiryDate(), renewalDate);
        LocalDate expiry = policy.computeExpiry(newStart, plan.getDurationDays());

        MembershipEntity term = buildTerm(member, plan, newStart, expiry);
        memberships.save(term);
        audit.record(ctx.userId(), "membership.renewed", "membership", term.getId(),
                located.organizationId(), member.getBranchId(),
                "plan=" + plan.getName() + " start=" + newStart, "success");
        log.info("event=membership.renewed organizationId={} outcome=success", located.organizationId());
        return MembershipDto.from(term);
    }

    private MembershipEntity buildTerm(MemberEntity member, PlanEntity plan, LocalDate start, LocalDate expiry) {
        return new MembershipEntity(
                "ms." + UUID.randomUUID(),
                member.getId(),
                member.getOrganizationId(),
                member.getBranchId(),
                plan.getId(),
                plan.getName(),
                start,
                expiry,
                plan.getPriceMinorUnits(),
                plan.getPriceCurrency(),
                clock.instant());
    }

    private MemberEntity lockMember(String memberId, String orgId) {
        return members.findForUpdate(memberId, orgId)
                .orElseThrow(() -> new ValidationAppException("Member not found"));
    }

    private PlanEntity loadPlan(String planId, String orgId) {
        return plans.findByIdAndOrganizationId(planId, orgId)
                .orElseThrow(() -> new ValidationAppException("Plan does not belong to this organization"));
    }

    private void authorizeRead(MemberLocator.Located located) {
        AccessContext ctx = located.access();
        MemberEntity m = located.member();
        boolean staff = ctx.can("memberships.read")
                && ctx.canSeeMember(m.getBranchId(), m.getAssignedTrainerUserId(), m.getLinkedUserId());
        boolean self = ctx.can("self.membership.read")
                && currentUser.requireUserId().equals(m.getLinkedUserId());
        if (!staff && !self) {
            throw new AccessDeniedAppException("Not permitted to view this member's memberships");
        }
    }
}
