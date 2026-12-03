package com.escapehub.puzzle.application;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Captures and reuses puzzle-critical facts for the lifetime of a mission run.
 */
@Service
public class PuzzleFactSnapshotService {

    private final PuzzleFactProvider facts;
    private final PuzzleFactSnapshotRepository snapshots;
    private final Clock clock;

    /**
     * Creates the snapshot boundary.
     */
    public PuzzleFactSnapshotService(
            final PuzzleFactProvider facts, final PuzzleFactSnapshotRepository snapshots, final Clock clock) {
        this.facts = facts;
        this.snapshots = snapshots;
        this.clock = clock;
    }

    /**
     * Gets the immutable fact for a puzzle in a mission run, capturing it only on first access.
     *
     * @param missionRunId the execution that owns the snapshot
     * @param puzzleId     the dynamic puzzle
     * @return the stable snapshot, if the provider supports the puzzle
     */
    public Optional<PuzzleFactSnapshot> snapshotFor(final UUID missionRunId, final String puzzleId) {
        if (missionRunId == null) {
            throw new IllegalArgumentException("Mission run id must not be null");
        }
        if (puzzleId == null || puzzleId.isBlank()) {
            throw new IllegalArgumentException("Puzzle id must not be blank");
        }
        final String normalizedPuzzleId = puzzleId.trim();
        final Optional<PuzzleFactSnapshot> existing = snapshots.findByRunIdAndPuzzleId(
                missionRunId, normalizedPuzzleId);
        if (existing.isPresent()) {
            return existing;
        }
        return facts.findByPuzzleId(normalizedPuzzleId)
                .map(fact -> snapshots.saveIfAbsent(new PuzzleFactSnapshot(
                        missionRunId, normalizedPuzzleId, fact, facts.sourceName(), clock.instant())));
    }
}
