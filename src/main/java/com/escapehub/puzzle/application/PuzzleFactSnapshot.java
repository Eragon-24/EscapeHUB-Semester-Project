package com.escapehub.puzzle.application;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Puzzle-critical external data captured for one mission run.
 */
public record PuzzleFactSnapshot(
        UUID missionRunId,
        String puzzleId,
        PuzzleFact fact,
        String source,
        Instant capturedAt) {

    /**
     * Validates the execution-scoped snapshot metadata.
     */
    public PuzzleFactSnapshot {
        Objects.requireNonNull(missionRunId, "Mission run id must not be null");
        if (puzzleId == null || puzzleId.isBlank()) {
            throw new IllegalArgumentException("Puzzle id must not be blank");
        }
        Objects.requireNonNull(fact, "Puzzle fact must not be null");
        if (source == null || source.isBlank()) {
            throw new IllegalArgumentException("Snapshot source must not be blank");
        }
        Objects.requireNonNull(capturedAt, "Capture time must not be null");
        puzzleId = puzzleId.trim();
        source = source.trim();
    }
}
