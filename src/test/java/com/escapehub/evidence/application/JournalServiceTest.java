package com.escapehub.evidence.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.escapehub.evidence.application.AddEvidenceCommand;
import com.escapehub.evidence.application.DuplicateEvidenceException;
import com.escapehub.evidence.application.InvalidEvidenceException;
import com.escapehub.evidence.domain.EvidenceEntry;
import com.escapehub.evidence.infrastructure.InMemoryEvidenceRepository;
import com.escapehub.gameplay.application.CreateGameSessionService;
import com.escapehub.gameplay.application.JoinGameSessionService;
import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.MissionRun;
import com.escapehub.gameplay.domain.SessionParticipants;
import com.escapehub.gameplay.infrastructure.InMemoryGameSessionRepository;
import com.escapehub.gameplay.infrastructure.InMemoryMissionRunRepository;
import com.escapehub.gameplay.infrastructure.InMemorySessionParticipantsRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class JournalServiceTest {

    private CreateGameSessionService createService;
    private JoinGameSessionService joinService;
    private InMemoryEvidenceRepository evidence;
    private InMemorySessionParticipantsRepository participantsRepository;
    private InMemoryMissionRunRepository missionRuns;
    private JournalService journal;

    @BeforeEach
    void setUp() {
        final InMemoryGameSessionRepository sessions = new InMemoryGameSessionRepository();
        participantsRepository = new InMemorySessionParticipantsRepository();
        createService = new CreateGameSessionService(sessions);
        joinService = new JoinGameSessionService(sessions, participantsRepository);
        evidence = new InMemoryEvidenceRepository();
        missionRuns = new InMemoryMissionRunRepository();
        journal = new JournalService(sessions, participantsRepository, evidence, missionRuns);
    }

    private void add(final GameSession session, final String title, final String description) {
        evidence.save(new EvidenceEntry(
                UUID.randomUUID(), session.id(), title, description, Instant.now()));
    }

    @Test
    void allParticipantsSeeTheSameEntries() {
        final GameSession session = createService.createSession("alice");
        joinService.joinSession(session.joinCode(), "bob");
        add(session, "Σημειωματάριο", "Κωδικός 483920");
        add(session, "Σεντούκι", "Κλειδωμένο");

        final List<EvidenceEntry> forAlice = journal.viewJournal(session.joinCode(), "alice", null);
        final List<EvidenceEntry> forBob = journal.viewJournal(session.joinCode(), "bob", "");

        assertEquals(2, forAlice.size());
        assertEquals(forAlice, forBob);
    }

    @Test
    void searchReturnsOnlyMatchingEntriesOfThisSession() {
        final GameSession mine = createService.createSession("alice");
        final GameSession other = createService.createSession("carol");
        add(mine, "Σημειωματάριο", "Κωδικός");
        add(mine, "Σεντούκι", "Κλειδωμένο");
        add(other, "Σημειωματάριο άλλης ομάδας", "Μυστικό");

        final List<EvidenceEntry> result = journal.viewJournal(mine.joinCode(), "alice", "σημειωμ");

        assertEquals(1, result.size());
        assertEquals(mine.id(), result.get(0).sessionId());
        assertEquals(1, journal.viewJournal(mine.joinCode(), "alice", "κλειδωμενο").size());
    }

    @Test
    void runScopedJournalSearchReturnsOnlyMatchingEvidence() {
        final GameSession session = createService.createSession("alice");
        final EvidenceEntry notebook = journal.addEvidence(
                session.joinCode(), "alice", new AddEvidenceCommand("LAB_NOTEBOOK", null, null, null));
        final EvidenceEntry formula = journal.addEvidence(
                session.joinCode(), "alice", new AddEvidenceCommand("CHEMICAL_FORMULA", null, null, null));
        final var run = missionRuns.findActiveBySessionId(session.id()).orElseThrow();

        assertEquals(List.of(formula),
                journal.viewJournal(session.id(), run.id(), "alice", "χημικος"));
        assertNotEquals(notebook, formula);
    }

    @Test
    void newEvidenceAppearsOnNextLoad() {
        final GameSession session = createService.createSession("alice");
        assertEquals(0, journal.viewJournal(session.joinCode(), "alice", null).size());

        add(session, "Νέα ένδειξη", "περιγραφή");

        assertEquals(1, journal.viewJournal(session.joinCode(), "alice", null).size());
    }

    @Test
    void participantCannotViewAnotherSessionsJournal() {
        final GameSession mine = createService.createSession("alice");
        final GameSession other = createService.createSession("carol");
        add(other, "Μυστικό", "x");

        assertThrows(SecurityException.class,
                () -> journal.viewJournal(other.joinCode(), "alice", null));
        assertThrows(SecurityException.class,
                () -> journal.viewJournal(mine.joinCode(), "carol", null));
    }

    @Test
    void creatorKeepsAccessAfterBeingRemovedFromActiveParticipants() {
        final GameSession session = createService.createSession("alice");
        final SessionParticipants participants =
                joinService.joinSession(session.joinCode(), "bob");
        add(session, "Σημειωματάριο", "Κωδικός");
        participants.removePlayer("alice");
        participantsRepository.save(participants);

        assertEquals(1, journal.viewJournal(session.joinCode(), "alice", null).size());
        assertEquals(1, journal.viewJournal(session.joinCode(), "BOB", null).size());
    }

    @Test
    void formerParticipantWhoLeftLosesAccess() {
        final GameSession session = createService.createSession("alice");
        final SessionParticipants participants =
                joinService.joinSession(session.joinCode(), "bob");
        participants.removePlayer("bob");
        participantsRepository.save(participants);

        assertThrows(SecurityException.class,
                () -> journal.viewJournal(session.joinCode(), "bob", null));
    }

    @Test
    void rejectsUnknownOrBlankJoinCode() {
        assertThrows(IllegalArgumentException.class,
                () -> journal.viewJournal("ZZZZZZ", "alice", null));
        assertThrows(IllegalArgumentException.class,
                () -> journal.viewJournal(" ", "alice", null));
    }

    @Test
    void participantAddsEvidenceThatCreatorAndParticipantSee() {
        final GameSession session = createService.createSession("alice");
        joinService.joinSession(session.joinCode(), "bob");

        final EvidenceEntry added = journal.addEvidence(
                session.joinCode(),
                "bob",
                new AddEvidenceCommand("LAB_NOTEBOOK", null, null, null));

        assertEquals(session.id(), added.sessionId());
        assertEquals("LAB_NOTEBOOK", added.evidenceId());
        assertEquals(List.of(added),
                journal.viewJournal(session.joinCode(), "alice", null));
        assertEquals(List.of(added),
                journal.viewJournal(session.joinCode(), "BOB", null));
    }

    @Test
    void outsiderCannotViewOrAddEvidence() {
        final GameSession session = createService.createSession("alice");

        assertThrows(SecurityException.class,
                () -> journal.viewJournal(session.joinCode(), "eve", null));
        assertThrows(SecurityException.class,
                () -> journal.addEvidence(
                        session.joinCode(),
                        "eve",
                        new AddEvidenceCommand("LAB_NOTEBOOK", null, null, null)));
    }

    @Test
    void duplicateEvidenceIsRejectedForEveryAuthorizedMember() {
        final GameSession session = createService.createSession("alice");
        joinService.joinSession(session.joinCode(), "bob");

        journal.addEvidence(
                session.joinCode(),
                "alice",
                new AddEvidenceCommand("LAB_NOTEBOOK", null, null, null));

        assertThrows(DuplicateEvidenceException.class,
                () -> journal.addEvidence(
                        session.joinCode(),
                        "bob",
                        new AddEvidenceCommand(
                                "LAB_NOTEBOOK", "Διαφορετικός τίτλος", null, null)));
        assertEquals(1, journal.viewJournal(session.joinCode(), "bob", null).size());
    }

    @Test
    void acceptsEvidenceAtTheTextLengthLimits() {
        final GameSession session = createService.createSession("alice");
        final String source = "source";
        final String suffix = " (Πηγή: " + source + ")";
        final String description = "d".repeat(2000 - suffix.length());

        final EvidenceEntry entry = journal.addEvidence(
                session.joinCode(),
                "alice",
                new AddEvidenceCommand("LAB_NOTEBOOK", "t".repeat(200), description, source));

        assertEquals(200, entry.title().length());
        assertEquals(2000, entry.description().length());
    }

    @Test
    void rejectsEvidenceBeyondTheTextLengthLimits() {
        final GameSession session = createService.createSession("alice");
        final String source = "source";
        final String suffix = " (Πηγή: " + source + ")";

        assertThrows(InvalidEvidenceException.class, () -> journal.addEvidence(
                session.joinCode(),
                "alice",
                new AddEvidenceCommand("LAB_NOTEBOOK", "t".repeat(201), "description", source)));
        assertThrows(InvalidEvidenceException.class, () -> journal.addEvidence(
                session.joinCode(),
                "alice",
                new AddEvidenceCommand(
                        "LAB_NOTEBOOK", "title", "d".repeat(2001 - suffix.length()), source)));
    }

    @Test
    void evidenceIsIsolatedBetweenTeamsAndMissionRunsAndForeignRunsAreDenied() {
        final GameSession teamOne = createService.createSession("alice");
        final GameSession teamTwo = createService.createSession("carol");
        joinService.joinSession(teamOne.joinCode(), "bob");
        joinService.joinSession(teamTwo.joinCode(), "dave");

        final EvidenceEntry firstRunEvidence = journal.addEvidence(
                teamOne.joinCode(), "alice", new AddEvidenceCommand("LAB_NOTEBOOK", null, null, null));
        final MissionRun firstRun = missionRuns.findActiveBySessionId(teamOne.id()).orElseThrow();
        final MissionRun secondRun = missionRuns.startNext(
                teamOne.id(), UUID.randomUUID(), Instant.now()).orElseThrow();
        final EvidenceEntry secondRunEvidence = journal.addEvidence(
                teamOne.joinCode(), "bob", new AddEvidenceCommand("LAB_NOTEBOOK", null, null, null));
        journal.addEvidence(teamTwo.joinCode(), "carol",
                new AddEvidenceCommand("LAB_NOTEBOOK", null, null, null));

        assertNotEquals(firstRun.id(), secondRun.id());
        assertEquals(firstRun.id(), firstRunEvidence.missionRunId());
        assertEquals(secondRun.id(), secondRunEvidence.missionRunId());
        assertEquals(List.of(firstRunEvidence), journal.viewJournal(
                teamOne.id(), firstRun.id(), "alice", null));
        assertEquals(List.of(secondRunEvidence), journal.viewJournal(
                teamOne.id(), secondRun.id(), "bob", null));
        assertEquals(List.of(secondRunEvidence), journal.viewJournal(teamOne.joinCode(), "bob", null));
        assertThrows(SecurityException.class,
                () -> journal.viewJournal(teamOne.id(), secondRun.id(), "dave", null));
        assertThrows(SessionNotFoundException.class,
                () -> journal.viewJournal(teamTwo.id(), secondRun.id(), "carol", null));
    }
}
