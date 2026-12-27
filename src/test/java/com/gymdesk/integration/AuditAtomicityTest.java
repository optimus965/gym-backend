package com.gymdesk.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.gymdesk.authorization.application.AuditService;
import com.gymdesk.support.AbstractPostgresTest;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Phase 3: audit durability is tied to the change it describes (CLAUDE.md §8, §11).
 * {@link AuditService#record} uses {@code MANDATORY} propagation, so it joins the caller's
 * transaction: it commits atomically with the change, rolls back when the change does, and
 * refuses to run with no active transaction (never a silent orphan write).
 */
@SpringBootTest
@ActiveProfiles("test")
class AuditAtomicityTest extends AbstractPostgresTest {

    @Autowired
    AuditService audit;

    @Autowired
    PlatformTransactionManager txManager;

    @Autowired
    JdbcTemplate jdbc;

    private long auditRowsFor(String targetId) {
        Long n = jdbc.queryForObject(
                "SELECT count(*) FROM authorization_audit WHERE target_id = ?", Long.class, targetId);
        return n == null ? 0 : n;
    }

    @Test
    @DisplayName("an audit record committed with its transaction is persisted")
    void auditCommitsWithTheTransaction() {
        String targetId = "audit.commit." + UUID.randomUUID();
        new TransactionTemplate(txManager).executeWithoutResult(status ->
                audit.record("user.owner", "test.audit", "test", targetId, "org.iron", null, "ok", "success"));
        assertThat(auditRowsFor(targetId)).isEqualTo(1);
    }

    @Test
    @DisplayName("an audit record rolls back with the transaction it joined")
    void auditRollsBackWithTheTransaction() {
        String targetId = "audit.rollback." + UUID.randomUUID();
        assertThatThrownBy(() -> new TransactionTemplate(txManager).executeWithoutResult(status -> {
            audit.record("user.owner", "test.audit", "test", targetId, "org.iron", null, "boom", "success");
            throw new IllegalStateException("force rollback after the audit write");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(auditRowsFor(targetId)).as("the audit write must not survive the rollback").isZero();
    }

    @Test
    @DisplayName("MANDATORY: recording an audit entry with no active transaction is refused")
    void auditRequiresAnActiveTransaction() {
        assertThatThrownBy(() -> audit.record(
                "user.owner", "test.audit", "test", "audit.notx", "org.iron", null, "x", "success"))
                .isInstanceOf(IllegalTransactionStateException.class);
    }
}
