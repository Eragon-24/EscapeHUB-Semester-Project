package com.escapehub.gameplay.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.escapehub.evidence.application.AddEvidenceCommand;
import com.escapehub.evidence.application.JournalService;
import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.ItemType;
import com.escapehub.gameplay.domain.GameState;
import com.escapehub.gameplay.domain.GameStatus;
import com.escapehub.gameplay.domain.MissionRun;
import com.escapehub.gameplay.domain.MissionRunStatus;
import com.escapehub.mission.application.MissionCatalog;
import com.escapehub.mission.domain.MissionDefinition;
import com.escapehub.puzzle.application.PuzzleFactProvider;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * US-048: the creator chooses the mission from the catalog, everybody sees the choice, and a choice never ends a
 * run that has not really been completed. The missions come from the catalog; none is named in the code under test
 * except as test data.
 */
@SpringBootTest
class MissionSelectionServiceTest {

    @Autowired
    private MissionSelectionService selection;

    @Autowired
    private MissionCatalog catalog;

    @Autowired
    private MissionRunService runs;

    @Autowired
    private MissionRunRepository runRepository;

    @Autowired
    private GameRepository games;

    @Autowired
    private CreateGameSessionService createService;

    @Autowired
    private JoinGameSessionService joinService;

    @Autowired
    private SharedStateService sharedState;

    @Autowired
    private SubmitPuzzleActionService panel;

    @Autowired
    private GameStateService gameStates;

    @Autowired
    private BranchRouteService routes;

    @Autowired
    private MissionCompletionService completion;

    @Autowired
    private JournalService journal;

    @MockitoBean(name = "puzzleFactProvider")
    private PuzzleFactProvider facts;

    private GameSession session;
    private String first;
    private String second;

    @BeforeEach
    void setUp() {
        Mockito.when(facts.sourceName()).thenReturn("Mission selection test provider");
        session = createService.createSession("alice");
        joinService.joinSession(session.joinCode(), "bob");
        final List<String> ids = catalog.findAll().stream().map(MissionDefinition::id).toList();
        first = ids.get(0);
        second = ids.get(1);
    }

    private GameState state() {
        return sharedState.snapshot(session.id(), "bob");
    }

    private MissionRun activeRun() {
        return runRepository.findActiveBySessionId(session.id()).orElseThrow();
    }

    private void playTheFirstMissionToTheEnd() {
        sharedState.snapshot(session.id(), "alice");
        gameStates.completePuzzle(session.joinCode(), "alice", "chest", Set.of(ItemType.LAB_KEY));
        panel.submit(session.id(), "alice", "control-panel", "switch-on");
        panel.submit(session.id(), "alice", "control-panel", "turn-valve");
        panel.submit(session.id(), "alice", "control-panel", "inspect");
        panel.submit(session.id(), "bob", "control-panel", "inspect");
        for (final String id : List.of("archive-logbook", "chemistry-residue", "power-fuse-box",
                "archive-drawer", "chemistry-formula", "power-security-log")) {
            routes.explore(session.id(), "alice", id.substring(0, id.indexOf('-')), id);
        }
        assertEquals(MissionCompletionResult.Status.COMPLETED,
                completion.complete(session.id(), "alice").outcome());
    }

    @Test
    void everyMissionOfTheCatalogIsOffered() {
        final List<String> offered = selection.availableMissions().stream()
                .map(MissionSelectionService.MissionSummary::id).toList();

        assertEquals(catalog.findAll().stream().map(MissionDefinition::id).toList(), offered);
        assertTrue(offered.size() >= 2, "at least two missions are configured");
        assertEquals(offered, selection.view(session.id(), "bob").missions().stream()
                .map(MissionSelectionService.MissionOption::id).toList());
    }

    @Test
    void beforeTheGameStartsTheCreatorChoosesAndTheRunGetsThatMissionId() {
        assertNull(selection.view(session.id(), "alice").selectedMissionId());

        selection.select(session.id(), "alice", second);

        assertEquals(second, activeRun().missionId());
        assertEquals(1, runRepository.findBySessionId(session.id()).size());
        final MissionDefinition mission = catalog.findById(second).orElseThrow();
        assertEquals(mission.initialRoomId(), state().currentRoomId(), "the game starts in the chosen mission");
        assertEquals(activeRun().id(), state().missionRunId());
    }

    @Test
    void theOtherMembersSeeTheSameChoiceButCannotChange() {
        selection.select(session.id(), "alice", second);

        final var forBob = selection.view(session.id(), "bob");
        final var forAlice = selection.view(session.id(), "alice");

        assertEquals(second, forBob.selectedMissionId());
        assertEquals(forAlice.selectedMissionId(), forBob.selectedMissionId());
        assertEquals(forAlice.runId(), forBob.runId());
        assertTrue(forBob.missions().stream().filter(m -> m.id().equals(second)).allMatch(m -> m.selected()));
        assertTrue(forAlice.canSelect());
        assertFalse(forBob.canSelect());
        assertThrows(AccessDeniedException.class, () -> selection.select(session.id(), "bob", first));
        assertEquals(second, activeRun().missionId());
    }

    @Test
    void aRunThatWasNeverPlayedIsReplacedAndNotCompleted() {
        state();
        final MissionRun unplayed = activeRun();
        assertEquals(first, unplayed.missionId());

        selection.select(session.id(), "alice", second);

        final List<MissionRun> history = runRepository.findBySessionId(session.id());
        assertEquals(1, history.size(), "no empty run is left in the history");
        assertEquals(MissionRunStatus.ACTIVE, history.get(0).status());
        assertEquals(second, history.get(0).missionId());
        assertEquals(unplayed.number(), history.get(0).number());
        assertTrue(runRepository.findById(unplayed.id()).isEmpty());
        assertTrue(games.findByMissionRunId(unplayed.id()).isEmpty(), "the game of the discarded run is removed too");
        assertEquals(catalog.findById(second).orElseThrow().initialRoomId(), state().currentRoomId());
        assertEquals(GameStatus.IN_PROGRESS, state().status());
    }

    @Test
    void aRunInProgressIsNeverCompletedByAChoiceAndKeepsItsProgress() {
        sharedState.interact(session.id(), "alice", "lab-notebook", "pickup");
        final MissionRun running = activeRun();
        final long version = state().version();

        assertThrows(IllegalStateException.class, () -> selection.select(session.id(), "alice", second));

        assertEquals(running, activeRun());
        assertEquals(MissionRunStatus.ACTIVE, activeRun().status());
        assertEquals(version, state().version());
        assertEquals(1, runRepository.findBySessionId(session.id()).size());
        assertTrue(selection.view(session.id(), "bob").inProgress());
    }

    @Test
    void choosingTheMissionThatIsAlreadyRunningChangesNothing() {
        sharedState.interact(session.id(), "alice", "lab-notebook", "pickup");
        final MissionRun running = activeRun();

        final var view = selection.select(session.id(), "alice", running.missionId());

        assertEquals(running, activeRun());
        assertEquals(running.missionId(), view.selectedMissionId());
        assertEquals(1, runRepository.findBySessionId(session.id()).size());
    }

    @Test
    void aRunWithOnlyEvidenceCountsAsPlayed() {
        state();
        journal.addEvidence(session.joinCode(), "alice", new AddEvidenceCommand("LAB_NOTEBOOK", null, null, null));

        assertThrows(IllegalStateException.class, () -> selection.select(session.id(), "alice", second));
        assertEquals(first, activeRun().missionId());
    }

    @Test
    void theSavedMissionCanBeContinued() {
        sharedState.interact(session.id(), "alice", "lab-notebook", "pickup");
        final var saved = runs.saveRun(session.id(), "alice");

        final var resumed = runs.resumeRun(session.id(), "bob");

        assertEquals(saved.missionRun().id(), resumed.missionRun().id());
        assertEquals(first, resumed.missionRun().missionId());
        assertEquals(saved.gameState().attributes(), resumed.gameState().attributes());
        assertTrue(selection.view(session.id(), "alice").inProgress());
    }

    @Test
    void afterACompletedMissionANewOneCanBeChosenAndTheOldRunStaysReadable() {
        state();
        playTheFirstMissionToTheEnd();
        final MissionRun finished = activeRun();
        assertTrue(selection.view(session.id(), "bob").completed());

        selection.select(session.id(), "alice", second);

        final List<MissionRun> history = runRepository.findBySessionId(session.id());
        assertEquals(2, history.size());
        assertEquals(finished.id(), history.get(0).id());
        assertEquals(MissionRunStatus.COMPLETED, history.get(0).status());
        assertEquals(second, history.get(1).missionId());
        assertEquals(MissionRunStatus.ACTIVE, history.get(1).status());
        assertEquals(Set.of(), state().completedPuzzleIds());
    }

    @Test
    void onlyTheCreatorOfTheSessionMayChooseAndOnlyAKnownMission() {
        assertThrows(AccessDeniedException.class, () -> selection.select(session.id(), "mallory", second));
        assertThrows(AccessDeniedException.class, () -> selection.view(session.id(), "mallory"));
        assertThrows(NoSuchElementException.class, () -> selection.select(session.id(), "alice", "no-such-mission"));
        assertThrows(IllegalArgumentException.class, () -> selection.select(session.id(), "alice", " "));
        assertThrows(IllegalArgumentException.class, () -> selection.select(session.id(), "alice", null));
        assertThrows(NoSuchElementException.class,
                () -> selection.select(java.util.UUID.randomUUID(), "alice", second));

        assertTrue(runRepository.findBySessionId(session.id()).isEmpty(), "refused choices create no run");
    }

    @Test
    void theChoiceOfOneSessionDoesNotAffectAnother() {
        final GameSession other = createService.createSession("carol");

        selection.select(session.id(), "alice", second);

        assertNull(selection.view(other.id(), "carol").selectedMissionId());
    }
}
