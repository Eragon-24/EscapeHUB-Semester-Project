package com.escapehub.gameplay.web;

import com.escapehub.gameplay.application.InventoryService;
import com.escapehub.gameplay.domain.InventoryView;
import java.security.Principal;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * US-027: read-only access to the collected items of a mission run.
 *
 * <p>Status mapping: 200 participant, 302 to login when anonymous, 403 not a participant (Spring Security),
 * 404 unknown session or run, 409 inactive session.</p>
 */
@RestController
public class InventoryController {

    private final InventoryService service;

    /**
     * Creates the controller.
     *
     * @param service inventory read model
     */
    public InventoryController(final InventoryService service) {
        this.service = service;
    }

    /**
     * Returns the inventory of the session's active mission run.
     *
     * @param sessionId the session, used to authorize the request
     * @param principal the authenticated user
     * @return the collected items of the active run
     */
    @GetMapping("/game-sessions/{sessionId}/inventory")
    public InventoryView activeInventory(@PathVariable final UUID sessionId, final Principal principal) {
        return service.getInventory(sessionId, principal.getName());
    }

    /**
     * Returns the inventory of one specific mission run of the session, active or completed.
     *
     * @param sessionId the session, used to authorize the request
     * @param missionRunId the run
     * @param principal the authenticated user
     * @return the collected items of that run
     */
    @GetMapping("/game-sessions/{sessionId}/mission-runs/{missionRunId}/inventory")
    public InventoryView runInventory(
            @PathVariable final UUID sessionId,
            @PathVariable final UUID missionRunId,
            final Principal principal) {
        return service.getInventory(sessionId, missionRunId, principal.getName());
    }

    /**
     * Maps an unknown session or run to 404.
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
