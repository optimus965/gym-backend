package com.gymdesk.identity.application;

import com.gymdesk.authorization.application.AuditService;
import com.gymdesk.authorization.application.StaffRoleGrants;
import com.gymdesk.identity.domain.StaffInvitationEntity;
import com.gymdesk.identity.domain.StaffInvitationJpaRepository;
import com.gymdesk.identity.domain.UserEntity;
import com.gymdesk.identity.domain.UserRepository;
import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Applies a single invitation acceptance atomically and in isolation.
 *
 * <p>Each call runs in its own transaction ({@code REQUIRES_NEW}) so that, when {@code /me}
 * accepts several invitations at once, one that fails to apply rolls back only itself and the
 * sign-in still succeeds. Separated from {@link StaffService} so the new transaction is entered
 * through a Spring proxy (a self-call would not start one).
 */
@Service
public class InvitationAcceptance {

    private static final Logger log = LoggerFactory.getLogger(InvitationAcceptance.class);
    private static final String PENDING = "pending";

    private final StaffInvitationJpaRepository invitations;
    private final UserRepository users;
    private final StaffRoleGrants grants;
    private final AuditService audit;
    private final Clock clock;

    public InvitationAcceptance(StaffInvitationJpaRepository invitations, UserRepository users,
                                StaffRoleGrants grants, AuditService audit, Clock clock) {
        this.invitations = invitations;
        this.users = users;
        this.grants = grants;
        this.audit = audit;
        this.clock = clock;
    }

    /**
     * Re-reads the invitation, and if it is still pending and not expired: ensures the backing
     * user account exists, applies the invited grant, and marks the invitation accepted — all in
     * one transaction. An expired invitation is marked {@code expired} instead. Idempotent on
     * re-sign-in: a non-pending invitation is a no-op.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void acceptOne(String invitationId, String userId, String email, String displayName) {
        StaffInvitationEntity inv = invitations.findById(invitationId).orElse(null);
        if (inv == null || !PENDING.equals(inv.getStatus())) {
            return;
        }
        Instant now = clock.instant();
        if (inv.getExpiresAtUtc() != null && !inv.getExpiresAtUtc().isAfter(now)) {
            inv.markExpired();
            return;
        }
        ensureAccount(userId, email, displayName);
        grants.applyInvitedGrant(userId, inv.getRoleId(), inv.getOrganizationId(), inv.getBranchId());
        inv.markAccepted(userId, now);
        audit.record(userId, "staff.invitation.accepted", "staff_invitation", inv.getId(),
                inv.getOrganizationId(), inv.getBranchId(), "role=" + inv.getRoleId(), "success");
        log.info("event=staff.invitation.accepted organizationId={} outcome=success", inv.getOrganizationId());
    }

    /** Idempotent just-in-time provisioning of the global user row (mirrors onboarding's rule). */
    private void ensureAccount(String userId, String email, String displayName) {
        if (users.existsById(userId)) {
            return;
        }
        String name = (displayName != null && !displayName.isBlank())
                ? displayName.trim()
                : (email != null && !email.isBlank() ? email.trim() : userId);
        String mail = (email != null && !email.isBlank()) ? email.trim() : userId;
        users.save(new UserEntity(userId, name, mail, false, null));
    }
}
