package com.gymdesk.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Migration upgrade with existing data (CLAUDE.md §8, §12): migrations are additive and must
 * never wipe data to "fix" a schema. Every other integration test proves a clean fresh
 * install (V1→latest in one go); this one proves a true upgrade — migrate an isolated
 * database to an earlier baseline (V4), write rows a real deployment would hold, then apply
 * the next migration (V5) and assert the legacy rows survive and the new schema is present.
 *
 * <p>Uses its own container (not the shared app one) because it migrates in two steps.
 */
class MigrationUpgradeTest {

    private static final Map<String, String> PLACEHOLDERS =
            Map.of("app_role", "gym_app", "app_role_password", "gym_app_pw");

    private static PostgreSQLContainer<?> db;

    @BeforeAll
    static void startDb() {
        db = new PostgreSQLContainer<>("postgres:16-alpine")
                .withDatabaseName("upgradedb")
                .withUsername("migrator")
                .withPassword("migrator_pw");
        db.start();
    }

    @AfterAll
    static void stopDb() {
        if (db != null) {
            db.stop();
        }
    }

    private Flyway flywayTo(String target) {
        return Flyway.configure()
                .dataSource(db.getJdbcUrl(), db.getUsername(), db.getPassword())
                .locations("classpath:db/migration")
                .placeholders(PLACEHOLDERS)
                .target(target)
                .load();
    }

    @Test
    @DisplayName("upgrading V4→V5 keeps existing rows and applies the new permission")
    void upgradeRetainsDataAndAppliesNewSchema() throws Exception {
        // 1) Bring an empty database up to the earlier baseline.
        flywayTo("4").migrate();

        // 2) Write rows a running V4 deployment would already hold.
        exec("INSERT INTO users (id, display_name, email, is_platform_admin, linked_member_id) "
                + "VALUES ('user.legacy', 'Legacy Owner', 'legacy@demo.gymdesk', FALSE, NULL)");
        exec("INSERT INTO user_roles (id, user_id, role_id, organization_id, branch_id) "
                + "VALUES ('ur.legacy', 'user.legacy', 'role.default.gymOwner', NULL, NULL)");

        // Sanity: the new permission does not exist yet at V4.
        assertThat(count("SELECT count(*) FROM permissions WHERE key = 'roles.assign'")).isZero();

        // 3) Apply the next migration against the populated database. Targets V5 specifically
        //    (not "latest") so this V4→V5 upgrade case stays pinned as later migrations are added.
        Flyway flyway = flywayTo("5");
        flyway.migrate();

        // The upgrade ran as an upgrade, not a fresh install.
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("5");

        // 4) New schema is present...
        assertThat(count("SELECT count(*) FROM permissions WHERE key = 'roles.assign'")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM role_permissions "
                + "WHERE role_id = 'role.default.gymOwner' AND permission_key = 'roles.assign'")).isEqualTo(1);

        // ...and the pre-existing rows were retained, not wiped.
        assertThat(count("SELECT count(*) FROM users WHERE id = 'user.legacy'")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM user_roles WHERE id = 'ur.legacy'")).isEqualTo(1);
    }

    private void exec(String sql) throws Exception {
        try (Connection c = conn(); Statement s = c.createStatement()) {
            s.execute(sql);
        }
    }

    private long count(String sql) throws Exception {
        try (Connection c = conn(); Statement s = c.createStatement(); ResultSet rs = s.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private Connection conn() throws Exception {
        return DriverManager.getConnection(db.getJdbcUrl(), db.getUsername(), db.getPassword());
    }
}
