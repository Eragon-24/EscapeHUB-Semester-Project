package com.escapehub.gameplay.domain;

import java.util.Objects;

public record InventoryItem(String id, String displayName, InventoryItemKind kind) {
    public InventoryItem {
        if (id == null || id.isBlank() || displayName == null || displayName.isBlank()) {
            throw new IllegalArgumentException("Inventory item id and name must not be blank");
        }
        Objects.requireNonNull(kind, "Inventory item kind must not be null");
    }
}