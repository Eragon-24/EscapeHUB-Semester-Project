package com.escapehub.gameplay.application;

/** Feedback for one action submitted to an ordered puzzle. */
public record PuzzleActionSubmissionResult(
        String puzzleId,
        String actionId,
        Status status,
        int completedActions,
        int totalActions,
        String message) {

    /** Outcome of the requested action. */
    public enum Status {
        /** The action was correct, but more actions are required. */
        ACCEPTED,
        WAITING_FOR_PLAYERS,
        /** The action was out of order and made no state change. */
        REJECTED,
        /** This action completed the whole sequence and solved the puzzle. */
        COMPLETED,
        /** The sequence had already solved this puzzle. */
        ALREADY_SOLVED
    }
}
