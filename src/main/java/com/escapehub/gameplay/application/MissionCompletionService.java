package com.escapehub.gameplay.application;

import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.GameState;
import com.escapehub.gameplay.domain.GameStatus;
import com.escapehub.gameplay.domain.MissionCompletion;
import com.escapehub.gameplay.domain.MissionRun;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * US-038: records when the mission of a session's active run was completed and how long the team needed.
 *
 * <p>Completion is decided by the server: it is recorded only when {@link MissionCompletion} is satisfied by the
 * progress of the run, and only once. The start time is the start of the mission run.</p>
 */
@Service
public class MissionCompletionService {

    private final GameSessionRepository sessions;
    private final SharedStateService sharedState;
    private final GameStateService gameStates;
    private final MissionRunRepository missionRuns;
    private final MissionCompletion completion;

    /**
     * Creates the service with the completion rule of the laboratory mission.
     */
    @Autowired
    public MissionCompletionService(
            final GameSessionRepository sessions,
            final SharedStateService sharedState,
            final GameStateService gameStates,
            final MissionRunRepository missionRuns) {
        this(sessions, sharedState, gameStates, missionRuns, MissionCompletion.laboratory());
    }

    /**
     * Creates the service with the completion rule of a specific mission.
     */
    public MissionCompletionService(
            final GameSessionRepository sessions,
            final SharedStateService sharedState,
            final GameStateService gameStates,
            final MissionRunRepository missionRuns,
            final MissionCompletion completion) {
        this.sessions = sessions;
        this.sharedState = sharedState;
        this.gameStates = gameStates;
        this.missionRuns = missionRuns;
        this.completion = completion;
    }

    /**
     * Shows the status of the mission of the active run.
     *
     * @param sessionId the session
     * @param username the requesting participant
     * @return the status, the times and, while the mission is in progress, what is still missing
     * @throws NoSuchElementException when the session does not exist
     * @throws org.springframework.security.access.AccessDeniedException when the user is not a participant
     * @throws IllegalStateException when the session is no longer active
     */
    public MissionView view(final UUID sessionId, final String username) {
        final GameState state = sharedState.snapshot(sessionId, username);
        return viewOf(state);
    }

    /**
     * Tries to record the completion of the mission.
     *
     * @param sessionId the session
     * @param username the participant who completes the mission
     * @return the outcome and the resulting status of the mission
     * @throws NoSuchElementException when the session does not exist
     * @throws org.springframework.security.access.AccessDeniedException when the user is not a participant
     * @throws IllegalStateException when the session is no longer active
     */
    public Completion complete(final UUID sessionId, final String username) {
        sharedState.requireParticipant(sessionId, username);
        // snapshot() also initializes the game of the session when needed
        sharedState.snapshot(sessionId, username);
        final GameSession session = sessions.findById(sessionId)
                .orElseThrow(() -> new NoSuchElementException("Η συνεδρία δεν βρέθηκε."));
        final MissionCompletionResult result =
                gameStates.completeMission(session.joinCode(), username.trim(), completion);
        return new Completion(result.status(), viewOf(result.state()));
    }

    private MissionView viewOf(final GameState state) {
        final MissionRun run = missionRuns.findById(state.missionRunId())
                .orElseThrow(() -> new IllegalStateException("Το mission run δεν βρέθηκε."));
        final boolean completed = state.status() == GameStatus.COMPLETED;
        final Long durationSeconds = completed ? durationSeconds(run.startedAt(), state.completedAt()) : null;
        final List<String> missing = completed
                ? List.of()
                : completion.unmet(state).stream().map(Enum::name).toList();
        return new MissionView(
                state.sessionId(),
                state.missionRunId(),
                state.status(),
                run.startedAt(),
                state.completedAt(),
                durationSeconds,
                missing);
    }

    private static long durationSeconds(final Instant startedAt, final Instant completedAt) {
        final Duration duration = Duration.between(startedAt, completedAt);
        return duration.isNegative() ? 0 : duration.toSeconds();
    }

    /**
     * The status of a mission.
     *
     * @param sessionId the session
     * @param missionRunId the run the mission belongs to
     * @param status {@code IN_PROGRESS} or {@code COMPLETED}
     * @param startedAt when the mission started
     * @param completedAt when it was completed, or {@code null} while it is in progress
     * @param durationSeconds seconds from start to completion, or {@code null} while it is in progress
     * @param missingRequirements the names of the conditions that are not met yet; empty once completed
     */
    public record MissionView(
            UUID sessionId,
            UUID missionRunId,
            GameStatus status,
            Instant startedAt,
            Instant completedAt,
            Long durationSeconds,
            List<String> missingRequirements) {
    }

    /**
     * The outcome of a completion attempt together with the status of the mission.
     *
     * @param outcome what happened
     * @param mission the mission after the attempt
     */
    public record Completion(MissionCompletionResult.Status outcome, MissionView mission) {
    }
}
