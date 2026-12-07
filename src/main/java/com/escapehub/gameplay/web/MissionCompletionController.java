package com.escapehub.gameplay.web;

import com.escapehub.gameplay.application.MissionCompletionResult;
import com.escapehub.gameplay.application.MissionCompletionService;
import java.security.Principal;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * US-038: the completion of the mission of a session's active run.
 *
 * <p>Status mapping: 200 status shown or completion recorded, 403 not a participant (Spring Security),
 * 404 unknown session, 409 conditions not met, mission already completed, or session no longer active.</p>
 */
@RestController
public class MissionCompletionController {

    private final MissionCompletionService service;

    /**
     * Creates the controller.
     *
     * @param service mission completion use cases
     */
    public MissionCompletionController(final MissionCompletionService service) {
        this.service = service;
    }

    /**
     * Shows the status of the mission: its status, the times, the total duration and what is still missing.
     *
     * @param sessionId the session
     * @param principal the authenticated user
     * @return the status of the mission
     */
    @GetMapping("/game-sessions/{sessionId}/mission")
    public MissionCompletionService.MissionView mission(
            @PathVariable final UUID sessionId, final Principal principal) {
        return service.view(sessionId, principal.getName());
    }

    /**
     * Records the completion of the mission. It is refused with 409, and changes nothing, when a required
     * condition is not met or the mission is already completed.
     *
     * @param sessionId the session
     * @param principal the authenticated user
     * @return the outcome and the status of the mission
     */
    @PostMapping("/game-sessions/{sessionId}/mission/complete")
    public ResponseEntity<MissionCompletionService.Completion> complete(
            @PathVariable final UUID sessionId, final Principal principal) {
        final MissionCompletionService.Completion completion = service.complete(sessionId, principal.getName());
        final HttpStatus status = completion.outcome() == MissionCompletionResult.Status.COMPLETED
                ? HttpStatus.OK
                : HttpStatus.CONFLICT;
        return ResponseEntity.status(status).body(completion);
    }

    /**
     * Maps an unknown session to 404.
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
}
