package com.escapehub.puzzle.application;

import java.util.Optional;

/**
 * Application port for transformed facts used by dynamic puzzles.
 */
public interface PuzzleFactProvider {

    /**
     * Identifies the external source for snapshot diagnostics.
     */
    default String sourceName() {
        return getClass().getSimpleName();
    }

    /**
     * Finds the fact for a configured dynamic puzzle.
     *
     * @param puzzleId the puzzle identifier
     * @return the transformed clue and answer, if this provider supports the puzzle
     */
    Optional<PuzzleFact> findByPuzzleId(String puzzleId);
}
