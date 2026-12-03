package com.escapehub.gameplay.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.escapehub.gameplay.application.PuzzleSubmissionResult.Status;
import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.GameState;
import com.escapehub.gameplay.infrastructure.InMemoryGameRepository;
import com.escapehub.gameplay.infrastructure.InMemoryGameSessionRepository;
import com.escapehub.gameplay.infrastructure.InMemoryMissionRunRepository;
import com.escapehub.gameplay.infrastructure.InMemorySessionParticipantsRepository;
import com.escapehub.gameplay.infrastructure.InMemorySessionUpdateChannel;
import com.escapehub.integration.reliability.ResilientPuzzleFactProvider;
import com.escapehub.integration.wikidata.WikidataElementFactProvider;
import com.escapehub.integration.wikidata.WikidataProperties;
import com.escapehub.puzzle.application.PuzzleFact;
import com.escapehub.puzzle.application.PuzzleFactProvider;
import com.escapehub.puzzle.application.PuzzleFactSnapshotService;
import com.escapehub.puzzle.application.PuzzleFactUnavailableException;
import com.escapehub.puzzle.application.SnapshotTestRepositoryFactory;
import com.escapehub.puzzle.infrastructure.InMemoryPuzzleCatalog;
import com.escapehub.puzzle.infrastructure.PuzzleCatalogProperties;
import java.io.IOException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * AC-05 and AC-06: a failed external request can neither solve a puzzle nor advance the mission, and it leaves the
 * shared game state exactly as it was, so the players can simply try again.
 */
class ExternalFailureKeepsGameStateTest {

    private static final String ENDPOINT = "https://www.wikidata.org/wiki/Special:EntityData/Q677.json";
    private static final String PUZZLE = "external-record";

    private final AtomicReference<PuzzleFactProvider> facts = new AtomicReference<>();
    private InMemorySessionUpdateChannel channel;
    private SharedStateService sharedState;
    private SubmitPuzzleAnswerService service;
    private GameSession session;

    @BeforeEach
    void setUp() {
        final InMemoryGameSessionRepository sessions = new InMemoryGameSessionRepository();
        final InMemorySessionParticipantsRepository participants = new InMemorySessionParticipantsRepository();
        channel = new InMemorySessionUpdateChannel();
        final GameStateService gameStates = new GameStateService(sessions, participants,
                new InMemoryGameRepository(), new InMemoryMissionRunRepository(), channel, Clock.systemUTC());
        sharedState = new SharedStateService(sessions, participants, gameStates, List.of(),
                new RoomItemCatalog(List.of("lab-notebook")));
        final InMemoryPuzzleCatalog catalog = new InMemoryPuzzleCatalog(new PuzzleCatalogProperties(List.of(
                new PuzzleCatalogProperties.DynamicPuzzle(PUZZLE, "External record", "Find the atomic number"))));
        service = new SubmitPuzzleAnswerService(sessions, sharedState, gameStates, catalog,
                new PuzzleFactSnapshotService(
                        puzzleId -> facts.get().findByPuzzleId(puzzleId),
                        SnapshotTestRepositoryFactory.create(),
                        Clock.systemUTC()));
        session = new CreateGameSessionService(sessions).createSession("alice");
        new JoinGameSessionService(sessions, participants).joinSession(session.joinCode(), "bob");
    }

    private GameState state() {
        return sharedState.snapshot(session.id(), "alice");
    }

    private List<String> publishedKeys() {
        final List<String> keys = new ArrayList<>();
        channel.subscribe(session.id(), update -> keys.add(update.key()));
        return keys;
    }

    private static WikidataElementFactProvider wikidataAnswering(
            final java.util.function.Consumer<MockRestServiceServer> script) {
        final RestClient.Builder builder = RestClient.builder();
        script.accept(MockRestServiceServer.bindTo(builder).build());
        final WikidataProperties.FactPuzzle puzzle = new WikidataProperties.FactPuzzle("Q677", "en", "P246",
                "P1086", "atomic number", WikidataProperties.AnswerType.POSITIVE_INTEGER, "{label} ({clue})");
        return new WikidataElementFactProvider(builder, new WikidataProperties(
                ENDPOINT.replace("Q677", "{itemId}"), "EscapeHub-test/0.7", Map.of(PUZZLE, puzzle)));
    }

    private void assertNothingChanged(final GameState before, final List<String> published) {
        final GameState after = state();
        assertEquals(before, after);
        assertTrue(after.completedPuzzleIds().isEmpty());
        assertTrue(after.activeStageIds().isEmpty());
        assertFalse(after.exitUnlocked());
        assertTrue(published.isEmpty());
    }

    @Test
    void aProviderOutageDoesNotSolveThePuzzleNorChangeTheGameState() {
        facts.set(wikidataAnswering(server ->
                server.expect(requestTo(ENDPOINT)).andRespond(withServerError())));
        final GameState before = state();
        final List<String> published = publishedKeys();

        assertThrows(PuzzleFactUnavailableException.class, () -> service.submit(session.id(), "alice", PUZZLE, "26"));

        assertNothingChanged(before, published);
    }

    @Test
    void aNetworkFailureDoesNotSolveThePuzzleNorChangeTheGameState() {
        facts.set(wikidataAnswering(server ->
                server.expect(requestTo(ENDPOINT)).andRespond(withException(new IOException("timed out")))));
        final GameState before = state();
        final List<String> published = publishedKeys();

        assertThrows(PuzzleFactUnavailableException.class, () -> service.submit(session.id(), "bob", PUZZLE, "26"));

        assertNothingChanged(before, published);
    }

    @Test
    void aMalformedAnswerFromTheProviderDoesNotSolveThePuzzleEvenWithTheCorrectNumber() {
        facts.set(wikidataAnswering(server -> server.expect(requestTo(ENDPOINT))
                .andRespond(withSuccess("{\"entities\":", MediaType.APPLICATION_JSON))));
        final GameState before = state();
        final List<String> published = publishedKeys();

        assertThrows(PuzzleFactUnavailableException.class, () -> service.submit(session.id(), "alice", PUZZLE, "26"));

        assertNothingChanged(before, published);
    }

    @Test
    void anUnexpectedErrorInsideAnAdapterIsContainedAndChangesNothing() {
        facts.set(new ResilientPuzzleFactProvider(puzzleId -> {
            throw new IllegalStateException("adapter bug");
        }));
        final GameState before = state();
        final List<String> published = publishedKeys();

        assertThrows(PuzzleFactUnavailableException.class, () -> service.submit(session.id(), "alice", PUZZLE, "26"));

        assertNothingChanged(before, published);
    }

    @Test
    void theSamePuzzleCanBeSolvedAfterTheProviderRecovers() {
        facts.set(puzzleId -> {
            throw new PuzzleFactUnavailableException();
        });
        assertThrows(PuzzleFactUnavailableException.class, () -> service.submit(session.id(), "alice", PUZZLE, "26"));

        facts.set(puzzleId -> Optional.of(new PuzzleFact("Iron (Fe)", "26")));
        final PuzzleSubmissionResult result = service.submit(session.id(), "alice", PUZZLE, "26");

        assertEquals(Status.ACCEPTED, result.status());
        assertTrue(state().completedPuzzleIds().contains(PUZZLE));
    }
}