
package com.escapehub.gameplay.application;

import com.escapehub.gameplay.domain.Game;
import com.escapehub.gameplay.domain.GameState;
import com.escapehub.gameplay.domain.InventoryItem;
import com.escapehub.gameplay.domain.InventoryItemKind;
import com.escapehub.gameplay.domain.InventoryView;
import com.escapehub.gameplay.domain.ItemType;
import com.escapehub.gameplay.domain.MissionRun;
import com.escapehub.mission.application.MissionCatalog;
import com.escapehub.mission.domain.MissionDefinition;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * US-027: read model of the items a mission run has collected.
 *
 * <p>The inventory belongs to the mission run. Room items and key items are stored
 * in the Game owned by that run.</p>
 */
@Service
public class InventoryService {

    private static final String ITEM_PREFIX = "inventory.";

    /** Player-facing names of the key items. */
    private static final Map<ItemType, String> KEY_ITEM_NAMES = Map.of(
            ItemType.LAB_KEY, "Κλειδί εργαστηρίου",
            ItemType.STORAGE_KEY, "Κλειδί αποθήκης",
            ItemType.OFFICE_KEY, "Κλειδί γραφείου");

    private final SharedStateService sharedState;
    private final RoomItemCatalog itemCatalog;
    private final MissionRunRepository missionRuns;
    private final GameRepository games;
    private final MissionCatalog missionCatalog;

    /**
     * Backward-compatible constructor for existing tests.
     */
    public InventoryService(
            final SharedStateService sharedState,
            final RoomItemCatalog itemCatalog,
            final MissionRunRepository missionRuns,
            final GameRepository games) {
        this.sharedState = sharedState;
        this.itemCatalog = itemCatalog;
        this.missionRuns = missionRuns;
        this.games = games;
        this.missionCatalog = null;
    }

    /**
     * Creates the service using configuration-based mission definitions.
     */
    @Autowired
    public InventoryService(
            final SharedStateService sharedState,
            final MissionRunRepository missionRuns,
            final GameRepository games,
            final MissionCatalog missionCatalog) {
        this.sharedState = sharedState;
        this.itemCatalog = null;
        this.missionRuns = missionRuns;
        this.games = games;
        this.missionCatalog = missionCatalog;
    }

    /**
     * Returns the inventory of the session's active mission run.
     */
    public InventoryView getInventory(final UUID sessionId, final String username) {
        return viewOf(sharedState.snapshot(sessionId, username));
    }

    /**
     * Returns the inventory of one specific mission run, active or completed.
     */
    public InventoryView getInventory(
            final UUID sessionId,
            final UUID missionRunId,
            final String username) {

        sharedState.requireParticipant(sessionId, username);

        missionRuns.findById(missionRunId)
                .filter(run -> run.sessionId().equals(sessionId))
                .orElseThrow(() -> new NoSuchElementException("Mission run not found."));

        final GameState state = games.findByMissionRunId(missionRunId)
                .map(Game::snapshot)
                .orElseGet(() -> new Game(sessionId, missionRunId).snapshot());

        return viewOf(state);
    }

    private InventoryView viewOf(final GameState state) {
        final List<InventoryItem> items = new ArrayList<>();

        state.attributes().forEach((key, value) -> {
            if (key.startsWith(ITEM_PREFIX) && "true".equals(value)) {
                final String itemId = key.substring(ITEM_PREFIX.length());

                if (!itemId.isBlank()) {
                    items.add(new InventoryItem(
                            itemId,
                            displayNameOf(state, itemId),
                            InventoryItemKind.ROOM_ITEM));
                }
            }
        });

        state.collectedItems().forEach(type -> items.add(new InventoryItem(
                itemId(type),
                keyItemName(type),
                InventoryItemKind.KEY_ITEM)));

        items.sort(Comparator.comparing(InventoryItem::kind)
                .thenComparing(InventoryItem::displayName)
                .thenComparing(InventoryItem::id));

        return new InventoryView(
                state.sessionId(),
                state.missionRunId(),
                items,
                items.size(),
                state.version());
    }

    /**
     * Resolves a room item's display name from the mission belonging to the run.
     */
    private String displayNameOf(final GameState state, final String itemId) {
        if (missionCatalog == null) {
            return itemCatalog.displayNameOf(itemId);
        }

        final MissionRun run = missionRuns.findById(state.missionRunId())
                .orElseThrow(() -> new IllegalStateException("Mission run not found."));

        final MissionDefinition mission = missionCatalog.findById(run.missionId())
                .orElseThrow(() -> new IllegalStateException(
                        "Mission not found: " + run.missionId()));

        return mission.rooms().stream()
                .map(room -> room.items().get(itemId))
                .filter(name -> name != null)
                .findFirst()
                .orElse(itemId);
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
