package com.escapehub.gameplay.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.GameState;
import com.escapehub.gameplay.domain.GameStatus;
import com.escapehub.gameplay.domain.ItemInteractionRule;
import com.escapehub.gameplay.domain.ItemType;
import com.escapehub.gameplay.domain.RouteMap;
import com.escapehub.gameplay.infrastructure.InMemoryGameRepository;
import com.escapehub.gameplay.infrastructure.InMemoryGameSessionRepository;
import com.escapehub.gameplay.infrastructure.InMemoryMissionRunRepository;
import com.escapehub.gameplay.infrastructure.InMemorySessionParticipantsRepository;
import com.escapehub.gameplay.infrastructure.InMemorySessionUpdateChannel;
import com.escapehub.puzzle.infrastructure.InMemoryPuzzleCatalog;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/** US-038: once the mission is completed, nothing in the gameplay state can change any more. */
class MissionCompletedGuardTest {

    private InMemoryGameSessionRepository sessions;
    private InMemoryMissionRunRepository missionRuns;
    private InMemorySessionUpdateChannel channel;
    private GameStateService gameStates;
    private SharedStateService sharedState;
    private SubmitPuzzleActionService puzzleActions;
    private BranchRouteService routes;
    private MissionCompletionService missions;
    private GameSession session;
    private final List<String> published = new ArrayList<>();

    @BeforeEach
    void setUp() {
        sessions = new InMemoryGameSessionRepository();
        final InMemorySessionParticipantsRepository participants = new InMemorySessionParticipantsRepository();
        missionRuns = new InMemoryMissionRunRepository();
        channel = new InMemorySessionUpdateChannel();
        gameStates = new GameStateService(
                sessions, participants, new InMemoryGameRepository(), missionRuns, channel, Clock.systemUTC());
        sharedState = new SharedStateService(
                sessions, participants, gameStates, List.of(), new RoomItemCatalog(List.of("lab-notebook")));
        puzzleActions = new SubmitPuzzleActionService(
                sessions, sharedState, gameStates, new InMemoryPuzzleCatalog());
        routes = new BranchRouteService(sessions, sharedState, gameStates, RouteMap.laboratory());
        missions = new MissionCompletionService(sessions, sharedState, gameStates, missionRuns);
        session = new CreateGameSessionService(sessions).createSession("alice");
        new JoinGameSessionService(sessions, participants).joinSession(session.joinCode(), "bob");
        completeTheMission();
        channel.subscribe(session.id(), update -> published.add(update.key()));
    }

    private void completeTheMission() {
        sharedState.snapshot(session.id(), "alice");
        gameStates.completePuzzle(session.joinCode(), "alice", "chest", Set.of(ItemType.LAB_KEY));
        puzzleActions.submit(session.id(), "alice", "control-panel", "switch-on");
        puzzleActions.submit(session.id(), "alice", "control-panel", "turn-valve");
        assertEquals(PuzzleActionSubmissionResult.Status.WAITING_FOR_PLAYERS,
                puzzleActions.submit(session.id(), "alice", "control-panel", "inspect").status());
        assertEquals(PuzzleActionSubmissionResult.Status.COMPLETED,
                puzzleActions.submit(session.id(), "bob", "control-panel", "inspect").status());
        for (final String discovery : List.of(
                "archive-logbook", "chemistry-residue", "power-fuse-box",
                "archive-drawer", "chemistry-formula", "power-security-log")) {
            routes.explore(session.id(), "alice", discovery.substring(0, discovery.indexOf('-')), discovery);
        }
        assertEquals(MissionCompletionResult.Status.COMPLETED,
                missions.complete(session.id(), "alice").outcome());
    }

    private GameState state() {
        return sharedState.snapshot(session.id(), "bob");
    }

    private void assertRefusedAndNothingChanged(final Executable change) {
        final GameState before = state();
        published.clear();

        assertThrows(MissionCompletedException.class, change);

        assertEquals(before, state());
        assertTrue(published.isEmpty());
    }

    @Test
    void changingTheRoomIsRefused() {
        assertRefusedAndNothingChanged(() -> gameStates.changeRoom(session.joinCode(), "alice", "storage-room"));
    }

    @Test
    void changingAnAttributeIsRefused() {
        assertRefusedAndNothingChanged(
                () -> gameStates.updateAttribute(session.joinCode(), "alice", "note", "x"));
        assertRefusedAndNothingChanged(
                () -> sharedState.applyChange(session.id(), "bob", "note", "x"));
    }

    @Test
    void pickingUpAnItemIsRefused() {
        assertRefusedAndNothingChanged(() -> sharedState.interact(session.id(), "alice", "lab-notebook", "pickup"));
    }

    @Test
    void completingAnotherPuzzleIsRefused() {
        assertRefusedAndNothingChanged(
                () -> gameStates.completePuzzle(session.joinCode(), "alice", "control-panel", Set.of()));
    }

    @Test
    void puzzleActionsAreRefused() {
        assertRefusedAndNothingChanged(() -> gameStates.performPuzzleAction(
                session.joinCode(), "alice", "control-panel", List.of("a", "b"), 1, "a", Set.of()));
    }

    @Test
    void usingAnItemIsRefused() {
        final ItemInteractionRule rule = new ItemInteractionRule(
                "open-door", "Open the door", ItemType.LAB_KEY, null, false);

        assertRefusedAndNothingChanged(
                () -> gameStates.useItemInInteraction(session.joinCode(), "alice", rule, ItemType.LAB_KEY));
    }

    @Test
    void discoveriesAreRefused() {
        assertRefusedAndNothingChanged(
                () -> routes.explore(session.id(), "alice", "archive", "archive-logbook"));
    }

    @Test
    void readingTheCompletedMissionStillWorks() {
        assertEquals(GameStatus.COMPLETED, state().status());
        assertEquals(GameStatus.COMPLETED, gameStates.getState(session.joinCode(), "bob").orElseThrow().status());
        assertEquals(GameStatus.COMPLETED, missions.view(session.id(), "alice").status());
        assertEquals(MissionCompletionResult.Status.ALREADY_COMPLETED,
                missions.complete(session.id(), "bob").outcome());
    }

    @Test
    void aNewRunCanBePlayedAfterTheCompletionOfTheOldOne() {
        final var next = new MissionRunService(sessions, sharedState, missionRuns, Clock.systemUTC())
                .startNewRun(session.id(), "alice");

        assertEquals(next.id(), state().missionRunId());
        assertEquals(GameStatus.IN_PROGRESS, state().status());
        gameStates.changeRoom(session.joinCode(), "alice", "storage-room");
        assertEquals("storage-room", state().currentRoomId());
    }
}
