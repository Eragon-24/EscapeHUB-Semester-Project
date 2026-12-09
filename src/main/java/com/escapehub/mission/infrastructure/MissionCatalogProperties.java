
package com.escapehub.mission.infrastructure;

import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for all available missions.
 *
 * Mission content is declared as data and validated by the mission catalog.
 */
@ConfigurationProperties(prefix = "escapehub.missions")
public record MissionCatalogProperties(List<Mission> definitions) {

    public MissionCatalogProperties {
        definitions = definitions == null ? List.of() : List.copyOf(definitions);
    }

    /** Complete configuration of one mission. */
    public record Mission(
            String id,
            String name,
            String initialRoomId,
            List<Room> rooms,
            List<Stage> stages) {

        public Mission {
            rooms = rooms == null ? List.of() : List.copyOf(rooms);
            stages = stages == null ? List.of() : List.copyOf(stages);
        }
    }

    /** Configuration of a room belonging to a mission. */
    public record Room(
            String id,
            String name,
            String description,
            Map<String, String> items,
            List<String> puzzleIds) {

        public Room {
            items = items == null ? Map.of() : Map.copyOf(items);
            puzzleIds = puzzleIds == null ? List.of() : List.copyOf(puzzleIds);
        }
    }

    /** Conditions required to activate a mission stage. */
    public record Stage(
            String id,
            List<String> requiredPuzzleIds,
            List<String> requiredItems,
            List<String> requiredDiscoveryIds,
            boolean unlocksExit) {

        public Stage {
            requiredPuzzleIds = requiredPuzzleIds == null
                    ? List.of() : List.copyOf(requiredPuzzleIds);
            requiredItems = requiredItems == null
                    ? List.of() : List.copyOf(requiredItems);
            requiredDiscoveryIds = requiredDiscoveryIds == null
                    ? List.of() : List.copyOf(requiredDiscoveryIds);
        }
    }
}
