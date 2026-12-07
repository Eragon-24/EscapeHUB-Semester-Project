
package com.escapehub.gameplay.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * One execution of a mission inside a game session (US-027).
 *
 * <p>The session owns the multiplayer concerns (participants, authorization, communication).
 * The run owns the gameplay progress and identifies the mission being played.</p>
 *
 * @param id unique run identifier
 * @param sessionId the game session the run belongs to
 * @param missionId the mission being played
 * @param number position of the run inside its session, starting at 1
 * @param status whether the run is the active one
 * @param startedAt when the run started
 * @param endedAt when the run was completed, or {@code null} while it is active
 */
public record MissionRun(
        UUID id,
        UUID sessionId,
        String missionId,
        int number,
        MissionRunStatus status,
        Instant startedAt,
        Instant endedAt) {

    private static final String DEFAULT_MISSION_ID = "laboratory";
    private static final Pattern MISSION_ID_PATTERN =
            Pattern.compile("[a-z0-9-]{1,32}");

    /**
     * Validates the run.
     */
    public MissionRun {
        Objects.requireNonNull(id, "Run id must not be null");
        Objects.requireNonNull(sessionId, "Session id must not be null");
        Objects.requireNonNull(missionId, "Mission id must not be null");
        Objects.requireNonNull(status, "Run status must not be null");
        Objects.requireNonNull(startedAt, "Start time must not be null");

        if (!MISSION_ID_PATTERN.matcher(missionId).matches()) {
            throw new IllegalArgumentException("Invalid mission id: " + missionId);
        }
        if (number < 1) {
            throw new IllegalArgumentException("Run number must be at least 1");
        }
        if ((status == MissionRunStatus.ACTIVE) != (endedAt == null)) {
            throw new IllegalArgumentException("Only a completed run has an end time");
        }
    }

    /**
     * Backwards-compatible constructor for the original laboratory mission.
     */
    public MissionRun(
            final UUID id,
            final UUID sessionId,
            final int number,
            final MissionRunStatus status,
            final Instant startedAt,
            final Instant endedAt) {

        this(id, sessionId, DEFAULT_MISSION_ID, number, status, startedAt, endedAt);
    }

    /**
     * Creates the first active run of a session using the default mission.
     */
    public static MissionRun first(
            final UUID id,
            final UUID sessionId,
            final Instant startedAt) {

        return first(id, sessionId, DEFAULT_MISSION_ID, startedAt);
    }

    /**
     * Creates the first active run of a session for a specified mission.
     */
    public static MissionRun first(
            final UUID id,
            final UUID sessionId,
            final String missionId,
            final Instant startedAt) {

        return new MissionRun(
                id, sessionId, missionId, 1, MissionRunStatus.ACTIVE, startedAt, null);
    }

    /**
     * Returns the next run in the same mission.
     */
    public MissionRun next(final UUID nextId, final Instant startedAt) {
        return next(nextId, missionId, startedAt);
    }

    /**
     * Returns the next run, optionally belonging to another mission.
     */
    public MissionRun next(
            final UUID nextId,
            final String nextMissionId,
            final Instant startedAt) {

        return new MissionRun(
                nextId,
                sessionId,
                nextMissionId,
                number + 1,
                MissionRunStatus.ACTIVE,
                startedAt,
                null);
    }

    /**
     * Returns this run as completed.
     */
    public MissionRun complete(final Instant endedAt) {
        return new MissionRun(
                id,
                sessionId,
                missionId,
                number,
                MissionRunStatus.COMPLETED,
                startedAt,
                endedAt);
    }
}
