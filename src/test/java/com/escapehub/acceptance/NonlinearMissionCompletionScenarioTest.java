package com.escapehub.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.escapehub.gameplay.application.DiscoveryResult;
import com.escapehub.gameplay.application.MissionCompletionResult;
import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.GameState;
import com.escapehub.gameplay.domain.GameStatus;
import com.escapehub.gameplay.domain.RouteMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Scenario 2: the same mission can be completed by at least two different orders of exploration, and every order
 * ends in the same completed mission. Steps that are tried too early must be refused without harming the run.
 *
 * <p>A step is the id of a discovery, {@code chest} for the chest puzzle, {@code locked:<id>} for a discovery that
 * must still be refused, or {@code too-early} for a completion that must still be refused. Steps alternate between
 * the two players.</p>
 */
class NonlinearMissionCompletionScenarioTest {

    static final List<String> CHEST_FIRST = List.of(
            "chest", "archive-logbook", "chemistry-residue", "power-fuse-box",
            "archive-drawer", "chemistry-formula", "power-security-log");

    static final List<String> ROUTES_FIRST_CHEST_LAST = List.of(
            "archive-logbook", "locked:archive-drawer", "power-fuse-box", "chemistry-residue",
            "archive-drawer", "too-early", "chemistry-formula", "too-early", "chest", "power-security-log");

    static final List<String> POWER_ROUTE_FIRST_CHEST_IN_THE_MIDDLE = List.of(
            "power-fuse-box", "locked:power-security-log", "chemistry-residue", "too-early",
            "archive-logbook", "chemistry-formula", "archive-drawer", "chest", "power-security-log");

    static Stream<List<String>> orders() {
        return Stream.of(CHEST_FIRST, ROUTES_FIRST_CHEST_LAST, POWER_ROUTE_FIRST_CHEST_IN_THE_MIDDLE);
    }

    /** What must be the same, whatever the order was; the version and the times legitimately differ. */
    private record Outcome(
            GameStatus status,
            Set<String> completedPuzzles,
            Set<String> activeStages,
            boolean exitUnlocked,
            Set<String> discoveries,
            String objective) {

        static Outcome of(final GameState state) {
            return new Outcome(state.status(), state.completedPuzzleIds(), state.activeStageIds(),
                    state.exitUnlocked(), RouteMap.laboratory().discoveredIn(state.attributes()),
                    Map.copyOf(state.attributes()).get(RouteMap.OBJECTIVE_KEY));
        }
    }

    private Outcome play(final ScenarioStack stack, final GameSession session, final List<String> order) {
        for (int i = 0; i < order.size(); i++) {
            final String step = order.get(i);
            final String user = i % 2 == 0 ? "alice" : "bob";
            if ("chest".equals(step)) {
                assertEquals("ACCEPTED",
                        stack.answers.submit(session.id(), user, "chest", ScenarioStack.CHEST_CODE).status().name());
            } else if ("too-early".equals(step)) {
                assertEquals(MissionCompletionResult.Status.REQUIREMENTS_NOT_MET,
                        stack.missions.complete(session.id(), user).outcome(), "step " + i);
            } else if (step.startsWith("locked:")) {
                final String id = step.substring("locked:".length());
                assertEquals(DiscoveryResult.Status.LOCKED, stack.routes.explore(
                        session.id(), user, id.substring(0, id.indexOf('-')), id).status(), "step " + i);
            } else {
                assertEquals(DiscoveryResult.Status.DISCOVERED, stack.routes.explore(
                        session.id(), user, step.substring(0, step.indexOf('-')), step).status(), step);
            }
        }
        stack.solveControlPanel(session);
        assertEquals(MissionCompletionResult.Status.COMPLETED,
                stack.missions.complete(session.id(), "alice").outcome());
        return Outcome.of(stack.state(session));
    }

    @ParameterizedTest
    @MethodSource("orders")
    void everyOrderCompletesTheMission(final List<String> order) {
        final ScenarioStack stack = new ScenarioStack();
        final GameSession session = stack.newStartedTeam();

        final Outcome outcome = play(stack, session, order);

        assertEquals(GameStatus.COMPLETED, outcome.status());
        assertEquals(Set.of("chest", "control-panel"), outcome.completedPuzzles());
        assertEquals(Set.of("exit", "lab-power"), outcome.activeStages());
        assertTrue(outcome.exitUnlocked());
        assertEquals(6, outcome.discoveries().size());
        assertEquals("true", outcome.objective());
    }

    @Test
    void theOrdersReallyDifferAndStillEndInTheSameMission() {
        final List<Outcome> outcomes = new java.util.ArrayList<>();
        final List<List<String>> sequences = new java.util.ArrayList<>();
        for (final List<String> order : orders().toList()) {
            final ScenarioStack stack = new ScenarioStack();
            final GameSession session = stack.newStartedTeam();
            final List<String> published = stack.recordKeys(session);
            outcomes.add(play(stack, session, order));
            sequences.add(List.copyOf(published));
        }

        assertEquals(outcomes.get(0), outcomes.get(1));
        assertEquals(outcomes.get(0), outcomes.get(2));
        assertNotEquals(sequences.get(0), sequences.get(1));
        assertNotEquals(sequences.get(0), sequences.get(2));
        assertNotEquals(sequences.get(1), sequences.get(2));
        assertEquals(Set.copyOf(sequences.get(0)), Set.copyOf(sequences.get(1)),
                "different order, but the same things happened");
    }

    @Test
    void aRefusedStepDoesNotChangeTheRun() {
        final ScenarioStack stack = new ScenarioStack();
        final GameSession session = stack.newStartedTeam();
        final GameState before = stack.state(session);
        final List<String> published = stack.recordKeys(session);

        stack.routes.explore(session.id(), "alice", "archive", "archive-drawer");
        stack.missions.complete(session.id(), "bob");

        assertEquals(before, stack.state(session));
        assertTrue(published.isEmpty());
    }
}
