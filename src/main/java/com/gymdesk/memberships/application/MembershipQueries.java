package com.gymdesk.memberships.application;

import com.gymdesk.memberships.domain.MembershipEntity;
import com.gymdesk.memberships.domain.MembershipJpaRepository;
import com.gymdesk.memberships.domain.MembershipPolicy;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read-only membership queries exposed to sibling modules (e.g. payments/dues,
 * attendance) as a deliberate public interface, so no module reaches into another's
 * repositories. Callers must have already bound the tenant context (RLS still applies).
 */
@Service
public class MembershipQueries {

    private final MembershipJpaRepository memberships;
    private final MembershipPolicy policy;

    public MembershipQueries(MembershipJpaRepository memberships, MembershipPolicy policy) {
        this.memberships = memberships;
        this.policy = policy;
    }

    /**
     * Whether the member is active on {@code date} (inclusive). Any term covering the
     * date qualifies — so an early renewal (which adds a future-dated term) never makes
     * a member who is still within their prior term ineligible for the gym today.
     */
    @Transactional(propagation = Propagation.MANDATORY, readOnly = true)
    public boolean isActiveOn(String memberId, LocalDate date) {
        return memberships.findByMemberIdOrderByStartDateDescCreatedAtUtcDesc(memberId).stream()
                .anyMatch(t -> policy.isActiveOn(t.getStartDate(), t.getExpiryDate(), date));
    }

    @Transactional(propagation = Propagation.MANDATORY, readOnly = true)
    public long totalChargedMinorUnits(String memberId) {
        return memberships.totalChargedMinorUnits(memberId);
    }

    /** Representative currency for a member's terms (most recent), if any. */
    @Transactional(propagation = Propagation.MANDATORY, readOnly = true)
    public String currencyFor(String memberId) {
        List<String> currencies = memberships.currenciesFor(memberId);
        return currencies.isEmpty() ? null : currencies.get(0);
    }

    @Transactional(propagation = Propagation.MANDATORY, readOnly = true)
    public boolean membershipBelongsToMember(String membershipId, String memberId) {
        return memberships.existsByIdAndMemberId(membershipId, memberId);
    }

    /** Latest term expiry for every member in the org that has one (for reporting). */
    @Transactional(propagation = Propagation.MANDATORY, readOnly = true)
    public java.util.Map<String, LocalDate> latestExpiryByMember(String organizationId) {
        java.util.Map<String, LocalDate> latest = new java.util.HashMap<>();
        java.util.Map<String, LocalDate> latestStart = new java.util.HashMap<>();
        for (MembershipEntity m : memberships.findByOrganizationId(organizationId)) {
            LocalDate seenStart = latestStart.get(m.getMemberId());
            if (seenStart == null || m.getStartDate().isAfter(seenStart)) {
                latestStart.put(m.getMemberId(), m.getStartDate());
                latest.put(m.getMemberId(), m.getExpiryDate());
            }
        }
        return latest;
    }
}
