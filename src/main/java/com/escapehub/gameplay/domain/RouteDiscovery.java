package com.escapehub.gameplay.domain;

import java.util.Set;
import java.util.regex.Pattern;

/**
 * US-036: one discovery that the team can make on a branch route.
 *
 * @param id stable identifier, unique across all routes
 * @param title name shown to the players
 * @param finding what the team learns; sent to the players only after the discovery is made
 * @param lockedHint what to tell the players while the discovery is still locked
 * @param requiredDiscoveryIds discoveries (of this or of another route) needed first
 * @param requiredPuzzleIds puzzles that must be solved first
 */
public record RouteDiscovery(
        String id,
        String title,
        String finding,
        String lockedHint,
        Set<String> requiredDiscoveryIds,
        Set<String> requiredPuzzleIds) {

    private static final Pattern ID = Pattern.compile("[a-z0-9-]{1,32}");

    /**
     * Validates the discovery.
     */
    public RouteDiscovery {
        if (id == null || !ID.matcher(id).matches()) {
            throw new IllegalArgumentException("Discovery id must be 1-32 characters of a-z, 0-9 or -");
        }
        if (title == null || title.isBlank() || finding == null || finding.isBlank()
                || lockedHint == null) {
            throw new IllegalArgumentException("Discovery texts must be provided");
        }
        if (requiredDiscoveryIds == null || requiredPuzzleIds == null) {
            throw new IllegalArgumentException("Discovery requirements must not be null");
        }
        requiredDiscoveryIds = Set.copyOf(requiredDiscoveryIds);
        requiredPuzzleIds = Set.copyOf(requiredPuzzleIds);
    }
}
