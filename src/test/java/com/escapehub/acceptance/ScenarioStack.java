package com.escapehub.acceptance;

import com.escapehub.evidence.application.JournalService;
import com.escapehub.evidence.infrastructure.InMemoryEvidenceRepository;
import com.escapehub.gameplay.application.BranchRouteService;
import com.escapehub.gameplay.application.CreateGameSessionService;
import com.escapehub.gameplay.application.GameStateService;
import com.escapehub.gameplay.application.JoinGameSessionService;
import com.escapehub.gameplay.application.MissionCompletionService;
import com.escapehub.gameplay.application.RoomItemCatalog;
import com.escapehub.gameplay.application.SharedStateService;
import com.escapehub.gameplay.application.SubmitPuzzleActionService;
import com.escapehub.gameplay.application.SubmitPuzzleAnswerService;
import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.GameState;
import com.escapehub.gameplay.domain.RouteMap;
import com.escapehub.gameplay.infrastructure.InMemoryGameRepository;
import com.escapehub.gameplay.infrastructure.InMemoryGameSessionRepository;
import com.escapehub.gameplay.infrastructure.InMemoryMissionRunRepository;
import com.escapehub.gameplay.infrastructure.InMemorySessionParticipantsRepository;
import com.escapehub.gameplay.infrastructure.InMemorySessionUpdateChannel;
import com.escapehub.puzzle.application.PuzzleFactProvider;
import com.escapehub.puzzle.application.PuzzleFactSnapshotService;
import com.escapehub.puzzle.application.SnapshotTestRepositoryFactory;
import com.escapehub.puzzle.infrastructure.InMemoryPuzzleCatalog;
import com.escapehub.puzzle.infrastructure.PuzzleCatalogProperties;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/**
 * US-045: the whole backend of one game (sessions, gameplay, routes, mission completion, puzzles with an external
 * source, journal) wired in memory, so the critical scenarios run without a server, a database or a live API.
 *
 * <p>The external source is a replaceable stub: a scenario decides what it answers, how long it takes and whether
 * it fails. Nothing here talks to a real network.</p>
 */
final class ScenarioStack {

    static final String EXTERNAL_PUZZLE = "external-record";
    static final String CHEST_CODE = "483920";

    final InMemoryGameSessionRepository sessions = new InMemoryGameSessionRepository();
    final InMemorySessionParticipantsRepository participants = new InMemorySessionParticipantsRepository();
    final InMemoryMissionRunRepository missionRuns = new InMemoryMissionRunRepository();
    final InMemorySessionUpdateChannel channel = new InMemorySessionUpdateChannel();
    final InMemoryEvidenceRepository evidence = new InMemoryEvidenceRepository();
    final AtomicReference<PuzzleFactProvider> externalSource =
            new AtomicReference<>(puzzleId -> Optional.empty());
    final GameStateService gameStates;
    final SharedStateService sharedState;
    final BranchRouteService routes;
    final MissionCompletionService missions;
    final SubmitPuzzleAnswerService answers;
    final SubmitPuzzleActionService actions;
    final JournalService journal;
    final CreateGameSessionService createSession = new CreateGameSessionService(sessions);
    final JoinGameSessionService joinSession = new JoinGameSessionService(sessions, participants);

    ScenarioStack() {
        gameStates = new GameStateService(
                sessions, participants, new InMemoryGameRepository(), missionRuns, channel, Clock.systemUTC());
        sharedState = new SharedStateService(
                sessions, participants, gameStates, List.of(), new RoomItemCatalog(List.of("lab-notebook")));
        routes = new BranchRouteService(sessions, sharedState, gameStates, RouteMap.laboratory());
        missions = new MissionCompletionService(sessions, sharedState, gameStates, missionRuns);
        final InMemoryPuzzleCatalog catalog = new InMemoryPuzzleCatalog(new PuzzleCatalogProperties(List.of(
                new PuzzleCatalogProperties.DynamicPuzzle(EXTERNAL_PUZZLE, "External record", "Find the number"))));
        answers = new SubmitPuzzleAnswerService(sessions, sharedState, gameStates, catalog,
                new PuzzleFactSnapshotService(
                        puzzleId -> externalSource.get().findByPuzzleId(puzzleId),
                        SnapshotTestRepositoryFactory.create(),
                        Clock.systemUTC()));
        actions = new SubmitPuzzleActionService(sessions, sharedState, gameStates, catalog);
        journal = new JournalService(sessions, participants, evidence, missionRuns);
    }

    /** A session of two players, {@code alice} (creator) and {@code bob}. The game itself is not started. */
    GameSession newTeam() {
        final GameSession session = createSession.createSession("alice");
        joinSession.joinSession(session.joinCode(), "bob");
        return session;
    }

    /** A team whose game has been entered, so that its mission run exists. */
    GameSession newStartedTeam() {
        final GameSession session = newTeam();
        sharedState.snapshot(session.id(), "alice");
        return session;
    }

    void solveControlPanel(final GameSession session) {
        actions.submit(session.id(), "alice", "control-panel", "switch-on");
        actions.submit(session.id(), "bob", "control-panel", "turn-valve");
        actions.submit(session.id(), "alice", "control-panel", "inspect");
    }

    GameState state(final GameSession session) {
        return sharedState.snapshot(session.id(), "alice");
    }

    /** Collects the key of every update published to the session from now on. */
    List<String> recordKeys(final GameSession session) {
        final List<String> keys = Collections.synchronizedList(new ArrayList<>());
        channel.subscribe(session.id(), update -> keys.add(update.key()));
        return keys;
    }
}
