package com.escapehub.gameplay.domain;

import java.util.Set;
import java.util.regex.Pattern;

/**
 * US-026: a stage (next element) of a mission that becomes active when its requirements are met.
 *
 * @param id stable stage identifier, for example {@code exit}
 * @param requiredPuzzleIds puzzles that must be completed before the stage activates
 * @param requiredItems items the team must have collected before the stage activates
 * @param requiredDiscoveryIds route findings that must be made before the stage activates
 * @param unlocksExit whether activating the stage unlocks the exit of the room
 */
public record MissionStage(
        String id,
        Set<String> requiredPuzzleIds,
        Set<ItemType> requiredItems,
        Set<String> requiredDiscoveryIds,
        boolean unlocksExit) {

    private static final Pattern ID = Pattern.compile("[a-z0-9-]{1,32}");

    /** Backward-compatible constructor for stages that do not require route findings. */
    public MissionStage(
            final String id,
            final Set<String> requiredPuzzleIds,
            final Set<ItemType> requiredItems,
            final boolean unlocksExit) {
        this(id, requiredPuzzleIds, requiredItems, Set.of(), unlocksExit);
    }

    /**
     * Validates the stage. A stage without any requirement is rejected, because it would activate by itself.
     */
    public MissionStage {
        if (id == null || !ID.matcher(id).matches()) {
            throw new IllegalArgumentException("Stage id must be 1-32 characters of a-z, 0-9 or -");
        }
        if (requiredPuzzleIds == null || requiredItems == null || requiredDiscoveryIds == null) {
            throw new IllegalArgumentException("Stage requirements must not be null");
        }
        if (requiredPuzzleIds.isEmpty() && requiredItems.isEmpty() && requiredDiscoveryIds.isEmpty()) {
            throw new IllegalArgumentException("A stage needs at least one requirement");
        }
        requiredPuzzleIds = Set.copyOf(requiredPuzzleIds);
        requiredItems = Set.copyOf(requiredItems);
        requiredDiscoveryIds = Set.copyOf(requiredDiscoveryIds);
    }
}
