package com.escapehub.gameplay.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.escapehub.gameplay.application.GameRepository;
import com.escapehub.gameplay.application.MissionRunRepository;
import com.escapehub.gameplay.domain.Game;
import com.escapehub.gameplay.domain.GameStatus;
import com.escapehub.gameplay.domain.MissionRun;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * US-038: the PostgreSQL storage of the mission status and the completion time (migration V10).
 * Runs only when {@code DB_URL} is set, as in CI.
 */
@SpringBootTest
@ActiveProfiles("postgres")
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class MissionCompletionPostgresTest {

    @Autowired
    private MissionRunRepository missionRuns;

    @Autowired
    private GameRepository games;

    @Autowired
    private JdbcTemplate jdbc;

    private final String suffix = UUID.randomUUID().toString().substring(0, 6);
    private UUID sessionId;
    private MissionRun run;

    @BeforeEach
    void createSessionAndRun() {
        final Long userId = jdbc.queryForObject(
                "INSERT INTO user_account (username, email, password_hash) VALUES (?, ?, 'x') RETURNING id",
                Long.class, "fin_" + suffix, "fin_" + suffix + "@example.com");
        sessionId = UUID.randomUUID();
        jdbc.update("INSERT INTO game_session (id, join_code, creator_user_id) VALUES (?, ?, ?)",
                sessionId, suffix.toUpperCase(Locale.ROOT), userId);
        run = missionRuns.save(MissionRun.first(UUID.randomUUID(), sessionId, Instant.now()));
    }

    @AfterEach
    void removeSession() {
        jdbc.update("DELETE FROM game_session WHERE id = ?", sessionId);
        jdbc.update("DELETE FROM user_account WHERE username = ?", "fin_" + suffix);
    }

    @Test
    void migrationV10IsApplied() {
        final Integer applied = jdbc.queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE version = '10' AND success = TRUE",
                Integer.class);
        assertEquals(1, applied);
    }

    @Test
    void aMissionInProgressIsStoredWithoutACompletionTime() {
        games.save(new Game(sessionId, run.id()));

        final var state = games.findByMissionRunId(run.id()).orElseThrow().snapshot();

        assertEquals(GameStatus.IN_PROGRESS, state.status());
        assertNull(state.completedAt());
    }

    @Test
    void aCompletedMissionKeepsItsStatusAndTimeAfterAReload() {
        final Instant completedAt = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        final Game game = new Game(sessionId, run.id());
        game.completeMission(completedAt);
        games.save(game);

        final Game reloaded = games.findByMissionRunId(run.id()).orElseThrow();

        assertEquals(GameStatus.COMPLETED, reloaded.snapshot().status());
        assertEquals(completedAt, reloaded.snapshot().completedAt());
        assertEquals(game.snapshot(), reloaded.snapshot());
    }

    @Test
    void theCompletionOfOneRunDoesNotTouchTheNextRun() {
        final Game first = new Game(sessionId, run.id());
        first.completeMission(Instant.now().truncatedTo(ChronoUnit.MILLIS));
        games.save(first);
        final MissionRun second = missionRuns.startNext(sessionId, UUID.randomUUID(), Instant.now()).orElseThrow();
        games.save(new Game(sessionId, second.id()));

        assertEquals(GameStatus.COMPLETED, games.findByMissionRunId(run.id()).orElseThrow().snapshot().status());
        assertEquals(GameStatus.IN_PROGRESS,
                games.findByMissionRunId(second.id()).orElseThrow().snapshot().status());
    }

    @Test
    void theDatabaseRefusesACompletedMissionWithoutATimeAndATimeWithoutCompletion() {
        games.save(new Game(sessionId, run.id()));

        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "UPDATE game_state SET status = 'COMPLETED' WHERE mission_run_id = ?", run.id()));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "UPDATE game_state SET completed_at = now() WHERE mission_run_id = ?", run.id()));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "UPDATE game_state SET status = 'UNKNOWN' WHERE mission_run_id = ?", run.id()));
    }
}
