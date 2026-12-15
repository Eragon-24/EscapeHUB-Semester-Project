package com.escapehub.gameplay.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.escapehub.gameplay.application.GameRepository;
import com.escapehub.gameplay.application.MissionRunRepository;
import com.escapehub.gameplay.domain.Game;
import com.escapehub.gameplay.domain.MissionRun;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * US-043: the PostgreSQL storage keeps the mission of each run and the progress of runs of different missions
 * apart. Runs only when {@code DB_URL} is set, as in CI.
 */
@SpringBootTest
@ActiveProfiles("postgres")
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class SecondMissionPostgresTest {

    private static final String SEALED_ARCHIVE = "sealed-archive";

    @Autowired
    private MissionRunRepository missionRuns;

    @Autowired
    private GameRepository games;

    @Autowired
    private JdbcTemplate jdbc;

    private final String suffix = UUID.randomUUID().toString().substring(0, 6);
    private UUID sessionId;

    @BeforeEach
    void createSession() {
        final Long userId = jdbc.queryForObject(
                "INSERT INTO user_account (username, email, password_hash) VALUES (?, ?, 'x') RETURNING id",
                Long.class, "m2_" + suffix, "m2_" + suffix + "@example.com");
        sessionId = UUID.randomUUID();
        jdbc.update("INSERT INTO game_session (id, join_code, creator_user_id) VALUES (?, ?, ?)",
                sessionId, suffix.toUpperCase(Locale.ROOT), userId);
    }

    @AfterEach
    void removeSession() {
        jdbc.update("DELETE FROM game_session WHERE id = ?", sessionId);
        jdbc.update("DELETE FROM user_account WHERE username = ?", "m2_" + suffix);
    }

    @Test
    void theMissionOfARunIsStoredAndFoundAgain() {
        final MissionRun first = missionRuns.save(MissionRun.first(UUID.randomUUID(), sessionId, Instant.now()));
        assertEquals("laboratory", first.missionId());

        final MissionRun second = missionRuns.startNext(
                sessionId, UUID.randomUUID(), SEALED_ARCHIVE, Instant.now()).orElseThrow();

        assertEquals(SEALED_ARCHIVE, second.missionId());
        assertEquals(SEALED_ARCHIVE, missionRuns.findActiveBySessionId(sessionId).orElseThrow().missionId());
        assertEquals(List.of("laboratory", SEALED_ARCHIVE),
                missionRuns.findBySessionId(sessionId).stream().map(MissionRun::missionId).toList());
    }

    @Test
    void theProgressOfRunsOfDifferentMissionsIsStoredSeparately() {
        final MissionRun first = missionRuns.save(MissionRun.first(UUID.randomUUID(), sessionId, Instant.now()));
        final Game laboratory = new Game(sessionId, first.id());
        laboratory.completePuzzle("chest");
        laboratory.putAttribute("inventory.lab-notebook", "true");
        games.save(laboratory);

        final MissionRun second = missionRuns.startNext(
                sessionId, UUID.randomUUID(), SEALED_ARCHIVE, Instant.now()).orElseThrow();
        final Game archive = new Game(sessionId, second.id());
        archive.completePuzzle("vault-door-code");
        archive.putAttribute("inventory.visitor-ledger", "true");
        games.save(archive);

        final var laboratoryState = games.findByMissionRunId(first.id()).orElseThrow().snapshot();
        final var archiveState = games.findByMissionRunId(second.id()).orElseThrow().snapshot();
        assertTrue(laboratoryState.completedPuzzleIds().contains("chest"));
        assertFalse(laboratoryState.completedPuzzleIds().contains("vault-door-code"));
        assertTrue(archiveState.completedPuzzleIds().contains("vault-door-code"));
        assertFalse(archiveState.completedPuzzleIds().contains("chest"));
        assertFalse(laboratoryState.attributes().containsKey("inventory.visitor-ledger"));
        assertFalse(archiveState.attributes().containsKey("inventory.lab-notebook"));
    }

    @Test
    void discardingAnActiveRunKeepsCompletedRunsAndRemovesItsGame() {
        final MissionRun first = missionRuns.save(MissionRun.first(UUID.randomUUID(), sessionId, Instant.now()));
        final MissionRun second = missionRuns.startNext(
                sessionId, UUID.randomUUID(), SEALED_ARCHIVE, Instant.now()).orElseThrow();
        games.save(new Game(sessionId, second.id()));

        assertFalse(missionRuns.discardActive(first.id()));
        assertTrue(missionRuns.discardActive(second.id()));

        assertTrue(missionRuns.findById(second.id()).isEmpty());
        assertTrue(games.findByMissionRunId(second.id()).isEmpty());
        assertEquals(1, missionRuns.findBySessionId(sessionId).size());
    }
}
