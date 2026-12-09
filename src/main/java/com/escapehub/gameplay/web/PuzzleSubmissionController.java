package com.escapehub.gameplay.web;

import com.escapehub.gameplay.application.PuzzleActionSubmissionResult;
import com.escapehub.gameplay.application.PuzzleSubmissionResult;
import com.escapehub.gameplay.application.SharedStateService;
import com.escapehub.gameplay.application.SubmitPuzzleActionService;
import com.escapehub.gameplay.application.SubmitPuzzleAnswerService;
import com.escapehub.gameplay.domain.GameState;
import com.escapehub.puzzle.application.RoomPuzzleResolver;
import com.escapehub.puzzle.application.PuzzleFactUnavailableException;
import com.escapehub.puzzle.application.PuzzlePromptService;

import java.security.Principal;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * US-022/US-025: lets a participant view puzzles and submit answers or ordered puzzle actions.
 *
 * <p>The answer is always checked on the server; the response only tells the participant whether it was accepted.
 * The puzzle's solution is never sent to the client.</p>
 */
@RestController
public class PuzzleSubmissionController {

    private final SubmitPuzzleAnswerService submitService;
    private final SubmitPuzzleActionService actionService;
    private final SharedStateService sharedState;
    private final RoomPuzzleResolver roomPuzzleResolver;
    private final PuzzlePromptService prompts;

    /**
     * Creates the controller.
     *
     * @param submitService the answer submission use case
     * @param sharedState   used to check that the user takes part in the session
     * @param roomPuzzleResolver resolves puzzles available in the current room
     */
    public PuzzleSubmissionController(
            final SubmitPuzzleAnswerService submitService,
            final SubmitPuzzleActionService actionService,
            final SharedStateService sharedState,
            final RoomPuzzleResolver roomPuzzleResolver,
            final PuzzlePromptService prompts) {
        this.submitService = submitService;
        this.actionService = actionService;
        this.sharedState = sharedState;
        this.roomPuzzleResolver = roomPuzzleResolver;
        this.prompts = prompts;
    }

    /**
     * Lists puzzle prompts and available action choices without exposing answers or their required order.
     *
     * @param sessionId the participant's game session
     * @param principal the authenticated user
     * @return the available puzzles
     */
    @GetMapping("/game-sessions/{sessionId}/puzzles")
    public List<PuzzleView> puzzles(@PathVariable final UUID sessionId, final Principal principal) {
        sharedState.requireParticipant(sessionId, principal.getName());
        final GameState execution = sharedState.snapshot(sessionId, principal.getName());
        return roomPuzzleResolver.findFor(execution).stream()
                .map(p -> {
                    return new PuzzleView(
                            p.id(),
                            prompts.promptFor(p, execution.missionRunId()),
                            p.isActionSequencePuzzle(),
                            p.requiredActions().stream().distinct().sorted().toList());
                })
                .toList();
    }

    /**
     * Submits an answer for a puzzle of the session.
     *
     * @param sessionId the participant's game session
     * @param puzzleId  the puzzle
     * @param answer    the submitted answer
     * @param principal the authenticated user
     * @return whether the answer was accepted, rejected, or the puzzle was already solved, with feedback
     */
    @PostMapping("/game-sessions/{sessionId}/puzzles/{puzzleId}/answer")
    public PuzzleSubmissionResult submit(
            @PathVariable final UUID sessionId,
            @PathVariable final String puzzleId,
            @RequestParam final String answer,
            final Principal principal) {
        return submitService.submit(sessionId, principal.getName(), puzzleId, answer);
    }

    /**
     * Submits one action in the configured sequence for an ordered puzzle.
     */
    @PostMapping("/game-sessions/{sessionId}/puzzles/{puzzleId}/actions/{actionId}")
    public PuzzleActionSubmissionResult submitAction(
            @PathVariable final UUID sessionId,
            @PathVariable final String puzzleId,
            @PathVariable final String actionId,
            final Principal principal) {
        return actionService.submit(sessionId, principal.getName(), puzzleId, actionId);
    }

    /**
     * Maps an unknown session or puzzle to 404.
     *
     * @param e the exception
     * @return the error body
     */
    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, String>> notFound(final NoSuchElementException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", e.getMessage()));
    }

    /**
     * Maps an inactive session to 409.
     *
     * @param e the exception
     * @return the error body
     */
    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, String>> conflict(final IllegalStateException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", e.getMessage()));
    }

    /**
     * Maps unsupported puzzle operations to 400.
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> badRequest(final IllegalArgumentException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", e.getMessage()));
    }

    /**
     * Reports an unavailable or invalid upstream record without treating it as a valid puzzle answer.
     */
    @ExceptionHandler(PuzzleFactUnavailableException.class)
    public ResponseEntity<Map<String, String>> unavailableFact(final PuzzleFactUnavailableException exception) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of("error", exception.getMessage()));
    }

    /**
     * A puzzle as shown to the players.
     *
     * @param id     the puzzle id
     * @param prompt the question
     */
    public record PuzzleView(String id, String prompt, boolean actionSequence, List<String> actions) {
    }
}
