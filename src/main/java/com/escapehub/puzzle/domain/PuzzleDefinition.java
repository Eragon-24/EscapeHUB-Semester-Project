package com.escapehub.puzzle.domain;

import java.util.List;
import java.util.regex.Pattern;

/**
 * US-022/US-025/US-030: the configured definition of a puzzle.
 *
 * @param id stable puzzle identifier
 * @param title player-facing puzzle title
 * @param prompt the question shown to the players
 * @param solution the correct answer, checked on the server only
 * @param requiredActions actions that must be completed in order
 * @param requiredDistinctPlayers minimum number of distinct players required
 * @param dynamicAnswer whether the answer is resolved from a mission fact at runtime
 * @param routeId the mission route that provides this finding
 */
public record PuzzleDefinition(
        String id,
        String title,
        String prompt,
        String solution,
        List<String> requiredActions,
        int requiredDistinctPlayers,
        boolean dynamicAnswer,
        String routeId) {

    private static final Pattern ID = Pattern.compile("[a-z0-9-]{1,32}");

    /** Backward-compatible constructor for catalog definitions with an explicit dynamic-answer flag. */
    public PuzzleDefinition(
            final String id,
            final String title,
            final String prompt,
            final String solution,
            final List<String> requiredActions,
            final int requiredDistinctPlayers,
            final boolean dynamicAnswer) {
        this(id, title, prompt, solution, requiredActions, requiredDistinctPlayers, dynamicAnswer, "main");
    }

    /** Backward-compatible constructor for catalog definitions with static answers or actions. */
    public PuzzleDefinition(
            final String id,
            final String title,
            final String prompt,
            final String solution,
            final List<String> requiredActions,
            final int requiredDistinctPlayers) {
        this(id, title, prompt, solution, requiredActions, requiredDistinctPlayers, false);
    }

    /** Backward-compatible constructor for existing catalog definitions. */
    public PuzzleDefinition(final String id, final String prompt, final String solution) {
        this(id, id, prompt, solution, List.of(), 1);
    }

    /** Backward-compatible constructor for titled answer puzzles. */
    public PuzzleDefinition(
            final String id, final String title, final String prompt, final String solution) {
        this(id, title, prompt, solution, List.of(), 1);
    }

    /** Backward-compatible constructor for existing action sequence puzzles. */
    public PuzzleDefinition(
            final String id,
            final String title,
            final String prompt,
            final String solution,
            final List<String> requiredActions) {
        this(id, title, prompt, solution, requiredActions, 1);
    }

    /** Creates an action sequence puzzle with the default single-player requirement. */
    public PuzzleDefinition(
            final String id, final String title, final String prompt, final List<String> requiredActions) {
        this(id, title, prompt, "", requiredActions, 1);
    }

    /** Creates an action sequence puzzle with a distinct-player requirement. */
    public PuzzleDefinition(
            final String id,
            final String title,
            final String prompt,
            final List<String> requiredActions,
            final int requiredDistinctPlayers) {
        this(id, title, prompt, "", requiredActions, requiredDistinctPlayers);
    }

    /** Creates a puzzle whose answer is resolved from an application-level mission fact. */
    public static PuzzleDefinition dynamicAnswerPuzzle(
            final String id, final String title, final String prompt, final int requiredDistinctPlayers) {
        return new PuzzleDefinition(id, title, prompt, "", List.of(), requiredDistinctPlayers, true);
    }

    /** Validates the definition. */
    public PuzzleDefinition {
        if (id == null || !ID.matcher(id).matches()) {
            throw new IllegalArgumentException("Puzzle id must be 1-32 characters of a-z, 0-9 or -");
        }
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Puzzle title must not be blank");
        }
        if (prompt == null || prompt.isBlank()) {
            throw new IllegalArgumentException("Puzzle prompt must not be blank");
        }
        if (requiredActions == null) {
            throw new IllegalArgumentException("Required actions must not be null");
        }
        if (requiredDistinctPlayers < 1) {
            throw new IllegalArgumentException("Required distinct players must be at least one");
        }
        if (routeId == null || !ID.matcher(routeId).matches()) {
            throw new IllegalArgumentException("Route id must be 1-32 characters of a-z, 0-9 or -");
        }

        requiredActions = List.copyOf(requiredActions);

        if (requiredActions.isEmpty() && (solution == null || solution.isBlank()) && !dynamicAnswer) {
            throw new IllegalArgumentException("Answer puzzle solution must not be blank");
        }
        if (!requiredActions.isEmpty() && solution != null && !solution.isBlank()) {
            throw new IllegalArgumentException("Action sequence puzzles cannot have a direct answer");
        }
        if (dynamicAnswer && (!requiredActions.isEmpty() || solution != null && !solution.isBlank())) {
            throw new IllegalArgumentException("Dynamic-answer puzzles cannot have a static answer or action sequence");
        }
        for (final String action : requiredActions) {
            if (action == null || !ID.matcher(action).matches()) {
                throw new IllegalArgumentException("Puzzle actions must be 1-32 characters of a-z, 0-9 or -");
            }
        }
        if (solution == null) {
            solution = "";
        }
        title = title.trim();
    }

    /** Whether this puzzle is solved by executing its configured actions. */
    public boolean isActionSequencePuzzle() {
        return !requiredActions.isEmpty();
    }

    /** Whether the answer is resolved from a mission fact at runtime. */
    public boolean usesDynamicAnswer() {
        return dynamicAnswer;
    }
}
