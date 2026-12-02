package com.escapehub.puzzle.application;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import org.springframework.stereotype.Service;

/**
 * Captures and reuses puzzle-critical facts for the lifetime of a mission run.
 */
@Service
public class PuzzleFactSnapshotService {

    private final PuzzleFactProvider facts;
    private final Clock clock;
    private final ConcurrentMap<SnapshotKey, PuzzleFactSnapshot> snapshots = new ConcurrentHashMap<>();

    /**
     * Creates the snapshot boundary.
     */
    public PuzzleFactSnapshotService(final PuzzleFactProvider facts, final Clock clock) {
        this.facts = facts;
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
        final SnapshotKey key = new SnapshotKey(missionRunId, normalizedPuzzleId);
        return Optional.ofNullable(snapshots.computeIfAbsent(key, ignored -> facts.findByPuzzleId(normalizedPuzzleId)
                .map(fact -> new PuzzleFactSnapshot(
                        missionRunId, normalizedPuzzleId, fact, facts.sourceName(), clock.instant()))
                .orElse(null)));
    }

    private record SnapshotKey(UUID missionRunId, String puzzleId) {
    }
}
