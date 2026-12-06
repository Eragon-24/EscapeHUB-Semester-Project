package com.escapehub.gameplay.domain;

import java.util.List;
import java.util.regex.Pattern;

/**
 * US-036: a branch route of a mission, an ordered list of discoveries.
 *
 * <p>The first discovery of a route never has requirements, so every route can be started at any time,
 * whatever the team explored before.</p>
 *
 * @param id stable identifier of the route
 * @param title name shown to the players
 * @param discoveries the discoveries of the route
 */
public record BranchRoute(String id, String title, List<RouteDiscovery> discoveries) {

    private static final Pattern ID = Pattern.compile("[a-z0-9-]{1,32}");

    /**
     * Validates the route.
     */
    public BranchRoute {
        if (id == null || !ID.matcher(id).matches()) {
            throw new IllegalArgumentException("Route id must be 1-32 characters of a-z, 0-9 or -");
        }
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Route title must not be blank");
        }
        if (discoveries == null || discoveries.isEmpty()) {
            throw new IllegalArgumentException("A route needs at least one discovery");
        }
        final RouteDiscovery first = discoveries.get(0);
        if (!first.requiredDiscoveryIds().isEmpty() || !first.requiredPuzzleIds().isEmpty()) {
            throw new IllegalArgumentException("The first discovery of a route must have no requirements");
        }
        discoveries = List.copyOf(discoveries);
    }
}
