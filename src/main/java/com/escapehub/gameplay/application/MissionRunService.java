package com.escapehub.gameplay.application;

import com.escapehub.evidence.application.EvidenceRepository;
import com.escapehub.gameplay.domain.Game;
import com.escapehub.gameplay.domain.GameState;
import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.MissionRun;
import com.escapehub.gameplay.domain.MissionSnapshot;

import java.time.Clock;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Manages mission runs and their persisted progress.
 *
 * <p>The session keeps authorization and participants; the run owns the gameplay progress. The first run of a
 * session starts together with its game on first entry. The session creator can start the next run: the
 * previous run is completed and stays readable, and the new run starts with a fresh game, so its inventory,
 * puzzles and stages are independent of every earlier run.</p>
 */
@Service
public class MissionRunService {

    private final GameSessionRepository sessions;
    private final SharedStateService sharedState;
    private final MissionRunRepository missionRuns;
    private final Clock clock;
    private final GameRepository games;
    private final EvidenceRepository evidence;

    /**
     * Creates the service for callers that only use mission-run lifecycle operations.
     *
     * @param sessions session metadata
     * @param sharedState participant checks and active-run state
     * @param missionRuns mission-run storage
     * @param clock source of the current time
     */
    public MissionRunService(
            final GameSessionRepository sessions,
            final SharedStateService sharedState,
            final MissionRunRepository missionRuns,
            final Clock clock) {
        this(sessions, sharedState, missionRuns, clock, null, null);
    }

    /**
     * Creates the service.
     *
     * @param sessions    session metadata
     * @param sharedState participation checks and active-run state
     * @param missionRuns mission-run storage
     * @param clock       source of the save time
     * @param games       game-state storage
     * @param evidence    evidence storage
     */
    @Autowired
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
    }

    /**
     * Completes the active run and starts a new one with an independent game.
     *
     * @param sessionId the session
     * @param username  the requesting user; must be the session creator
     * @return the new active run
     * @throws AccessDeniedException when the user is not a participant or not the creator of the session
     */
    public synchronized MissionRun startNewRun(final UUID sessionId, final String username) {
        sharedState.requireParticipant(sessionId, username);
        final GameSession session = sessions.findById(sessionId)
                .orElseThrow(() -> new NoSuchElementException("Η συνεδρία δεν βρέθηκε."));
        if (!session.creatorUsername().equalsIgnoreCase(username.trim())) {
            throw new AccessDeniedException(
                    "Μόνο ο δημιουργός μπορεί να ξεκινήσει νέο run.");
        }
        // The first run is created lazily with its game; make sure it exists before starting the next one.
        sharedState.snapshot(sessionId, username);
        return missionRuns.startNext(sessionId, UUID.randomUUID(), clock.instant())
                .orElseThrow(() -> new IllegalStateException(
                        "Η συνεδρία δεν έχει ενεργό mission run."));
    }

    /**
     * Saves the complete current state of the active mission run.
     *
     * @param sessionId the session
     * @param username  the requesting participant
     * @return the persisted mission snapshot
     */
    public synchronized MissionSnapshot saveRun(final UUID sessionId, final String username) {
        requireSnapshotRepositories();
        final GameState state = sharedState.snapshot(sessionId, username);
        final MissionRun run = missionRuns.findActiveBySessionId(sessionId)
                .filter(active -> active.id().equals(state.missionRunId()))
                .orElseThrow(() -> new IllegalStateException(
                        "Η ενεργή αποστολή δεν είναι διαθέσιμη."));
        final Game game = games.findByMissionRunId(run.id())
                .orElseThrow(() -> new IllegalStateException(
                        "Δεν βρέθηκε αποθηκευμένη κατάσταση αποστολής."));
        games.save(game);
        return new MissionSnapshot(
                run, game.snapshot(), evidence.findByMissionRunId(run.id()), clock.instant());
    }

    /**
     * Restores the active mission run from durable storage.
     *
     * @param sessionId the session
     * @param username  the requesting participant
     * @return the restored mission snapshot
     */
    public synchronized MissionSnapshot resumeRun(final UUID sessionId, final String username) {
        requireSnapshotRepositories();
        sharedState.requireParticipant(sessionId, username);
        final MissionRun run = missionRuns.findActiveBySessionId(sessionId)
                .orElseThrow(() -> new IllegalStateException(
                        "Η συνεδρία δεν έχει ενεργή αποστολή."));
        final Game game = games.findByMissionRunId(run.id())
                .orElseThrow(() -> new IllegalStateException(
                        "Δεν βρέθηκε αποθηκευμένη κατάσταση αποστολής."));
        return new MissionSnapshot(
                run, game.snapshot(), evidence.findByMissionRunId(run.id()), clock.instant());
    }

    private void requireSnapshotRepositories() {
        if (games == null || evidence == null) {
            throw new IllegalStateException(
                    "Mission save/resume requires game and evidence repositories.");
        }
    }

    /**
     * Lists the runs of a session, oldest first.
     *
     * @param sessionId the session
     * @param username  the requesting participant
     * @return the runs of that session only
     */
    public List<MissionRun> listRuns(final UUID sessionId, final String username) {
        sharedState.requireParticipant(sessionId, username);
        return missionRuns.findBySessionId(sessionId);
    }
}
