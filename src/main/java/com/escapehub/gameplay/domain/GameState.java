package com.escapehub.gameplay.domain;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * The stored progress of one mission run.
 *
 * @param completedAt when the mission was completed (US-038); {@code null} while it is in progress
 */
public record GameState(
        UUID sessionId,
        UUID missionRunId,
        String currentRoomId,
        GameStatus status,
        Map<String, String> attributes,
        Set<String> completedPuzzleIds,
        Set<ItemType> collectedItems,
        boolean exitUnlocked,
        long version,
        Set<String> activeStageIds,
        Instant completedAt) {

    public GameState {
        Objects.requireNonNull(sessionId, "Session id must not be null");
        Objects.requireNonNull(missionRunId, "Mission run id must not be null");
        Objects.requireNonNull(currentRoomId, "Room id must not be null");
        Objects.requireNonNull(status, "Status must not be null");
        attributes = Map.copyOf(attributes);
        completedPuzzleIds = Set.copyOf(completedPuzzleIds);
        collectedItems = Set.copyOf(collectedItems);
        activeStageIds = Set.copyOf(activeStageIds);
        if ((status == GameStatus.COMPLETED) != (completedAt != null)) {
            throw new IllegalArgumentException("Only a completed mission has a completion time");
        }
    }

    /**
     * A state of a mission that is still in progress (US-038).
     */
    public GameState(
            final UUID sessionId,
            final UUID missionRunId,
            final String currentRoomId,
            final GameStatus status,
            final Map<String, String> attributes,
            final Set<String> completedPuzzleIds,
            final Set<ItemType> collectedItems,
            final boolean exitUnlocked,
            final long version,
            final Set<String> activeStageIds) {
        this(sessionId, missionRunId, currentRoomId, status, attributes, completedPuzzleIds, collectedItems,
                exitUnlocked, version, activeStageIds, null);
    }

    /**
     * A state without any activated stage (US-026).
     */
    public GameState(
            final UUID sessionId,
            final UUID missionRunId,
            final String currentRoomId,
            final GameStatus status,
            final Map<String, String> attributes,
            final Set<String> completedPuzzleIds,
            final Set<ItemType> collectedItems,
            final boolean exitUnlocked,
            final long version) {
        this(sessionId, missionRunId, currentRoomId, status, attributes, completedPuzzleIds, collectedItems,
                exitUnlocked, version, Set.of());
    }
}
