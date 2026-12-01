package com.escapehub.gameplay.domain;

/**
 * Lifecycle of a {@link MissionRun}.
 */
public enum MissionRunStatus {
    /** The run being played; a session has exactly one active run. */
    ACTIVE,
    /** A finished run, replaced by a newer run of the same session. It stays readable. */
    COMPLETED
}
