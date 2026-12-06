package com.escapehub.evidence.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.escapehub.evidence.application.EvidenceRepository;
import com.escapehub.evidence.domain.EvidenceEntry;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("postgres")
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class CollectedEvidenceMigrationPostgresTest {

    @Autowired
    private EvidenceRepository repository;

    @Autowired
    private JdbcTemplate jdbc;

    private UUID createSession(final String suffix) {
        final Long userId = jdbc.queryForObject(
                "INSERT INTO user_account (username, email, password_hash) "
                        + "VALUES (?, ?, 'x') RETURNING id",
                Long.class, "mig_" + suffix, "mig_" + suffix + "@example.com");
        final UUID sessionId = UUID.randomUUID();
        jdbc.update("INSERT INTO game_session (id, join_code, creator_user_id) VALUES (?, ?, ?)",
                sessionId, suffix.toUpperCase(java.util.Locale.ROOT), userId);
        jdbc.update("INSERT INTO mission_run (id, session_id, run_number, status, started_at) "
                        + "VALUES (?, ?, 1, 'ACTIVE', CURRENT_TIMESTAMP)",
                sessionId, sessionId);
        return sessionId;
    }

    @Test
    void migrationV3IsAppliedAndEvidenceRoundTripsThroughPostgres() {
        final String suffix = UUID.randomUUID().toString().substring(0, 6).replace("-", "a");
        final UUID sessionId = createSession(suffix);
        try {
            final Integer applied = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM flyway_schema_history "
                            + "WHERE version = '3' AND success = TRUE", Integer.class);
            assertEquals(1, applied);

            final Instant now = Instant.parse("2026-11-26T10:00:00Z");
            final EvidenceEntry first = new EvidenceEntry(
                    UUID.randomUUID(), sessionId, "Σημειωματάριο", "Κωδικός", now);
            final EvidenceEntry second = new EvidenceEntry(
                    UUID.randomUUID(), sessionId, "Σεντούκι", "Κλειδωμένο", now.plusSeconds(1));
            repository.save(second);
            repository.save(first);

            assertEquals(List.of(first, second), repository.findBySessionId(sessionId));
        } finally {
            jdbc.update("DELETE FROM game_session WHERE id = ?", sessionId);
            jdbc.update("DELETE FROM user_account WHERE username = ?", "mig_" + suffix);
        }
    }

    @Test
    void postgresEvidenceQueriesRemainRunScopedAndKeepSessionHistory() {
        final String suffix = UUID.randomUUID().toString().substring(0, 6).replace("-", "a");
        final UUID sessionId = createSession(suffix);
        final UUID secondRunId = UUID.randomUUID();
        try {
            jdbc.update("UPDATE mission_run SET status = 'COMPLETED', ended_at = CURRENT_TIMESTAMP WHERE id = ?",
                    sessionId);
            jdbc.update("INSERT INTO mission_run (id, session_id, run_number, status, started_at) "
                            + "VALUES (?, ?, 2, 'ACTIVE', CURRENT_TIMESTAMP)",
                    secondRunId, sessionId);

            final Instant now = Instant.parse("2026-11-26T10:00:00Z");
            final EvidenceEntry firstRun = new EvidenceEntry(
                    UUID.randomUUID(), sessionId, sessionId, "LAB_NOTEBOOK", "First run", "First clue", now);
            final EvidenceEntry secondRun = new EvidenceEntry(
                    UUID.randomUUID(), sessionId, secondRunId, "LAB_NOTEBOOK", "Second run", "Second clue",
                    now.plusSeconds(1));
            repository.save(firstRun);
            repository.save(secondRun);

            assertEquals(List.of(firstRun.id()), repository.findByMissionRunId(sessionId).stream()
                    .map(EvidenceEntry::id)
                    .toList());
            assertEquals(List.of(secondRun.id()), repository.findByMissionRunId(secondRunId).stream()
                    .map(EvidenceEntry::id)
                    .toList());
            assertEquals(List.of(firstRun.id(), secondRun.id()), repository.findBySessionId(sessionId).stream()
                    .map(EvidenceEntry::id)
                    .toList());
        } finally {
            jdbc.update("DELETE FROM game_session WHERE id = ?", sessionId);
            jdbc.update("DELETE FROM user_account WHERE username = ?", "mig_" + suffix);
        }
    }

    @Test
    void evidenceForUnknownSessionIsRejectedByForeignKey() {
        final EvidenceEntry orphan = new EvidenceEntry(
                UUID.randomUUID(), UUID.randomUUID(), "Orphan", "no session", Instant.now());

        assertThrows(DataIntegrityViolationException.class, () -> repository.save(orphan));
    }
}
