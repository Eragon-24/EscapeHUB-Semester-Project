package com.escapehub.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.escapehub.evidence.application.AddEvidenceCommand;
import com.escapehub.evidence.application.DuplicateEvidenceException;
import com.escapehub.evidence.domain.EvidenceEntry;
import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.ItemType;
import com.escapehub.gameplay.domain.MissionRun;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * Scenario 5: two players of the same team update the shared evidence journal at the same time.
 *
 * <p>The calls really run in parallel: every thread waits at a barrier and they are released together, and each
 * check is repeated {@value #ROUNDS} times on fresh teams so that a race cannot hide behind lucky timing.</p>
 *
 * <p><b>Conflict policy.</b> A clue is unique inside a mission run. Two different clues are both kept. If both
 * players add the same clue, the first one stored wins; the other is refused with
 * {@link DuplicateEvidenceException} and changes nothing, so no duplicate and no conflicting entry exists.</p>
 */
class ConcurrentJournalScenarioTest {

    private static final int ROUNDS = 40;

    private static AddEvidenceCommand clue(final String evidenceId) {
        return new AddEvidenceCommand(evidenceId, null, null, null);
    }

    /** The outcome of one call: the stored entry or the exception that refused it. */
    private record Outcome(EvidenceEntry entry, Throwable failure) {
    }

    /** Runs the calls at the same moment and returns what each of them did, in the order given. */
    static List<Outcome> race(final List<Callable<EvidenceEntry>> calls) throws Exception {
        final CyclicBarrier barrier = new CyclicBarrier(calls.size());
        final ExecutorService pool = Executors.newFixedThreadPool(calls.size());
        try {
            final List<Future<Outcome>> futures = new ArrayList<>();
            for (final Callable<EvidenceEntry> call : calls) {
                futures.add(pool.submit(() -> {
                    barrier.await(5, TimeUnit.SECONDS);
                    try {
                        return new Outcome(call.call(), null);
                    } catch (final Exception e) {
                        return new Outcome(null, e);
                    }
                }));
            }
            final List<Outcome> outcomes = new ArrayList<>();
            for (final Future<Outcome> future : futures) {
                outcomes.add(future.get(10, TimeUnit.SECONDS));
            }
            return outcomes;
        } finally {
            pool.shutdownNow();
        }
    }

    private static Set<String> ids(final List<EvidenceEntry> entries) {
        return entries.stream().map(EvidenceEntry::evidenceId).collect(Collectors.toSet());
    }

    @Test
    void twoDifferentCluesAddedAtTheSameTimeAreBothKept() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            final ScenarioStack stack = new ScenarioStack();
            final GameSession team = stack.newStartedTeam();
            final MissionRun run = stack.missionRuns.findActiveBySessionId(team.id()).orElseThrow();

            final List<Outcome> outcomes = race(List.of(
                    () -> stack.journal.addEvidence(team.joinCode(), "alice", clue("LAB_NOTEBOOK")),
                    () -> stack.journal.addEvidence(team.joinCode(), "bob", clue("CHEMICAL_FORMULA"))));

            outcomes.forEach(outcome -> assertNull(outcome.failure()));
            for (final String player : List.of("alice", "bob")) {
                final List<EvidenceEntry> seen = stack.journal.viewJournal(team.joinCode(), player, null);
                assertEquals(Set.of("LAB_NOTEBOOK", "CHEMICAL_FORMULA"), ids(seen), "round " + round);
                assertEquals(2, seen.size());
                assertTrue(seen.stream().allMatch(entry -> entry.missionRunId().equals(run.id())));
                assertTrue(seen.stream().allMatch(entry -> entry.sessionId().equals(team.id())));
                assertEquals(2, seen.stream().map(EvidenceEntry::id).distinct().count());
            }
        }
    }

    @Test
    void theSameClueAddedAtTheSameTimeIsStoredOnceAndTheOtherPlayerIsToldItExists() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            final ScenarioStack stack = new ScenarioStack();
            final GameSession team = stack.newStartedTeam();

            final List<Outcome> outcomes = race(List.of(
                    () -> stack.journal.addEvidence(team.joinCode(), "alice", clue("LAB_NOTEBOOK")),
                    () -> stack.journal.addEvidence(team.joinCode(), "bob", clue("LAB_NOTEBOOK"))));

            final List<Outcome> stored = outcomes.stream().filter(o -> o.entry() != null).toList();
            final List<Outcome> refused = outcomes.stream().filter(o -> o.failure() != null).toList();
            assertEquals(1, stored.size(), "round " + round);
            assertEquals(1, refused.size(), "round " + round);
            assertInstanceOf(DuplicateEvidenceException.class, refused.get(0).failure());
            final List<EvidenceEntry> journal = stack.journal.viewJournal(team.joinCode(), "bob", null);
            assertEquals(List.of(stored.get(0).entry()), journal, "the winner's entry is the only one");
        }
    }

    @Test
    void manyPlayersAddingOverlappingCluesLeaveEachClueExactlyOnce() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            final ScenarioStack stack = new ScenarioStack();
            final GameSession team = stack.newStartedTeam();
            final List<Callable<EvidenceEntry>> calls = new ArrayList<>();
            for (final String evidenceId : List.of(
                    "LAB_NOTEBOOK", "LAB_NOTEBOOK", "CHEST_INSCRIPTION", "CHEST_INSCRIPTION", "EXIT_SCHEMATIC")) {
                final String player = calls.size() % 2 == 0 ? "alice" : "bob";
                calls.add(() -> stack.journal.addEvidence(team.joinCode(), player, clue(evidenceId)));
            }

            final List<Outcome> outcomes = race(calls);

            assertEquals(3, outcomes.stream().filter(o -> o.entry() != null).count(), "round " + round);
            assertTrue(outcomes.stream().filter(o -> o.failure() != null)
                    .allMatch(o -> o.failure() instanceof DuplicateEvidenceException));
            final List<EvidenceEntry> journal = stack.journal.viewJournal(team.joinCode(), "alice", null);
            assertEquals(Set.of("LAB_NOTEBOOK", "CHEST_INSCRIPTION", "EXIT_SCHEMATIC"), ids(journal));
            assertEquals(3, journal.size());
        }
    }

    @Test
    void aTeamThatHasNotEnteredTheGameYetStillGetsASingleRunAndBothClues() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            final ScenarioStack stack = new ScenarioStack();
            final GameSession team = stack.newTeam();

            final List<Outcome> outcomes = race(List.of(
                    () -> stack.journal.addEvidence(team.joinCode(), "alice", clue("LAB_NOTEBOOK")),
                    () -> stack.journal.addEvidence(team.joinCode(), "bob", clue("EXIT_SCHEMATIC"))));

            outcomes.forEach(outcome -> assertNull(outcome.failure()));
            assertEquals(1, stack.missionRuns.findBySessionId(team.id()).size(), "one run for the team");
            final List<EvidenceEntry> journal = stack.journal.viewJournal(team.joinCode(), "alice", null);
            assertEquals(2, journal.size());
            assertEquals(1, journal.stream().map(EvidenceEntry::missionRunId).distinct().count());
        }
    }

    @Test
    void journalUpdatesAndGameplayHappeningTogetherDoNotLoseEachOther() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            final ScenarioStack stack = new ScenarioStack();
            final GameSession team = stack.newStartedTeam();

            final List<Outcome> outcomes = race(List.of(
                    () -> stack.journal.addEvidence(team.joinCode(), "alice", clue("CHEST_INSCRIPTION")),
                    () -> {
                        stack.answers.submit(team.id(), "bob", "chest", ScenarioStack.CHEST_CODE);
                        return null;
                    }));

            outcomes.forEach(outcome -> assertNull(outcome.failure()));
            assertEquals(Set.of("CHEST_INSCRIPTION"),
                    ids(stack.journal.viewJournal(team.joinCode(), "bob", null)));
            final var state = stack.state(team);
            assertTrue(state.completedPuzzleIds().contains("chest"));
            assertTrue(state.collectedItems().contains(ItemType.LAB_KEY));
            assertFalse(state.exitUnlocked());
        }
    }

    @Test
    void anotherTeamsJournalIsNeverTouchedByTheRace() throws Exception {
        final ScenarioStack stack = new ScenarioStack();
        final GameSession team = stack.newStartedTeam();
        final GameSession other = stack.createSession.createSession("carol");
        stack.sharedState.snapshot(other.id(), "carol");

        race(List.of(
                () -> stack.journal.addEvidence(team.joinCode(), "alice", clue("LAB_NOTEBOOK")),
                () -> stack.journal.addEvidence(team.joinCode(), "bob", clue("LAB_NOTEBOOK"))));

        assertTrue(stack.journal.viewJournal(other.joinCode(), "carol", null).isEmpty());
    }
}
