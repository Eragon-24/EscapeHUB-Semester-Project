package com.escapehub.puzzle.application;

import java.util.Optional;
import java.util.UUID;

/** Storage port for immutable, mission-run-scoped puzzle facts. */
public interface PuzzleFactSnapshotRepository {

    /** Finds the stable snapshot for one dynamic puzzle in one run. */
    Optional<PuzzleFactSnapshot> findByRunIdAndPuzzleId(UUID missionRunId, String puzzleId);

    /** Inserts a snapshot once and returns the stored winner if another request inserted it first. */
    PuzzleFactSnapshot saveIfAbsent(PuzzleFactSnapshot snapshot);
}
