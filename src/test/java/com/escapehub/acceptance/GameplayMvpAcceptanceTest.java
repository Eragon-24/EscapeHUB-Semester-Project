package com.escapehub.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.escapehub.evidence.application.AddEvidenceCommand;
import com.escapehub.evidence.application.DuplicateEvidenceException;
import com.escapehub.evidence.application.JournalService;
import com.escapehub.evidence.domain.EvidenceEntry;
import com.escapehub.gameplay.application.BranchRouteService;
import com.escapehub.gameplay.application.CreateGameSessionService;
import com.escapehub.gameplay.application.DiscoveryResult;
import com.escapehub.gameplay.application.GameStateService;
import com.escapehub.gameplay.application.JoinGameSessionService;
import com.escapehub.gameplay.application.MissionCompletionResult;
import com.escapehub.gameplay.application.MissionCompletionService;
import com.escapehub.gameplay.application.MissionSelectionService;
import com.escapehub.gameplay.application.PuzzleActionSubmissionResult;
import com.escapehub.gameplay.application.PuzzleSubmissionResult;
import com.escapehub.gameplay.application.SharedStateService;
import com.escapehub.gameplay.application.SubmitPuzzleActionService;
import com.escapehub.gameplay.application.SubmitPuzzleAnswerService;
import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.GameState;
import com.escapehub.gameplay.domain.GameStatus;
import com.escapehub.mission.application.MissionCatalog;
import com.escapehub.mission.domain.MissionDefinition;
import com.escapehub.puzzle.application.PuzzleCatalog;
import com.escapehub.puzzle.application.PuzzleFactProvider;
import com.escapehub.puzzle.application.RoomPuzzleResolver;
import com.escapehub.puzzle.domain.PuzzleDefinition;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * US-056: acceptance of the complete gameplay MVP (requirements 3, 4, 5 and 9) with both configured missions.
 *
 * <p>Nothing here re-implements or replaces the checks of US-042 to US-045. The test starts the real application
 * context, so both missions come from {@code application.yml}, and a team of two players uses the same services the
 * web layer uses: the creator selects the mission, both players explore, solve and fill in the journal, and the
 * mission is completed. The external fact source is replaced, so no live API is called.</p>
 */
@SpringBootTest
class GameplayMvpAcceptanceTest {

    private static final String LABORATORY = "laboratory";
    private static final String SEALED_ARCHIVE = "sealed-archive";
    private static final String CREATOR = "alice";
    private static final String PLAYER = "bob";

    /** Archive and chemistry routes first, the chest early, the power route last. */
    private static final List<String> ARCHIVE_ROUTE_FIRST = List.of(
            "chest", "archive-logbook", "chemistry-residue", "archive-drawer", "chemistry-formula",
            "power-fuse-box", "power-security-log", "control-panel");

    /** Power route and the cooperative puzzle first, the chest only near the end. */
    private static final List<String> POWER_ROUTE_FIRST = List.of(
            "power-fuse-box", "locked:power-security-log", "control-panel", "chemistry-residue",
            "locked:archive-drawer", "archive-logbook", "chemistry-formula", "archive-drawer", "chest",
            "power-security-log");

    @Autowired
    private CreateGameSessionService createSession;

    @Autowired
    private JoinGameSessionService joinSession;

    @Autowired
    private MissionSelectionService selection;

    @Autowired
    private MissionCatalog missions;

    @Autowired
    private PuzzleCatalog puzzles;

    @Autowired
    private RoomPuzzleResolver roomPuzzles;

    @Autowired
    private SharedStateService sharedState;

    @Autowired
    private GameStateService gameStates;

    @Autowired
    private BranchRouteService routes;

    @Autowired
    private SubmitPuzzleAnswerService answers;

    @Autowired
    private SubmitPuzzleActionService actions;

    @Autowired
    private MissionCompletionService completion;

    @Autowired
    private JournalService journal;

    @MockitoBean(name = "puzzleFactProvider")
    private PuzzleFactProvider facts;

    @BeforeEach
    void setUp() {
        Mockito.when(facts.sourceName()).thenReturn("US-056 acceptance provider");
    }

    // ---- AC1, AC2, AC5, AC6, AC7: the shape of the main mission as it is configured and offered ----

    @Test
    void theMainMissionHasThreeRoutesTheRequiredPuzzlesAndAFinalStepAcrossRoutes() {
        final MissionDefinition laboratory = missions.findById(LABORATORY).orElseThrow();

        assertTrue(laboratory.routeMap().routes().size() >= 3, "AC1: at least three routes");

        final GameSession team = newTeamPlaying(LABORATORY);
        final List<PuzzleDefinition> offered = roomPuzzles.findFor(state(team, PLAYER));
        assertTrue(offered.size() >= 4, "AC2: at least four puzzles in the room, found " + offered.size());
        assertTrue(offered.stream().anyMatch(p -> p.isActionSequencePuzzle() && p.requiredActions().size() >= 2),
                "AC6: an ordered-action puzzle");
        assertTrue(offered.stream().anyMatch(p -> p.requiredDistinctPlayers() >= 2),
                "AC7: a puzzle that needs two different players");

        final MissionDefinition.Stage exit = laboratory.stages().stream()
                .filter(MissionDefinition.Stage::unlocksExit).findFirst().orElseThrow();
        final Set<String> routesOfTheFinalStep = exit.requiredDiscoveryIds().stream()
                .map(id -> laboratory.routeMap().routeIdForDiscovery(id).orElseThrow())
                .collect(Collectors.toSet());
        assertTrue(routesOfTheFinalStep.size() >= 2, "AC5: the final step needs findings of different routes");
    }

    @Test
    void fourDifferentPuzzlesOfTheMainMissionCanReallyBeSolvedInTheGame() {
        final GameSession team = newTeamPlaying(LABORATORY);

        assertEquals(PuzzleSubmissionResult.Status.REJECTED, answer(team, PLAYER, "chest", "000000"));
        assertEquals(PuzzleSubmissionResult.Status.ACCEPTED, answer(team, PLAYER, "chest", "483920"));
        assertEquals(PuzzleSubmissionResult.Status.ACCEPTED, answer(team, CREATOR, "element-sequence", "1678"));
        assertEquals(PuzzleSubmissionResult.Status.ACCEPTED, answer(team, PLAYER, "historical-images", "8226"));
        assertEquals(PuzzleSubmissionResult.Status.ACCEPTED, answer(team, CREATOR, "caesar-secret", "SECRET"));
        solveControlPanel(team);

        assertTrue(state(team, CREATOR).completedPuzzleIds().containsAll(
                Set.of("chest", "element-sequence", "historical-images", "caesar-secret", "control-panel")));
    }

    // ---- AC3: the same mission is completed through two different orders ----

    @Test
    void theMainMissionIsCompletedThroughTwoDifferentExplorationOrders() {
        final List<String> first = playToCompletion(newTeamPlaying(LABORATORY), ARCHIVE_ROUTE_FIRST);
        final List<String> second = playToCompletion(newTeamPlaying(LABORATORY), POWER_ROUTE_FIRST);

        assertNotEquals(first, second, "the two teams discovered the findings in a different order");
        assertEquals(Set.copyOf(first), Set.copyOf(second), "and still made the same findings");
    }

    // ---- AC5: the final step really waits for the findings of every required route ----

    @Test
    void theExitStaysLockedUntilTheFindingOfTheLastRequiredRouteIsMade() {
        final GameSession team = newTeamPlaying(LABORATORY);
        final List<String> allButThePowerFinding = ARCHIVE_ROUTE_FIRST.stream()
                .filter(step -> !"power-security-log".equals(step))
                .toList();
        play(team, allButThePowerFinding);

        assertTrue(state(team, CREATOR).completedPuzzleIds().containsAll(Set.of("chest", "control-panel")));
        assertFalse(state(team, CREATOR).exitUnlocked(), "the archive route alone does not open the exit");
        assertEquals(MissionCompletionResult.Status.REQUIREMENTS_NOT_MET,
                completion.complete(team.id(), CREATOR).outcome());

        assertEquals(DiscoveryResult.Status.DISCOVERED, explore(team, PLAYER, "power-security-log").status());
        assertTrue(state(team, CREATOR).exitUnlocked());
        assertEquals(MissionCompletionResult.Status.COMPLETED, completion.complete(team.id(), PLAYER).outcome());
    }

    // ---- AC6, AC7: ordered actions and the contribution of two different users ----

    @Test
    void theOrderedPuzzleNeedsTheRightOrderAndASecondPlayer() {
        final GameSession team = newTeamPlaying(LABORATORY);

        assertEquals(PuzzleActionSubmissionResult.Status.REJECTED, act(team, CREATOR, "turn-valve"));
        assertEquals(PuzzleActionSubmissionResult.Status.ACCEPTED, act(team, CREATOR, "switch-on"));
        assertEquals(PuzzleActionSubmissionResult.Status.REJECTED, act(team, CREATOR, "inspect"));
        assertEquals(PuzzleActionSubmissionResult.Status.ACCEPTED, act(team, CREATOR, "turn-valve"));
        assertEquals(PuzzleActionSubmissionResult.Status.WAITING_FOR_PLAYERS, act(team, CREATOR, "inspect"));
        assertFalse(state(team, PLAYER).completedPuzzleIds().contains("control-panel"),
                "one player alone cannot solve it");

        assertEquals(PuzzleActionSubmissionResult.Status.COMPLETED, act(team, PLAYER, "inspect"));
        assertTrue(state(team, CREATOR).completedPuzzleIds().contains("control-panel"));
        assertTrue(state(team, CREATOR).activeStageIds().contains("lab-power"));
    }

    // ---- AC4: the shared journal ----

    @Test
    void theJournalIsSharedByTheTeamAndBelongsToItsMissionRun() {
        final GameSession team = newTeamPlaying(LABORATORY);
        final GameSession otherTeam = newTeamPlaying(LABORATORY, "carol", "dave");
        final UUID run = state(team, CREATOR).missionRunId();

        journal.addEvidence(team.joinCode(), CREATOR, new AddEvidenceCommand("LAB_NOTEBOOK", null, null, null));
        journal.addEvidence(team.joinCode(), PLAYER, new AddEvidenceCommand("CHEMICAL_FORMULA", null, null, null));

        final List<EvidenceEntry> seenByCreator = journal.viewJournal(team.joinCode(), CREATOR, null);
        final List<EvidenceEntry> seenByPlayer = journal.viewJournal(team.joinCode(), PLAYER, null);
        assertEquals(Set.of("LAB_NOTEBOOK", "CHEMICAL_FORMULA"), evidenceIds(seenByCreator));
        assertEquals(seenByCreator, seenByPlayer, "both players see the same entries");
        assertTrue(seenByCreator.stream().allMatch(entry -> run.equals(entry.missionRunId())));

        assertThrows(DuplicateEvidenceException.class, () -> journal.addEvidence(
                team.joinCode(), PLAYER, new AddEvidenceCommand("LAB_NOTEBOOK", null, null, null)));
        assertEquals(2, journal.viewJournal(team.joinCode(), PLAYER, null).size());

        assertTrue(journal.viewJournal(otherTeam.joinCode(), "carol", null).isEmpty(),
                "another team does not see these entries");
        assertThrows(SecurityException.class, () -> journal.viewJournal(team.joinCode(), "carol", null));
    }

    // ---- AC8, AC9: the second mission through the same mechanisms, chosen by the same team ----

    @Test
    void theSameTeamChoosesAndCompletesTheSecondMissionAfterTheFirstWithTheSameEngine() {
        final GameSession team = newTeamPlaying(LABORATORY);
        journal.addEvidence(team.joinCode(), PLAYER, new AddEvidenceCommand("LAB_NOTEBOOK", null, null, null));
        playToCompletion(team, ARCHIVE_ROUTE_FIRST);
        final UUID laboratoryRun = state(team, CREATOR).missionRunId();

        final MissionSelectionService.SelectionView chosen = selection.select(team.id(), CREATOR, SEALED_ARCHIVE);
        assertEquals(SEALED_ARCHIVE, chosen.selectedMissionId());
        assertEquals(2, chosen.runNumber());
        assertEquals(SEALED_ARCHIVE, selection.view(team.id(), PLAYER).selectedMissionId(),
                "the other player sees the creator's choice");

        final GameState start = state(team, PLAYER);
        assertNotEquals(laboratoryRun, start.missionRunId());
        assertEquals("archive-lobby", start.currentRoomId());
        assertEquals(GameStatus.IN_PROGRESS, start.status());
        assertTrue(start.completedPuzzleIds().isEmpty());
        assertTrue(journal.viewJournal(team.joinCode(), PLAYER, null).isEmpty(), "a new run starts a new journal");
        assertEquals(1, journal.viewJournal(team.id(), laboratoryRun, PLAYER, null).size(),
                "the journal of the first run is kept");

        assertEquals(DiscoveryResult.Status.DISCOVERED, explore(team, CREATOR, "records-index").status());
        assertEquals(DiscoveryResult.Status.LOCKED, explore(team, PLAYER, "records-sealed-file").status());
        assertEquals(PuzzleSubmissionResult.Status.ACCEPTED, answer(team, PLAYER, "vault-door-code", "7391"));
        assertEquals(DiscoveryResult.Status.DISCOVERED, explore(team, PLAYER, "records-sealed-file").status());

        gameStates.changeRoom(team.joinCode(), CREATOR, "records-hall");
        assertEquals(DiscoveryResult.Status.DISCOVERED, explore(team, CREATOR, "restoration-damage").status());
        assertFalse(state(team, CREATOR).exitUnlocked(), "the second mission also waits for both routes");
        assertEquals(MissionCompletionResult.Status.REQUIREMENTS_NOT_MET,
                completion.complete(team.id(), CREATOR).outcome());
        assertEquals(PuzzleSubmissionResult.Status.ACCEPTED, answer(team, CREATOR, "seal-riddle", "seal"));
        assertTrue(explore(team, PLAYER, "restoration-seal-mark").objectiveCompleted());

        final MissionCompletionService.Completion done = completion.complete(team.id(), CREATOR);
        assertEquals(MissionCompletionResult.Status.COMPLETED, done.outcome());
        assertEquals(GameStatus.COMPLETED, done.mission().status());
        assertTrue(selection.view(team.id(), PLAYER).completed());
    }

    @Test
    void theSecondMissionIsOnlyConfigurationForTheExistingEngine() {
        final MissionDefinition archive = missions.findById(SEALED_ARCHIVE).orElseThrow();

        assertTrue(missions.findAll().stream().map(MissionDefinition::id).toList()
                .containsAll(List.of(LABORATORY, SEALED_ARCHIVE)));
        assertTrue(archive.routeMap().routes().size() >= 2);
        archive.rooms().stream()
                .flatMap(room -> room.puzzleIds().stream())
                .forEach(id -> assertTrue(puzzles.findById(id).isPresent(),
                        "puzzle " + id + " is served by the shared puzzle catalog"));
        final MissionDefinition.Stage exit = archive.stages().stream()
                .filter(MissionDefinition.Stage::unlocksExit).findFirst().orElseThrow();
        assertEquals(2, exit.requiredDiscoveryIds().stream()
                .map(id -> archive.routeMap().routeIdForDiscovery(id).orElseThrow())
                .distinct().count());
    }

    // ---- helpers ----

    private GameSession newTeamPlaying(final String missionId) {
        return newTeamPlaying(missionId, CREATOR, PLAYER);
    }

    /** A team of two players whose creator selected the mission through the mission selection, as in the UI. */
    private GameSession newTeamPlaying(final String missionId, final String creator, final String player) {
        final GameSession session = createSession.createSession(creator);
        joinSession.joinSession(session.joinCode(), player);
        final MissionSelectionService.SelectionView view = selection.select(session.id(), creator, missionId);
        assertEquals(missionId, view.selectedMissionId());
        assertEquals(missionId, selection.view(session.id(), player).selectedMissionId());
        sharedState.interact(session.id(), player, firstItemOf(missionId), "pickup");
        return session;
    }

    private String firstItemOf(final String missionId) {
        final MissionDefinition mission = missions.findById(missionId).orElseThrow();
        return mission.rooms().stream()
                .filter(room -> room.id().equals(mission.initialRoomId()))
                .map(MissionDefinition.Room::items)
                .map(Map::keySet)
                .flatMap(Set::stream)
                .findFirst()
                .orElseThrow();
    }

    /** Plays the steps, completes the mission and returns the order in which the findings were made. */
    private List<String> playToCompletion(final GameSession team, final List<String> steps) {
        final List<String> findings = play(team, steps);
        assertTrue(state(team, CREATOR).exitUnlocked());
        final MissionCompletionService.Completion done = completion.complete(team.id(), CREATOR);
        assertEquals(MissionCompletionResult.Status.COMPLETED, done.outcome());
        assertEquals(GameStatus.COMPLETED, state(team, PLAYER).status());
        return findings;
    }

    /**
     * A step is a discovery id, {@code chest}, {@code control-panel} or {@code locked:<discovery>} for a discovery
     * that must still be refused. The players take turns, and the mission may not be completed before the end.
     */
    private List<String> play(final GameSession team, final List<String> steps) {
        final List<String> findings = new ArrayList<>();
        for (int i = 0; i < steps.size(); i++) {
            final String step = steps.get(i);
            final String user = i % 2 == 0 ? CREATOR : PLAYER;
            if ("chest".equals(step)) {
                assertEquals(PuzzleSubmissionResult.Status.ACCEPTED, answer(team, user, "chest", "483920"));
            } else if ("control-panel".equals(step)) {
                solveControlPanel(team);
            } else if (step.startsWith("locked:")) {
                assertEquals(DiscoveryResult.Status.LOCKED,
                        explore(team, user, step.substring("locked:".length())).status(), step);
            } else {
                assertEquals(DiscoveryResult.Status.DISCOVERED, explore(team, user, step).status(), step);
                findings.add(step);
            }
            if (i < steps.size() - 1) {
                assertEquals(MissionCompletionResult.Status.REQUIREMENTS_NOT_MET,
                        completion.complete(team.id(), user).outcome(), "completed too early at " + step);
            }
        }
        return findings;
    }

    private void solveControlPanel(final GameSession team) {
        assertEquals(PuzzleActionSubmissionResult.Status.ACCEPTED, act(team, CREATOR, "switch-on"));
        assertEquals(PuzzleActionSubmissionResult.Status.ACCEPTED, act(team, PLAYER, "turn-valve"));
        assertEquals(PuzzleActionSubmissionResult.Status.COMPLETED, act(team, CREATOR, "inspect"));
    }

    private DiscoveryResult explore(final GameSession team, final String user, final String discoveryId) {
        final String routeId = missions.findAll().stream()
                .map(mission -> mission.routeMap().routeIdForDiscovery(discoveryId))
                .flatMap(Optional::stream)
                .findFirst()
                .orElseThrow();
        return routes.explore(team.id(), user, routeId, discoveryId);
    }

    private PuzzleSubmissionResult.Status answer(
            final GameSession team, final String user, final String puzzleId, final String value) {
        return answers.submit(team.id(), user, puzzleId, value).status();
    }

    private PuzzleActionSubmissionResult.Status act(final GameSession team, final String user, final String action) {
        return actions.submit(team.id(), user, "control-panel", action).status();
    }

    private GameState state(final GameSession team, final String user) {
        return sharedState.snapshot(team.id(), user);
    }

    private static Set<String> evidenceIds(final List<EvidenceEntry> entries) {
        return entries.stream().map(EvidenceEntry::evidenceId).collect(Collectors.toSet());
    }
}
