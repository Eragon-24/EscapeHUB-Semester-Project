package com.escapehub.gameplay.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.GameState;
import com.escapehub.gameplay.domain.GameStatus;
import com.escapehub.gameplay.domain.MissionRun;
import com.escapehub.gameplay.domain.MissionRunStatus;
import com.escapehub.puzzle.application.PuzzleFactProvider;
import com.escapehub.puzzle.application.RoomPuzzleResolver;
import com.escapehub.puzzle.domain.PuzzleDefinition;
import java.util.List;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * US-043: the second configured mission can be started as its own mission run, keeps its progress apart from the
 * other runs and can be played to completion with the mechanisms that already exist.
 */
@SpringBootTest
class SecondMissionRunTest {

    private static final String LABORATORY = "laboratory";
    private static final String SEALED_ARCHIVE = "sealed-archive";

    @Autowired
    private CreateGameSessionService createService;

    @Autowired
    private JoinGameSessionService joinService;

    @Autowired
    private MissionRunService runs;

    @Autowired
    private MissionRunRepository runRepository;

    @Autowired
    private GameRepository games;

    @Autowired
    private SharedStateService sharedState;

    @Autowired
    private GameStateService gameStates;

    @Autowired
    private SubmitPuzzleAnswerService answers;

    @Autowired
    private BranchRouteService routes;

    @Autowired
    private MissionCompletionService completion;

    @Autowired
    private InventoryService inventory;

    @Autowired
    private RoomPuzzleResolver roomPuzzles;

    @MockitoBean(name = "puzzleFactProvider")
    private PuzzleFactProvider facts;

    private GameSession session;

    @BeforeEach
    void setUp() {
        Mockito.when(facts.sourceName()).thenReturn("Second mission test provider");
        session = createService.createSession("alice");
        joinService.joinSession(session.joinCode(), "bob");
    }

    private MissionRun startSecondMission() {
        return runs.startNewRun(session.id(), "alice", SEALED_ARCHIVE);
    }

    private GameState state() {
        return sharedState.snapshot(session.id(), "bob");
    }

    private PuzzleSubmissionResult.Status answer(final String puzzleId, final String answer) {
        return answers.submit(session.id(), "bob", puzzleId, answer).status();
    }

    private DiscoveryResult explore(final String routeId, final String discoveryId) {
        return routes.explore(session.id(), "alice", routeId, discoveryId);
    }

    @Test
    void aSeparateRunIsStartedForTheSecondMission() {
        final MissionRun first = runRepository.findById(state().missionRunId()).orElseThrow();
        assertEquals(LABORATORY, first.missionId());

        final MissionRun second = startSecondMission();

        assertEquals(SEALED_ARCHIVE, second.missionId());
        assertEquals(2, second.number());
        assertEquals(MissionRunStatus.ACTIVE, second.status());
        assertEquals(second.id(), runRepository.findActiveBySessionId(session.id()).orElseThrow().id());
        assertEquals(MissionRunStatus.COMPLETED, runRepository.findById(first.id()).orElseThrow().status());
        assertEquals(second.id(), state().missionRunId());
        assertEquals("archive-lobby", state().currentRoomId());
        assertEquals(GameStatus.IN_PROGRESS, state().status());
    }

    @Test
    void onlyTheCreatorCanStartAKnownMission() {
        state();

        assertThrows(AccessDeniedException.class, () -> runs.startNewRun(session.id(), "bob", SEALED_ARCHIVE));
        assertThrows(NoSuchElementException.class, () -> runs.startNewRun(session.id(), "alice", "no-such-mission"));
        assertThrows(IllegalArgumentException.class, () -> runs.startNewRun(session.id(), "alice", " "));

        assertEquals(LABORATORY, runRepository.findActiveBySessionId(session.id()).orElseThrow().missionId());
        assertEquals(1, runRepository.findBySessionId(session.id()).size());
    }

    @Test
    void eachMissionOffersOnlyThePuzzlesOfItsOwnRooms() {
        final List<String> laboratoryPuzzles = roomPuzzles.findFor(state()).stream()
                .map(PuzzleDefinition::id).toList();
        assertTrue(laboratoryPuzzles.contains("chest"));
        assertFalse(laboratoryPuzzles.contains("vault-door-code"));

        startSecondMission();
        assertEquals(List.of("vault-door-code"),
                roomPuzzles.findFor(state()).stream().map(PuzzleDefinition::id).toList());

        gameStates.changeRoom(session.joinCode(), "alice", "records-hall");
        assertEquals(List.of("seal-riddle"),
                roomPuzzles.findFor(state()).stream().map(PuzzleDefinition::id).toList());
    }

    @Test
    void aRoomOfAnotherMissionCannotBeEntered() {
        startSecondMission();
        assertEquals("archive-lobby", state().currentRoomId());

        assertThrows(IllegalArgumentException.class,
                () -> gameStates.changeRoom(session.joinCode(), "alice", "abandoned-laboratory"));
        assertEquals("archive-lobby", state().currentRoomId());
    }

    @Test
    void theProgressOfDifferentRunsStaysSeparate() {
        final GameState laboratory = state();
        sharedState.interact(session.id(), "alice", "lab-notebook", "pickup");
        assertEquals(PuzzleSubmissionResult.Status.ACCEPTED, answer("chest", "483920"));
        final GameState laboratoryProgress = state();
        assertEquals(1, inventory.getInventory(session.id(), "alice").count() - 1);

        final MissionRun second = startSecondMission();
        final GameState fresh = state();
        assertEquals(second.id(), fresh.missionRunId());
        assertTrue(fresh.completedPuzzleIds().isEmpty());
        assertTrue(fresh.collectedItems().isEmpty());
        assertEquals(0, inventory.getInventory(session.id(), "alice").count());

        sharedState.interact(session.id(), "alice", "visitor-ledger", "pickup");
        assertEquals(PuzzleSubmissionResult.Status.ACCEPTED, answer("vault-door-code", "7391"));
        assertEquals(1, inventory.getInventory(session.id(), "alice").count());
        assertTrue(state().completedPuzzleIds().contains("vault-door-code"));

        final GameState laboratoryAfter = games.findByMissionRunId(laboratory.missionRunId())
                .orElseThrow().snapshot();
        assertEquals(laboratoryProgress.completedPuzzleIds(), laboratoryAfter.completedPuzzleIds());
        assertEquals(laboratoryProgress.collectedItems(), laboratoryAfter.collectedItems());
        assertEquals(laboratoryProgress.attributes(), laboratoryAfter.attributes());
        assertFalse(laboratoryAfter.completedPuzzleIds().contains("vault-door-code"));
        assertFalse(laboratoryAfter.attributes().containsKey("inventory.visitor-ledger"));
    }

    @Test
    void startingTheLaboratoryAgainDoesNotSeeTheEarlierRunsProgress() {
        state();
        assertEquals(PuzzleSubmissionResult.Status.ACCEPTED, answer("chest", "483920"));
        final MissionRun firstRun = runRepository.findActiveBySessionId(session.id()).orElseThrow();
        startSecondMission();

        final MissionRun third = runs.startNewRun(session.id(), "alice", LABORATORY);
        final GameState fresh = state();

        assertNotEquals(firstRun.id(), third.id());
        assertEquals(LABORATORY, third.missionId());
        assertEquals(3, third.number());
        assertEquals("abandoned-laboratory", fresh.currentRoomId());
        assertTrue(fresh.completedPuzzleIds().isEmpty());
        assertTrue(games.findByMissionRunId(firstRun.id()).orElseThrow().snapshot()
                .completedPuzzleIds().contains("chest"));
    }

    @Test
    void theSecondMissionCanBePlayedToCompletion() {
        state();
        final MissionRun run = startSecondMission();

        sharedState.interact(session.id(), "bob", "visitor-ledger", "pickup");
        assertEquals(1, inventory.getInventory(session.id(), "alice").count());

        assertEquals(DiscoveryResult.Status.DISCOVERED, explore("records", "records-index").status());
        assertEquals(DiscoveryResult.Status.LOCKED, explore("records", "records-sealed-file").status());
        assertEquals(PuzzleSubmissionResult.Status.REJECTED, answer("vault-door-code", "0000"));
        assertEquals(PuzzleSubmissionResult.Status.ACCEPTED, answer("vault-door-code", "7391"));
        assertEquals(PuzzleSubmissionResult.Status.ALREADY_SOLVED, answer("vault-door-code", "7391"));
        assertEquals(DiscoveryResult.Status.DISCOVERED, explore("records", "records-sealed-file").status());

        gameStates.changeRoom(session.joinCode(), "alice", "records-hall");
        sharedState.interact(session.id(), "alice", "wax-stamp", "pickup");
        assertEquals(2, inventory.getInventory(session.id(), "alice").count());

        assertEquals(DiscoveryResult.Status.DISCOVERED, explore("restoration", "restoration-damage").status());
        assertEquals(DiscoveryResult.Status.LOCKED, explore("restoration", "restoration-seal-mark").status());
        assertFalse(state().exitUnlocked());
        assertEquals(MissionCompletionResult.Status.REQUIREMENTS_NOT_MET,
                completion.complete(session.id(), "alice").outcome());

        assertEquals(PuzzleSubmissionResult.Status.ACCEPTED, answer("seal-riddle", "seal"));
        final DiscoveryResult last = explore("restoration", "restoration-seal-mark");
        assertEquals(DiscoveryResult.Status.DISCOVERED, last.status());
        assertTrue(last.objectiveCompleted());
        assertTrue(state().exitUnlocked());
        assertEquals(run.id(), state().missionRunId());

        final var finished = completion.complete(session.id(), "alice");
        assertEquals(MissionCompletionResult.Status.COMPLETED, finished.outcome());
        assertEquals(GameStatus.COMPLETED, finished.mission().status());
        assertEquals(run.id(), finished.mission().missionRunId());
        assertEquals(MissionCompletionResult.Status.ALREADY_COMPLETED,
                completion.complete(session.id(), "bob").outcome());
    }
}
