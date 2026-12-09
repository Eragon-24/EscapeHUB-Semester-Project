package com.escapehub.gameplay.domain;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * US-036: the branch routes of a mission and its final objective.
 *
 * <p>The class holds no session state, so the same instance serves every mission run. What a run has discovered
 * is stored in the run's game, in attributes that start with {@link #DISCOVERY_KEY_PREFIX}. Those keys have the
 * server-only {@code progress.} prefix, so a client cannot write them.</p>
 */
public final class RouteMap {

    /** Attribute prefix of the discoveries of a mission run. */
    public static final String DISCOVERY_KEY_PREFIX = "progress.routes.";

    /** Attribute that records that the final objective of a mission run is completed. */
    public static final String OBJECTIVE_KEY = "progress.objective.final";

    private final List<BranchRoute> routes;
    private final Set<String> objectiveDiscoveryIds;
    private final Map<String, RouteDiscovery> discoveries;

    /**
     * Creates the map and rejects a configuration that could never be completed.
     *
     * @param routes the routes
     * @param objectiveDiscoveryIds discoveries needed for the final objective
     */
    public RouteMap(final List<BranchRoute> routes, final Set<String> objectiveDiscoveryIds) {
        if (routes == null || objectiveDiscoveryIds == null) {
            throw new IllegalArgumentException("Routes and objective requirements must not be null");
        }
        if (routes.isEmpty() && !objectiveDiscoveryIds.isEmpty()) {
            throw new IllegalArgumentException("An objective requires at least one route");
        }
        if (routes.stream().map(BranchRoute::id).distinct().count() != routes.size()) {
            throw new IllegalArgumentException("Route ids must be unique");
        }
        final List<String> discoveryIds = routes.stream()
                .flatMap(route -> route.discoveries().stream())
                .map(RouteDiscovery::id)
                .toList();
        if (discoveryIds.stream().distinct().count() != discoveryIds.size()) {
            throw new IllegalArgumentException("Discovery ids must be unique across routes");
        }
        this.routes = List.copyOf(routes);
        this.objectiveDiscoveryIds = Set.copyOf(objectiveDiscoveryIds);
        this.discoveries = routes.stream()
                .flatMap(route -> route.discoveries().stream())
                .collect(Collectors.toUnmodifiableMap(RouteDiscovery::id, discovery -> discovery));
        requireReachable();
    }

    /**
     * The three routes of the laboratory mission. Each can be started at any time; their later discoveries
     * need something found on another route, and the final objective needs the end of all three.
     *
     * @return the laboratory routes
     */
    public static RouteMap laboratory() {
        return new RouteMap(List.of(
                new BranchRoute("archive", "Αρχείο", List.of(
                        new RouteDiscovery("archive-logbook", "Ημερολόγιο ερευνητή",
                                "Ο ερευνητής σημειώνει ότι έκρυψε το πείραμα πριν εγκαταλείψει το εργαστήριο.",
                                "", Set.of(), Set.of()),
                        new RouteDiscovery("archive-drawer", "Κρυφό συρτάρι",
                                "Το συρτάρι περιέχει τον φάκελο του πειράματος με το όνομα του υπευθύνου.",
                                "Η κλειδαριά έχει μια παράξενη σκόνη. Ίσως το Χημείο ξέρει τι είναι.",
                                Set.of("archive-logbook", "chemistry-residue"), Set.of()))),
                new BranchRoute("chemistry", "Χημείο", List.of(
                        new RouteDiscovery("chemistry-residue", "Ίχνη αντιδραστηρίου",
                                "Στον πάγκο υπάρχουν ίχνη από ένα σπάνιο αντιδραστήριο.",
                                "", Set.of(), Set.of()),
                        new RouteDiscovery("chemistry-formula", "Σύνθεση του τύπου",
                                "Με τις σημειώσεις του ερευνητή συμπληρώνεται ο χημικός τύπος.",
                                "Λείπουν οι σημειώσεις κάποιου. Ψάξτε στο Αρχείο.",
                                Set.of("chemistry-residue", "archive-logbook"), Set.of()))),
                new BranchRoute("power", "Μηχανοστάσιο", List.of(
                        new RouteDiscovery("power-fuse-box", "Πίνακας ασφαλειών",
                                "Μια ασφάλεια αφαιρέθηκε σκόπιμα: κάποιος έκοψε το ρεύμα.",
                                "", Set.of(), Set.of()),
                        new RouteDiscovery("power-security-log", "Καταγραφικό ασφαλείας",
                                "Το καταγραφικό δείχνει ποιος μπήκε τελευταίος στο εργαστήριο.",
                                "Λείπει ένα εξάρτημα. Ίσως βρίσκεται στο κλειδωμένο σεντούκι.",
                                Set.of("power-fuse-box"), Set.of("chest"))))),
                Set.of("archive-drawer", "chemistry-formula", "power-security-log"));
    }

    public List<BranchRoute> routes() {
        return routes;
    }

    public Set<String> objectiveDiscoveryIds() {
        return objectiveDiscoveryIds;
    }

    /**
     * Finds a discovery of a specific route.
     *
     * @param routeId the route
     * @param discoveryId the discovery
     * @return the discovery, or empty if the route does not exist or does not contain it
     */
    public Optional<RouteDiscovery> find(final String routeId, final String discoveryId) {
        return routes.stream()
                .filter(route -> route.id().equals(routeId))
                .flatMap(route -> route.discoveries().stream())
                .filter(discovery -> discovery.id().equals(discoveryId))
                .findFirst();
    }

    /**
     * Finds the route that owns a discovery.
     *
     * @param discoveryId the discovery
     * @return the route id, or empty if the discovery does not exist
     */
    public Optional<String> routeIdForDiscovery(final String discoveryId) {
        return routes.stream()
                .filter(route -> route.discoveries().stream()
                        .anyMatch(discovery -> discovery.id().equals(discoveryId)))
                .map(BranchRoute::id)
                .findFirst();
    }

    /**
     * Returns whether the progress of a run allows a discovery to be made.
     *
     * @param discovery the discovery
     * @param discovered discoveries already made in the run
     * @param completedPuzzleIds puzzles solved in the run
     * @return true when every requirement is met
     */
    public boolean isAvailable(
            final RouteDiscovery discovery,
            final Collection<String> discovered,
            final Collection<String> completedPuzzleIds) {
        return discovered.containsAll(discovery.requiredDiscoveryIds())
                && completedPuzzleIds.containsAll(discovery.requiredPuzzleIds());
    }

    /**
     * Returns the discoveries recorded in the attributes of a run's game.
     *
     * @param attributes the game attributes
     * @return the ids of the known discoveries that were made
     */
    public Set<String> discoveredIn(final Map<String, String> attributes) {
        return discoveries.keySet().stream()
                .filter(id -> "true".equals(attributes.get(DISCOVERY_KEY_PREFIX + id)))
                .collect(Collectors.toUnmodifiableSet());
    }

    private void requireReachable() {
        if (!discoveries.keySet().containsAll(objectiveDiscoveryIds)) {
            throw new IllegalArgumentException("The objective requires an unknown discovery");
        }
        final Set<String> reachable = new HashSet<>();
        final List<RouteDiscovery> pending = new ArrayList<>(discoveries.values());
        while (pending.removeIf(discovery -> reachable.containsAll(discovery.requiredDiscoveryIds())
                && reachable.add(discovery.id()))) {
            // repeat until no further discovery becomes reachable
        }
        if (!pending.isEmpty()) {
            throw new IllegalArgumentException("Some discoveries can never be reached");
        }
    }
}
