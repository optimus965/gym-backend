package com.gymdesk.identity.application;

import com.gymdesk.authorization.api.RoleAssignmentDto;
import com.gymdesk.authorization.application.AccessService;
import com.gymdesk.authorization.application.AuditService;
import com.gymdesk.authorization.application.StaffRoleGrants;
import com.gymdesk.identity.api.StaffInvitationDto;
import com.gymdesk.identity.api.StaffMemberDto;
import com.gymdesk.identity.api.CreateInvitationRequest;
import com.gymdesk.identity.api.UserDto;
import com.gymdesk.identity.domain.StaffInvitationEntity;
import com.gymdesk.identity.domain.StaffInvitationJpaRepository;
import com.gymdesk.identity.domain.UserEntity;
import com.gymdesk.identity.domain.UserRepository;
import com.gymdesk.security.CurrentUser;
import com.gymdesk.shared.error.ConflictException;
import com.gymdesk.shared.error.ErrorCode;
import com.gymdesk.shared.error.NotFoundException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Staff directory and invitation use cases.
 *
 * <p>Lives in {@code identity} because it combines the user store (directory profiles, account
 * provisioning on acceptance) with authorization's grant rules ({@link StaffRoleGrants}) — the
 * same integration point as {@code /me}. Grant policy itself is owned by {@code authorization};
 * this service never decides authorization by inspecting role names.
 *
 * <p>Onboarding is "Variant B": an invitation stores intent only; no email is sent yet (SES is
 * not wired). The invitee self-registers through the normal Cognito flow, and
 * {@link #acceptPendingInvitations} links the invited role on their first authenticated request.
 */
@Service
public class StaffService {

    private static final Logger log = LoggerFactory.getLogger(StaffService.class);
    private static final Duration INVITE_TTL = Duration.ofDays(7);
    private static final String PENDING = "pending";

    private final StaffInvitationJpaRepository invitations;
    private final UserRepository users;
    private final StaffRoleGrants grants;
    private final AccessService access;
    private final AuditService audit;
    private final InvitationAcceptance acceptance;
    private final CurrentUser currentUser;
    private final Clock clock;

    public StaffService(StaffInvitationJpaRepository invitations, UserRepository users,
                        StaffRoleGrants grants, AccessService access, AuditService audit,
                        InvitationAcceptance acceptance, CurrentUser currentUser, Clock clock) {
        this.invitations = invitations;
        this.users = users;
        this.grants = grants;
        this.access = access;
        this.audit = audit;
        this.acceptance = acceptance;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    /**
     * The staff directory: everyone holding at least one non-member, non-platform role in the
     * organization, with their account profile and scoped grants, sorted by name. Requires
     * {@code staff.manage} (enforced by {@link StaffRoleGrants#staffAssignmentsInOrg}).
     */
    @Transactional(readOnly = true)
    public List<StaffMemberDto> directory(String organizationId) {
        List<RoleAssignmentDto> staffGrants = grants.staffAssignmentsInOrg(organizationId);
        Map<String, List<RoleAssignmentDto>> byUser = new LinkedHashMap<>();
        for (RoleAssignmentDto a : staffGrants) {
            byUser.computeIfAbsent(a.userId(), k -> new ArrayList<>()).add(a);
        }
        List<StaffMemberDto> result = new ArrayList<>();
        for (Map.Entry<String, List<RoleAssignmentDto>> entry : byUser.entrySet()) {
            UserEntity user = users.findById(entry.getKey()).orElse(null);
            if (user == null) {
                // A grant whose user row is missing should not exist (FK), but skip defensively
                // rather than surface a half-built directory entry.
                continue;
            }
            result.add(new StaffMemberDto(UserDto.from(user), entry.getValue()));
        }
        result.sort(Comparator.comparing(m -> m.user().displayName(), String.CASE_INSENSITIVE_ORDER));
        return result;
    }

    /**
     * The organization's assignable trainers (users holding the Trainer role), for the
     * "assign a trainer" picker on the member form. Requires {@code members.read}, so every role
     * that edits members can load it — distinct from the {@code staff.manage}-gated directory.
     */
    @Transactional(readOnly = true)
    public List<UserDto> assignableTrainers(String organizationId) {
        List<RoleAssignmentDto> trainerGrants = grants.trainerAssignmentsInOrg(organizationId);
        List<UserDto> result = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (RoleAssignmentDto a : trainerGrants) {
            if (!seen.add(a.userId())) {
                continue; // a trainer with grants at several branches appears once
            }
            users.findById(a.userId()).ifPresent(u -> result.add(UserDto.from(u)));
        }
        result.sort(Comparator.comparing(UserDto::displayName, String.CASE_INSENSITIVE_ORDER));
        return result;
    }

    /** Invitations in the organization, optionally filtered by status. Requires {@code staff.manage}. */
    @Transactional
    public List<StaffInvitationDto> list(String organizationId, String status) {
        access.forCurrentUserInOrg(organizationId).require("staff.manage");
        Instant now = clock.instant();
        return invitations.findByOrganizationIdOrderByCreatedAtUtcDesc(organizationId).stream()
                .peek(e -> lazilyExpire(e, now))
                .filter(e -> status == null || status.isBlank() || e.getStatus().equals(status))
                .map(StaffInvitationDto::from)
                .toList();
    }

    /** Creates a pending invitation after enforcing the inviter's grant authority. */
    @Transactional
    public StaffInvitationDto invite(String organizationId, CreateInvitationRequest req) {
        String email = req.email().trim().toLowerCase(Locale.ROOT);
        grants.requireCanInvite(organizationId, req.roleId(), req.branchId());

        Instant now = clock.instant();
        boolean pendingExists = invitations
                .findByOrganizationIdAndEmailIgnoreCaseAndStatus(organizationId, email, PENDING)
                .stream()
                .anyMatch(e -> e.getExpiresAtUtc() == null || e.getExpiresAtUtc().isAfter(now));
        if (pendingExists) {
            throw new ConflictException(ErrorCode.INVITE_ALREADY_PENDING,
                    "An invitation for this email is already pending");
        }

        String actor = currentUser.requireUserId();
        StaffInvitationEntity entity = new StaffInvitationEntity(
                "inv." + UUID.randomUUID(),
                organizationId,
                email,
                req.roleId(),
                blankToNull(req.branchId()),
                PENDING,
                UUID.randomUUID().toString(),
                actor,
                now,
                now.plus(INVITE_TTL));
        invitations.save(entity);
        audit.record(actor, "staff.invitation.created", "staff_invitation", entity.getId(),
                organizationId, entity.getBranchId(), "role=" + req.roleId(), "success");
        // TODO(email): Variant B sends no email yet (SES not wired). The invitee self-signs-up with
        // this email and acceptPendingInvitations links the role on their first /me. When SES is
        // added, send the invitation + token link here.
        log.info("event=staff.invitation.created organizationId={} outcome=success", organizationId);
        return StaffInvitationDto.from(entity);
    }

    /** Re-sends (extends the expiry of) a pending invitation. Requires {@code staff.manage}. */
    @Transactional
    public void resend(String invitationId) {
        StaffInvitationEntity e = invitations.findById(invitationId)
                .orElseThrow(() -> new NotFoundException("Invitation not found"));
        access.forCurrentUserInOrg(e.getOrganizationId()).require("staff.manage");
        if (!e.isPending()) {
            throw new ConflictException("Only a pending invitation can be resent");
        }
        e.extendExpiry(clock.instant().plus(INVITE_TTL));
        audit.record(currentUser.requireUserId(), "staff.invitation.resent", "staff_invitation",
                e.getId(), e.getOrganizationId(), e.getBranchId(), "role=" + e.getRoleId(), "success");
        // TODO(email): re-send the invitation email once SES is wired.
    }

    /** Revokes a pending invitation so it can no longer be accepted. Requires {@code staff.manage}. */
    @Transactional
    public void revoke(String invitationId) {
        StaffInvitationEntity e = invitations.findById(invitationId)
                .orElseThrow(() -> new NotFoundException("Invitation not found"));
        access.forCurrentUserInOrg(e.getOrganizationId()).require("staff.manage");
        if (!e.isPending()) {
            throw new ConflictException("Only a pending invitation can be revoked");
        }
        e.markRevoked();
        audit.record(currentUser.requireUserId(), "staff.invitation.revoked", "staff_invitation",
                e.getId(), e.getOrganizationId(), e.getBranchId(), "role=" + e.getRoleId(), "success");
    }

    /**
     * Links any pending, non-expired invitations for a freshly-authenticated caller, matched by
     * their verified email. Called from {@code /me} before building the response, so an invited
     * person appears as staff on their first sign-in. A no-op unless the email is verified.
     *
     * <p>Each invitation is applied in its own transaction ({@link InvitationAcceptance}) and
     * isolated: one invitation that can no longer be applied (e.g. its branch was deleted) is
     * logged and skipped, never blocking sign-in or the other invitations.
     */
    public void acceptPendingInvitations(String userId, String email, String displayName, boolean emailVerified) {
        if (!emailVerified || email == null || email.isBlank()) {
            return;
        }
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        List<StaffInvitationEntity> pending = invitations.findByEmailIgnoreCaseAndStatus(normalized, PENDING);
        for (StaffInvitationEntity inv : pending) {
            try {
                acceptance.acceptOne(inv.getId(), userId, email, displayName);
            } catch (RuntimeException ex) {
                log.warn("event=staff.invitation.accept_failed invitationId={} outcome=skipped exceptionType={}",
                        inv.getId(), ex.getClass().getName());
            }
        }
    }

    private void lazilyExpire(StaffInvitationEntity e, Instant now) {
        if (e.isPending() && e.getExpiresAtUtc() != null && !e.getExpiresAtUtc().isAfter(now)) {
            e.markExpired();
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
