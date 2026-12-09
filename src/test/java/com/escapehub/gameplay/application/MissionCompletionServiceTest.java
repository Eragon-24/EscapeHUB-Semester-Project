package com.escapehub.gameplay.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.GameStatus;
import com.escapehub.gameplay.domain.ItemType;
import com.escapehub.gameplay.domain.MissionRun;
import com.escapehub.gameplay.domain.RouteMap;
import com.escapehub.gameplay.infrastructure.InMemoryGameRepository;
import com.escapehub.gameplay.infrastructure.InMemoryGameSessionRepository;
import com.escapehub.gameplay.infrastructure.InMemoryMissionRunRepository;
import com.escapehub.gameplay.infrastructure.InMemorySessionParticipantsRepository;
import com.escapehub.gameplay.infrastructure.InMemorySessionUpdateChannel;
import com.escapehub.puzzle.infrastructure.InMemoryPuzzleCatalog;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

/** US-038: recording the completion of a mission, valid and invalid. */
class MissionCompletionServiceTest {

    private static final Instant START = Instant.parse("2026-12-06T10:00:00Z");

    /** A clock the test can move. */
    private static final class TestClock extends Clock {
        private Instant now = START;

        void advance(final Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(final ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private TestClock clock;
    private InMemoryGameSessionRepository sessions;
    private InMemoryGameRepository games;
    private InMemoryMissionRunRepository missionRuns;
    private InMemorySessionUpdateChannel channel;
    private GameStateService gameStates;
    private SharedStateService sharedState;
    private SubmitPuzzleActionService puzzleActions;
    private BranchRouteService routes;
    private MissionCompletionService missions;
    private GameSession session;

    @BeforeEach
    void setUp() {
        clock = new TestClock();
        sessions = new InMemoryGameSessionRepository();
        final InMemorySessionParticipantsRepository participants = new InMemorySessionParticipantsRepository();
        games = new InMemoryGameRepository();
        missionRuns = new InMemoryMissionRunRepository();
        channel = new InMemorySessionUpdateChannel();
        gameStates = new GameStateService(sessions, participants, games, missionRuns, channel, clock);
        sharedState = new SharedStateService(
                sessions, participants, gameStates, List.of(), new RoomItemCatalog(List.of("lab-notebook")));
        puzzleActions = new SubmitPuzzleActionService(
                sessions, sharedState, gameStates, new InMemoryPuzzleCatalog());
        routes = new BranchRouteService(sessions, sharedState, gameStates, RouteMap.laboratory());
        missions = new MissionCompletionService(sessions, sharedState, gameStates, missionRuns);
        session = new CreateGameSessionService(sessions).createSession("alice");
        new JoinGameSessionService(sessions, participants).joinSession(session.joinCode(), "bob");
    }

    private void unlockTheExit() {
        sharedState.snapshot(session.id(), "alice");
        gameStates.completePuzzle(session.joinCode(), "alice", "chest", Set.of(ItemType.LAB_KEY));
        puzzleActions.submit(session.id(), "alice", "control-panel", "switch-on");
        puzzleActions.submit(session.id(), "alice", "control-panel", "turn-valve");
        assertEquals(PuzzleActionSubmissionResult.Status.WAITING_FOR_PLAYERS,
                puzzleActions.submit(session.id(), "alice", "control-panel", "inspect").status());
        assertEquals(PuzzleActionSubmissionResult.Status.COMPLETED,
                puzzleActions.submit(session.id(), "bob", "control-panel", "inspect").status());
        for (final String discovery : List.of(
                "archive-logbook", "chemistry-residue", "archive-drawer",
                "power-fuse-box", "power-security-log")) {
            routes.explore(session.id(), "alice", discovery.substring(0, discovery.indexOf('-')), discovery);
        }
    }

    private void completeTheFinalObjective() {
        for (final String discovery : List.of(
                "archive-logbook", "chemistry-residue", "power-fuse-box",
                "archive-drawer", "chemistry-formula", "power-security-log")) {
            routes.explore(session.id(), "alice", discovery.substring(0, discovery.indexOf('-')), discovery);
        }
    }

    private void meetEveryCondition() {
        unlockTheExit();
        completeTheFinalObjective();
    }

    private List<String> publishedStatusValues() {
        final List<String> values = new ArrayList<>();
        channel.subscribe(session.id(), update -> {
            if ("game.status".equals(update.key())) {
                values.add(update.value());
            }
        });
        return values;
    }

    @Test
    void aNewMissionIsInProgressAndStillNeedsEveryCondition() {
        final var view = missions.view(session.id(), "alice");

        assertEquals(GameStatus.IN_PROGRESS, view.status());
        assertEquals(START, view.startedAt());
        assertNull(view.completedAt());
        assertNull(view.durationSeconds());
        assertEquals(List.of("EXIT_UNLOCKED", "FINAL_OBJECTIVE"), view.missingRequirements());
    }

    @Test
    void completingWhenTheConditionsAreMetRecordsTheTimesAndTheTotalDuration() {
        meetEveryCondition();
        clock.advance(Duration.ofMinutes(47).plusSeconds(12));

        final var completion = missions.complete(session.id(), "bob");

        assertEquals(MissionCompletionResult.Status.COMPLETED, completion.outcome());
        final var mission = completion.mission();
        assertEquals(GameStatus.COMPLETED, mission.status());
        assertEquals(START, mission.startedAt());
        assertEquals(START.plusSeconds(47 * 60 + 12), mission.completedAt());
        assertEquals(47 * 60 + 12, mission.durationSeconds());
        assertTrue(mission.missingRequirements().isEmpty());
        assertEquals(mission, missions.view(session.id(), "alice"));
    }

    @Test
    void theCompletionIsPublishedToTheTeamExactlyOnce() {
        meetEveryCondition();
        final List<String> published = publishedStatusValues();

        missions.complete(session.id(), "alice");
        missions.complete(session.id(), "bob");

        assertEquals(List.of("COMPLETED"), published);
    }

    @Test
    void withoutTheFinalObjectiveTheMissionIsNotCompleted() {
        unlockTheExit();
        final List<String> published = publishedStatusValues();

        final var completion = missions.complete(session.id(), "alice");

        assertEquals(MissionCompletionResult.Status.REQUIREMENTS_NOT_MET, completion.outcome());
        assertEquals(GameStatus.IN_PROGRESS, completion.mission().status());
        assertEquals(List.of("FINAL_OBJECTIVE"), completion.mission().missingRequirements());
        assertNull(completion.mission().completedAt());
        assertTrue(published.isEmpty());
    }

    @Test
    void withoutTheExitTheMissionIsNotCompleted() {
        sharedState.snapshot(session.id(), "alice");
        gameStates.completePuzzle(session.joinCode(), "alice", "chest", Set.of());
        completeTheFinalObjective();

        final var completion = missions.complete(session.id(), "alice");

        assertEquals(MissionCompletionResult.Status.REQUIREMENTS_NOT_MET, completion.outcome());
        assertEquals(List.of("EXIT_UNLOCKED"), completion.mission().missingRequirements());
        assertEquals(GameStatus.IN_PROGRESS, missions.view(session.id(), "alice").status());
    }

    @Test
    void aMissionThatNothingWasDoneInIsNotCompleted() {
        final var completion = missions.complete(session.id(), "alice");

        assertEquals(MissionCompletionResult.Status.REQUIREMENTS_NOT_MET, completion.outcome());
        assertEquals(List.of("EXIT_UNLOCKED", "FINAL_OBJECTIVE"), completion.mission().missingRequirements());
    }

    @Test
    void theSameMissionCannotBeCompletedTwiceAndKeepsItsFirstTime() {
        meetEveryCondition();
        clock.advance(Duration.ofMinutes(10));
        final var first = missions.complete(session.id(), "alice");
        final long version = sharedState.snapshot(session.id(), "alice").version();
        clock.advance(Duration.ofMinutes(30));

        final var second = missions.complete(session.id(), "bob");

        assertEquals(MissionCompletionResult.Status.ALREADY_COMPLETED, second.outcome());
        assertEquals(first.mission(), second.mission());
        assertEquals(600, second.mission().durationSeconds());
        assertEquals(version, sharedState.snapshot(session.id(), "alice").version());
    }

    @Test
    void ofSeveralSimultaneousCompletionsExactlyOneIsRecorded() throws Exception {
        meetEveryCondition();
        final ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            final List<Callable<MissionCompletionResult.Status>> calls = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                final String user = i % 2 == 0 ? "alice" : "bob";
                calls.add(() -> missions.complete(session.id(), user).outcome());
            }
            int completed = 0;
            for (final Future<MissionCompletionResult.Status> result : pool.invokeAll(calls)) {
                if (result.get() == MissionCompletionResult.Status.COMPLETED) {
                    completed++;
                }
            }
            assertEquals(1, completed);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void onlyAParticipantCanSeeOrCompleteTheMission() {
        meetEveryCondition();

        assertThrows(AccessDeniedException.class, () -> missions.view(session.id(), "mallory"));
        assertThrows(AccessDeniedException.class, () -> missions.complete(session.id(), "mallory"));
        assertEquals(GameStatus.IN_PROGRESS, missions.view(session.id(), "alice").status());
    }

    @Test
    void anUnknownSessionIsNotFound() {
        assertThrows(NoSuchElementException.class, () -> missions.view(java.util.UUID.randomUUID(), "alice"));
        assertThrows(NoSuchElementException.class, () -> missions.complete(java.util.UUID.randomUUID(), "alice"));
    }

    @Test
    void aClientCannotForgeTheMissionStatus() {
        sharedState.snapshot(session.id(), "alice");

        assertThrows(StateChangeRejectedException.class,
                () -> sharedState.applyChange(session.id(), "alice", "game.status", "COMPLETED"));

        assertEquals(GameStatus.IN_PROGRESS, missions.view(session.id(), "alice").status());
    }

    @Test
    void aNewRunStartsInProgressAndTheCompletedRunKeepsItsCompletion() {
        meetEveryCondition();
        clock.advance(Duration.ofMinutes(5));
        final var firstRun = missions.complete(session.id(), "alice").mission();
        clock.advance(Duration.ofMinutes(1));

        final MissionRun next = new MissionRunService(sessions, sharedState, missionRuns, clock)
                .startNewRun(session.id(), "alice");
        final var nextMission = missions.view(session.id(), "alice");

        assertEquals(next.id(), nextMission.missionRunId());
        assertEquals(GameStatus.IN_PROGRESS, nextMission.status());
        assertEquals(clock.instant(), nextMission.startedAt());
        assertNull(nextMission.completedAt());
        final var oldGame = games.findByMissionRunId(firstRun.missionRunId()).orElseThrow().snapshot();
        assertEquals(GameStatus.COMPLETED, oldGame.status());
        assertEquals(firstRun.completedAt(), oldGame.completedAt());
    }
}
