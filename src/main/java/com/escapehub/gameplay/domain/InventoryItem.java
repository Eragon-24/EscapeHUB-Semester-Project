package com.escapehub.gameplay.domain;

import java.util.Objects;

/**
 * One collected item shown in a session's inventory (US-027).
 *
 * @param id stable item identifier
 * @param displayName player-facing name
 * @param kind origin of the entry
 */
public record InventoryItem(String id, String displayName, InventoryItemKind kind) {

    /**
     * Validates the entry.
     */
    public InventoryItem {
        if (id == null || id.isBlank() || displayName == null || displayName.isBlank()) {
            throw new IllegalArgumentException("Inventory item id and name must not be blank");
        }
        Objects.requireNonNull(kind, "Inventory item kind must not be null");
    }
}
