
package com.escapehub.gameplay.application;

import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.MissionRun;
import com.escapehub.mission.application.MissionCatalog;
import java.time.Clock;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

/**
 * US-027: manages the mission runs of a game session.
 *
 * <p>The session keeps authorization and participants; the run owns the gameplay progress.
 * The first run of a session starts together with its game on first entry. The session creator
 * can start the next run: the previous run is completed and stays readable, and the new run
 * starts with a fresh game, so its inventory, puzzles and stages are independent of every
 * earlier run.</p>
 */
@Service
public class MissionRunService {

    private final GameSessionRepository sessions;
    private final SharedStateService sharedState;
    private final MissionRunRepository missionRuns;
    private final Clock clock;
    private final MissionCatalog missionCatalog;

    /**
     * Creates the service with mission configuration support.
     *
     * @param sessions session metadata
     * @param sharedState participation checks and lazy start of the first run
     * @param missionRuns storage of the mission runs
     * @param clock source of the current time
     * @param missionCatalog configured mission definitions
     */
    @Autowired
    public MissionRunService(
            final GameSessionRepository sessions,
            final SharedStateService sharedState,
            final MissionRunRepository missionRuns,
            final Clock clock,
            final MissionCatalog missionCatalog) {
        this.sessions = sessions;
        this.sharedState = sharedState;
        this.missionRuns = missionRuns;
        this.clock = clock;
        this.missionCatalog = missionCatalog;
    }

    /**
     * Backward-compatible constructor for existing tests.
     *
     * @param sessions session metadata
     * @param sharedState participation checks and lazy start of the first run
     * @param missionRuns storage of the mission runs
     * @param clock source of the current time
     */
    public MissionRunService(
            final GameSessionRepository sessions,
            final SharedStateService sharedState,
            final MissionRunRepository missionRuns,
            final Clock clock) {
        this.sessions = sessions;
        this.sharedState = sharedState;
        this.missionRuns = missionRuns;
        this.clock = clock;
        this.missionCatalog = null;
    }

    /**
     * Completes the active run and starts a new one in the same mission.
     *
     * @param sessionId the session
     * @param username the requesting user; must be the session creator
     * @return the new active run
     */
    public synchronized MissionRun startNewRun(
            final UUID sessionId,
            final String username) {
        requireCreator(sessionId, username);
        sharedState.snapshot(sessionId, username);

        return missionRuns.startNext(
                        sessionId,
                        UUID.randomUUID(),
                        clock.instant())
                .orElseThrow(() -> new IllegalStateException(
                        "Η συνεδρία δεν έχει ενεργό mission run."));
    }

    /**
     * Completes the active run and starts a new one in the specified mission.
     *
     * @param sessionId the session
     * @param username the requesting user; must be the session creator
     * @param missionId the configured mission to start
     * @return the new active run
     */
    public synchronized MissionRun startNewRun(
            final UUID sessionId,
            final String username,
            final String missionId) {
        requireCreator(sessionId, username);

        if (missionCatalog == null) {
            throw new IllegalStateException(
                    "Mission catalog is not available.");
        }
        if (missionId == null || missionId.isBlank()) {
            throw new IllegalArgumentException("Mission id must not be blank.");
        }

        missionCatalog.findById(missionId)
                .orElseThrow(() -> new NoSuchElementException(
                        "Η αποστολή δεν βρέθηκε: " + missionId));

        sharedState.snapshot(sessionId, username);

        return missionRuns.startNext(
                        sessionId,
                        UUID.randomUUID(),
                        missionId,
                        clock.instant())
                .orElseThrow(() -> new IllegalStateException(
                        "Η συνεδρία δεν έχει ενεργό mission run."));
    }

    /**
     * Checks that the requester is a participant and the session creator.
     *
     * @param sessionId the session
     * @param username the requesting user
     */
    private void requireCreator(final UUID sessionId, final String username) {
        sharedState.requireParticipant(sessionId, username);

        final GameSession session = sessions.findById(sessionId)
                .orElseThrow(() -> new NoSuchElementException(
                        "Η συνεδρία δεν βρέθηκε."));

        if (!session.creatorUsername().equalsIgnoreCase(username.trim())) {
            throw new AccessDeniedException(
                    "Μόνο ο δημιουργός της συνεδρίας μπορεί να ξεκινήσει νέο run.");
        }
    }

    /**
     * Lists the runs of a session, oldest first.
     *
     * @param sessionId the session
     * @param username the requesting participant
     * @return the runs of that session only
     */
    public List<MissionRun> listRuns(
            final UUID sessionId,
            final String username) {
        sharedState.requireParticipant(sessionId, username);
        return missionRuns.findBySessionId(sessionId);
    }
}
