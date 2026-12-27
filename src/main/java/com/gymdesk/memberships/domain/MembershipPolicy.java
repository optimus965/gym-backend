package com.gymdesk.memberships.domain;

import java.time.LocalDate;
import org.springframework.stereotype.Component;

/**
 * Centralized, authoritative membership date rules. The server owns these; the
 * client previews with the same logic. Pure domain (no Spring state) and deterministic
 * for a given {@code today}.
 */
@Component
public class MembershipPolicy {

    /** A term is "expiring soon" when expiry is within this many days (inclusive). */
    public static final int EXPIRING_SOON_WINDOW_DAYS = 7;

    /**
     * Expiry for a term of {@code durationDays} starting on {@code start}, inclusive of
     * the start day: a 30-day term starting Jan 1 expires Jan 30 (valid through it).
     */
    public LocalDate computeExpiry(LocalDate start, int durationDays) {
        return start.plusDays(durationDays - 1L);
    }

    /**
     * Start date for a renewal applied on {@code renewalDate} to a term expiring on
     * {@code currentExpiry}.
     * <ul>
     *   <li>Early / on-time (renewal on or before expiry): starts the day AFTER expiry,
     *       so paid days are not lost.</li>
     *   <li>Late (already lapsed): starts on the renewal date; the gap is not back-billed.</li>
     * </ul>
     */
    public LocalDate computeRenewalStart(LocalDate currentExpiry, LocalDate renewalDate) {
        return !renewalDate.isAfter(currentExpiry) ? currentExpiry.plusDays(1) : renewalDate;
    }

    /** Whether the member may work out on {@code date} under this term (inclusive). */
    public boolean isActiveOn(LocalDate start, LocalDate expiry, LocalDate date) {
        return !date.isBefore(start) && !date.isAfter(expiry);
    }

    /**
     * Status of a term as of {@code today}. {@code expiry} null means no current term.
     * {@code archived} wins over everything.
     */
    public MembershipStatus statusOf(LocalDate expiry, LocalDate today, boolean archived) {
        if (archived) {
            return MembershipStatus.archived;
        }
        if (expiry == null) {
            return MembershipStatus.noMembership;
        }
        if (today.isAfter(expiry)) {
            return MembershipStatus.expired;
        }
        long daysToExpiry = expiry.toEpochDay() - today.toEpochDay();
        if (daysToExpiry < EXPIRING_SOON_WINDOW_DAYS) {
            return MembershipStatus.expiringSoon;
        }
        return MembershipStatus.active;
    }
}
