package com.escapehub.puzzle.domain;

import java.util.List;
import java.util.regex.Pattern;

/**
 * US-022/US-025: the configured definition of a puzzle, with either a server-side answer or an ordered action list.
 * The answer and required action order never leave the server.
 *
 * @param id stable puzzle identifier, for example {@code chest}
 * @param title player-facing puzzle title
 * @param prompt the question shown to the players
 * @param solution the correct answer, checked on the server only (empty for action sequence puzzles)
 * @param requiredActions actions that must be completed in order; empty for answer puzzles
 */
public record PuzzleDefinition(
        String id, String title, String prompt, String solution, List<String> requiredActions) {

    private static final Pattern ID = Pattern.compile("[a-z0-9-]{1,32}");

    /**
     * Backward-compatible constructor for existing catalog definitions.
     */
    public PuzzleDefinition(final String id, final String prompt, final String solution) {
        this(id, id, prompt, solution, List.of());
    }

    /** Backward-compatible constructor for titled answer puzzles. */
    public PuzzleDefinition(final String id, final String title, final String prompt, final String solution) {
        this(id, title, prompt, solution, List.of());
    }

    /** Creates an action sequence puzzle without a directly submit-able answer. */
    public PuzzleDefinition(
            final String id, final String title, final String prompt, final List<String> requiredActions) {
        this(id, title, prompt, "", requiredActions);
    }

    /**
     * Validates the definition.
     */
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
        requiredActions = List.copyOf(requiredActions);
        if (requiredActions.isEmpty() && (solution == null || solution.isBlank())) {
            throw new IllegalArgumentException("Answer puzzle solution must not be blank");
        }
        if (!requiredActions.isEmpty() && solution != null && !solution.isBlank()) {
            throw new IllegalArgumentException("Action sequence puzzles cannot have a direct answer");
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
}
