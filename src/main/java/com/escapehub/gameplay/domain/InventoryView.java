package com.escapehub.gameplay.domain;

import java.util.List;
import java.util.UUID;

/**
 * Immutable view of the inventory of one mission run (US-027).
 *
 * @param sessionId session the run belongs to
 * @param missionRunId the run the inventory belongs to
 * @param items collected items, in a stable order
 * @param count number of collected items
 * @param stateVersion version of the game state this view was read from
 */
public record InventoryView(
        UUID sessionId, UUID missionRunId, List<InventoryItem> items, int count, long stateVersion) {

    /**
     * Validates the view and makes the list immutable.
     */
    public InventoryView {
        if (sessionId == null || missionRunId == null || items == null) {
            throw new IllegalArgumentException("Inventory view fields must not be null");
        }
        items = List.copyOf(items);
    }
}
