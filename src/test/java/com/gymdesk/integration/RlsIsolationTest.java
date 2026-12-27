package com.gymdesk.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.gymdesk.support.AbstractPostgresTest;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Exercises PostgreSQL row-level security as the restricted runtime role
 * ({@code gym_app}) — the defense-in-depth layer below the application's explicit
 * scoped queries (CLAUDE.md §5). These behaviours were previously only verified by
 * hand in {@code psql}; here they are asserted automatically against a real database.
 *
 * <p>All work runs on one connection obtained from the application {@link DataSource}
 * (the {@code gym_app} role, which has NOBYPASSRLS) in manually controlled, rolled-back
 * transactions, so the demo seed is never mutated. The tenant GUC is set exactly as
 * {@link com.gymdesk.tenant.TenantSession} sets it in production.
 */
@SpringBootTest // default MOCK web environment: the security filter chain needs HttpSecurity
@ActiveProfiles("test")
class RlsIsolationTest extends AbstractPostgresTest {

    @Autowired
    DataSource dataSource;

    // --- reads -------------------------------------------------------------

    @Test
    @DisplayName("fail-closed: with no tenant context set, a tenant table returns zero rows")
    void unsetContextSeesNothing() throws SQLException {
        inRolledBackTx(null, conn -> {
            assertThat(count(conn, "SELECT count(*) FROM plans")).isZero();
            assertThat(count(conn, "SELECT count(*) FROM members")).isZero();
        });
    }

    @Test
    @DisplayName("a bound tenant sees only its own rows, never another organization's")
    void boundTenantSeesOnlyItsOwnRows() throws SQLException {
        inRolledBackTx("org.iron", conn -> {
            // Iron has three seeded plans; none of Pulse's are visible.
            assertThat(count(conn, "SELECT count(*) FROM plans")).isEqualTo(3);
            assertThat(count(conn, "SELECT count(*) FROM plans WHERE organization_id = 'org.pulse'")).isZero();
        });
        inRolledBackTx("org.pulse", conn -> {
            assertThat(count(conn, "SELECT count(*) FROM plans")).isEqualTo(1);
            assertThat(count(conn, "SELECT count(*) FROM plans WHERE organization_id = 'org.iron'")).isZero();
        });
    }

    // --- writes (WITH CHECK) ----------------------------------------------

    @Test
    @DisplayName("WITH CHECK: bound to Iron, inserting a row tagged for Pulse is rejected")
    void crossTenantInsertRejectedByWithCheck() throws SQLException {
        inRolledBackTx("org.iron", conn ->
                assertThatThrownBy(() -> insertPlan(conn, "plan.evil", "org.pulse"))
                        .isInstanceOf(SQLException.class)
                        .hasMessageContaining("row-level security"));
    }

    @Test
    @DisplayName("fail-closed: with no context, an insert into a tenant table is rejected")
    void insertWithoutContextRejected() throws SQLException {
        inRolledBackTx(null, conn ->
                assertThatThrownBy(() -> insertPlan(conn, "plan.orphan", "org.iron"))
                        .isInstanceOf(SQLException.class)
                        .hasMessageContaining("row-level security"));
    }

    @Test
    @DisplayName("a row tagged for the bound tenant inserts normally (sanity check on the policy)")
    void insertForOwnTenantSucceeds() throws SQLException {
        inRolledBackTx("org.iron", conn -> {
            insertPlan(conn, "plan.iron.temp", "org.iron");
            assertThat(count(conn, "SELECT count(*) FROM plans WHERE id = 'plan.iron.temp'")).isEqualTo(1);
            // rolled back at the end of the callback, so the seed is untouched
        });
    }

    @Test
    @DisplayName("WITH CHECK: bound to Iron, re-tagging an Iron row to Pulse is rejected")
    void crossTenantUpdateRejectedByWithCheck() throws SQLException {
        inRolledBackTx("org.iron", conn ->
                assertThatThrownBy(() -> exec(conn,
                        "UPDATE plans SET organization_id = 'org.pulse' WHERE id = 'plan.iron.monthly'"))
                        .isInstanceOf(SQLException.class)
                        .hasMessageContaining("row-level security"));
    }

    @Test
    @DisplayName("USING: bound to Iron, an update targeting a Pulse row affects zero rows")
    void crossTenantUpdateIsInvisible() throws SQLException {
        inRolledBackTx("org.iron", conn -> {
            int affected = execUpdateCount(conn,
                    "UPDATE plans SET name = 'tampered' WHERE id = 'plan.pulse.monthly'");
            assertThat(affected).isZero();
        });
    }

    // --- helpers -----------------------------------------------------------

    @FunctionalInterface
    private interface TxWork {
        void run(Connection conn) throws SQLException;
    }

    /**
     * Opens one gym_app connection, optionally binds the tenant GUC transaction-locally
     * (exactly as {@code TenantSession} does), runs {@code work}, then always rolls back.
     */
    private void inRolledBackTx(String organizationId, TxWork work) throws SQLException {
        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);
            try {
                if (organizationId != null) {
                    try (PreparedStatement ps =
                                 conn.prepareStatement("SELECT set_config('app.current_org_id', ?, true)")) {
                        ps.setString(1, organizationId);
                        ps.execute();
                    }
                }
                work.run(conn);
            } finally {
                conn.rollback();
            }
        }
    }

    private long count(Connection conn, String sql) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private void exec(Connection conn, String sql) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.executeUpdate();
        }
    }

    private int execUpdateCount(Connection conn, String sql) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            return ps.executeUpdate();
        }
    }

    private void insertPlan(Connection conn, String id, String organizationId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO plans (id, organization_id, name, duration_days, price_minor_units, price_currency) "
                        + "VALUES (?, ?, 'Temp', 30, 100000, 'INR')")) {
            ps.setString(1, id);
            ps.setString(2, organizationId);
            ps.executeUpdate();
        }
    }
}
