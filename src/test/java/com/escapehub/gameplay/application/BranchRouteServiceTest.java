package com.escapehub.gameplay.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.escapehub.gameplay.domain.BranchRoute;
import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.GameState;
import com.escapehub.gameplay.domain.RouteDiscovery;
import com.escapehub.gameplay.domain.RouteMap;
import com.escapehub.gameplay.infrastructure.InMemoryGameRepository;
import com.escapehub.gameplay.infrastructure.InMemoryGameSessionRepository;
import com.escapehub.gameplay.infrastructure.InMemoryMissionRunRepository;
import com.escapehub.gameplay.infrastructure.InMemorySessionParticipantsRepository;
import com.escapehub.gameplay.infrastructure.InMemorySessionUpdateChannel;
import com.escapehub.mission.application.MissionCatalog;
import com.escapehub.mission.domain.MissionDefinition;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.security.access.AccessDeniedException;

/** US-036: non-linear exploration of the branch routes of a mission run. */
class BranchRouteServiceTest {

    private InMemoryGameSessionRepository sessions;
    private InMemoryGameRepository games;
    private InMemoryMissionRunRepository missionRuns;
    private InMemorySessionUpdateChannel channel;
    private GameStateService gameStates;
    private SharedStateService sharedState;
    private BranchRouteService routes;
    private GameSession session;

    @BeforeEach
    void setUp() {
        sessions = new InMemoryGameSessionRepository();
        final InMemorySessionParticipantsRepository participants = new InMemorySessionParticipantsRepository();
        games = new InMemoryGameRepository();
        missionRuns = new InMemoryMissionRunRepository();
        channel = new InMemorySessionUpdateChannel();
        gameStates = new GameStateService(
                sessions, participants, games, missionRuns, channel, Clock.systemUTC());
        sharedState = new SharedStateService(
                sessions, participants, gameStates, List.of(), new RoomItemCatalog(List.of("lab-notebook")));
        routes = new BranchRouteService(sessions, sharedState, gameStates, RouteMap.laboratory());
        session = new CreateGameSessionService(sessions).createSession("alice");
        new JoinGameSessionService(sessions, participants).joinSession(session.joinCode(), "bob");
    }

    private static Stream<List<String>> everyRouteOrder() {
        return Stream.of(
                List.of("archive", "chemistry", "power"),
                List.of("archive", "power", "chemistry"),
                List.of("chemistry", "archive", "power"),
                List.of("chemistry", "power", "archive"),
                List.of("power", "archive", "chemistry"),
                List.of("power", "chemistry", "archive"));
    }

    private DiscoveryResult explore(final String discoveryId) {
        final String routeId = discoveryId.substring(0, discoveryId.indexOf('-'));
        return routes.explore(session.id(), "alice", routeId, discoveryId);
    }

    private void solveChest() {
        sharedState.snapshot(session.id(), "alice");
        gameStates.completePuzzle(session.joinCode(), "alice", "chest", Set.of());
    }

    private GameState state() {
        return sharedState.snapshot(session.id(), "bob");
    }

    private Set<String> discovered() {
        return RouteMap.laboratory().discoveredIn(state().attributes());
    }

    private List<String> publishedKeys() {
        final List<String> keys = new ArrayList<>();
        channel.subscribe(session.id(), update -> keys.add(update.key()));
        return keys;
    }

    @Test
    void thereAreThreeRoutesAndEachOneCanBeStartedAtTheBeginning() {
        final BranchRouteService.RoutesView view = routes.view(session.id(), "bob");

        assertEquals(List.of("archive", "chemistry", "power"),
                view.routes().stream().map(BranchRouteService.RouteView::id).toList());
        for (final BranchRouteService.RouteView route : view.routes()) {
            assertEquals(BranchRouteService.DiscoveryState.AVAILABLE, route.discoveries().get(0).state());
            assertEquals(BranchRouteService.DiscoveryState.LOCKED, route.discoveries().get(1).state());
        }
        assertEquals(0, view.objectiveFound());
        assertEquals(3, view.objectiveRequired());
        assertFalse(view.objectiveCompleted());
    }

    @Test
    void routeServiceUsesTheActiveMissionsConfiguredRouteMap() {
        final RouteDiscovery discovery = new RouteDiscovery(
                "vault-record", "Vault record", "A configured finding", "", Set.of(), Set.of());
        final RouteMap configuredMap = new RouteMap(
                List.of(new BranchRoute("vault", "Vault", List.of(discovery))), Set.of("vault-record"));
        final MissionDefinition mission = new MissionDefinition(
                "laboratory", "Configured mission", "room", List.of(), List.of(), configuredMap);
        final MissionCatalog catalog = new MissionCatalog() {
            @Override
            public List<MissionDefinition> findAll() {
                return List.of(mission);
            }

            @Override
            public Optional<MissionDefinition> findById(final String id) {
                return "laboratory".equals(id) ? Optional.of(mission) : Optional.empty();
            }
        };
        final BranchRouteService configuredRoutes = new BranchRouteService(
                sessions, sharedState, gameStates, missionRuns, catalog);

        assertEquals(List.of("vault"), configuredRoutes.view(session.id(), "alice").routes().stream()
                .map(BranchRouteService.RouteView::id)
                .toList());
    }

    @ParameterizedTest
    @MethodSource("everyRouteOrder")
    void everyOrderOfExplorationLeadsToTheFinalObjective(final List<String> order) {
        for (final String routeId : order) {
            final String first = RouteMap.laboratory().routes().stream()
                    .filter(route -> route.id().equals(routeId))
                    .findFirst().orElseThrow()
                    .discoveries().get(0).id();
            assertEquals(DiscoveryResult.Status.DISCOVERED, explore(first).status());
        }
        solveChest();
        final List<String> ends = order.stream()
                .map(routeId -> switch (routeId) {
                    case "archive" -> "archive-drawer";
                    case "chemistry" -> "chemistry-formula";
                    default -> "power-security-log";
                })
                .toList();

        assertFalse(explore(ends.get(0)).objectiveCompleted());
        assertFalse(explore(ends.get(1)).objectiveCompleted());
        assertTrue(explore(ends.get(2)).objectiveCompleted());
        assertEquals(6, discovered().size());
        assertTrue(routes.view(session.id(), "bob").objectiveCompleted());
    }

    @Test
    void oneRouteCanBeFinishedBeforeAnotherIsTouchedOnceItsClueIsFound() {
        solveChest();
        explore("power-fuse-box");
        explore("power-security-log");
        explore("chemistry-residue");
        explore("archive-logbook");

        assertEquals(DiscoveryResult.Status.DISCOVERED, explore("archive-drawer").status());
        assertEquals(DiscoveryResult.Status.DISCOVERED, explore("chemistry-formula").status());
        assertTrue(routes.view(session.id(), "alice").objectiveCompleted());
    }

    @Test
    void progressOnOneRouteUnlocksAnOptionOnAnother() {
        explore("archive-logbook");
        assertEquals(DiscoveryResult.Status.LOCKED, explore("archive-drawer").status());

        explore("chemistry-residue");

        assertEquals(DiscoveryResult.Status.DISCOVERED, explore("archive-drawer").status());
    }

    @Test
    void aLockedDiscoveryChangesAndPublishesNothing() {
        final long version = state().version();
        final List<String> keys = publishedKeys();

        final DiscoveryResult result = explore("chemistry-formula");

        assertEquals(DiscoveryResult.Status.LOCKED, result.status());
        assertFalse(result.message().contains("συμπληρώνεται"), "the finding must stay hidden");
        assertEquals(version, state().version());
        assertTrue(discovered().isEmpty());
        assertTrue(keys.isEmpty());
    }

    @Test
    void aDiscoveryThatNeedsAPuzzleStaysLockedUntilThePuzzleIsSolved() {
        explore("power-fuse-box");
        assertEquals(DiscoveryResult.Status.LOCKED, explore("power-security-log").status());

        solveChest();

        assertEquals(DiscoveryResult.Status.DISCOVERED, explore("power-security-log").status());
    }

    @Test
    void aDiscoveryIsSharedWithTheTeamAndRecordedOnlyOnce() {
        final List<String> keys = publishedKeys();
        explore("archive-logbook");

        final DiscoveryResult again = routes.explore(session.id(), "bob", "archive", "archive-logbook");

        assertEquals(DiscoveryResult.Status.ALREADY_DISCOVERED, again.status());
        assertEquals(List.of("progress.routes.archive-logbook"), keys);
        assertEquals(Set.of("archive-logbook"), discovered());
    }

    @Test
    void discoveriesBelongToTheMissionRun() {
        explore("archive-logbook");
        final var firstRun = missionRuns.findActiveBySessionId(session.id()).orElseThrow();

        new MissionRunService(sessions, sharedState, missionRuns, Clock.systemUTC())
                .startNewRun(session.id(), "alice");

        assertTrue(discovered().isEmpty(), "a new run starts with nothing discovered");
        assertEquals(Set.of("archive-logbook"), RouteMap.laboratory().discoveredIn(
                games.findByMissionRunId(firstRun.id()).orElseThrow().snapshot().attributes()));
    }

    @Test
    void anotherSessionSeesNoneOfTheDiscoveries() {
        final GameSession other = new CreateGameSessionService(sessions).createSession("carol");

        explore("archive-logbook");

        assertEquals(0, RouteMap.laboratory()
                .discoveredIn(sharedState.snapshot(other.id(), "carol").attributes()).size());
    }

    @Test
    void someoneOutsideTheSessionCanNeitherSeeNorExplore() {
        assertThrows(AccessDeniedException.class, () -> routes.view(session.id(), "mallory"));
        assertThrows(AccessDeniedException.class,
                () -> routes.explore(session.id(), "mallory", "archive", "archive-logbook"));
        assertTrue(discovered().isEmpty());
    }

    @Test
    void anUnknownDiscoveryOrOneOfAnotherRouteIsRefused() {
        assertThrows(NoSuchElementException.class,
                () -> routes.explore(session.id(), "alice", "archive", "nothing"));
        assertThrows(NoSuchElementException.class,
                () -> routes.explore(session.id(), "alice", "archive", "power-fuse-box"));
        assertTrue(discovered().isEmpty());
    }

    @Test
    void aClientCannotWriteADiscoveryOrTheObjectiveDirectly() {
        assertThrows(StateChangeRejectedException.class, () -> sharedState.applyChange(
                session.id(), "alice", "progress.routes.archive-drawer", "true"));
        assertThrows(StateChangeRejectedException.class, () -> sharedState.applyChange(
                session.id(), "alice", RouteMap.OBJECTIVE_KEY, "true"));
        assertTrue(discovered().isEmpty());
        assertFalse(routes.view(session.id(), "alice").objectiveCompleted());
    }
}
