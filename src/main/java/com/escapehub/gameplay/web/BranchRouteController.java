package com.escapehub.gameplay.web;

import com.escapehub.gameplay.application.BranchRouteService;
import com.escapehub.gameplay.application.DiscoveryResult;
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
 * US-036: endpoints for the branch routes of a session's active mission run.
 */
@RestController
public class BranchRouteController {

    private final BranchRouteService service;

    public BranchRouteController(final BranchRouteService service) {
        this.service = service;
    }

    /**
     * Shows the routes of the session.
     */
    @GetMapping("/game-sessions/{sessionId}/routes")
    public BranchRouteService.RoutesView routes(@PathVariable final UUID sessionId, final Principal principal) {
        return service.view(sessionId, principal.getName());
    }

    /**
     * Tries to make a discovery; a locked one is answered with 409 and changes nothing.
     */
    @PostMapping("/game-sessions/{sessionId}/routes/{routeId}/discoveries/{discoveryId}")
    public ResponseEntity<DiscoveryResult> explore(
            @PathVariable final UUID sessionId,
            @PathVariable final String routeId,
            @PathVariable final String discoveryId,
            final Principal principal) {
        final DiscoveryResult result = service.explore(sessionId, principal.getName(), routeId, discoveryId);
        final HttpStatus status = result.status() == DiscoveryResult.Status.LOCKED
                ? HttpStatus.CONFLICT
                : HttpStatus.OK;
        return ResponseEntity.status(status).body(result);
    }

    /**
     * Maps an unknown session or discovery to 404.
     */
    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, String>> notFound(final NoSuchElementException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", e.getMessage()));
    }

    /**
     * Maps an inactive session to 409.
     */
    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, String>> conflict(final IllegalStateException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", e.getMessage()));
    }
}
