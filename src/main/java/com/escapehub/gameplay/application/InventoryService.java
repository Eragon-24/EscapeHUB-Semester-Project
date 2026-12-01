package com.escapehub.gameplay.application;

import com.escapehub.gameplay.domain.Game;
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
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * US-027: read model of the items a mission run has collected.
 *
 * <p>The inventory belongs to the mission run: room items ({@code inventory.*} entries) and key items
 * ({@link ItemType}) live in the {@code Game} owned by the run, so runs never share items, whether they belong
 * to different sessions or to the same one. The session is used only to authorize the request: only
 * participants of the session may read the inventory of its runs.</p>
 */
@Service
public class InventoryService {

    private static final String ITEM_PREFIX = "inventory.";

    /** Player-facing names of the key items; any {@link ItemType} without an entry gets a derived name. */
    private static final Map<ItemType, String> KEY_ITEM_NAMES = Map.of(
            ItemType.LAB_KEY, "Κλειδί εργαστηρίου",
            ItemType.STORAGE_KEY, "Κλειδί αποθήκης",
            ItemType.OFFICE_KEY, "Κλειδί γραφείου");

    private final SharedStateService sharedState;
    private final RoomItemCatalog itemCatalog;
    private final MissionRunRepository missionRuns;
    private final GameRepository games;

    /**
     * Creates the service.
     *
     * @param sharedState service that checks participation and reads the session's state
     * @param itemCatalog configured room items and their display names
     * @param missionRuns storage of the mission runs
     * @param games storage of the game of each mission run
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
    }

    /**
     * Returns the inventory of the session's active mission run.
     *
     * @param sessionId the session, used to authorize the request
     * @param username the requesting participant
     * @return the collected items of the active run only
     */
    public InventoryView getInventory(final UUID sessionId, final String username) {
        return viewOf(sharedState.snapshot(sessionId, username));
    }

    /**
     * Returns the inventory of one specific mission run, active or completed.
     *
     * @param sessionId the session, used to authorize the request
     * @param missionRunId the run
     * @param username the requesting participant
     * @return the collected items of that run only
     * @throws NoSuchElementException when the run does not exist or belongs to another session
     */
    public InventoryView getInventory(final UUID sessionId, final UUID missionRunId, final String username) {
        sharedState.requireParticipant(sessionId, username);
        missionRuns.findById(missionRunId)
                .filter(run -> run.sessionId().equals(sessionId))
                .orElseThrow(() -> new NoSuchElementException("Το mission run δεν βρέθηκε."));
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
                            itemId, itemCatalog.displayNameOf(itemId), InventoryItemKind.ROOM_ITEM));
                }
            }
        });
        state.collectedItems().forEach(type -> items.add(new InventoryItem(
                itemId(type), keyItemName(type), InventoryItemKind.KEY_ITEM)));
        items.sort(Comparator.comparing(InventoryItem::kind)
                .thenComparing(InventoryItem::displayName)
                .thenComparing(InventoryItem::id));
        return new InventoryView(state.sessionId(), state.missionRunId(), items, items.size(), state.version());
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
