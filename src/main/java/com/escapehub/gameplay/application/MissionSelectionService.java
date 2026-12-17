package com.escapehub.gameplay.application;

import com.escapehub.evidence.application.EvidenceRepository;
import com.escapehub.gameplay.domain.Game;
import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.GameStatus;
import com.escapehub.gameplay.domain.MissionRun;
import com.escapehub.gameplay.domain.MissionRunStatus;
import com.escapehub.mission.application.MissionCatalog;
import com.escapehub.mission.domain.MissionDefinition;
import java.time.Clock;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

/**
 * US-048: lets the creator of a session choose which mission of the {@link MissionCatalog} the team plays, and
 * lets every participant see that choice.
 *
 * <p>The choice is stored as the {@code missionId} of the session's active {@link MissionRun}, so all members read
 * the same value. Choosing never ends a run by mistake:</p>
 * <ul>
 *   <li>no run yet: the first run starts with the chosen mission;</li>
 *   <li>a run that was never played (no progress, no evidence): it is replaced, not completed, so no empty run
 *       stays in the history;</li>
 *   <li>a run that is in progress with another mission: refused, the team continues it (US-037 save and resume);</li>
 *   <li>a run whose mission is completed: a new run of the chosen mission starts and the old one stays readable.</li>
 * </ul>
 */
@Service
public class MissionSelectionService {

    private final GameSessionRepository sessions;
    private final SharedStateService sharedState;
    private final MissionRunRepository missionRuns;
    private final GameRepository games;
    private final EvidenceRepository evidence;
    private final MissionCatalog missionCatalog;
    private final GameStateService gameStates;
    private final Clock clock;

    /**
     * Creates the service.
     *
     * @param sessions session metadata
     * @param sharedState participation checks
     * @param missionRuns mission-run storage
     * @param games game storage, to see whether a run was played
     * @param evidence evidence storage, to see whether a run was played
     * @param missionCatalog the configured missions
     * @param gameStates the game service; its lock keeps a choice from racing with the first entry into the game
     * @param clock source of the current time
     */
    public MissionSelectionService(
            final GameSessionRepository sessions,
            final SharedStateService sharedState,
            final MissionRunRepository missionRuns,
            final GameRepository games,
            final EvidenceRepository evidence,
            final MissionCatalog missionCatalog,
            final GameStateService gameStates,
            final Clock clock) {
        this.sessions = sessions;
        this.sharedState = sharedState;
        this.missionRuns = missionRuns;
        this.games = games;
        this.evidence = evidence;
        this.missionCatalog = missionCatalog;
        this.gameStates = gameStates;
        this.clock = clock;
    }

    /**
     * Lists every mission that the catalog loads.
     *
     * @return the available missions
     */
    public List<MissionSummary> availableMissions() {
        return missionCatalog.findAll().stream()
                .map(mission -> new MissionSummary(mission.id(), mission.name()))
                .toList();
    }

    /**
     * Shows what the team can choose and what is chosen now. Every participant sees the same.
     *
     * @param sessionId the session
     * @param username the requesting participant
     * @return the missions, the chosen one and what the user may do
     * @throws NoSuchElementException when the session does not exist
     * @throws AccessDeniedException when the user is not a participant
     * @throws IllegalStateException when the session is no longer active
     */
    public SelectionView view(final UUID sessionId, final String username) {
        sharedState.requireParticipant(sessionId, username);
        final GameSession session = findSession(sessionId);
        final Optional<MissionRun> run = missionRuns.findActiveBySessionId(sessionId);
        final boolean completed = run.map(this::isCompleted).orElse(false);
        final boolean inProgress = run.map(active -> !isCompleted(active) && hasProgress(active)).orElse(false);
        final String selected = run.map(MissionRun::missionId).orElse(null);
        final List<MissionOption> options = missionCatalog.findAll().stream()
                .map(mission -> new MissionOption(mission.id(), mission.name(), mission.id().equals(selected)))
                .toList();
        return new SelectionView(
                options,
                selected,
                run.map(MissionRun::id).orElse(null),
                run.map(MissionRun::number).orElse(null),
                session.creatorUsername().equalsIgnoreCase(username.trim()),
                inProgress,
                completed);
    }

    /**
     * Chooses the mission of the session; only the creator may do it.
     *
     * @param sessionId the session
     * @param username the requesting user, who must be the creator
     * @param missionId a mission of the catalog
     * @return the selection after the choice
     * @throws NoSuchElementException when the session or the mission does not exist
     * @throws AccessDeniedException when the user is not the creator
     * @throws IllegalStateException when the current run is in progress with another mission
     */
    public SelectionView select(final UUID sessionId, final String username, final String missionId) {
        sharedState.requireParticipant(sessionId, username);
        final GameSession session = findSession(sessionId);
        if (!session.creatorUsername().equalsIgnoreCase(username.trim())) {
            throw new AccessDeniedException("Μόνο ο δημιουργός της συνεδρίας μπορεί να επιλέξει αποστολή.");
        }
        if (missionId == null || missionId.isBlank()) {
            throw new IllegalArgumentException("Απαιτείται αναγνωριστικό αποστολής.");
        }
        final MissionDefinition mission = missionCatalog.findById(missionId.trim())
                .orElseThrow(() -> new NoSuchElementException("Η αποστολή δεν βρέθηκε: " + missionId.trim()));

        // The game service lock is held so that nobody enters the game and creates a run in between.
        synchronized (gameStates) {
            applyChoice(sessionId, mission.id());
        }
        return view(sessionId, username);
    }

    private void applyChoice(final UUID sessionId, final String missionId) {
        final Optional<MissionRun> active = missionRuns.findActiveBySessionId(sessionId);
        if (active.isEmpty()) {
            missionRuns.save(MissionRun.first(UUID.randomUUID(), sessionId, missionId, clock.instant()));
            return;
        }
        final MissionRun run = active.get();
        final boolean completed = isCompleted(run);
        if (!completed && run.missionId().equals(missionId)) {
            return;
        }
        if (completed) {
            missionRuns.startNext(sessionId, UUID.randomUUID(), missionId, clock.instant())
                    .orElseThrow(() -> new IllegalStateException("Η συνεδρία δεν έχει ενεργό mission run."));
            return;
        }
        if (hasProgress(run)) {
            throw new IllegalStateException(
                    "Η τρέχουσα αποστολή έχει πρόοδο. Συνεχίστε την ή ολοκληρώστε την πριν επιλέξετε άλλη.");
        }
        if (missionRuns.discardActive(run.id())) {
            games.discardByMissionRunId(run.id());
        }
        missionRuns.save(new MissionRun(
                UUID.randomUUID(), sessionId, missionId, run.number(), MissionRunStatus.ACTIVE,
                clock.instant(), null));
    }

    private boolean isCompleted(final MissionRun run) {
        return games.findByMissionRunId(run.id())
                .map(game -> game.snapshot().status() == GameStatus.COMPLETED)
                .orElse(false);
    }

    private boolean hasProgress(final MissionRun run) {
        final boolean played = games.findByMissionRunId(run.id())
                .map(Game::snapshot)
                .map(state -> state.version() > 0)
                .orElse(false);
        return played || !evidence.findByMissionRunId(run.id()).isEmpty();
    }

    private GameSession findSession(final UUID sessionId) {
        return sessions.findById(sessionId)
                .orElseThrow(() -> new NoSuchElementException("Η συνεδρία δεν βρέθηκε."));
    }

    /**
     * A mission of the catalog.
     *
     * @param id the mission id
     * @param name the player-facing name
     */
    public record MissionSummary(String id, String name) {
    }

    /**
     * A mission as offered to the team.
     *
     * @param id the mission id
     * @param name the player-facing name
     * @param selected whether the active run plays this mission
     */
    public record MissionOption(String id, String name, boolean selected) {
    }

    /**
     * What the team sees about the choice of the mission.
     *
     * @param missions every mission of the catalog
     * @param selectedMissionId the mission of the active run, or {@code null} while the session has no run yet
     * @param runId the active run, or {@code null}
     * @param runNumber the number of the active run, or {@code null}
     * @param canSelect whether the requesting user is the creator and may choose
     * @param inProgress whether the active run has progress that can be continued
     * @param completed whether the mission of the active run is completed
     */
    public record SelectionView(
            List<MissionOption> missions,
            String selectedMissionId,
            UUID runId,
            Integer runNumber,
            boolean canSelect,
            boolean inProgress,
            boolean completed) {
    }
}
