
package com.escapehub.mission.infrastructure;

import com.escapehub.gameplay.domain.BranchRoute;
import com.escapehub.gameplay.domain.ItemType;
import com.escapehub.gameplay.domain.MissionStage;
import com.escapehub.gameplay.domain.RouteDiscovery;
import com.escapehub.gameplay.domain.RouteMap;
import com.escapehub.mission.application.MissionCatalog;
import com.escapehub.mission.domain.MissionDefinition;
import com.escapehub.puzzle.application.PuzzleCatalog;
import com.escapehub.puzzle.domain.PuzzleDefinition;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Loads and validates mission definitions from application configuration. */
@Component
public class InMemoryMissionCatalog implements MissionCatalog {

    private static final Pattern ID = Pattern.compile("[a-z0-9-]{1,32}");

    // Keeps the configured order, so the missions are offered to players in a stable order (US-048).
    private final Map<String, MissionDefinition> missions;

    public InMemoryMissionCatalog(
            final MissionCatalogProperties properties,
            final PuzzleCatalog puzzles) {

        if (properties == null || puzzles == null) {
            throw new IllegalArgumentException(
                    "Mission configuration and puzzle catalog must not be null");
        }

        final Map<String, MissionDefinition> loaded = new LinkedHashMap<>();

        for (final MissionCatalogProperties.Mission configured : properties.definitions()) {
            final MissionDefinition mission = convert(configured);
            validate(mission, puzzles);

            if (loaded.putIfAbsent(mission.id(), mission) != null) {
                throw new IllegalArgumentException(
                        "Duplicate mission id: " + mission.id());
            }
        }

        missions = java.util.Collections.unmodifiableMap(loaded);
    }

    private MissionDefinition convert(final MissionCatalogProperties.Mission configured) {
        if (configured == null) {
            throw new IllegalArgumentException("Mission definition must not be null");
        }

        if (configured.rooms() == null || configured.stages() == null) {
            throw new IllegalArgumentException(
                    "Mission rooms and stages must not be null: " + configured.id());
        }

        final List<MissionDefinition.Room> rooms = new ArrayList<>();

        for (final MissionCatalogProperties.Room room : configured.rooms()) {
            if (room == null) {
                throw new IllegalArgumentException(
                        "Room definition must not be null in mission: " + configured.id());
            }

            if (room.items() == null || room.puzzleIds() == null) {
                throw new IllegalArgumentException(
                        "Room items and puzzle IDs must not be null: " + room.id());
            }

            rooms.add(new MissionDefinition.Room(
                    room.id(),
                    room.name(),
                    room.description(),
                    room.items(),
                    room.puzzleIds()));
        }

        final List<MissionDefinition.Stage> stages = new ArrayList<>();

        for (final MissionCatalogProperties.Stage stage : configured.stages()) {
            if (stage == null) {
                throw new IllegalArgumentException(
                        "Stage definition must not be null in mission: " + configured.id());
            }

            if (stage.requiredPuzzleIds() == null || stage.requiredItems() == null
                    || stage.requiredDiscoveryIds() == null) {
                throw new IllegalArgumentException(
                        "Stage requirements must not be null: " + stage.id());
            }

            stages.add(new MissionDefinition.Stage(
                    stage.id(),
                    stage.requiredPuzzleIds(),
                    stage.requiredItems(),
                    stage.requiredDiscoveryIds(),
                    stage.unlocksExit()));
        }

        return new MissionDefinition(
                configured.id(),
                configured.name(),
                configured.initialRoomId(),
                rooms,
                stages,
                convertRouteMap(configured.routeMap()));
    }

    private RouteMap convertRouteMap(final MissionCatalogProperties.RouteConfiguration configured) {
        if (configured == null || configured.routes() == null
                || configured.objectiveDiscoveryIds() == null) {
            throw new IllegalArgumentException("Mission route configuration must not be null");
        }

        final List<BranchRoute> routes = new ArrayList<>();
        for (final MissionCatalogProperties.Route route : configured.routes()) {
            if (route == null || route.discoveries() == null) {
                throw new IllegalArgumentException("Route and discoveries must not be null");
            }

            final List<RouteDiscovery> discoveries = new ArrayList<>();
            for (final MissionCatalogProperties.Discovery discovery : route.discoveries()) {
                if (discovery == null || discovery.requiredDiscoveryIds() == null
                        || discovery.requiredPuzzleIds() == null) {
                    throw new IllegalArgumentException("Discovery requirements must not be null");
                }

                discoveries.add(new RouteDiscovery(
                        discovery.id(),
                        discovery.title(),
                        discovery.finding(),
                        discovery.lockedHint(),
                        Set.copyOf(discovery.requiredDiscoveryIds()),
                        Set.copyOf(discovery.requiredPuzzleIds())));
            }
            routes.add(new BranchRoute(route.id(), route.title(), discoveries));
        }

        return new RouteMap(routes, Set.copyOf(configured.objectiveDiscoveryIds()));
    }

    private void validate(final MissionDefinition mission, final PuzzleCatalog puzzles) {
        if (!validId(mission.id())) {
            throw new IllegalArgumentException("Invalid mission id: " + mission.id());
        }

        if (mission.name() == null || mission.name().isBlank()) {
            throw new IllegalArgumentException(
                    "Mission name must not be blank: " + mission.id());
        }

        if (!validId(mission.initialRoomId())) {
            throw new IllegalArgumentException(
                    "Invalid initial room id in mission: " + mission.id());
        }

        if (mission.rooms().isEmpty()) {
            throw new IllegalArgumentException(
                    "Mission must define at least one room: " + mission.id());
        }

        final Set<String> roomIds = new HashSet<>();
        final Set<String> missionPuzzleIds = new HashSet<>();

        for (final MissionDefinition.Room room : mission.rooms()) {
            if (!validId(room.id())) {
                throw new IllegalArgumentException(
                        "Invalid room id in mission: " + mission.id());
            }

            if (!roomIds.add(room.id())) {
                throw new IllegalArgumentException(
                        "Duplicate room id '" + room.id()
                                + "' in mission: " + mission.id());
            }

            if (room.name() == null || room.name().isBlank()
                    || room.description() == null || room.description().isBlank()) {
                throw new IllegalArgumentException(
                        "Room name and description must not be blank: " + room.id());
            }

            for (final Map.Entry<String, String> item : room.items().entrySet()) {
                if (item.getKey() == null || item.getKey().isBlank()
                        || item.getValue() == null || item.getValue().isBlank()) {
                    throw new IllegalArgumentException(
                            "Room item ID and display name must not be blank: " + room.id());
                }
            }

            final Set<String> roomPuzzleIds = new HashSet<>();

            for (final String puzzleId : room.puzzleIds()) {
                if (!validId(puzzleId)) {
                    throw new IllegalArgumentException(
                            "Invalid puzzle id in room: " + room.id());
                }

                if (!roomPuzzleIds.add(puzzleId)) {
                    throw new IllegalArgumentException(
                            "Duplicate puzzle id '" + puzzleId
                                    + "' in room: " + room.id());
                }

                final PuzzleDefinition puzzle = puzzles.findById(puzzleId)
                        .orElseThrow(() -> new IllegalArgumentException(
                                "Unknown puzzle '" + puzzleId + "' in room: " + room.id()));
                if (!"main".equals(puzzle.routeId()) && mission.routeMap().routes().stream()
                        .noneMatch(route -> route.id().equals(puzzle.routeId()))) {
                    throw new IllegalArgumentException(
                            "Unknown route '" + puzzle.routeId() + "' for puzzle: " + puzzleId);
                }

                missionPuzzleIds.add(puzzleId);
            }
        }

        if (!roomIds.contains(mission.initialRoomId())) {
            throw new IllegalArgumentException(
                    "Initial room '" + mission.initialRoomId()
                            + "' does not exist in mission: " + mission.id());
        }

        for (final BranchRoute route : mission.routeMap().routes()) {
            for (final RouteDiscovery discovery : route.discoveries()) {
                for (final String puzzleId : discovery.requiredPuzzleIds()) {
                    if (!validId(puzzleId) || !missionPuzzleIds.contains(puzzleId)) {
                        throw new IllegalArgumentException(
                                "Discovery '" + discovery.id() + "' references puzzle '" + puzzleId
                                        + "' which is not present in mission: " + mission.id());
                    }
                }
            }
        }

        final Set<String> stageIds = new HashSet<>();

        for (final MissionDefinition.Stage stage : mission.stages()) {
            if (!validId(stage.id())) {
                throw new IllegalArgumentException(
                        "Invalid stage id in mission: " + mission.id());
            }

            if (!stageIds.add(stage.id())) {
                throw new IllegalArgumentException(
                        "Duplicate stage id '" + stage.id()
                                + "' in mission: " + mission.id());
            }

            final Set<String> requiredPuzzleIds = new HashSet<>();

            for (final String puzzleId : stage.requiredPuzzleIds()) {
                if (!validId(puzzleId)) {
                    throw new IllegalArgumentException(
                            "Invalid required puzzle id in stage: " + stage.id());
                }

                if (!requiredPuzzleIds.add(puzzleId)) {
                    throw new IllegalArgumentException(
                            "Duplicate required puzzle '" + puzzleId
                                    + "' in stage: " + stage.id());
                }

                if (!missionPuzzleIds.contains(puzzleId)) {
                    throw new IllegalArgumentException(
                            "Stage '" + stage.id() + "' references puzzle '" + puzzleId
                                    + "' which is not present in mission: " + mission.id());
                }
            }

            final Set<String> requiredDiscoveryIds = new HashSet<>();
            final Set<String> requiredDiscoveryRouteIds = new HashSet<>();

            for (final String discoveryId : stage.requiredDiscoveryIds()) {
                if (!validId(discoveryId)) {
                    throw new IllegalArgumentException(
                            "Invalid required discovery id in stage: " + stage.id());
                }

                if (!requiredDiscoveryIds.add(discoveryId)) {
                    throw new IllegalArgumentException(
                            "Duplicate required discovery '" + discoveryId
                                    + "' in stage: " + stage.id());
                }

                final String routeId = mission.routeMap().routeIdForDiscovery(discoveryId)
                        .orElseThrow(() -> new IllegalArgumentException(
                                "Unknown required discovery '" + discoveryId
                                        + "' in stage: " + stage.id()));
                requiredDiscoveryRouteIds.add(routeId);
            }

            if (stage.unlocksExit() && requiredDiscoveryRouteIds.size() < 2) {
                throw new IllegalArgumentException(
                        "An exit stage must require discoveries from at least two routes: " + stage.id());
            }

            final Set<ItemType> requiredItems = new HashSet<>();

            for (final String itemId : stage.requiredItems()) {
                try {
                    final ItemType itemType = ItemType.valueOf(itemId);

                    if (!requiredItems.add(itemType)) {
                        throw new IllegalArgumentException(
                                "Duplicate required item '" + itemId
                                        + "' in stage: " + stage.id());
                    }
                } catch (IllegalArgumentException | NullPointerException exception) {
                    if (exception.getMessage() != null
                            && exception.getMessage().startsWith("Duplicate required item")) {
                        throw exception;
                    }

                    throw new IllegalArgumentException(
                            "Unknown item type '" + itemId
                                    + "' in stage: " + stage.id());
                }
            }

            new MissionStage(
                    stage.id(),
                    requiredPuzzleIds,
                    requiredItems,
                    requiredDiscoveryIds,
                    stage.unlocksExit());
        }
    }

    private boolean validId(final String id) {
        return id != null && ID.matcher(id).matches();
    }

    @Override
    public List<MissionDefinition> findAll() {
        return new ArrayList<>(missions.values());
    }

    @Override
    public Optional<MissionDefinition> findById(final String id) {
        return Optional.ofNullable(missions.get(id));
    }
}
