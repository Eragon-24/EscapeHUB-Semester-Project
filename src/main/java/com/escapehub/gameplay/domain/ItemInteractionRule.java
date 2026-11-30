package com.escapehub.gameplay.domain;

import java.util.Objects;

/**
 * Defines an interactive object or puzzle lock in the game world that requires a specific item.
 * Upon successful use, the item is consumed from the session's inventory.
 *
 * @param interactionId    unique identifier of the interaction point
 * @param description      player-facing description of the interaction point
 * @param requiredItem     item required (and consumed) to trigger the interaction
 * @param unlockedPuzzleId optional puzzle identifier unlocked by this interaction (nullable)
 * @param unlocksExit      whether this interaction directly unlocks the room exit
 */
public record ItemInteractionRule(
        String interactionId,
        String description,
        ItemType requiredItem,
        String unlockedPuzzleId,
        boolean unlocksExit) {

    /**
     * Validates non-null required fields.
     */
    public ItemInteractionRule {
        if (interactionId == null || interactionId.isBlank()) {
            throw new IllegalArgumentException("Interaction id must not be blank");
        }
        if (description == null || description.isBlank()) {
            throw new IllegalArgumentException("Description must not be blank");
        }
        Objects.requireNonNull(requiredItem, "Required item must not be null");
    }
}