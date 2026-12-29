package com.escapehub.gameplay.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.GameState;
import com.escapehub.gameplay.domain.ItemType;
import com.escapehub.gameplay.domain.MissionStage;
import com.escapehub.gameplay.domain.RouteMap;
import com.escapehub.gameplay.domain.SharedStateUpdate;
import com.escapehub.gameplay.domain.StageProgression;
import com.escapehub.gameplay.infrastructure.InMemoryGameRepository;
import com.escapehub.gameplay.infrastructure.InMemoryGameSessionRepository;
import com.escapehub.gameplay.infrastructure.InMemoryMissionRunRepository;
import com.escapehub.gameplay.infrastructure.InMemorySessionParticipantsRepository;
import com.escapehub.gameplay.infrastructure.InMemorySessionUpdateChannel;
import com.escapehub.puzzle.application.PuzzleFactSnapshotService;
import com.escapehub.puzzle.application.SnapshotTestRepositoryFactory;
import com.escapehub.puzzle.infrastructure.InMemoryPuzzleCatalog;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

/**
 * US-026: solving a puzzle activates the correct next stage, once and only on the server.
 */
class StageActivationTest {

    private static final String CORRECT = "483920";

    private InMemoryGameSessionRepository sessions;
    private InMemorySessionParticipantsRepository participants;
    private InMemorySessionUpdateChannel channel;
    private GameStateService gameStates;
    private SharedStateService sharedState;
    private SubmitPuzzleAnswerService answers;
    private GameSession session;

    @BeforeEach
    void setUp() {
        sessions = new InMemoryGameSessionRepository();
        participants = new InMemorySessionParticipantsRepository();
        channel = new InMemorySessionUpdateChannel();
        gameStates = new GameStateService(
                sessions, participants, new InMemoryGameRepository(), new InMemoryMissionRunRepository(),
                channel, Clock.systemUTC());
        sharedState = new SharedStateService(
                sessions, participants, gameStates, List.of(), new RoomItemCatalog(List.of("lab-notebook")));
        answers = new SubmitPuzzleAnswerService(
                sessions, sharedState, gameStates, new InMemoryPuzzleCatalog(),
                new PuzzleFactSnapshotService(
                        puzzleId -> java.util.Optional.empty(), SnapshotTestRepositoryFactory.create(),
                        Clock.systemUTC()));
        session = new CreateGameSessionService(sessions).createSession("alice");
        new JoinGameSessionService(sessions, participants).joinSession(session.joinCode(), "bob");
    }

    private List<String> publishedKeys() {
        final List<String> keys = new ArrayList<>();
        channel.subscribe(session.id(), update -> keys.add(update.key()));
        return keys;
    }

    private GameState state() {
        return sharedState.snapshot(session.id(), "bob");
    }

    @Test
    void solvingTheChestUnlocksItsKeyButKeepsTheFinalExitLockedWithoutTheOtherRoute() {
        final List<String> keys = publishedKeys();

        answers.submit(session.id(), "alice", "chest", CORRECT);

        assertTrue(state().activeStageIds().isEmpty());
        assertFalse(state().exitUnlocked());
        assertEquals(List.of("progress.puzzles.chest", "progress.items.LAB_KEY"), keys);
    }

    @Test
    void wrongAnswerActivatesNothing() {
        final List<String> keys = publishedKeys();

        answers.submit(session.id(), "alice", "chest", "000000");

        assertTrue(state().activeStageIds().isEmpty());
        assertFalse(state().exitUnlocked());
        assertTrue(keys.isEmpty());
    }

    @Test
    void repeatedSolutionDoesNotActivateTwice() {
        answers.submit(session.id(), "alice", "chest", CORRECT);
        final long version = state().version();
        final List<String> keys = publishedKeys();

        answers.submit(session.id(), "bob", "chest", CORRECT);

        assertEquals(version, state().version());
        assertTrue(keys.isEmpty());
    }

    @Test
    void anotherSessionIsNotAffected() {
        final GameSession other = new CreateGameSessionService(sessions).createSession("carol");

        answers.submit(session.id(), "alice", "chest", CORRECT);

        assertTrue(sharedState.snapshot(other.id(), "carol").activeStageIds().isEmpty());
    }

    @Test
    void outsiderCannotActivateAStage() {
        assertThrows(AccessDeniedException.class,
                () -> answers.submit(session.id(), "mallory", "chest", CORRECT));
        assertTrue(state().activeStageIds().isEmpty());
    }

    @Test
    void clientCannotActivateAStageThroughTheSharedStateApi() {
        assertThrows(StateChangeRejectedException.class,
                () -> sharedState.applyChange(session.id(), "alice", "progress.stages.exit", "true"));
        assertTrue(state().activeStageIds().isEmpty());
        assertFalse(state().exitUnlocked());
    }

    @Test
    void onlyTheStageThatDependsOnThePuzzleIsActivated() {
        final GameStateService twoStages = new GameStateService(sessions, participants,
                new InMemoryGameRepository(), new InMemoryMissionRunRepository(), channel, Clock.systemUTC(),
                new StageProgression(List.of(
                        new MissionStage("archive", Set.of("door"), Set.of(), false),
                        new MissionStage("vault", Set.of("chest"), Set.of(), false))));
        twoStages.enterGame(session.joinCode(), "alice");

        final GameState solved = twoStages
                .completePuzzle(session.joinCode(), "alice", "chest", Set.of(ItemType.LAB_KEY))
                .orElseThrow();

        assertEquals(Set.of("vault"), solved.activeStageIds());
        assertFalse(solved.exitUnlocked());
        final GameState next = twoStages
                .completePuzzle(session.joinCode(), "bob", "door", Set.of())
                .orElseThrow();
        assertEquals(Set.of("vault", "archive"), next.activeStageIds());
    }

    @Test
    void completingTheControlPanelSequenceActivatesPowerButWaitsForTheChestRouteToOpenTheExit() {
        final SubmitPuzzleActionService actions =
                new SubmitPuzzleActionService(sessions, sharedState, gameStates, new InMemoryPuzzleCatalog());

        actions.submit(session.id(), "alice", "control-panel", "switch-on");
        actions.submit(session.id(), "bob", "control-panel", "turn-valve");
        assertTrue(state().activeStageIds().isEmpty());
        final List<String> keys = publishedKeys();
        actions.submit(session.id(), "alice", "control-panel", "inspect");
        actions.submit(session.id(), "alice", "control-panel", "inspect");

        assertEquals(Set.of("lab-power"), state().activeStageIds());
        assertFalse(state().exitUnlocked());
        assertEquals(List.of(
                "progress.puzzleActions.control-panel",
                "progress.puzzleActions.control-panel.actionPlayers.2",
                "progress.puzzles.control-panel",
                "progress.stages.lab-power"), keys);
    }

    @Test
    void finalExitRequiresFindingsFromTheArchiveAndPowerRoutes() {
        final InMemoryPuzzleCatalog catalog = new InMemoryPuzzleCatalog();
        assertEquals("archive", catalog.findById("chest").orElseThrow().routeId());
        assertEquals("power", catalog.findById("control-panel").orElseThrow().routeId());

        answers.submit(session.id(), "alice", "chest", CORRECT);
        final SubmitPuzzleActionService actions =
                new SubmitPuzzleActionService(sessions, sharedState, gameStates, catalog);
        actions.submit(session.id(), "alice", "control-panel", "switch-on");
        actions.submit(session.id(), "alice", "control-panel", "turn-valve");
        actions.submit(session.id(), "alice", "control-panel", "inspect");

        assertTrue(state().completedPuzzleIds().contains("chest"));
        assertFalse(state().completedPuzzleIds().contains("control-panel"));
        assertFalse(state().exitUnlocked());

        actions.submit(session.id(), "bob", "control-panel", "inspect");

        assertTrue(state().completedPuzzleIds().containsAll(Set.of("chest", "control-panel")));
        assertEquals(Set.of("lab-power"), state().activeStageIds());
        assertFalse(state().exitUnlocked());

        final BranchRouteService routes = new BranchRouteService(
                sessions, sharedState, gameStates, RouteMap.laboratory());
        routes.explore(session.id(), "alice", "archive", "archive-logbook");
        routes.explore(session.id(), "alice", "chemistry", "chemistry-residue");
        routes.explore(session.id(), "alice", "archive", "archive-drawer");
        routes.explore(session.id(), "alice", "power", "power-fuse-box");
        assertFalse(state().exitUnlocked());

        routes.explore(session.id(), "alice", "power", "power-security-log");

        assertEquals(Set.of("exit", "lab-power"), state().activeStageIds());
        assertTrue(state().exitUnlocked());
    }

    @Test
    void completingBothPuzzlesDoesNotUnlockTheExitWithoutFindingsFromTwoRoutes() {
        answers.submit(session.id(), "alice", "chest", CORRECT);
        final SubmitPuzzleActionService actions =
                new SubmitPuzzleActionService(sessions, sharedState, gameStates, new InMemoryPuzzleCatalog());
        actions.submit(session.id(), "alice", "control-panel", "switch-on");
        actions.submit(session.id(), "alice", "control-panel", "turn-valve");
        actions.submit(session.id(), "alice", "control-panel", "inspect");
        actions.submit(session.id(), "bob", "control-panel", "inspect");

        assertTrue(state().completedPuzzleIds().containsAll(Set.of("chest", "control-panel")));
        assertFalse(state().exitUnlocked());
    }

    @Test
    void wrongActionOrderActivatesNothing() {
        final SubmitPuzzleActionService actions =
                new SubmitPuzzleActionService(sessions, sharedState, gameStates, new InMemoryPuzzleCatalog());

        actions.submit(session.id(), "alice", "control-panel", "inspect");
        actions.submit(session.id(), "alice", "control-panel", "turn-valve");

        assertTrue(state().activeStageIds().isEmpty());
    }

    @Test
    void aStageThatNeedsTwoPuzzlesWaitsForBoth() {
        final GameStateService combined = new GameStateService(sessions, participants,
                new InMemoryGameRepository(), new InMemoryMissionRunRepository(), channel, Clock.systemUTC(),
                new StageProgression(List.of(
                        new MissionStage("final", Set.of("chest", "door"), Set.of(), true))));
        combined.enterGame(session.joinCode(), "alice");
        final List<SharedStateUpdate> updates = new ArrayList<>();
        channel.subscribe(session.id(), updates::add);

        final GameState first = combined
                .completePuzzle(session.joinCode(), "alice", "chest", Set.of()).orElseThrow();
        assertTrue(first.activeStageIds().isEmpty());
        assertFalse(first.exitUnlocked());

        final GameState second = combined
                .completePuzzle(session.joinCode(), "bob", "door", Set.of()).orElseThrow();
        assertEquals(Set.of("final"), second.activeStageIds());
        assertTrue(second.exitUnlocked());
        assertEquals(List.of(1L, 2L, 3L, 4L), updates.stream().map(SharedStateUpdate::version).toList());
    }
}
