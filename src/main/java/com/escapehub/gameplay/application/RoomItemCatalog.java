package com.escapehub.gameplay.application;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Configurable list of collectible items available in a room. */
@Component
@ConfigurationProperties(prefix = "escapehub.game-items")
public class RoomItemCatalog {

    private static final Pattern ITEM_ID = Pattern.compile("[A-Za-z0-9._-]{1,64}");

    private Map<String, Map<String, String>> rooms = new LinkedHashMap<>();

    public RoomItemCatalog() {
    }

    /** Convenience constructor retained for callers that configure one room with item IDs. */
    public RoomItemCatalog(final List<String> laboratoryItems) {
        this(Map.of("abandoned-laboratory", labelsFor(laboratoryItems)));
    }

    public RoomItemCatalog(final Map<String, Map<String, String>> rooms) {
        setRooms(rooms);
    }

    public void setRooms(final Map<String, Map<String, String>> rooms) {
        if (rooms == null) {
            throw new IllegalArgumentException("Room items must be configured");
        }
        final Map<String, Map<String, String>> validated = new LinkedHashMap<>();
        rooms.forEach((roomId, items) -> {
            if (roomId == null || !ITEM_ID.matcher(roomId).matches() || items == null || items.isEmpty()) {
                throw new IllegalArgumentException("Room IDs and item lists must be valid and non-empty");
            }
            items.forEach((itemId, displayName) -> {
                if (itemId == null || !ITEM_ID.matcher(itemId).matches()
                        || displayName == null || displayName.isBlank()) {
                    throw new IllegalArgumentException("Room item IDs and display names must be valid");
                }
            });
            validated.put(roomId, Map.copyOf(items));
        });
        this.rooms = Map.copyOf(validated);
    }

    public List<String> itemsIn(final String roomId) {
        return rooms.getOrDefault(roomId, Map.of()).keySet().stream().sorted().toList();
    }

    public List<RoomItem> roomItemsIn(final String roomId) {
        final Map<String, String> items = rooms.getOrDefault(roomId, Map.of());
        return items.keySet().stream().sorted()
                .map(itemId -> new RoomItem(itemId, items.get(itemId)))
                .toList();
    }

    public String displayName(final String roomId, final String itemId) {
        return rooms.getOrDefault(roomId, Map.of()).getOrDefault(itemId, itemId);
    }

    /**
     * Returns the display name of an item in any room, or a name derived from its id when it is not configured.
     *
     * @param itemId the item identifier
     * @return the player-facing name
     */
    public String displayNameOf(final String itemId) {
        return rooms.values().stream()
                .map(items -> items.get(itemId))
                .filter(name -> name != null)
                .findFirst()
                .orElseGet(() -> defaultDisplayName(itemId));
    }

    public boolean contains(final String roomId, final String itemId) {
        return itemsIn(roomId).contains(itemId);
    }

    private static Map<String, String> labelsFor(final List<String> itemIds) {
        if (itemIds == null || itemIds.isEmpty()
                || itemIds.stream().anyMatch(item -> item == null || !ITEM_ID.matcher(item).matches())) {
            throw new IllegalArgumentException("Room item IDs must be valid and at least one item must be configured");
        }
        return itemIds.stream().collect(Collectors.toMap(item -> item, RoomItemCatalog::defaultDisplayName));
    }

    private static String defaultDisplayName(final String itemId) {
        return java.util.Arrays.stream(itemId.split("[-_.]"))
                .filter(part -> !part.isBlank())
                .map(part -> Character.toUpperCase(part.charAt(0)) + part.substring(1))
                .collect(Collectors.joining(" "));
    }

    public record RoomItem(String id, String displayName) {
    }
}
