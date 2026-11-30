package com.escapehub.gameplay.application;

import com.escapehub.gameplay.domain.GameState;
import com.escapehub.gameplay.domain.InventoryItem;
import com.escapehub.gameplay.domain.InventoryItemKind;
import com.escapehub.gameplay.domain.InventoryView;
import com.escapehub.gameplay.domain.ItemType;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;


@Service
public class InventoryService {

    private static final String ITEM_PREFIX = "inventory.";

    private static final Map<ItemType, String> KEY_ITEM_NAMES = Map.of(
            ItemType.LAB_KEY, "Κλειδί εργαστηρίου",
            ItemType.STORAGE_KEY, "Κλειδί αποθήκης",
            ItemType.OFFICE_KEY, "Κλειδί γραφείου");

    private final SharedStateService sharedState;
    private final RoomItemCatalog itemCatalog;

    public InventoryService(final SharedStateService sharedState, final RoomItemCatalog itemCatalog) {
        this.sharedState = sharedState;
        this.itemCatalog = itemCatalog;
    }

    public InventoryView getInventory(final UUID sessionId, final String username) {
        final GameState state = sharedState.snapshot(sessionId, username);
        final List<InventoryItem> items = new ArrayList<>();
        state.attributes().forEach((key, value) -> {
            if (key.startsWith(ITEM_PREFIX) && "true".equals(value)) {
                final String itemId = key.substring(ITEM_PREFIX.length());
                if (!itemId.isBlank()) {
                    items.add(new InventoryItem(
                            itemId, itemCatalog.displayNameOf(itemId), InventoryItemKind.ROOM_ITEM));
                }
            }
        });
        state.collectedItems().forEach(type -> items.add(new InventoryItem(
                itemId(type), keyItemName(type), InventoryItemKind.KEY_ITEM)));
        items.sort(Comparator.comparing(InventoryItem::kind)
                .thenComparing(InventoryItem::displayName)
                .thenComparing(InventoryItem::id));
        return new InventoryView(sessionId, items, items.size(), state.version());
    }

    private static String itemId(final ItemType type) {
        return type.name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    private static String keyItemName(final ItemType type) {
        final String known = KEY_ITEM_NAMES.get(type);
        if (known != null) {
            return known;
        }
        final String words = type.name().toLowerCase(Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }
}