package com.escapehub.evidence.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

/** Checks that V9 preserves legacy evidence both with and without a pre-existing MissionRun. */
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class EvidenceMissionRunMigrationPostgresTest {

    private final String schema = "evidence_migr_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    private final UUID existingRunSessionId = UUID.randomUUID();
    private final UUID noRunSessionId = UUID.randomUUID();
    private final UUID existingRunEvidenceId = UUID.randomUUID();
    private final UUID noRunEvidenceId = UUID.randomUUID();

    private String url;
    private String user;
    private String password;
    private SingleConnectionDataSource dataSource;
    private JdbcTemplate jdbc;

    @BeforeEach
    void connect() {
        url = System.getenv("DB_URL");
        user = System.getenv().getOrDefault("DB_USERNAME", "escapehub");
        password = System.getenv().getOrDefault("DB_PASSWORD", "change-this-local-password");
        dataSource = new SingleConnectionDataSource(url, user, password, true);
        jdbc = new JdbcTemplate(dataSource);
    }

    @AfterEach
    void dropSchema() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
        dataSource.destroy();
    }

    private Flyway flyway(final String target) {
        final FluentConfiguration configuration = Flyway.configure()
                .dataSource(url, user, password)
                .schemas(schema)
                .defaultSchema(schema)
                .locations("classpath:db/migration");
        if (target != null) {
            configuration.target(target);
        }
        return configuration.load();
    }

    private long createUser(final String suffix) {
        return jdbc.queryForObject(
                "INSERT INTO user_account (username, email, password_hash) VALUES (?, ?, 'x') RETURNING id",
                Long.class, "evidence_mig_" + suffix, "evidence_mig_" + suffix + "@example.com");
    }

    private void createSession(final UUID sessionId, final String joinCode, final long creatorId) {
        jdbc.update("INSERT INTO game_session (id, join_code, creator_user_id) VALUES (?, ?, ?)",
                sessionId, joinCode, creatorId);
    }

    private void createLegacyEvidence(final UUID evidenceId, final UUID sessionId, final String title) {
        jdbc.update("INSERT INTO collected_evidence (id, session_id, evidence_id, title, description, discovered_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?)",
                evidenceId, sessionId, "LEGACY_" + title.toUpperCase(java.util.Locale.ROOT), title,
                "Legacy journal entry", Timestamp.from(Instant.parse("2026-11-26T10:00:00Z")));
    }

    @Test
    void v9PreservesEvidenceForSessionsWithAndWithoutAnExistingMissionRun() {
        flyway("6").migrate();
        jdbc.execute("SET search_path TO " + schema);

        final long existingRunCreator = createUser("existing");
        createSession(existingRunSessionId, "EXIST1", existingRunCreator);
        createLegacyEvidence(existingRunEvidenceId, existingRunSessionId, "existing");

        // V7 creates a first run for the session that already existed at migration time.
        flyway("7").migrate();
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM mission_run WHERE session_id = ?", Integer.class, existingRunSessionId));

        // A session created later can have legacy journal rows but no run yet.
        final long noRunCreator = createUser("norun");
        createSession(noRunSessionId, "NORUN1", noRunCreator);
        createLegacyEvidence(noRunEvidenceId, noRunSessionId, "norun");
        flyway("8").migrate();
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM mission_run WHERE session_id = ?", Integer.class, noRunSessionId));

        flyway(null).migrate();

        final List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT evidence.id, evidence.session_id, evidence.mission_run_id, evidence.evidence_id, "
                        + "evidence.title, run.run_number, run.status "
                        + "FROM collected_evidence evidence "
                        + "JOIN mission_run run ON run.id = evidence.mission_run_id "
                        + "ORDER BY evidence.title");
        assertEquals(2, rows.size());

        final Map<String, Object> existingRunEvidence = rows.get(0);
        assertEquals(existingRunEvidenceId, existingRunEvidence.get("id"));
        assertEquals(existingRunSessionId, existingRunEvidence.get("session_id"));
        assertEquals(existingRunSessionId, existingRunEvidence.get("mission_run_id"));
        assertEquals("LEGACY_EXISTING", existingRunEvidence.get("evidence_id"));
        assertEquals("existing", existingRunEvidence.get("title"));
        assertEquals(1, ((Number) existingRunEvidence.get("run_number")).intValue());

        final Map<String, Object> noRunEvidence = rows.get(1);
        assertEquals(noRunEvidenceId, noRunEvidence.get("id"));
        assertEquals(noRunSessionId, noRunEvidence.get("session_id"));
        assertEquals(noRunSessionId, noRunEvidence.get("mission_run_id"));
        assertEquals("LEGACY_NORUN", noRunEvidence.get("evidence_id"));
        assertEquals("norun", noRunEvidence.get("title"));
        assertEquals(1, ((Number) noRunEvidence.get("run_number")).intValue());
        assertEquals("ACTIVE", noRunEvidence.get("status"));
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM collected_evidence WHERE mission_run_id IS NULL", Integer.class));
    }
}
