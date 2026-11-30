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

@RestController
public class InventoryController {

    private final InventoryService service;

    public InventoryController(final InventoryService service) {
        this.service = service;
    }

    @GetMapping("/game-sessions/{sessionId}/inventory")
    public InventoryView inventory(@PathVariable final UUID sessionId, final Principal principal) {
        return service.getInventory(sessionId, principal.getName());
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, String>> notFound(final NoSuchElementException e) {
        return error(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, String>> conflict(final IllegalStateException e) {
        return error(HttpStatus.CONFLICT, e.getMessage());
    }

    private ResponseEntity<Map<String, String>> error(final HttpStatus status, final String message) {
        return ResponseEntity.status(status).body(Map.of("error", message));
    }
}