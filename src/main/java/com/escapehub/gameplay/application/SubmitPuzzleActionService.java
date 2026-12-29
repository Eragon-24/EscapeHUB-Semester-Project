package com.escapehub.gameplay.application;

import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.ItemType;
import com.escapehub.puzzle.application.PuzzleCatalog;
import com.escapehub.puzzle.domain.PuzzleDefinition;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Handles player actions for puzzles whose solution is an ordered sequence. */
@Service
public class SubmitPuzzleActionService {

    private static final Map<String, Set<ItemType>> REWARDS = Map.of(
            "chest", Set.of(ItemType.LAB_KEY),
            "triad-keys", Set.of(ItemType.STORAGE_KEY, ItemType.OFFICE_KEY));

    private final GameSessionRepository sessions;
    private final SharedStateService sharedState;
    private final GameStateService gameStates;
    private final PuzzleCatalog catalog;

    public SubmitPuzzleActionService(
            final GameSessionRepository sessions,
            final SharedStateService sharedState,
            final GameStateService gameStates,
            final PuzzleCatalog catalog) {
        this.sessions = sessions;
        this.sharedState = sharedState;
        this.gameStates = gameStates;
        this.catalog = catalog;
    }

    /** Submits one action; only the next configured action advances the shared session progress. */
    public PuzzleActionSubmissionResult submit(
            final UUID sessionId, final String username, final String puzzleId, final String actionId) {
        sharedState.requireParticipant(sessionId, username);
        final PuzzleDefinition puzzle = catalog.findById(puzzleId)
                .orElseThrow(() -> new NoSuchElementException("Puzzle not found"));
        if (!puzzle.isActionSequencePuzzle()) {
            throw new IllegalArgumentException("Puzzle does not require an action sequence");
        }
        // Also initializes a new session's game before advancing its first action.
        sharedState.snapshot(sessionId, username);
        final GameSession session = sessions.findById(sessionId)
                .orElseThrow(() -> new NoSuchElementException("Session not found"));
        final PuzzleActionProgress progress = gameStates.performPuzzleAction(
                session.joinCode(),
                username.trim(),
                puzzle.id(),
                puzzle.requiredActions(),
                puzzle.requiredDistinctPlayers(),
                actionId,
                REWARDS.getOrDefault(puzzle.id(), Set.of()));
        final PuzzleActionSubmissionResult.Status status;
        final String message;
        if (progress.alreadySolved()) {
            status = PuzzleActionSubmissionResult.Status.ALREADY_SOLVED;
            message = "Puzzle is already solved.";
        } else if (!progress.actionAccepted()) {
            status = PuzzleActionSubmissionResult.Status.REJECTED;
            message = "That action is out of sequence or was already completed by this player.";
        } else if (progress.completed()) {
            status = PuzzleActionSubmissionResult.Status.COMPLETED;
            message = "The sequence is correct. Puzzle solved.";
        } else if (progress.waitingForPlayers()) {
            status = PuzzleActionSubmissionResult.Status.WAITING_FOR_PLAYERS;
            message = "The sequence is complete. Waiting for another player to contribute.";
        } else {
            status = PuzzleActionSubmissionResult.Status.ACCEPTED;
            message = "Correct action. Continue the sequence.";
        }
        return new PuzzleActionSubmissionResult(
                puzzle.id(), actionId, status, progress.completedActions(), progress.totalActions(), message);
    }
}
