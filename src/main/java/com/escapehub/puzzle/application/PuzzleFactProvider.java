package com.escapehub.puzzle.application;

import java.util.Optional;

/** Application port for transformed facts used by dynamic puzzles. */
public interface PuzzleFactProvider {

    /** Identifies the external source for snapshot diagnostics. */
    default String sourceName() {
        return getClass().getSimpleName();
    }

    /** Finds the fact for a configured dynamic puzzle. */
    Optional<PuzzleFact> findByPuzzleId(String puzzleId);
}