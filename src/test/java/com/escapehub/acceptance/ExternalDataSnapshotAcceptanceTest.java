package com.escapehub.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.escapehub.gameplay.application.CreateGameSessionService;
import com.escapehub.gameplay.application.GameStateService;
import com.escapehub.gameplay.application.JoinGameSessionService;
import com.escapehub.gameplay.application.PuzzleSubmissionResult;
import com.escapehub.gameplay.application.RoomItemCatalog;
import com.escapehub.gameplay.application.SharedStateService;
import com.escapehub.gameplay.application.SubmitPuzzleAnswerService;
import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.GameState;
import com.escapehub.gameplay.infrastructure.InMemoryGameRepository;
import com.escapehub.gameplay.infrastructure.InMemoryGameSessionRepository;
import com.escapehub.gameplay.infrastructure.InMemoryMissionRunRepository;
import com.escapehub.gameplay.infrastructure.InMemorySessionParticipantsRepository;
import com.escapehub.gameplay.infrastructure.InMemorySessionUpdateChannel;
import com.escapehub.integration.correlation.CorrelatedArchiveFactProvider;
import com.escapehub.integration.correlation.CorrelatedArchiveProperties;
import com.escapehub.integration.correlation.OpenLibraryWorkLookup;
import com.escapehub.integration.correlation.WikidataWorkLookup;
import com.escapehub.integration.reliability.ResilientPuzzleFactProvider;
import com.escapehub.puzzle.application.CompositePuzzleFactProvider;
import com.escapehub.puzzle.application.PuzzleFactProvider;
import com.escapehub.puzzle.application.PuzzleFactSnapshot;
import com.escapehub.puzzle.application.PuzzleFactSnapshotRepository;
import com.escapehub.puzzle.application.PuzzleFactSnapshotService;
import com.escapehub.puzzle.application.PuzzleFactUnavailableException;
import com.escapehub.puzzle.application.SnapshotTestRepositoryFactory;
import com.escapehub.puzzle.infrastructure.InMemoryPuzzleCatalog;
import com.escapehub.puzzle.infrastructure.PuzzleCatalogProperties;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * US-057 acceptance tests verifying MissionRun-scoped snapshot immutability,
 * per-run refresh boundaries, and safe failure handling for the correlated
 * Wikidata + Open Library puzzle using only in-memory fixtures and stubs.
 */
class ExternalDataSnapshotAcceptanceTest {

    private static final String ARCHIVE_PUZZLE = "archive-record";
    private static final Instant FIXED_TIME = Instant.parse("2026-12-10T12:00:00Z");

    private final AtomicReference<WikidataWorkLookup> wikidataStub = new AtomicReference<>();
    private final AtomicReference<OpenLibraryWorkLookup> openLibraryStub = new AtomicReference<>();
    private final AtomicInteger wikidataCalls = new AtomicInteger();
    private final AtomicInteger openLibraryCalls = new AtomicInteger();

    private InMemorySessionUpdateChannel channel;
    private SharedStateService sharedState;
    private SubmitPuzzleAnswerService submitService;
    private PuzzleFactSnapshotRepository snapshotRepository;
    private PuzzleFactSnapshotService snapshotService;
    private CreateGameSessionService createSession;
    private JoinGameSessionService joinSession;

    @BeforeEach
    void setUp() {
        final InMemoryGameSessionRepository sessions = new InMemoryGameSessionRepository();
        final InMemorySessionParticipantsRepository participants = new InMemorySessionParticipantsRepository();
        channel = new InMemorySessionUpdateChannel();
        final GameStateService gameStates = new GameStateService(
                sessions,
                participants,
                new InMemoryGameRepository(),
                new InMemoryMissionRunRepository(),
                channel,
                Clock.fixed(FIXED_TIME, ZoneOffset.UTC));
        sharedState = new SharedStateService(
                sessions,
                participants,
                gameStates,
                List.of(),
                new RoomItemCatalog(List.of("lab-notebook")));
        final InMemoryPuzzleCatalog catalog = new InMemoryPuzzleCatalog(new PuzzleCatalogProperties(List.of(
                new PuzzleCatalogProperties.DynamicPuzzle(
                        ARCHIVE_PUZZLE,
                        "Correlated archive lock",
                        "Cross-reference the archive records and enter the verified publication year."))));

        final CorrelatedArchiveProperties correlatedProperties = new CorrelatedArchiveProperties(
                "https://openlibrary.org/works/{workId}.json",
                "EscapeHub-test/0.7",
                Map.of(ARCHIVE_PUZZLE, new CorrelatedArchiveProperties.ArchivePuzzle(
                        "Q20124",
                        "en",
                        "P577",
                        "P648",
                        "Cross-referenced archive record: \"{wikidataTitle}\" "
                                + "(Open Library {openLibraryWorkId}: \"{openLibraryTitle}\").")));
        final CorrelatedArchiveFactProvider correlatedProvider = new CorrelatedArchiveFactProvider(
                puzzle -> {
                    wikidataCalls.incrementAndGet();
                    return wikidataStub.get().fetch(puzzle);
                },
                workId -> {
                    openLibraryCalls.incrementAndGet();
                    return openLibraryStub.get().fetchByWorkId(workId);
                },
                correlatedProperties);
        final PuzzleFactProvider protectedProvider = new ResilientPuzzleFactProvider(
                new CompositePuzzleFactProvider(List.of(correlatedProvider)));

        snapshotRepository = SnapshotTestRepositoryFactory.create();
        snapshotService = new PuzzleFactSnapshotService(
                protectedProvider,
                snapshotRepository,
                Clock.fixed(FIXED_TIME, ZoneOffset.UTC));
        submitService = new SubmitPuzzleAnswerService(
                sessions, sharedState, gameStates, catalog, snapshotService);
        createSession = new CreateGameSessionService(sessions);
        joinSession = new JoinGameSessionService(sessions, participants);
    }

    private GameSession startTwoPlayerSession(final String creator, final String teammate) {
        final GameSession session = createSession.createSession(creator);
        joinSession.joinSession(session.joinCode(), teammate);
        sharedState.snapshot(session.id(), creator);
        return session;
    }

    private void stubCorrelatedSources(final String title, final int year, final String workId) {
        wikidataStub.set(puzzle -> new WikidataWorkLookup.WikidataWork(title, year, workId));
        openLibraryStub.set(id -> new OpenLibraryWorkLookup.OpenLibraryWork(id, title, year));
    }

    @Test
    void correlatedArchiveSnapshotStaysImmutableWithinMissionRunEvenWhenProvidersChangeOrFail() {
        stubCorrelatedSources("On the Origin of Species", 1859, "OL481122W");
        final GameSession session = startTwoPlayerSession("alice", "bob");
        final UUID runId = sharedState.snapshot(session.id(), "alice").missionRunId();

        final PuzzleFactSnapshot captured = snapshotService.snapshotFor(runId, ARCHIVE_PUZZLE).orElseThrow();
        assertEquals("1859", captured.fact().answer());
        assertEquals(1, wikidataCalls.get());
        assertEquals(1, openLibraryCalls.get());

        // Providers change their live response after snapshot capture
        stubCorrelatedSources("On the Origin of Species (Revised)", 1860, "OL481122W");
        final PuzzleSubmissionResult rejected =
                submitService.submit(session.id(), "bob", ARCHIVE_PUZZLE, "1860");
        assertEquals(PuzzleSubmissionResult.Status.REJECTED, rejected.status());
        assertFalse(sharedState.snapshot(session.id(), "alice").completedPuzzleIds().contains(ARCHIVE_PUZZLE));

        // Providers fail completely, yet the active run still validates against its captured snapshot
        wikidataStub.set(puzzle -> {
            throw new PuzzleFactUnavailableException();
        });
        openLibraryStub.set(workId -> {
            throw new PuzzleFactUnavailableException();
        });

        final PuzzleSubmissionResult accepted =
                submitService.submit(session.id(), "alice", ARCHIVE_PUZZLE, "1859");
        assertEquals(PuzzleSubmissionResult.Status.ACCEPTED, accepted.status());
        assertTrue(sharedState.snapshot(session.id(), "alice").completedPuzzleIds().contains(ARCHIVE_PUZZLE));
        assertEquals(1, wikidataCalls.get());
        assertEquals(1, openLibraryCalls.get());
    }

    @Test
    void differentMissionRunCapturesNewCorrelatedSnapshotWithoutAlteringPreviousRun() {
        stubCorrelatedSources("On the Origin of Species", 1859, "OL481122W");
        final GameSession firstSession = startTwoPlayerSession("alice", "bob");
        final UUID firstRunId = sharedState.snapshot(firstSession.id(), "alice").missionRunId();

        final PuzzleFactSnapshot firstSnapshot =
                snapshotService.snapshotFor(firstRunId, ARCHIVE_PUZZLE).orElseThrow();
        assertEquals("1859", firstSnapshot.fact().answer());

        // External sources publish updated correlated data before a second run starts
        stubCorrelatedSources("On the Origin of Species", 1860, "OL481122W");
        final GameSession secondSession = startTwoPlayerSession("carol", "dave");
        final UUID secondRunId = sharedState.snapshot(secondSession.id(), "carol").missionRunId();

        assertEquals(
                PuzzleSubmissionResult.Status.REJECTED,
                submitService.submit(secondSession.id(), "carol", ARCHIVE_PUZZLE, "1859").status());
        assertEquals(
                PuzzleSubmissionResult.Status.ACCEPTED,
                submitService.submit(secondSession.id(), "dave", ARCHIVE_PUZZLE, "1860").status());

        assertEquals("1859",
                snapshotRepository.findByRunIdAndPuzzleId(firstRunId, ARCHIVE_PUZZLE)
                        .orElseThrow().fact().answer());
        assertEquals("1860",
                snapshotRepository.findByRunIdAndPuzzleId(secondRunId, ARCHIVE_PUZZLE)
                        .orElseThrow().fact().answer());
    }

    @Test
    void failedCorrelatedLookupLeavesGameplayStateUnchangedAndDoesNotPersistSnapshot() {
        wikidataStub.set(puzzle -> new WikidataWorkLookup.WikidataWork(
                "On the Origin of Species", 1859, "OL481122W"));
        openLibraryStub.set(workId -> new OpenLibraryWorkLookup.OpenLibraryWork(
                workId, "On the Origin of Species", 1860));

        final GameSession session = startTwoPlayerSession("alice", "bob");
        final UUID runId = sharedState.snapshot(session.id(), "alice").missionRunId();
        final GameState before = sharedState.snapshot(session.id(), "alice");
        final List<String> publishedKeys = new ArrayList<>();
        channel.subscribe(session.id(), update -> publishedKeys.add(update.key()));

        assertThrows(
                PuzzleFactUnavailableException.class,
                () -> submitService.submit(session.id(), "alice", ARCHIVE_PUZZLE, "1859"));

        final GameState after = sharedState.snapshot(session.id(), "alice");
        assertEquals(before, after);
        assertTrue(after.completedPuzzleIds().isEmpty());
        assertTrue(after.activeStageIds().isEmpty());
        assertFalse(after.exitUnlocked());
        assertTrue(publishedKeys.isEmpty());
        assertTrue(snapshotRepository.findByRunIdAndPuzzleId(runId, ARCHIVE_PUZZLE).isEmpty());

        // Once the providers correlate cleanly, the run captures the snapshot and accepts the answer
        stubCorrelatedSources("On the Origin of Species", 1859, "OL481122W");
        final PuzzleSubmissionResult recovered =
                submitService.submit(session.id(), "bob", ARCHIVE_PUZZLE, "1859");
        assertEquals(PuzzleSubmissionResult.Status.ACCEPTED, recovered.status());
        assertEquals("1859",
                snapshotRepository.findByRunIdAndPuzzleId(runId, ARCHIVE_PUZZLE)
                        .orElseThrow().fact().answer());
    }
}