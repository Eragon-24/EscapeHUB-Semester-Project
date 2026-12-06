package com.escapehub.gameplay.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.escapehub.evidence.application.EvidenceRepository;
import com.escapehub.evidence.domain.EvidenceEntry;
import com.escapehub.evidence.infrastructure.JpaEvidenceRepository;
import com.escapehub.evidence.infrastructure.SpringDataCollectedEvidenceRepository;
import com.escapehub.gameplay.application.GameSessionRepository;
import com.escapehub.gameplay.application.GameRepository;
import com.escapehub.gameplay.application.MissionRunRepository;
import com.escapehub.gameplay.application.MissionRunService;
import com.escapehub.gameplay.application.SharedStateService;
import com.escapehub.gameplay.domain.Game;
import com.escapehub.gameplay.domain.GameState;
import com.escapehub.gameplay.domain.ItemType;
import com.escapehub.gameplay.domain.MissionRun;
import com.escapehub.gameplay.domain.MissionSnapshot;
import com.escapehub.gameplay.domain.MissionRunStatus;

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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.test.context.ActiveProfiles;

/**
 * US-027: the PostgreSQL storage of mission runs and of the game each run owns (migration V7).
 * Runs only when {@code DB_URL} is set, as in CI.
 */
@SpringBootTest
@ActiveProfiles("postgres")
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class MissionRunPostgresTest {

    @Autowired
    private MissionRunRepository missionRuns;

    @Autowired
    private GameRepository games;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private EvidenceRepository evidence;

    @Autowired
    private SpringDataCollectedEvidenceRepository evidenceRows;

    private final String suffix = UUID.randomUUID().toString().substring(0, 6);
    private UUID sessionId;

    @BeforeEach
    void createSession() {
        final Long userId = jdbc.queryForObject(
                "INSERT INTO user_account (username, email, password_hash) VALUES (?, ?, 'x') RETURNING id",
                Long.class, "run_" + suffix, "run_" + suffix + "@example.com");
        sessionId = UUID.randomUUID();
        jdbc.update("INSERT INTO game_session (id, join_code, creator_user_id) VALUES (?, ?, ?)",
                sessionId, suffix.toUpperCase(Locale.ROOT), userId);
    }

    @AfterEach
    void removeSession() {
        jdbc.update("DELETE FROM game_session WHERE id = ?", sessionId);
        jdbc.update("DELETE FROM user_account WHERE username = ?", "run_" + suffix);
    }

    private MissionRun firstRun() {
        return missionRuns.save(MissionRun.first(UUID.randomUUID(), sessionId, Instant.now()));
    }

    @Test
    void migrationV7IsApplied() {
        final Integer applied = jdbc.queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE version = '7' AND success = TRUE",
                Integer.class);
        assertEquals(1, applied);
    }

    @Test
    void theFirstRunIsStoredAndFoundAsTheActiveRunOfItsSession() {
        final MissionRun run = firstRun();

        assertEquals(run.id(), missionRuns.findActiveBySessionId(sessionId).orElseThrow().id());
        assertEquals(run.id(), missionRuns.findById(run.id()).orElseThrow().id());
        assertEquals(List.of(run.id()), missionRuns.findBySessionId(sessionId).stream()
                .map(MissionRun::id).toList());
        assertTrue(missionRuns.findActiveBySessionId(UUID.randomUUID()).isEmpty());
    }

    @Test
    void eachRunOwnsItsGameProgressAndInventory() {
        final MissionRun first = firstRun();
        final Game firstGame = new Game(sessionId, first.id());
        firstGame.putAttribute("inventory.lab-notebook", "true");
        firstGame.collectItem(ItemType.LAB_KEY);
        firstGame.completePuzzle("chest");
        firstGame.activateStage("exit");
        games.save(firstGame);

        final MissionRun second = missionRuns.startNext(sessionId, UUID.randomUUID(), Instant.now())
                .orElseThrow();
        final Game secondGame = new Game(sessionId, second.id());
        secondGame.putAttribute("inventory.silver-key", "true");
        games.save(secondGame);

        final Game reloadedFirst = games.findByMissionRunId(first.id()).orElseThrow();
        final Game reloadedSecond = games.findByMissionRunId(second.id()).orElseThrow();
        assertEquals(firstGame.snapshot(), reloadedFirst.snapshot());
        assertEquals(secondGame.snapshot(), reloadedSecond.snapshot());
        assertEquals(first.id(), reloadedFirst.snapshot().missionRunId());
        assertEquals(second.id(), reloadedSecond.snapshot().missionRunId());
        assertEquals(sessionId, reloadedSecond.snapshot().sessionId());
        assertFalse(reloadedFirst.snapshot().attributes().containsKey("inventory.silver-key"));
        assertFalse(reloadedSecond.snapshot().attributes().containsKey("inventory.lab-notebook"));
        assertTrue(reloadedSecond.snapshot().collectedItems().isEmpty());
        assertTrue(reloadedSecond.snapshot().completedPuzzleIds().isEmpty());
        assertTrue(reloadedSecond.snapshot().activeStageIds().isEmpty());
    }

    /** US-036: route discoveries are stored with the run's game and survive a reload. */
    @Test
    void routeDiscoveriesAreStoredWithTheirRun() {
        final MissionRun run = firstRun();
        final Game game = new Game(sessionId, run.id());
        game.putAttribute("progress.routes.archive-logbook", "true");
        game.putAttribute("progress.objective.final", "true");
        games.save(game);

        final var attributes = games.findByMissionRunId(run.id()).orElseThrow().snapshot().attributes();

        assertEquals("true", attributes.get("progress.routes.archive-logbook"));
        assertEquals("true", attributes.get("progress.objective.final"));
    }

    @Test
    void startingARunCompletesThePreviousOneAndKeepsASingleActiveRun() {
        firstRun();

        missionRuns.startNext(sessionId, UUID.randomUUID(), Instant.now()).orElseThrow();
        missionRuns.startNext(sessionId, UUID.randomUUID(), Instant.now()).orElseThrow();

        final List<MissionRun> all = missionRuns.findBySessionId(sessionId);
        assertEquals(List.of(1, 2, 3), all.stream().map(MissionRun::number).toList());
        assertEquals(2, all.stream().filter(run -> run.status() == MissionRunStatus.COMPLETED).count());
        assertEquals(1, all.stream().filter(run -> run.status() == MissionRunStatus.ACTIVE).count());
        assertNotNull(all.get(0).endedAt());
        assertNull(all.get(2).endedAt());
    }

    @Test
    void theDatabaseRefusesASecondActiveRunOfTheSameSession() {
        firstRun();

        assertThrows(DataIntegrityViolationException.class, () -> missionRuns.save(
                MissionRun.first(UUID.randomUUID(), sessionId, Instant.now())));
        assertEquals(1, missionRuns.findBySessionId(sessionId).size());
    }

    @Test
    void startingARunWithoutAnActiveRunReturnsNothing() {
        assertTrue(missionRuns.startNext(sessionId, UUID.randomUUID(), Instant.now()).isEmpty());
    }

    @Test
    void aGameCannotBeStoredForAnUnknownRun() {
        assertThrows(DataIntegrityViolationException.class,
                () -> games.save(new Game(sessionId, UUID.randomUUID())));
    }

    @Test
    void deletingTheSessionRemovesItsRunsAndTheirGames() {
        final MissionRun first = firstRun();
        games.save(new Game(sessionId, first.id()));
        final MissionRun second = missionRuns.startNext(sessionId, UUID.randomUUID(), Instant.now())
                .orElseThrow();
        games.save(new Game(sessionId, second.id()));

        jdbc.update("DELETE FROM game_session WHERE id = ?", sessionId);

        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM mission_run WHERE session_id = ?", Integer.class, sessionId));
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM game_state WHERE mission_run_id IN (?, ?)", Integer.class,
                first.id(), second.id()));
    }

    @Test
    void aNewServiceRestoresThePersistedRunAndEvidenceAfterRestart() {
        final MissionRun run = firstRun();
        final Game game = new Game(sessionId, run.id());
        game.changeRoom("archive-room");
        game.putAttribute("inventory.lab-notebook", "true");
        game.putAttribute("choice.archive-route", "east");
        game.putAttribute("unlocked.routes.secret-archive", "true");
        game.collectItem(ItemType.LAB_KEY);
        game.completePuzzle("archive-lock");
        game.activateStage("archive");
        game.unlockExit();
        games.save(game);
        evidence.save(new EvidenceEntry(
                UUID.randomUUID(),
                sessionId,
                run.id(),
                "archive-note",
                "Archive note",
                "The route is open",
                Instant.now()));

        final SharedStateService savingState = mock(SharedStateService.class);
        final GameState savedGameState = game.snapshot();
        when(savingState.snapshot(sessionId, "alice")).thenReturn(savedGameState);
        final MissionRunService savingService = new MissionRunService(
                mock(GameSessionRepository.class),
                savingState,
                missionRuns,
                java.time.Clock.systemUTC(),
                games,
                evidence);
        final MissionSnapshot saved = savingService.saveRun(sessionId, "alice");

        final MissionRunRepository restartedRuns = new PostgresMissionRunRepository(jdbc, transactionManager);
        final GameRepository restartedGames = new PostgresGameRepository(jdbc, transactionManager);
        final EvidenceRepository restartedEvidence = new JpaEvidenceRepository(evidenceRows);
        final MissionRunService restartedService = new MissionRunService(
                mock(GameSessionRepository.class),
                mock(SharedStateService.class),
                restartedRuns,
                java.time.Clock.systemUTC(),
                restartedGames,
                restartedEvidence);

        final MissionSnapshot restored = restartedService.resumeRun(sessionId, "alice");

        assertEquals(saved.missionRun(), restored.missionRun());
        assertEquals(saved.gameState(), restored.gameState());
        assertEquals("archive-room", restored.gameState().currentRoomId());
        assertTrue(restored.gameState().collectedItems().contains(ItemType.LAB_KEY));
        assertTrue(restored.gameState().completedPuzzleIds().contains("archive-lock"));
        assertTrue(restored.gameState().activeStageIds().contains("archive"));
        assertEquals("east", restored.gameState().attributes().get("choice.archive-route"));
        assertEquals("true", restored.gameState().attributes().get("unlocked.routes.secret-archive"));
        assertEquals(1, restored.evidence().size());
        assertEquals(saved.evidence(), restored.evidence());
    }
}
