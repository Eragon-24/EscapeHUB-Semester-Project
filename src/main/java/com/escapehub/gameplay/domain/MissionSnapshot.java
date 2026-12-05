package com.escapehub.gameplay.domain;

import com.escapehub.evidence.domain.EvidenceEntry;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Complete restorable state of an active mission run.
 */
public record MissionSnapshot(
        GameState gameState,
        List<EvidenceEntry> evidence,
        Instant savedAt) {

    public MissionSnapshot {
        Objects.requireNonNull(gameState, "Game state must not be null");
        evidence = List.copyOf(Objects.requireNonNull(evidence, "Evidence must not be null"));
        Objects.requireNonNull(savedAt, "Save time must not be null");
    }
}
