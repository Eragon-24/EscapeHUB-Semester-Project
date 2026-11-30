package com.escapehub.gameplay.domain;

import java.util.List;
import java.util.UUID;

public record InventoryView(UUID sessionId, List<InventoryItem> items, int count, long stateVersion) {
    public InventoryView {
        if (sessionId == null || items == null) {
            throw new IllegalArgumentException("Inventory view fields must not be null");
        }
        items = List.copyOf(items);
    }
}