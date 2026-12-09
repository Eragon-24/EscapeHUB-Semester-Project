package com.escapehub.gameplay.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.escapehub.gameplay.domain.Game;
import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.GameState;
import com.escapehub.gameplay.domain.InventoryView;
import com.escapehub.gameplay.domain.ItemType;
import com.escapehub.gameplay.domain.MissionRun;
import com.escapehub.gameplay.domain.MissionRunStatus;
import com.escapehub.gameplay.infrastructure.InMemoryGameSessionRepository;
import com.escapehub.gameplay.infrastructure.InMemoryMissionRunRepository;
import com.escapehub.gameplay.infrastructure.InMemorySessionParticipantsRepository;
import com.escapehub.gameplay.infrastructure.InMemorySessionUpdateChannel;
import com.escapehub.evidence.domain.EvidenceEntry;
import com.escapehub.evidence.application.EvidenceRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

/**
 * US-027: the mission run owns the gameplay progress, so runs of one session keep separate inventories.
 */
class MissionRunServiceTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-11-30T10:00:00Z"), ZoneOffset.UTC);

    private GameRepository games;
    private InMemoryMissionRunRepository missionRuns;
    private SharedStateService sharedState;
    private InventoryService inventory;
    private MissionRunService runs;
    private GameSession session;
    private EvidenceRepository evidence;
    private InMemoryGameSessionRepository sessions;
    private InMemorySessionParticipantsRepository participants;
    private RoomItemCatalog catalog;
    private Map<UUID, GameState> persistedGames;
    private Map<UUID, List<EvidenceEntry>> persistedEvidence;

    @BeforeEach
    void setUp() {
        sessions = new InMemoryGameSessionRepository();
        participants = new InMemorySessionParticipantsRepository();
        persistedGames = new HashMap<>();
        persistedEvidence = new HashMap<>();
        games = new RestartableGameRepository(persistedGames);
        missionRuns = new InMemoryMissionRunRepository();
        catalog = new RoomItemCatalog(Map.of(
                "abandoned-laboratory", Map.of("lab-notebook", "Σημειωματάριο")));
        sharedState = createSharedState(games);
        inventory = new InventoryService(sharedState, catalog, missionRuns, games);
        evidence = new RestartableEvidenceRepository(persistedEvidence);
        runs = new MissionRunService(sessions, sharedState, missionRuns, clock, games, evidence);
        session = new CreateGameSessionService(sessions).createSession("alice");
        new JoinGameSessionService(sessions, participants).joinSession(session.joinCode(), "bob");
    }

    private Game activeGame() {
        final MissionRun run = missionRuns.findActiveBySessionId(session.id()).orElseThrow();
        return games.findByMissionRunId(run.id()).orElseThrow();
    }

    private SharedStateService createSharedState(final GameRepository gameRepository) {
        final GameStateService gameStates = new GameStateService(
                sessions,
                participants,
                gameRepository,
                missionRuns,
                new InMemorySessionUpdateChannel(),
                clock);
        return new SharedStateService(sessions, participants, gameStates, List.of(), catalog);
    }

    @Test
    void theFirstRunStartsWithTheGameAndHasItsOwnIdentity() {
        sharedState.snapshot(session.id(), "alice");

        final List<MissionRun> all = runs.listRuns(session.id(), "bob");

        assertEquals(1, all.size());
        assertEquals(1, all.get(0).number());
        assertEquals(MissionRunStatus.ACTIVE, all.get(0).status());
        assertEquals(session.id(), all.get(0).sessionId());
        assertNotEquals(session.id(), all.get(0).id());
        assertEquals(all.get(0).id(), activeGame().getMissionRunId());
    }

    @Test
    void aNewRunCompletesThePreviousOneAndGetsANewIdentity() {
        sharedState.snapshot(session.id(), "alice");
        final MissionRun first = missionRuns.findActiveBySessionId(session.id()).orElseThrow();

        final MissionRun second = runs.startNewRun(session.id(), "alice");

        final List<MissionRun> all = runs.listRuns(session.id(), "bob");
        assertEquals(List.of(1, 2), all.stream().map(MissionRun::number).toList());
        assertEquals(MissionRunStatus.COMPLETED, all.get(0).status());
        assertEquals(clock.instant(), all.get(0).endedAt());
        assertEquals(first.id(), all.get(0).id());
        assertEquals(second, all.get(1));
        assertEquals(MissionRunStatus.ACTIVE, second.status());
        assertNotEquals(first.id(), second.id());
    }

    @Test
    void startingARunBeforeAnyEntryStillStartsTheFirstRunFirst() {
        final MissionRun second = runs.startNewRun(session.id(), "alice");

        assertEquals(2, second.number());
        assertEquals(1, runs.listRuns(session.id(), "alice").stream()
                .filter(run -> run.status() == MissionRunStatus.COMPLETED).count());
    }

    @Test
    void itemsCollectedInOneRunDoNotAppearInTheNextRunOfTheSameSession() {
        sharedState.interact(session.id(), "alice", "lab-notebook", "pickup");
        final MissionRun first = missionRuns.findActiveBySessionId(session.id()).orElseThrow();

        final MissionRun second = runs.startNewRun(session.id(), "alice");

        final InventoryView active = inventory.getInventory(session.id(), "bob");
        assertEquals(second.id(), active.missionRunId());
        assertEquals(0, active.count());
        assertEquals(1, inventory.getInventory(session.id(), first.id(), "bob").count());
        assertEquals(0, inventory.getInventory(session.id(), second.id(), "bob").count());
    }

    @Test
    void playersOfTheSameRunShareItsInventoryWhileDifferentRunsAreIndependent() {
        sharedState.interact(session.id(), "alice", "lab-notebook", "pickup");
        assertEquals(inventory.getInventory(session.id(), "alice"), inventory.getInventory(session.id(), "bob"));
        assertEquals(1, inventory.getInventory(session.id(), "bob").count());

        runs.startNewRun(session.id(), "alice");

        assertEquals(inventory.getInventory(session.id(), "alice"), inventory.getInventory(session.id(), "bob"));
        assertEquals(0, inventory.getInventory(session.id(), "bob").count());
    }

    @Test
    void theSameItemCanBeCollectedAgainInANewRunButNotTwiceInTheSameRun() {
        sharedState.interact(session.id(), "alice", "lab-notebook", "pickup");
        final MissionRun first = missionRuns.findActiveBySessionId(session.id()).orElseThrow();
        runs.startNewRun(session.id(), "alice");

        sharedState.interact(session.id(), "bob", "lab-notebook", "pickup");

        assertThrows(StateChangeRejectedException.class,
                () -> sharedState.interact(session.id(), "alice", "lab-notebook", "pickup"));
        assertEquals(1, inventory.getInventory(session.id(), "alice").count());
        assertEquals(1, inventory.getInventory(session.id(), first.id(), "alice").count());
    }

    @Test
    void keyItemsPuzzlesAndStateAreAlsoOwnedByTheRun() {
        sharedState.snapshot(session.id(), "alice");
        final Game firstGame = activeGame();
        firstGame.collectItem(ItemType.LAB_KEY);
        firstGame.completePuzzle("chest");
        firstGame.putAttribute("lamp", "on");
        games.save(firstGame);

        runs.startNewRun(session.id(), "alice");

        final GameState fresh = sharedState.snapshot(session.id(), "alice");
        assertTrue(fresh.collectedItems().isEmpty());
        assertTrue(fresh.completedPuzzleIds().isEmpty());
        assertFalse(fresh.attributes().containsKey("lamp"));
        assertNotEquals(firstGame.getMissionRunId(), fresh.missionRunId());
        final GameState old = games.findByMissionRunId(firstGame.getMissionRunId()).orElseThrow().snapshot();
        assertEquals(1, old.collectedItems().size());
        assertTrue(old.completedPuzzleIds().contains("chest"));
        assertEquals("on", old.attributes().get("lamp"));
    }

    @Test
    void theOldRunStaysAvailableAndUnaffectedByLaterChanges() {
        sharedState.interact(session.id(), "alice", "lab-notebook", "pickup");
        final MissionRun first = missionRuns.findActiveBySessionId(session.id()).orElseThrow();
        final GameState before = games.findByMissionRunId(first.id()).orElseThrow().snapshot();

        runs.startNewRun(session.id(), "alice");
        sharedState.applyChange(session.id(), "bob", "lamp", "on");
        sharedState.interact(session.id(), "alice", "lab-notebook", "pickup");

        assertEquals(before, games.findByMissionRunId(first.id()).orElseThrow().snapshot());
        assertEquals(1, inventory.getInventory(session.id(), first.id(), "bob").count());
    }

    @Test
    void aSessionHasExactlyOneActiveRunAtATime() {
        runs.startNewRun(session.id(), "alice");
        runs.startNewRun(session.id(), "alice");

        final List<MissionRun> all = runs.listRuns(session.id(), "alice");

        assertEquals(List.of(1, 2, 3), all.stream().map(MissionRun::number).toList());
        assertEquals(1, all.stream().filter(run -> run.status() == MissionRunStatus.ACTIVE).count());
        assertEquals(MissionRunStatus.ACTIVE, all.get(2).status());
        assertThrows(IllegalArgumentException.class, () -> missionRuns.save(
                MissionRun.first(UUID.randomUUID(), session.id(), Instant.now())));
    }

    @Test
    void onlyTheSessionCreatorCanStartANewRun() {
        sharedState.snapshot(session.id(), "alice");

        assertThrows(AccessDeniedException.class, () -> runs.startNewRun(session.id(), "bob"));
        assertThrows(AccessDeniedException.class, () -> runs.startNewRun(session.id(), "mallory"));

        assertEquals(1, runs.listRuns(session.id(), "alice").size());
    }

    @Test
    void unknownSessionsAndOutsidersAreRefused() {
        assertThrows(NoSuchElementException.class, () -> runs.startNewRun(UUID.randomUUID(), "alice"));
        assertThrows(AccessDeniedException.class, () -> runs.listRuns(session.id(), "mallory"));
        assertTrue(runs.listRuns(session.id(), "alice").isEmpty());
    }

    @Test
    void saveAndResumePreserveRoomInventoryPuzzlesChoicesAndEvidence() {
        final MissionRun run = missionRuns.findActiveBySessionId(session.id()).orElseGet(() -> {
            sharedState.snapshot(session.id(), "alice");
            return missionRuns.findActiveBySessionId(session.id()).orElseThrow();
        });
        final Game game = games.findByMissionRunId(run.id()).orElseThrow();
        game.changeRoom("archive-room");
        game.collectItem(ItemType.LAB_KEY);
        game.completePuzzle("chest");
        game.putAttribute("choice.key", "east");
        game.putAttribute("unlocked.puzzles.secret", "true");
        game.unlockExit();
        games.save(game);
        evidence.save(new EvidenceEntry(
                UUID.randomUUID(), session.id(), run.id(), "note",
                "Laboratory note", "A hidden message", clock.instant()));

        final var saved = runs.saveRun(session.id(), "alice");
        final GameRepository restartedGames = new RestartableGameRepository(persistedGames);
        final EvidenceRepository restartedEvidence = new RestartableEvidenceRepository(persistedEvidence);
        final SharedStateService restartedSharedState = createSharedState(restartedGames);
        final MissionRunService restartedRuns = new MissionRunService(
                sessions, restartedSharedState, missionRuns, clock, restartedGames, restartedEvidence);
        final var resumed = restartedRuns.resumeRun(session.id(), "alice");

        assertEquals(saved.missionRun(), resumed.missionRun());
        assertEquals(saved.gameState().missionRunId(), resumed.gameState().missionRunId());
        assertEquals(saved.gameState(), resumed.gameState());
        assertEquals("archive-room", resumed.gameState().currentRoomId());
        assertTrue(resumed.gameState().collectedItems().contains(ItemType.LAB_KEY));
        assertTrue(resumed.gameState().completedPuzzleIds().contains("chest"));
        assertEquals("east", resumed.gameState().attributes().get("choice.key"));
        assertEquals("true", resumed.gameState().attributes().get("unlocked.puzzles.secret"));
        assertTrue(resumed.gameState().exitUnlocked());
        assertEquals(1, resumed.evidence().size());
        assertEquals("NOTE", resumed.evidence().get(0).evidenceId());
        assertEquals(saved.evidence(), resumed.evidence());
        assertTrue(restartedGames.findByMissionRunId(run.id()).isPresent());
    }

    @Test
    void onlyParticipantsCanResumeAMissionRun() {
        sharedState.snapshot(session.id(), "alice");

        assertThrows(AccessDeniedException.class, () -> runs.resumeRun(session.id(), "mallory"));
    }

    @Test
    void saveAndResumeRequireSnapshotRepositories() {
        final MissionRunService lifecycleOnly = new MissionRunService(
                sessions, sharedState, missionRuns, clock);

        assertThrows(IllegalStateException.class, () -> lifecycleOnly.saveRun(session.id(), "alice"));
        sharedState.snapshot(session.id(), "alice");
        assertThrows(IllegalStateException.class, () -> lifecycleOnly.resumeRun(session.id(), "alice"));
    }

    private static final class RestartableGameRepository implements GameRepository {

        private final Map<UUID, GameState> storage;

        private RestartableGameRepository(final Map<UUID, GameState> storage) {
            this.storage = storage;
        }

        @Override
        public synchronized Game save(final Game game) {
            storage.put(game.getMissionRunId(), game.snapshot());
            return game;
        }

        @Override
        public synchronized Optional<Game> findByMissionRunId(final UUID missionRunId) {
            return Optional.ofNullable(storage.get(missionRunId)).map(Game::restore);
        }
    }

    private static final class RestartableEvidenceRepository implements EvidenceRepository {

        private final Map<UUID, List<EvidenceEntry>> storage;

        private RestartableEvidenceRepository(final Map<UUID, List<EvidenceEntry>> storage) {
            this.storage = storage;
        }

        @Override
        public synchronized EvidenceEntry save(final EvidenceEntry entry) {
            storage.computeIfAbsent(entry.missionRunId(), ignored -> new ArrayList<>()).add(entry);
            return entry;
        }

        @Override
        public synchronized List<EvidenceEntry> findBySessionId(final UUID sessionId) {
            return storage.values().stream()
                    .flatMap(List::stream)
                    .filter(entry -> entry.sessionId().equals(sessionId))
                    .toList();
        }

        @Override
        public synchronized List<EvidenceEntry> findByMissionRunId(final UUID missionRunId) {
            return List.copyOf(storage.getOrDefault(missionRunId, List.of()));
        }
    }
}
