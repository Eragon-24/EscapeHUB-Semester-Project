package com.escapehub.gameplay.web;

import com.escapehub.gameplay.application.MissionSelectionService;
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
 * US-048: the mission catalog and the choice of the mission of a session.
 *
 * <p>Status mapping: 200 ok, 400 missing mission id, 403 not a participant or not the creator (Spring Security),
 * 404 unknown session or mission, 409 inactive session or a run in progress with another mission.</p>
 */
@RestController
public class MissionSelectionController {

    private final MissionSelectionService service;

    /**
     * Creates the controller.
     *
     * @param service the mission selection use cases
     */
    public MissionSelectionController(final MissionSelectionService service) {
        this.service = service;
    }

    /**
     * Lists the missions that the catalog loads.
     *
     * @return the available missions
     */
    @GetMapping("/missions")
    public List<MissionSelectionService.MissionSummary> missions() {
        return service.availableMissions();
    }

    /**
     * Shows the missions and the current choice of the session.
     *
     * @param sessionId the session
     * @param principal the authenticated participant
     * @return the selection
     */
    @GetMapping("/game-sessions/{sessionId}/mission-selection")
    public MissionSelectionService.SelectionView selection(
            @PathVariable final UUID sessionId, final Principal principal) {
        return service.view(sessionId, principal.getName());
    }

    /**
     * Chooses the mission of the session; only the creator may do it.
     *
     * @param sessionId the session
     * @param missionId a mission of the catalog
     * @param principal the authenticated creator
     * @return the selection after the choice
     */
    @PostMapping("/game-sessions/{sessionId}/mission-selection")
    public MissionSelectionService.SelectionView select(
            @PathVariable final UUID sessionId,
            @RequestParam final String missionId,
            final Principal principal) {
        return service.select(sessionId, principal.getName(), missionId);
    }

    /**
     * Maps an unknown session or mission to 404.
     *
     * @param e the exception
     * @return the error body
     */
    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, String>> notFound(final NoSuchElementException e) {
        return error(HttpStatus.NOT_FOUND, e.getMessage());
    }

    /**
     * Maps an inactive session or a run in progress to 409.
     *
     * @param e the exception
     * @return the error body
     */
    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, String>> conflict(final IllegalStateException e) {
        return error(HttpStatus.CONFLICT, e.getMessage());
    }

    /**
     * Maps a blank mission id to 400.
     *
     * @param e the exception
     * @return the error body
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> badRequest(final IllegalArgumentException e) {
        return error(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    private ResponseEntity<Map<String, String>> error(final HttpStatus status, final String message) {
        return ResponseEntity.status(status).body(Map.of("error", message));
    }
}
