package com.gymdesk.members.application;

import com.gymdesk.authorization.application.AccessContext;
import com.gymdesk.authorization.application.AccessService;
import com.gymdesk.authorization.application.AuditService;
import com.gymdesk.members.api.CreateMemberRequest;
import com.gymdesk.members.api.MemberDto;
import com.gymdesk.members.api.UpdateMemberRequest;
import com.gymdesk.members.domain.MemberEntity;
import com.gymdesk.members.domain.MemberJpaRepository;
import com.gymdesk.organizations.domain.BranchJpaRepository;
import com.gymdesk.security.CurrentUser;
import com.gymdesk.shared.error.AccessDeniedAppException;
import com.gymdesk.shared.error.ValidationAppException;
import com.gymdesk.tenant.TenantSession;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Member directory use cases, with permission, scope and data-visibility enforcement. */
@Service
public class MemberService {

    private static final Logger log = LoggerFactory.getLogger(MemberService.class);

    private final MemberJpaRepository members;
    private final BranchJpaRepository branches;
    private final AccessService access;
    private final MemberLocator locator;
    private final TenantSession tenant;
    private final CurrentUser currentUser;
    private final AuditService audit;
    private final Clock clock;

    public MemberService(MemberJpaRepository members, BranchJpaRepository branches, AccessService access,
                         MemberLocator locator, TenantSession tenant, CurrentUser currentUser, AuditService audit,
                         Clock clock) {
        this.members = members;
        this.branches = branches;
        this.access = access;
        this.locator = locator;
        this.tenant = tenant;
        this.currentUser = currentUser;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<MemberDto> list(String organizationId, String branchId, String q, boolean includeArchived) {
        AccessContext ctx = access.forCurrentUserInOrg(organizationId);
        // Staff list members; a self-service member reaches their own record here too.
        ctx.requireAny("members.read", "self.profile.read");
        tenant.bind(organizationId);
        String normalizedQ = (q == null || q.isBlank()) ? null : q.trim();
        String branch = emptyToNull(branchId);
        List<MemberEntity> found = normalizedQ == null
                ? members.findForOrg(organizationId, branch, includeArchived)
                : members.searchForOrg(organizationId, branch, normalizedQ, includeArchived);
        return found.stream()
                .filter(m -> ctx.canSeeMember(m.getBranchId(), m.getAssignedTrainerUserId(), m.getLinkedUserId()))
                .map(MemberDto::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public MemberDto get(String memberId) {
        MemberLocator.Located located = locator.locate(memberId);
        authorizeRead(located);
        return MemberDto.from(located.member());
    }

    @Transactional
    public MemberDto create(String organizationId, CreateMemberRequest req) {
        AccessContext ctx = access.forCurrentUserInOrg(organizationId);
        ctx.require("members.create");
        tenant.bind(organizationId);
        // Branch must belong to this organization, and the caller must reach it.
        branches.findByIdAndOrganizationId(req.branchId(), organizationId)
                .orElseThrow(() -> new ValidationAppException("Branch does not belong to this organization"));
        ctx.requireBranch(req.branchId());

        MemberEntity member = new MemberEntity(
                "member." + UUID.randomUUID(),
                organizationId,
                req.branchId(),
                req.name().trim(),
                req.phone().trim(),
                blankToNull(req.email()),
                blankToNull(req.notes()),
                blankToNull(req.assignedTrainerUserId()),
                null,
                clock.instant());
        members.save(member);
        audit.record(ctx.userId(), "member.created", "member", member.getId(),
                organizationId, member.getBranchId(), "name=" + member.getName(), "success");
        log.info("event=member.created organizationId={} outcome=success", organizationId);
        return MemberDto.from(member);
    }

    @Transactional
    public MemberDto update(String memberId, UpdateMemberRequest req) {
        MemberLocator.Located located = locator.locate(memberId);
        AccessContext ctx = located.access();
        MemberEntity member = located.member();
        ctx.require("members.update");
        // Must reach both the current branch and (if moving) the target branch.
        ctx.requireBranch(member.getBranchId());
        if (!member.getBranchId().equals(req.branchId())) {
            branches.findByIdAndOrganizationId(req.branchId(), located.organizationId())
                    .orElseThrow(() -> new ValidationAppException("Branch does not belong to this organization"));
            ctx.requireBranch(req.branchId());
            member.setBranchId(req.branchId());
        }
        member.setName(req.name().trim());
        member.setPhone(req.phone().trim());
        member.setEmail(blankToNull(req.email()));
        member.setNotes(blankToNull(req.notes()));
        member.setAssignedTrainerUserId(blankToNull(req.assignedTrainerUserId()));
        // Archive flag via the full-member PUT is honoured only with the archive permission.
        if (req.archived() != null && req.archived() != member.isArchived()) {
            ctx.require("members.archive");
            member.setArchived(req.archived());
        }
        members.save(member);
        audit.record(ctx.userId(), "member.updated", "member", member.getId(),
                located.organizationId(), member.getBranchId(), "updated profile", "success");
        log.info("event=member.updated organizationId={} outcome=success", located.organizationId());
        return MemberDto.from(member);
    }

    @Transactional
    public void setArchived(String memberId, boolean archived) {
        MemberLocator.Located located = locator.locate(memberId);
        AccessContext ctx = located.access();
        ctx.require("members.archive");
        ctx.requireBranch(located.member().getBranchId());
        located.member().setArchived(archived);
        members.save(located.member());
        audit.record(ctx.userId(), archived ? "member.archived" : "member.restored", "member",
                memberId, located.organizationId(), located.member().getBranchId(), null, "success");
        log.info("event=member.archived organizationId={} archived={} outcome=success",
                located.organizationId(), archived);
    }

    /** Read authorization: staff path (scoped members.read) OR member self path. */
    private void authorizeRead(MemberLocator.Located located) {
        AccessContext ctx = located.access();
        MemberEntity m = located.member();
        boolean staffVisible = ctx.can("members.read")
                && ctx.canSeeMember(m.getBranchId(), m.getAssignedTrainerUserId(), m.getLinkedUserId());
        boolean selfVisible = ctx.can("self.profile.read")
                && currentUser.requireUserId().equals(m.getLinkedUserId());
        if (!staffVisible && !selfVisible) {
            throw new AccessDeniedAppException("Not permitted to view this member");
        }
    }

    private static String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }

    private static String emptyToNull(String s) {
        return (s == null || s.isBlank()) ? null : s;
    }
}
