package com.escapehub.gameplay.application;

import com.escapehub.gameplay.domain.BranchRoute;
import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.GameState;
import com.escapehub.gameplay.domain.RouteDiscovery;
import com.escapehub.gameplay.domain.RouteMap;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * US-036: lets the participants of a session see and explore the branch routes of their active mission run.
 * The server alone decides what is available.
 */
@Service
public class BranchRouteService {

    private final GameSessionRepository sessions;
    private final SharedStateService sharedState;
    private final GameStateService gameStates;
    private final RouteMap routeMap;

    /**
     * Creates the service with the routes of the laboratory mission.
     */
    @Autowired
    public BranchRouteService(
            final GameSessionRepository sessions,
            final SharedStateService sharedState,
            final GameStateService gameStates) {
        this(sessions, sharedState, gameStates, RouteMap.laboratory());
    }

    /**
     * Creates the service with the routes of a specific mission.
     */
    public BranchRouteService(
            final GameSessionRepository sessions,
            final SharedStateService sharedState,
            final GameStateService gameStates,
            final RouteMap routeMap) {
        this.sessions = sessions;
        this.sharedState = sharedState;
        this.gameStates = gameStates;
        this.routeMap = routeMap;
    }

    /**
     * Returns the routes as the team currently sees them. The finding of a discovery is included only after it
     * has been made.
     *
     * @param sessionId the session
     * @param username the requesting participant
     * @return the routes and the state of the final objective
     */
    public RoutesView view(final UUID sessionId, final String username) {
        final GameState state = sharedState.snapshot(sessionId, username);
        final Set<String> discovered = routeMap.discoveredIn(state.attributes());
        final List<RouteView> routes = routeMap.routes().stream()
                .map(route -> routeView(route, discovered, state.completedPuzzleIds()))
                .toList();
        return new RoutesView(
                routes,
                (int) routeMap.objectiveDiscoveryIds().stream().filter(discovered::contains).count(),
                routeMap.objectiveDiscoveryIds().size(),
                "true".equals(state.attributes().get(RouteMap.OBJECTIVE_KEY)));
    }

    /**
     * Tries to make a discovery on a route.
     *
     * @param sessionId the session
     * @param username the exploring participant
     * @param routeId the route
     * @param discoveryId the discovery
     * @return what happened
     * @throws NoSuchElementException when the session does not exist or the route has no such discovery
     * @throws org.springframework.security.access.AccessDeniedException when the user is not a participant
     * @throws IllegalStateException when the session is no longer active
     */
    public DiscoveryResult explore(
            final UUID sessionId, final String username, final String routeId, final String discoveryId) {
        sharedState.requireParticipant(sessionId, username);
        final RouteDiscovery discovery = routeMap.find(routeId, discoveryId)
                .orElseThrow(() -> new NoSuchElementException("Η ανακάλυψη δεν βρέθηκε σε αυτή τη διαδρομή."));
        // snapshot() also initializes the game of the session when needed
        sharedState.snapshot(sessionId, username);
        final GameSession session = sessions.findById(sessionId)
                .orElseThrow(() -> new NoSuchElementException("Η συνεδρία δεν βρέθηκε."));
        return gameStates.discover(session.joinCode(), username.trim(), routeMap, discovery);
    }

    private RouteView routeView(
            final BranchRoute route, final Set<String> discovered, final Set<String> completedPuzzleIds) {
        return new RouteView(route.id(), route.title(), route.discoveries().stream()
                .map(discovery -> discoveryView(discovery, discovered, completedPuzzleIds))
                .toList());
    }

    private DiscoveryView discoveryView(
            final RouteDiscovery discovery, final Set<String> discovered, final Set<String> completedPuzzleIds) {
        if (discovered.contains(discovery.id())) {
            return new DiscoveryView(discovery.id(), discovery.title(), DiscoveryState.DISCOVERED,
                    discovery.finding());
        }
        if (routeMap.isAvailable(discovery, discovered, completedPuzzleIds)) {
            return new DiscoveryView(discovery.id(), discovery.title(), DiscoveryState.AVAILABLE, "");
        }
        return new DiscoveryView(discovery.id(), discovery.title(), DiscoveryState.LOCKED, discovery.lockedHint());
    }

    /** How a discovery looks to the team. */
    public enum DiscoveryState {
        LOCKED,
        AVAILABLE,
        DISCOVERED
    }

    /** One discovery; {@code text} is the finding or the locked hint. */
    public record DiscoveryView(String id, String title, DiscoveryState state, String text) {
    }

    /** One route with its discoveries. */
    public record RouteView(String id, String title, List<DiscoveryView> discoveries) {
    }

    /** All routes and the progress towards the final objective. */
    public record RoutesView(
            List<RouteView> routes, int objectiveFound, int objectiveRequired, boolean objectiveCompleted) {
    }
}
