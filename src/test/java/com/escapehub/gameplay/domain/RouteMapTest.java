package com.escapehub.gameplay.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** US-036: a route configuration that breaks the rules is rejected when the application starts. */
class RouteMapTest {

    private static RouteDiscovery discovery(final String id, final String... required) {
        return new RouteDiscovery(id, id, id, "", Set.of(required), Set.of());
    }

    @Test
    void theLaboratoryObjectiveNeedsSomethingFromThreeDifferentRoutes() {
        final RouteMap map = RouteMap.laboratory();

        final long routesNeeded = map.routes().stream()
                .filter(route -> route.discoveries().stream()
                        .anyMatch(d -> map.objectiveDiscoveryIds().contains(d.id())))
                .count();

        assertTrue(map.routes().size() >= 3);
        assertEquals(3, routesNeeded);
    }

    @Test
    void discoveriesResolveToTheirExistingRoutes() {
        final RouteMap map = RouteMap.laboratory();

        assertEquals("archive", map.routeIdForDiscovery("archive-drawer").orElseThrow());
        assertEquals("power", map.routeIdForDiscovery("power-security-log").orElseThrow());
        assertTrue(map.routeIdForDiscovery("unknown").isEmpty());
    }

    @Test
    void aRouteCannotStartWithARequirement() {
        assertThrows(IllegalArgumentException.class,
                () -> new BranchRoute("a", "A", List.of(discovery("a-one", "b-one"))));
    }

    @Test
    void discoveriesThatDependOnEachOtherAreRejected() {
        final List<BranchRoute> routes = List.of(
                new BranchRoute("a", "A", List.of(discovery("a-one"), discovery("a-two", "b-two"))),
                new BranchRoute("b", "B", List.of(discovery("b-one"), discovery("b-two", "a-two"))));

        assertThrows(IllegalArgumentException.class, () -> new RouteMap(routes, Set.of("a-two")));
    }

    @Test
    void anObjectiveWithAnUnknownDiscoveryIsRejected() {
        final List<BranchRoute> routes = List.of(new BranchRoute("a", "A", List.of(discovery("a-one"))));

        assertThrows(IllegalArgumentException.class, () -> new RouteMap(routes, Set.of("missing")));
    }
}
