package com.gymdesk.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.gymdesk.support.AbstractApiTest;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.TestPropertySource;

/**
 * Proves the injected {@link Clock} (CLAUDE.md §8) is the single, pinnable source of "now":
 * with a fixed clock, event timestamps become deterministic and calendar-date derivations
 * use the gym's business timezone rather than UTC. The clock is fixed just after midnight
 * IST, so its UTC date is the previous day — the business date must still be the IST date.
 *
 * <p>A long token TTL is configured so the past-dated access token the fixed clock mints
 * stays valid against the resource server's real-time expiry check (which is intentionally
 * not driven by this test clock).
 */
@Import(ClockInjectionTest.FixedClockConfig.class)
@TestPropertySource(properties = "app.security.jwt.ttl-minutes=525600")
class ClockInjectionTest extends AbstractApiTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    /** Today in IST at 00:30 — i.e. 19:00 UTC the previous calendar day. */
    static final Instant FIXED = ZonedDateTime.of(LocalDate.now(IST), LocalTime.of(0, 30), IST)
            .toInstant().truncatedTo(ChronoUnit.SECONDS);

    @TestConfiguration
    static class FixedClockConfig {
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(FIXED, ZoneOffset.UTC);
        }
    }

    @Test
    @DisplayName("a created member's createdAtUtc is stamped from the injected clock")
    void eventTimestampIsPinned() throws Exception {
        String owner = login("owner@demo.gymdesk");
        ResponseEntity<String> res = post("/orgs/org.iron/members", owner,
                "{\"branchId\":\"branch.iron.central\",\"name\":\"Clock Probe\",\"phone\":\"+91 90000 99999\"}");
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        Instant createdAt = Instant.parse(body(res).get("createdAtUtc").asText());
        assertThat(createdAt).isEqualTo(FIXED);
    }

    @Test
    @DisplayName("attendance business date uses the org timezone, not the clock's UTC date")
    void businessDateUsesOrgTimezone() throws Exception {
        LocalDate istDate = LocalDate.ofInstant(FIXED, IST);
        LocalDate utcDate = LocalDate.ofInstant(FIXED, ZoneOffset.UTC);
        // Precondition for the test to be meaningful: the two dates differ.
        assertThat(istDate).isNotEqualTo(utcDate);

        String owner = login("owner@demo.gymdesk");
        // Divya (east branch) is active today and has no check-in yet.
        ResponseEntity<String> res = post("/members/member.divya/attendance", owner,
                "{\"method\":\"staff\"}");
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode node = body(res);
        assertThat(Instant.parse(node.get("timestampUtc").asText())).isEqualTo(FIXED);
        assertThat(LocalDate.parse(node.get("date").asText())).isEqualTo(istDate);
    }
}
