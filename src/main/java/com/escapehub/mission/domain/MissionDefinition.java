
package com.escapehub.mission.domain;

import com.escapehub.gameplay.domain.RouteMap;
import java.util.List;
import java.util.Map;

/**
 * Complete definition of a configurable mission.
 *
 * @param id stable mission identifier
 * @param name player-facing mission name
 * @param initialRoomId room where the mission starts
 * @param rooms rooms available in the mission
 * @param stages progression stages of the mission
 * @param routeMap routes and discoveries configured for the mission
 */
public record MissionDefinition(
        String id,
        String name,
        String initialRoomId,
        List<Room> rooms,
        List<Stage> stages,
        RouteMap routeMap) {

    public MissionDefinition {
        rooms = List.copyOf(rooms);
        stages = List.copyOf(stages);
        if (routeMap == null) {
            throw new IllegalArgumentException("Mission route map must not be null");
        }
    }

    /** A room belonging to a mission. */
    public record Room(
            String id,
            String name,
            String description,
            Map<String, String> items,
            List<String> puzzleIds) {

        public Room {
            items = Map.copyOf(items);
            puzzleIds = List.copyOf(puzzleIds);
        }
    }

    /** Conditions required to activate a mission stage. */
    public record Stage(
            String id,
            List<String> requiredPuzzleIds,
            List<String> requiredItems,
            List<String> requiredDiscoveryIds,
            boolean unlocksExit) {

        public Stage(
                final String id,
                final List<String> requiredPuzzleIds,
                final List<String> requiredItems,
                final boolean unlocksExit) {
            this(id, requiredPuzzleIds, requiredItems, List.of(), unlocksExit);
        }

        public Stage {
            requiredPuzzleIds = List.copyOf(requiredPuzzleIds);
            requiredItems = List.copyOf(requiredItems);
            requiredDiscoveryIds = List.copyOf(requiredDiscoveryIds);
        }
    }
}
