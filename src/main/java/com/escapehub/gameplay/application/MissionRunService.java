
package com.escapehub.gameplay.application;

import com.escapehub.evidence.application.EvidenceRepository;
import com.escapehub.gameplay.domain.Game;
import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.GameState;
import com.escapehub.gameplay.domain.MissionRun;
import com.escapehub.gameplay.domain.MissionSnapshot;
import com.escapehub.mission.application.MissionCatalog;
import java.time.Clock;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

/**
 * Manages mission runs and their persisted progress.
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
    private final GameRepository games;
    private final EvidenceRepository evidence;
    private final MissionCatalog missionCatalog;

    /**
     * Creates the service with mission configuration and save/resume support.
     *
     * @param sessions session metadata
     * @param sharedState participation checks and active-run state
     * @param missionRuns mission-run storage
     * @param clock source of the current time
     * @param games game-state storage
     * @param evidence evidence storage
     * @param missionCatalog configured mission definitions
     */
    @Autowired
    public MissionRunService(
            final GameSessionRepository sessions,
            final SharedStateService sharedState,
            final MissionRunRepository missionRuns,
            final Clock clock,
            final GameRepository games,
            final EvidenceRepository evidence,
            final MissionCatalog missionCatalog) {
        this.sessions = sessions;
        this.sharedState = sharedState;
        this.missionRuns = missionRuns;
        this.clock = clock;
        this.games = games;
        this.evidence = evidence;
        this.missionCatalog = missionCatalog;
    }

    /**
     * Backward-compatible constructor for callers using save/resume without mission configuration.
     *
     * @param sessions session metadata
     * @param sharedState participation checks and active-run state
     * @param missionRuns mission-run storage
     * @param clock source of the current time
     * @param games game-state storage
     * @param evidence evidence storage
     */
    public MissionRunService(
            final GameSessionRepository sessions,
            final SharedStateService sharedState,
            final MissionRunRepository missionRuns,
            final Clock clock,
            final GameRepository games,
            final EvidenceRepository evidence) {
        this.sessions = sessions;
        this.sharedState = sharedState;
        this.missionRuns = missionRuns;
        this.clock = clock;
        this.games = games;
        this.evidence = evidence;
        this.missionCatalog = null;
    }

    /**
     * Backward-compatible constructor for mission-run lifecycle operations.
     *
     * @param sessions session metadata
     * @param sharedState participation checks and active-run state
     * @param missionRuns mission-run storage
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
        this.games = null;
        this.evidence = null;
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
            throw new IllegalStateException("Mission catalog is not available.");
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
     * Saves the complete current state of the active mission run.
     *
     * @param sessionId the session
     * @param username the requesting participant
     * @return the persisted mission snapshot
     */
    public synchronized MissionSnapshot saveRun(
            final UUID sessionId,
            final String username) {
        requireSnapshotRepositories();

        final GameState state = sharedState.snapshot(sessionId, username);

        final MissionRun run = missionRuns.findActiveBySessionId(sessionId)
                .filter(active -> active.id().equals(state.missionRunId()))
                .orElseThrow(() -> new IllegalStateException(
                        "Η ενεργή αποστολή δεν είναι διαθέσιμη."));

        final Game game = games.findByMissionRunId(run.id())
                .orElseThrow(() -> new IllegalStateException(
                        "Δεν βρέθηκε αποθηκευμένη κατάσταση αποστολής."));

        return new MissionSnapshot(
                run,
                game.snapshot(),
                evidence.findByMissionRunId(run.id()),
                clock.instant());
    }

    /**
     * Restores the active mission run from durable storage.
     *
     * @param sessionId the session
     * @param username the requesting participant
     * @return the restored mission snapshot
     */
    public synchronized MissionSnapshot resumeRun(
            final UUID sessionId,
            final String username) {
        requireSnapshotRepositories();
        sharedState.requireParticipant(sessionId, username);

        final MissionRun run = missionRuns.findActiveBySessionId(sessionId)
                .orElseThrow(() -> new IllegalStateException(
                        "Η συνεδρία δεν έχει ενεργή αποστολή."));

        final Game game = games.findByMissionRunId(run.id())
                .orElseThrow(() -> new IllegalStateException(
                        "Δεν βρέθηκε αποθηκευμένη κατάσταση αποστολής."));

        return new MissionSnapshot(
                run,
                game.snapshot(),
                evidence.findByMissionRunId(run.id()),
                clock.instant());
    }

    private void requireSnapshotRepositories() {
        if (games == null || evidence == null) {
            throw new IllegalStateException(
                    "Mission save/resume requires game and evidence repositories.");
        }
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
