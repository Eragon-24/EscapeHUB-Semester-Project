package com.escapehub.mission;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.escapehub.gameplay.application.RoomItemCatalog;
import com.escapehub.mission.application.MissionCatalog;
import com.escapehub.mission.domain.MissionDefinition;
import com.escapehub.mission.infrastructure.InMemoryMissionCatalog;
import com.escapehub.mission.infrastructure.MissionCatalogProperties;
import com.escapehub.puzzle.application.PuzzleCatalog;
import com.escapehub.puzzle.domain.PuzzleDefinition;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * US-043: the second mission is plain configuration. These tests load the real application configuration and
 * check that both missions are valid, distinct and built only from puzzle types that already exist.
 */
@SpringBootTest
class SecondMissionConfigurationTest {

    private static final String LABORATORY = "laboratory";
    private static final String SEALED_ARCHIVE = "sealed-archive";

    @Autowired
    private MissionCatalog missions;

    @Autowired
    private MissionCatalogProperties properties;

    @Autowired
    private PuzzleCatalog puzzles;

    @Autowired
    private RoomItemCatalog itemCatalog;

    private MissionDefinition second() {
        return missions.findById(SEALED_ARCHIVE).orElseThrow();
    }

    private MissionCatalogProperties.Mission secondProperties() {
        return properties.definitions().stream()
                .filter(mission -> SEALED_ARCHIVE.equals(mission.id()))
                .findFirst()
                .orElseThrow();
    }

    private InMemoryMissionCatalog catalogOf(final List<MissionCatalogProperties.Mission> definitions) {
        return new InMemoryMissionCatalog(new MissionCatalogProperties(definitions), puzzles);
    }

    @Test
    void twoDifferentMissionsAreLoadedFromTheConfiguration() {
        final List<String> ids = missions.findAll().stream().map(MissionDefinition::id).toList();

        assertTrue(ids.size() >= 2);
        assertTrue(ids.contains(LABORATORY));
        assertTrue(ids.contains(SEALED_ARCHIVE));
        assertEquals(ids.size(), new HashSet<>(ids).size(), "mission ids must be unique");
        assertTrue(missions.findById(LABORATORY).isPresent());
        assertEquals("Sealed Archive", second().name());
    }

    @Test
    void everyMissionHasTheRequiredFields() {
        for (final MissionDefinition mission : missions.findAll()) {
            assertNotNull(mission.id());
            assertFalse(mission.name().isBlank(), mission.id());
            assertFalse(mission.rooms().isEmpty(), mission.id());
            assertTrue(mission.rooms().stream().anyMatch(room -> room.id().equals(mission.initialRoomId())),
                    mission.id());
            assertTrue(mission.stages().stream().anyMatch(MissionDefinition.Stage::unlocksExit), mission.id());
            assertFalse(mission.routeMap().objectiveDiscoveryIds().isEmpty(), mission.id());
        }
    }

    @Test
    void theSecondMissionStartsInItsOwnRoomWithItsOwnContent() {
        final MissionDefinition archive = second();
        final MissionDefinition laboratory = missions.findById(LABORATORY).orElseThrow();

        assertEquals("archive-lobby", archive.initialRoomId());
        final Set<String> laboratoryRooms = new HashSet<>();
        laboratory.rooms().forEach(room -> laboratoryRooms.add(room.id()));
        archive.rooms().forEach(room -> assertFalse(laboratoryRooms.contains(room.id()), room.id()));
    }

    @Test
    void theSecondMissionUsesOnlyPuzzleTypesThatAlreadyExist() {
        final List<String> puzzleIds = second().rooms().stream()
                .flatMap(room -> room.puzzleIds().stream())
                .toList();

        assertFalse(puzzleIds.isEmpty());
        for (final String id : puzzleIds) {
            final PuzzleDefinition puzzle = puzzles.findById(id).orElseThrow();
            assertFalse(puzzle.usesDynamicAnswer(), id + " must not need an external fact");
            assertFalse(puzzle.isActionSequencePuzzle(), id + " must be an answer puzzle");
            assertFalse(puzzle.solution().isBlank(), id);
        }
    }

    @Test
    void theItemsOfTheSecondMissionCanBePickedUp() {
        for (final MissionDefinition.Room room : second().rooms()) {
            room.items().forEach((itemId, displayName) -> {
                assertTrue(itemCatalog.contains(room.id(), itemId), room.id() + "/" + itemId);
                assertEquals(displayName, itemCatalog.displayName(room.id(), itemId));
            });
        }
    }

    @Test
    void aThirdMissionNeedsOnlyData() {
        final MissionCatalogProperties.Mission base = secondProperties();
        final MissionCatalogProperties.Mission third = new MissionCatalogProperties.Mission(
                "third-mission", "Third Mission", base.initialRoomId(), base.rooms(), base.stages(),
                base.routeMap());
        final List<MissionCatalogProperties.Mission> definitions = new ArrayList<>(properties.definitions());
        definitions.add(third);

        final InMemoryMissionCatalog catalog = catalogOf(definitions);

        assertEquals(properties.definitions().size() + 1, catalog.findAll().size());
        assertTrue(catalog.findById("third-mission").isPresent());
        assertEquals(second().stages(), catalog.findById("third-mission").orElseThrow().stages());
    }

    @Test
    void aMissionWithAnExistingIdIsRejected() {
        final MissionCatalogProperties.Mission base = secondProperties();
        final List<MissionCatalogProperties.Mission> definitions = new ArrayList<>(properties.definitions());
        definitions.add(base);

        assertThrows(IllegalArgumentException.class, () -> catalogOf(definitions));
    }

    @Test
    void aStageThatNeedsAPuzzleOfAnotherMissionIsRejected() {
        final MissionCatalogProperties.Mission base = secondProperties();
        final MissionCatalogProperties.Stage stage = base.stages().get(0);
        final MissionCatalogProperties.Stage broken = new MissionCatalogProperties.Stage(
                stage.id(), List.of("chest"), stage.requiredItems(), stage.requiredDiscoveryIds(),
                stage.unlocksExit());
        final MissionCatalogProperties.Mission invalid = new MissionCatalogProperties.Mission(
                "broken-archive", base.name(), base.initialRoomId(), base.rooms(), List.of(broken),
                base.routeMap());

        assertThrows(IllegalArgumentException.class, () -> catalogOf(List.of(invalid)));
    }

    @Test
    void anUnknownPuzzleInTheSecondMissionIsRejected() {
        final MissionCatalogProperties.Mission base = secondProperties();
        final MissionCatalogProperties.Room room = base.rooms().get(0);
        final MissionCatalogProperties.Room broken = new MissionCatalogProperties.Room(
                room.id(), room.name(), room.description(), room.items(), List.of("no-such-puzzle"));
        final List<MissionCatalogProperties.Room> rooms = new ArrayList<>(base.rooms());
        rooms.set(0, broken);
        final MissionCatalogProperties.Mission invalid = new MissionCatalogProperties.Mission(
                "broken-archive", base.name(), base.initialRoomId(), rooms, base.stages(), base.routeMap());

        assertThrows(IllegalArgumentException.class, () -> catalogOf(List.of(invalid)));
    }
}
