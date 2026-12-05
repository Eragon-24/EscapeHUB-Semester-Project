package com.escapehub.gameplay.web;

import com.escapehub.gameplay.application.MissionRunService;
import com.escapehub.gameplay.domain.MissionRun;
import com.escapehub.gameplay.domain.MissionSnapshot;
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
import org.springframework.web.bind.annotation.RestController;

/**
 * US-027: the mission runs of a game session.
 *
 * <p>Status mapping: 201 new run, 200 list, 403 not a participant or not the creator (Spring Security),
 * 404 unknown session, 409 inactive session or no run to replace.</p>
 */
@RestController
public class MissionRunController {

    private final MissionRunService service;

    /**
     * Creates the controller.
     *
     * @param service mission run use cases
     */
    public MissionRunController(final MissionRunService service) {
        this.service = service;
    }

    /**
     * Starts the next mission run; only the session creator may do it.
     *
     * @param sessionId the session
     * @param principal the authenticated user
     * @return the new active run
     */
    @PostMapping("/game-sessions/{sessionId}/mission-runs")
    public ResponseEntity<MissionRun> startNewRun(
            @PathVariable final UUID sessionId, final Principal principal) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.startNewRun(sessionId, principal.getName()));
    }

    /**
     * Lists the runs of the session, oldest first.
     *
     * @param sessionId the session
     * @param principal the authenticated user
     * @return the runs
     */
    @GetMapping("/game-sessions/{sessionId}/mission-runs")
    public List<MissionRun> listRuns(@PathVariable final UUID sessionId, final Principal principal) {
        return service.listRuns(sessionId, principal.getName());
    }

    /**
     * Saves the active mission run so it can be restored after a restart.
     *
     * @param sessionId the session
     * @param principal the authenticated participant
     * @return the saved snapshot
     */
    @PostMapping({
            "/game-sessions/{sessionId}/mission-runs/save",
            "/game-sessions/{sessionId}/save"})
    public MissionSnapshot saveRun(
            @PathVariable final UUID sessionId, final Principal principal) {
        return service.saveRun(sessionId, principal.getName());
    }

    /**
     * Restores and returns the active mission run.
     *
     * @param sessionId the session
     * @param principal the authenticated participant
     * @return the restored snapshot
     */
    @PostMapping({
            "/game-sessions/{sessionId}/mission-runs/resume",
            "/game-sessions/{sessionId}/resume"})
    public MissionSnapshot resumeRun(
            @PathVariable final UUID sessionId, final Principal principal) {
        return service.resumeRun(sessionId, principal.getName());
    }

    /**
     * Maps an unknown session to 404.
     *
     * @param e the exception
     * @return the error body
     */
    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, String>> notFound(final NoSuchElementException e) {
        return error(HttpStatus.NOT_FOUND, e.getMessage());
    }

    /**
     * Maps an inactive session to 409.
     *
     * @param e the exception
     * @return the error body
     */
    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, String>> conflict(final IllegalStateException e) {
        return error(HttpStatus.CONFLICT, e.getMessage());
    }

    private ResponseEntity<Map<String, String>> error(final HttpStatus status, final String message) {
        return ResponseEntity.status(status).body(Map.of("error", message));
    }
}
