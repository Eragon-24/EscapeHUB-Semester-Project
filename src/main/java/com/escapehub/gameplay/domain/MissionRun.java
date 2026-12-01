package com.escapehub.gameplay.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * One execution of a mission inside a game session (US-027).
 *
 * <p>The session owns the multiplayer concerns (participants, authorization, communication). The run owns the
 * gameplay progress: its {@link Game} holds the room, the inventory, the puzzles and the stages. A session
 * has exactly one active run; starting the next run completes the previous one, which stays readable.</p>
 *
 * @param id unique run identifier
 * @param sessionId the game session the run belongs to
 * @param number position of the run inside its session, starting at 1
 * @param status whether the run is the active one
 * @param startedAt when the run started
 * @param endedAt when the run was completed, or {@code null} while it is active
 */
public record MissionRun(
        UUID id,
        UUID sessionId,
        int number,
        MissionRunStatus status,
        Instant startedAt,
        Instant endedAt) {

    /**
     * Validates the run.
     */
    public MissionRun {
        Objects.requireNonNull(id, "Run id must not be null");
        Objects.requireNonNull(sessionId, "Session id must not be null");
        Objects.requireNonNull(status, "Run status must not be null");
        Objects.requireNonNull(startedAt, "Start time must not be null");
        if (number < 1) {
            throw new IllegalArgumentException("Run number must be at least 1");
        }
        if ((status == MissionRunStatus.ACTIVE) != (endedAt == null)) {
            throw new IllegalArgumentException("Only a completed run has an end time");
        }
    }

    /**
     * Creates the first, active run of a session.
     *
     * @param id id of the run
     * @param sessionId the session
     * @param startedAt when it starts
     * @return the first run
     */
    public static MissionRun first(final UUID id, final UUID sessionId, final Instant startedAt) {
        return new MissionRun(id, sessionId, 1, MissionRunStatus.ACTIVE, startedAt, null);
    }

    /**
     * Returns the run that follows this one in the same session.
     *
     * @param nextId id of the new run
     * @param startedAt when it starts
     * @return the new active run
     */
    public MissionRun next(final UUID nextId, final Instant startedAt) {
        return new MissionRun(nextId, sessionId, number + 1, MissionRunStatus.ACTIVE, startedAt, null);
    }

    /**
     * Returns this run as completed.
     *
     * @param endedAt when it ended
     * @return the completed run
     */
    public MissionRun complete(final Instant endedAt) {
        return new MissionRun(id, sessionId, number, MissionRunStatus.COMPLETED, startedAt, endedAt);
    }
}
