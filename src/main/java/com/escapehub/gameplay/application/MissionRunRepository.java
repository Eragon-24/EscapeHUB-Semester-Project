package com.escapehub.gameplay.application;

import com.escapehub.gameplay.domain.MissionRun;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Storage of the mission runs of each game session (US-027). A session has exactly one active run.
 */
public interface MissionRunRepository {

    /**
     * Stores a run. A session cannot have two active runs.
     *
     * @param run the run
     * @return the stored run
     */
    MissionRun save(MissionRun run);

    /**
     * Finds a run by its identifier.
     *
     * @param id the run
     * @return the run, if it exists
     */
    Optional<MissionRun> findById(UUID id);

    /**
     * Finds the active run of a session.
     *
     * @param sessionId the session
     * @return the active run, if the session has one yet
     */
    Optional<MissionRun> findActiveBySessionId(UUID sessionId);

    /**
     * Lists the runs of a session, oldest first.
     *
     * @param sessionId the session
     * @return the runs of that session only
     */
    List<MissionRun> findBySessionId(UUID sessionId);

    /**
     * Atomically completes the active run of a session and starts the next one.
     *
     * @param sessionId the session
     * @param nextRunId identifier of the new run
     * @param now the time of the change
     * @return the new active run, or empty when the session has no active run
     */
    Optional<MissionRun> startNext(UUID sessionId, UUID nextRunId, Instant now);

    Optional<MissionRun> startNext(
            UUID sessionId,
            UUID nextRunId,
            String missionId,
            Instant now);

    /**
     * Removes the active run of a session that was never played (US-048), so that choosing another mission
     * does not leave an empty run behind. The data owned by the run goes with it.
     *
     * @param runId the active run to remove
     * @return true when an active run was removed
     */
    boolean discardActive(UUID runId);
}
