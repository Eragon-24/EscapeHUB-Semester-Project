package com.escapehub.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.escapehub.gameplay.application.DiscoveryResult;
import com.escapehub.gameplay.application.MissionCompletedException;
import com.escapehub.gameplay.application.MissionCompletionResult;
import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.GameState;
import com.escapehub.gameplay.domain.GameStatus;
import com.escapehub.gameplay.domain.RouteMap;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Scenario 1: the mission moves through its states in the right order: evidence is revealed, stages unlock and
 * the mission completes, and every step is visible to the team.
 */
class MissionStateTransitionsScenarioTest {

    private ScenarioStack stack;
    private GameSession session;

    @BeforeEach
    void setUp() {
        stack = new ScenarioStack();
        session = stack.newStartedTeam();
    }

    private List<String> missing() {
        return stack.missions.view(session.id(), "bob").missingRequirements();
    }

    private void explore(final String user, final String discoveryId) {
        final DiscoveryResult result = stack.routes.explore(
                session.id(), user, discoveryId.substring(0, discoveryId.indexOf('-')), discoveryId);
        assertEquals(DiscoveryResult.Status.DISCOVERED, result.status(), discoveryId);
    }

    @Test
    void theMissionGoesFromStartToCompletionThroughEveryExpectedState() {
        final List<String> published = stack.recordKeys(session);

        // start: nothing is revealed, nothing is unlocked
        GameState state = stack.state(session);
        assertEquals(GameStatus.IN_PROGRESS, state.status());
        assertTrue(state.activeStageIds().isEmpty());
        assertFalse(state.exitUnlocked());
        assertEquals(List.of("EXIT_UNLOCKED", "FINAL_OBJECTIVE"), missing());

        // evidence is revealed on the routes; this alone unlocks nothing
        explore("alice", "archive-logbook");
        explore("bob", "chemistry-residue");
        explore("alice", "power-fuse-box");
        state = stack.state(session);
        assertEquals(Set.of("archive-logbook", "chemistry-residue", "power-fuse-box"),
                RouteMap.laboratory().discoveredIn(state.attributes()));
        assertTrue(state.activeStageIds().isEmpty());
        assertEquals(List.of("EXIT_UNLOCKED", "FINAL_OBJECTIVE"), missing());

        // the chest provides the key, but the exit still needs the control panel and route findings
        assertEquals("ACCEPTED", stack.answers.submit(session.id(), "bob", "chest", ScenarioStack.CHEST_CODE)
                .status().name());
        state = stack.state(session);
        assertTrue(state.activeStageIds().isEmpty());
        assertFalse(state.exitUnlocked());
        assertEquals(List.of("EXIT_UNLOCKED", "FINAL_OBJECTIVE"), missing());
        assertEquals(MissionCompletionResult.Status.REQUIREMENTS_NOT_MET,
                stack.missions.complete(session.id(), "alice").outcome());

        // route findings complete the objective, but the exit remains locked until the control panel is solved
        explore("bob", "archive-drawer");
        explore("alice", "chemistry-formula");
        assertEquals(List.of("EXIT_UNLOCKED", "FINAL_OBJECTIVE"), missing());
        explore("bob", "power-security-log");
        assertEquals(List.of("EXIT_UNLOCKED"), missing());
        assertFalse(stack.state(session).exitUnlocked());

        stack.solveControlPanel(session);
        state = stack.state(session);
        assertEquals(Set.of("exit", "lab-power"), state.activeStageIds());
        assertTrue(state.exitUnlocked());
        assertEquals(List.of(), missing());
        assertEquals(GameStatus.IN_PROGRESS, state.status());

        // completion is recorded once, with a completion time
        final var completion = stack.missions.complete(session.id(), "alice");
        assertEquals(MissionCompletionResult.Status.COMPLETED, completion.outcome());
        state = stack.state(session);
        assertEquals(GameStatus.COMPLETED, state.status());
        assertNotNull(state.completedAt());
        assertEquals(MissionCompletionResult.Status.ALREADY_COMPLETED,
                stack.missions.complete(session.id(), "bob").outcome());

        // the team saw each transition, in the order in which it happened
        assertEquals(List.of(
                "progress.routes.archive-logbook", "progress.routes.chemistry-residue",
                "progress.routes.power-fuse-box",
                "progress.puzzles.chest", "progress.items.LAB_KEY",
                "progress.routes.archive-drawer", "progress.routes.chemistry-formula",
                "progress.routes.power-security-log", "progress.objective.final",
                "progress.puzzleActions.control-panel", "progress.puzzleActions.control-panel.actionPlayers.0",
                "progress.puzzleActions.control-panel.contributors",
                "progress.puzzleActions.control-panel", "progress.puzzleActions.control-panel.actionPlayers.1",
                "progress.puzzleActions.control-panel.contributors",
                "progress.puzzleActions.control-panel", "progress.puzzleActions.control-panel.actionPlayers.2",
                "progress.puzzles.control-panel",
                "progress.stages.exit", "game.exitUnlocked", "progress.stages.lab-power",
                "game.status"), published);
    }

    @Test
    void aSecondStageUnlocksIndependentlyOfTheExit() {
        stack.actions.submit(session.id(), "alice", "control-panel", "switch-on");
        stack.actions.submit(session.id(), "bob", "control-panel", "turn-valve");
        stack.actions.submit(session.id(), "alice", "control-panel", "inspect");

        final GameState state = stack.state(session);

        assertEquals(Set.of("lab-power"), state.activeStageIds());
        assertFalse(state.exitUnlocked());
        assertEquals(List.of("EXIT_UNLOCKED", "FINAL_OBJECTIVE"), missing());
    }

    @Test
    void afterTheCompletionTheStateIsFrozenButStillReadable() {
        stack.answers.submit(session.id(), "alice", "chest", ScenarioStack.CHEST_CODE);
        stack.solveControlPanel(session);
        for (final String id : List.of("archive-logbook", "chemistry-residue", "power-fuse-box",
                "archive-drawer", "chemistry-formula", "power-security-log")) {
            explore("alice", id);
        }
        stack.missions.complete(session.id(), "alice");
        final GameState completed = stack.state(session);
        assertNotNull(completed.completedAt());

        assertThrows(MissionCompletedException.class, () -> stack.gameStates.changeRoom(
                session.joinCode(), "bob", "somewhere-else"));
        assertThrows(MissionCompletedException.class, () -> stack.routes.explore(
                session.id(), "bob", "archive", "archive-logbook"));

        assertEquals(completed, stack.state(session));
        assertTrue(stack.missions.view(session.id(), "bob").missingRequirements().isEmpty());
    }
}
