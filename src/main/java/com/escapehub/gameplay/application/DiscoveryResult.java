package com.escapehub.gameplay.application;

/**
 * US-036: the answer to a participant who tried to make a discovery.
 *
 * @param discoveryId the discovery
 * @param status what happened
 * @param message the finding, or why it is still locked
 * @param objectiveCompleted whether the final objective of the run is completed
 */
public record DiscoveryResult(String discoveryId, Status status, String message, boolean objectiveCompleted) {

    /** Outcome of a discovery attempt. */
    public enum Status {
        DISCOVERED,
        ALREADY_DISCOVERED,
        LOCKED
    }
}
