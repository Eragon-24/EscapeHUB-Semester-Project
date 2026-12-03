package com.escapehub.puzzle.application;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

/**
 * Captures and reuses puzzle-critical facts for the lifetime of a mission run.
 */
@Service
public class PuzzleFactSnapshotService {

    private final PuzzleFactProvider facts;
    private final PuzzleFactSnapshotRepository snapshots;
    private final Clock clock;

    public PuzzleFactSnapshotService(
            @Qualifier("puzzleFactProvider") final PuzzleFactProvider facts,
            final PuzzleFactSnapshotRepository snapshots,
            final Clock clock) {
        this.facts = facts;
        this.snapshots = snapshots;
        this.clock = clock;
    }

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