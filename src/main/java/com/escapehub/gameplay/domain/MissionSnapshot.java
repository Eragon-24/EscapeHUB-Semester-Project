package com.escapehub.gameplay.domain;

import com.escapehub.evidence.domain.EvidenceEntry;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Complete restorable state of an active mission run.
 */
public record MissionSnapshot(
        MissionRun missionRun,
        GameState gameState,
        List<EvidenceEntry> evidence,
        Instant savedAt) {

    public MissionSnapshot {
        Objects.requireNonNull(missionRun, "Mission run must not be null");
        Objects.requireNonNull(gameState, "Game state must not be null");
        evidence = List.copyOf(Objects.requireNonNull(evidence, "Evidence must not be null"));
        Objects.requireNonNull(savedAt, "Save time must not be null");
        if (!missionRun.id().equals(gameState.missionRunId())
                || !missionRun.sessionId().equals(gameState.sessionId())) {
            throw new IllegalArgumentException("Mission run and game state must belong together");
        }
    }
}
