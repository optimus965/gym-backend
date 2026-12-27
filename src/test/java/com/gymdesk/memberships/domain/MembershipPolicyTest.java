package com.gymdesk.memberships.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MembershipPolicyTest {

    private final MembershipPolicy policy = new MembershipPolicy();

    @Test
    @DisplayName("expiry is inclusive: a 30-day term from Jan 1 expires Jan 30")
    void inclusiveExpiry() {
        assertThat(policy.computeExpiry(LocalDate.of(2026, 1, 1), 30)).isEqualTo(LocalDate.of(2026, 1, 30));
    }

    @Test
    @DisplayName("member may attend on the expiry day, not the day after")
    void activeThroughExpiryInclusive() {
        LocalDate start = LocalDate.of(2026, 1, 1);
        LocalDate expiry = policy.computeExpiry(start, 30);
        assertThat(policy.isActiveOn(start, expiry, expiry)).isTrue();
        assertThat(policy.isActiveOn(start, expiry, expiry.plusDays(1))).isFalse();
        assertThat(policy.isActiveOn(start, expiry, start.minusDays(1))).isFalse();
    }

    @Test
    @DisplayName("on-time renewal starts the day after current expiry (no paid days lost)")
    void onTimeRenewalStartsDayAfterExpiry() {
        LocalDate expiry = LocalDate.of(2026, 1, 10);
        assertThat(policy.computeRenewalStart(expiry, LocalDate.of(2026, 1, 5))).isEqualTo(LocalDate.of(2026, 1, 11));
        assertThat(policy.computeRenewalStart(expiry, expiry)).isEqualTo(LocalDate.of(2026, 1, 11));
    }

    @Test
    @DisplayName("late renewal starts on the return date (the lapsed gap is not back-billed)")
    void lateRenewalStartsOnReturnDate() {
        LocalDate expiry = LocalDate.of(2026, 1, 10);
        assertThat(policy.computeRenewalStart(expiry, LocalDate.of(2026, 1, 20))).isEqualTo(LocalDate.of(2026, 1, 20));
    }

    @Test
    @DisplayName("status: archived wins over everything")
    void archivedWins() {
        assertThat(policy.statusOf(LocalDate.of(2026, 1, 30), LocalDate.of(2026, 1, 1), true))
                .isEqualTo(MembershipStatus.archived);
    }

    @Test
    @DisplayName("status: no term -> noMembership")
    void noMembership() {
        assertThat(policy.statusOf(null, LocalDate.of(2026, 1, 1), false))
                .isEqualTo(MembershipStatus.noMembership);
    }

    @Test
    @DisplayName("status: expired when today is after expiry")
    void expired() {
        assertThat(policy.statusOf(LocalDate.of(2026, 1, 10), LocalDate.of(2026, 1, 11), false))
                .isEqualTo(MembershipStatus.expired);
    }

    @Test
    @DisplayName("status: expiringSoon within 7 days inclusive, else active")
    void expiringSoonWindow() {
        LocalDate expiry = LocalDate.of(2026, 1, 10);
        assertThat(policy.statusOf(expiry, LocalDate.of(2026, 1, 10), false)) // 0 days
                .isEqualTo(MembershipStatus.expiringSoon);
        assertThat(policy.statusOf(expiry, LocalDate.of(2026, 1, 4), false)) // 6 days
                .isEqualTo(MembershipStatus.expiringSoon);
        assertThat(policy.statusOf(expiry, LocalDate.of(2026, 1, 3), false)) // 7 days
                .isEqualTo(MembershipStatus.active);
    }

    @Test
    @DisplayName("expiry arithmetic crosses a leap day correctly")
    void leapYearBoundary() {
        // 2028 is a leap year: a 3-day term from Feb 28 covers Feb 28, 29, Mar 1.
        assertThat(policy.computeExpiry(LocalDate.of(2028, 2, 28), 3)).isEqualTo(LocalDate.of(2028, 3, 1));
    }
}
