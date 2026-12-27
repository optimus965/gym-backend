package com.gymdesk.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.gymdesk.authorization.application.AuditService;
import com.gymdesk.members.domain.MemberEntity;
import com.gymdesk.members.domain.MemberJpaRepository;
import com.gymdesk.support.AbstractPostgresTest;
import com.gymdesk.tenant.TenantSession;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Transaction atomicity (CLAUDE.md §8, §12): a use case that writes to more than one table
 * and then fails must leave no partial rows. This forces a failure after a member row and
 * its audit row have been written in the same transaction, and asserts both are rolled back
 * — proving the writes share one boundary (no independent/REQUIRES_NEW commit slips through).
 *
 * <p>The {@code members} table is RLS-protected, so the post-rollback check reads it inside a
 * tenant-bound transaction; {@code authorization_audit} is not tenant-filtered.
 */
@SpringBootTest
@ActiveProfiles("test")
class TransactionRollbackTest extends AbstractPostgresTest {

    private static final String ORG = "org.iron";

    @Autowired
    MemberJpaRepository members;

    @Autowired
    AuditService audit;

    @Autowired
    TenantSession tenant;

    @Autowired
    PlatformTransactionManager txManager;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    @DisplayName("a failure after multi-table writes rolls back every row (no partial state)")
    void forcedFailureLeavesNoPartialWrites() {
        String memberId = "member.rollback." + UUID.randomUUID();
        AtomicLong visibleBeforeFailure = new AtomicLong(-1);

        assertThatThrownBy(() -> new TransactionTemplate(txManager).executeWithoutResult(status -> {
            tenant.bind(ORG);
            members.saveAndFlush(new MemberEntity(memberId, ORG, "branch.iron.central",
                    "Rollback Probe", "+91 90000 00000", null, null, null, null, Instant.now()));
            audit.record("user.owner", "member.created", "member", memberId, ORG,
                    "branch.iron.central", "name=Rollback Probe", "success");
            // Both rows exist within the transaction right now...
            visibleBeforeFailure.set(countMembersInTenant(memberId));
            // ...then the use case fails.
            throw new IllegalStateException("forced mid-transaction failure");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(visibleBeforeFailure.get())
                .as("the member write really happened before the failure")
                .isEqualTo(1);
        assertThat(countMembersInTenant(memberId))
                .as("the member row must not survive the rollback")
                .isZero();
        assertThat(auditRowsFor(memberId))
                .as("the audit row written in the same tx must roll back too")
                .isZero();
    }

    /** Counts members by id inside a tenant-bound transaction (RLS requires the GUC set). */
    private long countMembersInTenant(String memberId) {
        Long n = new TransactionTemplate(txManager).execute(status -> {
            jdbc.queryForObject("SELECT set_config('app.current_org_id', ?, true)", String.class, ORG);
            return jdbc.queryForObject("SELECT count(*) FROM members WHERE id = ?", Long.class, memberId);
        });
        return n == null ? 0 : n;
    }

    private long auditRowsFor(String targetId) {
        Long n = jdbc.queryForObject(
                "SELECT count(*) FROM authorization_audit WHERE target_id = ?", Long.class, targetId);
        return n == null ? 0 : n;
    }
}
