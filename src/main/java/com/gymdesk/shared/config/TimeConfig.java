package com.gymdesk.shared.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Provides the application {@link Clock}. Services inject this rather than calling
 * {@code Instant.now()} / {@code LocalDate.now(zone)} directly (CLAUDE.md §8), so that
 * event timestamps and calendar-date derivations are driven by a single, overridable
 * source of "now" — deterministically pinnable in tests.
 *
 * <p>The bean is {@link Clock#systemUTC()}: event instants are UTC. Calendar-date
 * calculations that depend on the gym's business timezone convert explicitly with the
 * organization's IANA zone (e.g. {@code LocalDate.ofInstant(clock.instant(), zone)}).
 */
@Configuration
public class TimeConfig {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
