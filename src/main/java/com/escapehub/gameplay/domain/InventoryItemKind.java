package com.escapehub.gameplay.domain;

/**
 * Where an inventory entry comes from.
 */
public enum InventoryItemKind {
    /** An item picked up from a room object (stored as an {@code inventory.*} state entry). */
    ROOM_ITEM,
    /** A key item tracked by the game progress (see {@link ItemType}). */
    KEY_ITEM
}
