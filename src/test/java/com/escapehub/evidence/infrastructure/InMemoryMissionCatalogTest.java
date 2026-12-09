
package com.escapehub.evidence.infrastructure;

import com.escapehub.mission.domain.MissionDefinition;
import com.escapehub.mission.infrastructure.InMemoryMissionCatalog;
import com.escapehub.mission.infrastructure.MissionCatalogProperties;
import com.escapehub.puzzle.application.PuzzleCatalog;
import com.escapehub.puzzle.domain.PuzzleDefinition;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InMemoryMissionCatalogTest {

    @Test
    void loadsConfiguredMission() {
        final InMemoryMissionCatalog catalog = createCatalog(
                List.of(mission("laboratory", "laboratory-room",
                        List.of("chest"), List.of(stage("exit", "chest", "LAB_KEY")))),
                Set.of("chest"));

        final Optional<MissionDefinition> result = catalog.findById("laboratory");

        assertTrue(result.isPresent());
        assertEquals("Abandoned Laboratory", result.get().name());
        assertEquals("laboratory-room", result.get().initialRoomId());
        assertEquals(1, catalog.findAll().size());
    }

    @Test
    void loadsMultipleMissionsThatReuseTheSamePuzzle() {
        final InMemoryMissionCatalog catalog = createCatalog(
                List.of(
                        mission("laboratory", "laboratory-room",
                                List.of("chest"), List.of(stage("exit", "chest", "LAB_KEY"))),
                        mission("archive", "archive-room",
                                List.of("chest"), List.of(stage("archive-exit", "chest", "OFFICE_KEY")))
                ),
                Set.of("chest"));

        assertEquals(2, catalog.findAll().size());
        assertTrue(catalog.findById("laboratory").isPresent());
        assertTrue(catalog.findById("archive").isPresent());
    }

    @Test
    void returnsEmptyWhenMissionDoesNotExist() {
        final InMemoryMissionCatalog catalog = createCatalog(
                List.of(mission("laboratory", "laboratory-room",
                        List.of("chest"), List.of(stage("exit", "chest", "LAB_KEY")))),
                Set.of("chest"));

        assertFalse(catalog.findById("unknown").isPresent());
    }

    @Test
    void rejectsDuplicateMissionIds() {
        final MissionCatalogProperties.Mission first = mission(
                "laboratory", "room-one", List.of("chest"), List.of());

        final MissionCatalogProperties.Mission second = mission(
                "laboratory", "room-two", List.of("chest"), List.of());

        assertThrows(IllegalArgumentException.class,
                () -> createCatalog(List.of(first, second), Set.of("chest")));
    }

    @Test
    void rejectsInvalidMissionIds() {
        assertThrows(IllegalArgumentException.class,
                () -> createCatalog(
                        List.of(mission("Bad Id", "laboratory-room", List.of("chest"), List.of())),
                        Set.of("chest")));
    }

    @Test
    void rejectsMissingInitialRoom() {
        final MissionCatalogProperties.Mission invalid = new MissionCatalogProperties.Mission(
                "laboratory",
                "Abandoned Laboratory",
                "missing-room",
                List.of(new MissionCatalogProperties.Room(
                        "laboratory-room",
                        "Laboratory",
                        "A laboratory room",
                        Map.of(),
                        List.of("chest"))),
                List.of(),
                new MissionCatalogProperties.RouteConfiguration(List.of(), List.of()));

        assertThrows(IllegalArgumentException.class,
                () -> createCatalog(List.of(invalid), Set.of("chest")));
    }

    @Test
    void rejectsUnknownPuzzle() {
        assertThrows(IllegalArgumentException.class,
                () -> createCatalog(
                        List.of(mission("laboratory", "laboratory-room",
                                List.of("unknown-puzzle"), List.of())),
                        Set.of("chest")));
    }

    @Test
    void rejectsPuzzleRouteThatIsNotInTheRouteMap() {
        final MissionCatalogProperties properties = new MissionCatalogProperties(List.of(
                mission("laboratory", "laboratory-room", List.of("chest"), List.of())));

        assertThrows(IllegalArgumentException.class,
                () -> new InMemoryMissionCatalog(properties, puzzleCatalog(Set.of("chest"), "cabinet")));
    }

    @Test
    void loadsAndValidatesRoutesFromTheMissionConfiguration() {
        final MissionCatalogProperties.RouteConfiguration routeConfiguration =
                new MissionCatalogProperties.RouteConfiguration(
                        List.of(new MissionCatalogProperties.Route(
                                "vault",
                                "Vault",
                                List.of(new MissionCatalogProperties.Discovery(
                                        "vault-record", "Record", "A record", "", List.of(), List.of())))),
                        List.of("vault-record"));
        final MissionCatalogProperties.Mission configured = mission(
                "vault-mission", "vault-room", List.of("chest"), List.of(), routeConfiguration);

        final InMemoryMissionCatalog catalog = new InMemoryMissionCatalog(
                new MissionCatalogProperties(List.of(configured)),
                puzzleCatalog(Set.of("chest"), "vault"));

        assertEquals("vault", catalog.findById("vault-mission").orElseThrow()
                .routeMap().routeIdForDiscovery("vault-record").orElseThrow());
    }

    @Test
    void rejectsUnknownItemType() {
        final MissionCatalogProperties.Stage invalidStage =
                new MissionCatalogProperties.Stage(
                        "exit",
                        List.of("chest"),
                        List.of("UNKNOWN_KEY"),
                        List.of("archive-drawer", "power-security-log"),
                        true);

        assertThrows(IllegalArgumentException.class,
                () -> createCatalog(
                        List.of(mission("laboratory", "laboratory-room",
                                List.of("chest"), List.of(invalidStage))),
                        Set.of("chest")));
    }

    @Test
    void rejectsStagePuzzleNotIncludedInMissionRooms() {
        final MissionCatalogProperties.Stage invalidStage =
                stage("exit", "control-panel", "LAB_KEY");

        assertThrows(IllegalArgumentException.class,
                () -> createCatalog(
                        List.of(mission("laboratory", "laboratory-room",
                                List.of("chest"), List.of(invalidStage))),
                        Set.of("chest", "control-panel")));
    }

    @Test
    void rejectsUnknownRequiredRouteDiscovery() {
        final MissionCatalogProperties.Stage invalidStage = new MissionCatalogProperties.Stage(
                "exit", List.of(), List.of(), List.of("unknown-finding"), true);

        assertThrows(IllegalArgumentException.class,
                () -> createCatalog(
                        List.of(mission("laboratory", "laboratory-room", List.of(), List.of(invalidStage))),
                        Set.of("chest")));
    }

    @Test
    void rejectsExitFindingsThatComeFromOnlyOneRoute() {
        final MissionCatalogProperties.Stage invalidStage = new MissionCatalogProperties.Stage(
                "exit", List.of(), List.of(), List.of("archive-logbook", "archive-drawer"), true);

        assertThrows(IllegalArgumentException.class,
                () -> createCatalog(
                        List.of(mission("laboratory", "laboratory-room", List.of(), List.of(invalidStage))),
                        Set.of("chest")));
    }

    @Test
    void rejectsExitWithoutRouteFindings() {
        final MissionCatalogProperties.Stage invalidStage = new MissionCatalogProperties.Stage(
                "exit", List.of("chest"), List.of("LAB_KEY"), List.of(), true);

        assertThrows(IllegalArgumentException.class,
                () -> createCatalog(
                        List.of(mission("laboratory", "laboratory-room", List.of("chest"), List.of(invalidStage))),
                        Set.of("chest")));
    }

    @Test
    void rejectsMissionWithoutRooms() {
        final MissionCatalogProperties.Mission invalid =
                new MissionCatalogProperties.Mission(
                        "laboratory",
                        "Abandoned Laboratory",
                        "laboratory-room",
                        List.of(),
                        List.of(),
                        new MissionCatalogProperties.RouteConfiguration(List.of(), List.of()));

        assertThrows(IllegalArgumentException.class,
                () -> createCatalog(List.of(invalid), Set.of("chest")));
    }

    private InMemoryMissionCatalog createCatalog(
            final List<MissionCatalogProperties.Mission> missions,
            final Set<String> availablePuzzleIds) {

        final MissionCatalogProperties properties =
                new MissionCatalogProperties(missions);

        return new InMemoryMissionCatalog(properties, puzzleCatalog(availablePuzzleIds));
    }

    private PuzzleCatalog puzzleCatalog(final Set<String> availablePuzzleIds) {
        return puzzleCatalog(availablePuzzleIds, "main");
    }

    private PuzzleCatalog puzzleCatalog(final Set<String> availablePuzzleIds, final String routeId) {
        return new PuzzleCatalog() {
            @Override
            public List<PuzzleDefinition> findAll() {
                return availablePuzzleIds.stream()
                        .map(id -> new PuzzleDefinition(
                                id, "Puzzle " + id, "Test prompt", "answer", List.of(), 1, false, routeId))
                        .toList();
            }

            @Override
            public Optional<PuzzleDefinition> findById(final String id) {
                if (!availablePuzzleIds.contains(id)) {
                    return Optional.empty();
                }

                return Optional.of(
                        new PuzzleDefinition(
                                id, "Puzzle " + id, "Test prompt", "answer", List.of(), 1, false, routeId));
            }
        };
    }

    private MissionCatalogProperties.Mission mission(
            final String id,
            final String roomId,
            final List<String> puzzleIds,
            final List<MissionCatalogProperties.Stage> stages) {
        return mission(id, roomId, puzzleIds, stages, laboratoryRouteConfiguration());
    }

    private MissionCatalogProperties.Mission mission(
            final String id,
            final String roomId,
            final List<String> puzzleIds,
            final List<MissionCatalogProperties.Stage> stages,
            final MissionCatalogProperties.RouteConfiguration routeConfiguration) {

        return new MissionCatalogProperties.Mission(
                id,
                "Abandoned Laboratory",
                roomId,
                List.of(new MissionCatalogProperties.Room(
                        roomId,
                        "Laboratory",
                        "A laboratory room",
                        Map.of("lab-notebook", "Laboratory notebook"),
                        puzzleIds)),
                stages,
                routeConfiguration);
    }

    private MissionCatalogProperties.RouteConfiguration laboratoryRouteConfiguration() {
        return new MissionCatalogProperties.RouteConfiguration(
                List.of(
                        new MissionCatalogProperties.Route("archive", "Archive", List.of(
                                discovery("archive-logbook"), discovery("archive-drawer"))),
                        new MissionCatalogProperties.Route("chemistry", "Chemistry", List.of(
                                discovery("chemistry-residue"), discovery("chemistry-formula"))),
                        new MissionCatalogProperties.Route("power", "Power", List.of(
                                discovery("power-fuse-box"), discovery("power-security-log")))),
                List.of("archive-drawer", "chemistry-formula", "power-security-log"));
    }

    private MissionCatalogProperties.Discovery discovery(final String id) {
        return new MissionCatalogProperties.Discovery(
                id, id, id, "", List.of(), List.of());
    }

    private MissionCatalogProperties.Stage stage(
            final String id,
            final String puzzleId,
            final String itemId) {

        return new MissionCatalogProperties.Stage(
                id,
                List.of(puzzleId),
                List.of(itemId),
                List.of("archive-drawer", "power-security-log"),
                true);
    }
}
