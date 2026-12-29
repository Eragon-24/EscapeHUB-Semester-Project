package com.escapehub.gameplay.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.escapehub.gameplay.application.PuzzleActionSubmissionResult.Status;
import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.GameState;
import com.escapehub.gameplay.domain.ItemType;
import com.escapehub.gameplay.domain.SharedStateUpdate;
import com.escapehub.gameplay.infrastructure.InMemoryGameRepository;
import com.escapehub.gameplay.infrastructure.InMemoryGameSessionRepository;
import com.escapehub.gameplay.infrastructure.InMemoryMissionRunRepository;
import com.escapehub.gameplay.infrastructure.InMemorySessionParticipantsRepository;
import com.escapehub.gameplay.infrastructure.InMemorySessionUpdateChannel;
import com.escapehub.puzzle.application.PuzzleFactSnapshotService;
import com.escapehub.puzzle.application.SnapshotTestRepositoryFactory;
import com.escapehub.puzzle.infrastructure.InMemoryPuzzleCatalog;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SubmitPuzzleActionServiceTest {

    private static final String PUZZLE_ID = "control-panel";
    private static final List<String> ACTIONS = List.of("switch-on", "turn-valve", "inspect");

    private InMemoryGameSessionRepository sessions;
    private InMemorySessionParticipantsRepository participants;
    private InMemoryGameRepository games;
    private InMemorySessionUpdateChannel channel;
    private SharedStateService sharedState;
    private SubmitPuzzleActionService service;
    private SubmitPuzzleAnswerService answerService;
    private GameSession session;

    @BeforeEach
    void setUp() {
        sessions = new InMemoryGameSessionRepository();
        participants = new InMemorySessionParticipantsRepository();
        games = new InMemoryGameRepository();
        channel = new InMemorySessionUpdateChannel();
        final GameStateService gameStates = new GameStateService(
                sessions,
                participants,
                games,
                new InMemoryMissionRunRepository(),
                channel,
                Clock.fixed(Instant.parse("2026-11-29T10:00:00Z"), ZoneOffset.UTC));
        sharedState = new SharedStateService(
                sessions, participants, gameStates, List.of(), new RoomItemCatalog(List.of("lab-notebook")));
        final InMemoryPuzzleCatalog catalog = new InMemoryPuzzleCatalog();
        service = new SubmitPuzzleActionService(sessions, sharedState, gameStates, catalog);
        answerService = new SubmitPuzzleAnswerService(
                sessions, sharedState, gameStates, catalog,
                new PuzzleFactSnapshotService(
                        puzzleId -> java.util.Optional.empty(), SnapshotTestRepositoryFactory.create(), Clock.fixed(
                        Instant.parse("2026-11-29T10:00:00Z"), ZoneOffset.UTC)));
        session = new CreateGameSessionService(sessions).createSession("alice");
    }

    @Test
    void twoDifferentPlayersAreRequiredToCompleteThePuzzle() {
        final List<SharedStateUpdate> updates = new ArrayList<>();
        channel.subscribe(session.id(), updates::add);

        assertEquals(Status.ACCEPTED, service.submit(session.id(), "alice", PUZZLE_ID, ACTIONS.get(0)).status());
        assertEquals(Status.ACCEPTED, service.submit(session.id(), "alice", PUZZLE_ID, ACTIONS.get(1)).status());

        final PuzzleActionSubmissionResult firstFinalAction =
                service.submit(session.id(), "alice", PUZZLE_ID, ACTIONS.get(2));

        assertEquals(Status.WAITING_FOR_PLAYERS, firstFinalAction.status());
        assertFalse(sharedState.snapshot(session.id(), "alice").completedPuzzleIds().contains(PUZZLE_ID));

        final int updatesBeforeRetry = updates.size();
        final PuzzleActionSubmissionResult repeatedAction =
                service.submit(session.id(), "alice", PUZZLE_ID, ACTIONS.get(2));

        assertEquals(Status.WAITING_FOR_PLAYERS, repeatedAction.status());
        assertFalse(sharedState.snapshot(session.id(), "alice").completedPuzzleIds().contains(PUZZLE_ID));
        assertEquals(updatesBeforeRetry, updates.size());

        new JoinGameSessionService(sessions, participants).joinSession(session.joinCode(), "bob");
        final int updatesBeforeSecondContributor = updates.size();

        final PuzzleActionSubmissionResult secondPlayerAction =
                service.submit(session.id(), "bob", PUZZLE_ID, ACTIONS.get(2));

        assertEquals(Status.COMPLETED, secondPlayerAction.status());
        assertEquals(ACTIONS.size(), secondPlayerAction.completedActions());
        assertTrue(sharedState.snapshot(session.id(), "alice").completedPuzzleIds().contains(PUZZLE_ID));
        assertEquals(
                "progress.puzzleActions." + PUZZLE_ID + ".contributors",
                updates.get(updatesBeforeSecondContributor).key());
        assertEquals("alice,bob", updates.get(updatesBeforeSecondContributor).value());
    }

    @Test
    void wrongOrderIsRejectedWithoutChangingProgressOrCompletingThePuzzle() {
        final List<SharedStateUpdate> updates = new ArrayList<>();
        channel.subscribe(session.id(), updates::add);
        final GameState before = sharedState.snapshot(session.id(), "alice");

        final PuzzleActionSubmissionResult result =
                service.submit(session.id(), "alice", PUZZLE_ID, "inspect");

        final GameState after = sharedState.snapshot(session.id(), "alice");
        assertEquals(Status.REJECTED, result.status());
        assertEquals(0, result.completedActions());
        assertEquals(before.version(), after.version());
        assertTrue(updates.isEmpty());
        assertFalse(after.completedPuzzleIds().contains(PUZZLE_ID));
    }

    @Test
    void aCorrectButIncompleteSequenceDoesNotCompleteThePuzzle() {
        final List<SharedStateUpdate> updates = new ArrayList<>();
        channel.subscribe(session.id(), updates::add);

        service.submit(session.id(), "alice", PUZZLE_ID, ACTIONS.get(0));
        final PuzzleActionSubmissionResult result =
                service.submit(session.id(), "alice", PUZZLE_ID, ACTIONS.get(1));

        assertEquals(Status.ACCEPTED, result.status());
        assertEquals(2, result.completedActions());
        assertFalse(sharedState.snapshot(session.id(), "alice").completedPuzzleIds().contains(PUZZLE_ID));
        assertEquals(
                List.of(
                        "progress.puzzleActions." + PUZZLE_ID,
                        "progress.puzzleActions." + PUZZLE_ID + ".actionPlayers.0",
                        "progress.puzzleActions." + PUZZLE_ID + ".contributors",
                        "progress.puzzleActions." + PUZZLE_ID,
                        "progress.puzzleActions." + PUZZLE_ID + ".actionPlayers.1"),
                updates.stream().map(SharedStateUpdate::key).toList());
    }

    @Test
    void answerSubmissionCannotBypassAnActionSequence() {
        assertEquals(
                PuzzleSubmissionResult.Status.REJECTED,
                answerService.submit(session.id(), "alice", PUZZLE_ID, "").status());
        assertFalse(sharedState.snapshot(session.id(), "alice").completedPuzzleIds().contains(PUZZLE_ID));
    }

    @Test
    void threeDifferentPlayersCompleteTheTriadAndReceiveBothDoorKeys() {
        new JoinGameSessionService(sessions, participants).joinSession(session.joinCode(), "bob");
        new JoinGameSessionService(sessions, participants).joinSession(session.joinCode(), "charlie");

        assertEquals(Status.ACCEPTED, service.submit(session.id(), "alice", "triad-keys", "west-station").status());
        assertEquals(Status.REJECTED,
                service.submit(session.id(), "alice", "triad-keys", "center-station").status());
        assertEquals(Status.REJECTED,
                service.submit(session.id(), "bob", "triad-keys", "east-station").status());
        assertEquals(Status.ACCEPTED,
                service.submit(session.id(), "bob", "triad-keys", "center-station").status());
        assertEquals(Status.REJECTED,
                service.submit(session.id(), "bob", "triad-keys", "east-station").status());
        final GameState incompleteState = sharedState.snapshot(session.id(), "alice");
        assertFalse(incompleteState.collectedItems().contains(ItemType.STORAGE_KEY));
        assertFalse(incompleteState.collectedItems().contains(ItemType.OFFICE_KEY));
        assertEquals(Status.COMPLETED,
                service.submit(session.id(), "charlie", "triad-keys", "east-station").status());
        assertEquals(Status.ALREADY_SOLVED,
                service.submit(session.id(), "alice", "triad-keys", "east-station").status());

        final GameState state = sharedState.snapshot(session.id(), "alice");
        assertTrue(state.completedPuzzleIds().contains("triad-keys"));
        assertTrue(state.collectedItems().contains(ItemType.STORAGE_KEY));
        assertTrue(state.collectedItems().contains(ItemType.OFFICE_KEY));
        assertEquals("alice",
                state.attributes().get("progress.puzzleActions.triad-keys.actionPlayers.0"));
        assertEquals("bob",
                state.attributes().get("progress.puzzleActions.triad-keys.actionPlayers.1"));
        assertEquals("charlie",
                state.attributes().get("progress.puzzleActions.triad-keys.actionPlayers.2"));
    }
}
