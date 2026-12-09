package com.escapehub.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.escapehub.gameplay.application.MissionCompletionResult;
import com.escapehub.gameplay.application.PuzzleSubmissionResult;
import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.GameState;
import com.escapehub.integration.reliability.ResilientPuzzleFactProvider;
import com.escapehub.puzzle.application.PuzzleFact;
import com.escapehub.puzzle.application.PuzzleFactUnavailableException;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Scenario 3: the external source fails, is slow or answers something unexpected. No live API is used: the source
 * is a stub. The mission must stay exactly as it was and must still be completable.
 */
class ExternalFailureMissionScenarioTest {

    private ScenarioStack stack;
    private GameSession session;
    private final ExecutorService pool = Executors.newCachedThreadPool();

    @BeforeEach
    void setUp() {
        stack = new ScenarioStack();
        session = stack.newStartedTeam();
    }

    @AfterEach
    void tearDown() {
        pool.shutdownNow();
    }

    private void assertAnswerIsNeitherAcceptedNorRejected() {
        final GameState before = stack.state(session);
        final List<String> published = stack.recordKeys(session);

        assertThrows(PuzzleFactUnavailableException.class,
                () -> stack.answers.submit(session.id(), "alice", ScenarioStack.EXTERNAL_PUZZLE, "26"));

        assertEquals(before, stack.state(session));
        assertTrue(published.isEmpty());
    }

    private void playEverythingExceptTheCompletion() {
        stack.answers.submit(session.id(), "alice", "chest", ScenarioStack.CHEST_CODE);
        for (final String id : List.of("archive-logbook", "chemistry-residue", "power-fuse-box",
                "archive-drawer", "chemistry-formula", "power-security-log")) {
            stack.routes.explore(session.id(), "bob", id.substring(0, id.indexOf('-')), id);
        }
        stack.solveControlPanel(session);
    }

    private void completeTheMissionNormally() {
        playEverythingExceptTheCompletion();
        assertEquals(MissionCompletionResult.Status.COMPLETED,
                stack.missions.complete(session.id(), "alice").outcome());
    }

    @Test
    void aFailingSourceChangesNothingAndTheMissionCanStillBeCompleted() {
        stack.externalSource.set(puzzleId -> {
            throw new PuzzleFactUnavailableException();
        });

        assertAnswerIsNeitherAcceptedNorRejected();
        completeTheMissionNormally();

        assertFalse(stack.state(session).completedPuzzleIds().contains(ScenarioStack.EXTERNAL_PUZZLE));
    }

    @Test
    void anUnexpectedResponseOrCrashIsContainedAndChangesNothing() {
        stack.externalSource.set(new ResilientPuzzleFactProvider(puzzleId -> {
            throw new IllegalStateException("unexpected response shape");
        }));

        assertAnswerIsNeitherAcceptedNorRejected();
        completeTheMissionNormally();
    }

    @Test
    void aSlowSourceDoesNotBlockTheOtherPlayersAndItsAnswerIsStillValidatedAfterwards() throws Exception {
        final CountDownLatch lookupStarted = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        stack.externalSource.set(puzzleId -> {
            lookupStarted.countDown();
            try {
                release.await(10, TimeUnit.SECONDS);
            } catch (final InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return Optional.of(new PuzzleFact("Iron (Fe)", "26"));
        });

        final Future<PuzzleSubmissionResult> slow = pool.submit(
                () -> stack.answers.submit(session.id(), "alice", ScenarioStack.EXTERNAL_PUZZLE, "26"));
        assertTrue(lookupStarted.await(5, TimeUnit.SECONDS), "the slow lookup is in progress");

        final Future<?> meanwhile = pool.submit(this::playEverythingExceptTheCompletion);
        meanwhile.get(5, TimeUnit.SECONDS);
        assertFalse(slow.isDone(), "the slow lookup is still waiting");

        release.countDown();
        assertEquals(PuzzleSubmissionResult.Status.ACCEPTED, slow.get(5, TimeUnit.SECONDS).status());
        assertTrue(stack.state(session).completedPuzzleIds().contains(ScenarioStack.EXTERNAL_PUZZLE));
        assertEquals(MissionCompletionResult.Status.COMPLETED,
                stack.missions.complete(session.id(), "alice").outcome());
    }

    @Test
    void aWrongAnswerIsStillRejectedOnceTheSourceIsBack() {
        stack.externalSource.set(puzzleId -> {
            throw new PuzzleFactUnavailableException();
        });
        assertAnswerIsNeitherAcceptedNorRejected();
        stack.externalSource.set(puzzleId -> Optional.of(new PuzzleFact("Iron (Fe)", "26")));

        assertEquals(PuzzleSubmissionResult.Status.REJECTED,
                stack.answers.submit(session.id(), "alice", ScenarioStack.EXTERNAL_PUZZLE, "99").status());
        assertEquals(PuzzleSubmissionResult.Status.ACCEPTED,
                stack.answers.submit(session.id(), "bob", ScenarioStack.EXTERNAL_PUZZLE, "26").status());
    }
}
