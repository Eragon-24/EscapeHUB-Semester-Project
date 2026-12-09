package com.escapehub.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.escapehub.evidence.application.AddEvidenceCommand;
import com.escapehub.evidence.application.DuplicateEvidenceException;
import com.escapehub.evidence.application.JournalService;
import com.escapehub.evidence.domain.EvidenceEntry;
import com.escapehub.gameplay.application.CreateGameSessionService;
import com.escapehub.gameplay.application.JoinGameSessionService;
import com.escapehub.gameplay.domain.GameSession;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * Scenario 5 against the real database: the unique constraint of the journal (one clue per mission run) must give the
 * same conflict policy as the in-memory repository. Runs only when {@code DB_URL} is set, as in CI.
 */
@SpringBootTest
@ActiveProfiles("postgres")
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class ConcurrentJournalPostgresScenarioTest {

    private static final int ROUNDS = 10;

    @Autowired
    private JournalService journal;

    @Autowired
    private CreateGameSessionService createSession;

    @Autowired
    private JoinGameSessionService joinSession;

    @Autowired
    private JdbcTemplate jdbc;

    private final String suffix = UUID.randomUUID().toString().substring(0, 6);
    private final List<UUID> sessions = new ArrayList<>();

    @BeforeEach
    void createUsers() {
        for (final String name : List.of("pga_" + suffix, "pgb_" + suffix)) {
            jdbc.update("INSERT INTO user_account (username, email, password_hash) VALUES (?, ?, 'x')",
                    name, name + "@example.com");
        }
    }

    @AfterEach
    void cleanUp() {
        sessions.forEach(id -> jdbc.update("DELETE FROM game_session WHERE id = ?", id));
        jdbc.update("DELETE FROM user_account WHERE username IN (?, ?)", "pga_" + suffix, "pgb_" + suffix);
    }

    private GameSession newTeam() {
        final GameSession session = createSession.createSession("pga_" + suffix);
        sessions.add(session.id());
        joinSession.joinSession(session.joinCode(), "pgb_" + suffix);
        return session;
    }

    private static AddEvidenceCommand clue(final String evidenceId) {
        return new AddEvidenceCommand(evidenceId, null, null, null);
    }

    private record Outcome(EvidenceEntry entry, Throwable failure) {
    }

    private static List<Outcome> race(final List<Callable<EvidenceEntry>> calls) throws Exception {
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
                outcomes.add(future.get(20, TimeUnit.SECONDS));
            }
            return outcomes;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void twoDifferentCluesAddedAtTheSameTimeAreBothStoredInTheSameRun() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            final GameSession team = newTeam();
            final String a = "pga_" + suffix;
            final String b = "pgb_" + suffix;

            final List<Outcome> outcomes = race(List.of(
                    () -> journal.addEvidence(team.joinCode(), a, clue("LAB_NOTEBOOK")),
                    () -> journal.addEvidence(team.joinCode(), b, clue("CHEMICAL_FORMULA"))));

            outcomes.forEach(outcome -> assertNull(outcome.failure()));
            final List<EvidenceEntry> seen = journal.viewJournal(team.joinCode(), b, null);
            assertEquals(Set.of("LAB_NOTEBOOK", "CHEMICAL_FORMULA"),
                    seen.stream().map(EvidenceEntry::evidenceId).collect(Collectors.toSet()));
            assertEquals(1, seen.stream().map(EvidenceEntry::missionRunId).distinct().count());
        }
    }

    @Test
    void theSameClueAddedAtTheSameTimeIsStoredOnceAndTheLoserGetsTheDuplicateConflict() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            final GameSession team = newTeam();
            final String a = "pga_" + suffix;
            final String b = "pgb_" + suffix;

            final List<Outcome> outcomes = race(List.of(
                    () -> journal.addEvidence(team.joinCode(), a, clue("LAB_NOTEBOOK")),
                    () -> journal.addEvidence(team.joinCode(), b, clue("LAB_NOTEBOOK"))));

            assertEquals(1, outcomes.stream().filter(o -> o.entry() != null).count());
            final Outcome refused = outcomes.stream().filter(o -> o.failure() != null).findFirst().orElseThrow();
            assertInstanceOf(DuplicateEvidenceException.class, refused.failure());
            assertEquals(1, journal.viewJournal(team.joinCode(), a, null).size());
        }
    }
}
