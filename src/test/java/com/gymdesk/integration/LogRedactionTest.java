package com.gymdesk.integration;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.gymdesk.support.AbstractApiTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;

/**
 * Phase 3: application logs must not leak PII, secrets or tokens (CLAUDE.md §11). Business
 * events are logged with safe fields only (organizationId, outcome, stable event names) —
 * never member names, phone numbers, notes or bearer tokens. This captures the actual
 * {@code com.gymdesk} log output around PII-bearing operations and asserts it stays clean.
 */
class LogRedactionTest extends AbstractApiTest {

    @Test
    @DisplayName("creating a member and recording a payment never writes their PII or the token to the log")
    void sensitiveValuesAreNotLogged() throws Exception {
        String owner = login("owner@demo.gymdesk");

        // Distinctive PII unlikely to appear incidentally in any log line.
        String name = "Zzyzx Redaction-Target";
        String phone = "+91 70000 13579";
        String note = "REDACT-NOTE-9c7f-medical";

        Logger appLogger = (Logger) LoggerFactory.getLogger("com.gymdesk");
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        appLogger.addAppender(appender);
        try {
            String memberId = body(post("/orgs/org.iron/members", owner,
                    "{\"branchId\":\"branch.iron.central\",\"name\":\"" + name + "\",\"phone\":\"" + phone
                            + "\",\"notes\":\"" + note + "\"}")).get("id").asText();

            var pay = post("/members/" + memberId + "/payments", owner,
                    "{\"amount\":{\"minorUnits\":150000,\"currencyCode\":\"INR\"},\"method\":\"cash\","
                            + "\"date\":\"2026-01-01\",\"note\":\"" + note + "\"}");
            assertThat(pay.getStatusCode()).isEqualTo(HttpStatus.CREATED);

            // Flatten every captured line (message + arguments).
            StringBuilder logged = new StringBuilder();
            for (ILoggingEvent e : appender.list) {
                logged.append(e.getFormattedMessage()).append('\n');
            }
            String all = logged.toString();

            // We actually captured the business events (guards against a vacuous pass)...
            assertThat(all).contains("event=member.created", "event=payment.recorded");
            // ...and none of the sensitive values leaked.
            assertThat(all).doesNotContain(name);
            assertThat(all).doesNotContain(phone);
            assertThat(all).doesNotContain(note);
            assertThat(all).doesNotContain(owner); // the bearer token
        } finally {
            appLogger.detachAppender(appender);
        }
    }
}
