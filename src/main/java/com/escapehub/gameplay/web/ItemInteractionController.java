package com.escapehub.gameplay.web;

import com.escapehub.gameplay.application.SharedStateService;
import com.escapehub.gameplay.application.UseItemInInteractionService;
import com.escapehub.gameplay.domain.GameState;
import com.escapehub.gameplay.domain.ItemInteractionCatalog;
import com.escapehub.gameplay.domain.ItemInteractionResult;
import com.escapehub.gameplay.domain.ItemType;
import java.security.Principal;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * US-029: REST endpoints for viewing interaction points and using collected items on them.
 */
@RestController
public class ItemInteractionController {

    private final UseItemInInteractionService useItemService;
    private final SharedStateService sharedState;

    /**
     * Creates the controller.
     *
     * @param useItemService item interaction application service
     * @param sharedState    shared state service for session authorization and state inspection
     */
    public ItemInteractionController(
            final UseItemInInteractionService useItemService,
            final SharedStateService sharedState) {
        this.useItemService = useItemService;
        this.sharedState = sharedState;
    }

    /**
     * Lists available interaction points and whether each has been completed in this session.
     *
     * @param sessionId game session identifier
     * @param principal authenticated participant
     * @return list of interaction views (without revealing required items)
     */
    @GetMapping("/game-sessions/{sessionId}/interactions")
    public List<InteractionView> interactions(
            @PathVariable final UUID sessionId, final Principal principal) {
        final GameState state = sharedState.snapshot(sessionId, principal.getName());
        return ItemInteractionCatalog.findAll().stream()
                .map(rule -> new InteractionView(
                        rule.interactionId(),
                        rule.description(),
                        "COMPLETED".equals(
                                state.attributes().get("interactions." + rule.interactionId()))))
                .toList();
    }

    /**
     * Uses an item from the session inventory on the specified interaction point.
     *
     * @param sessionId     game session identifier
     * @param interactionId target interaction identifier
     * @param item          item type to use
     * @param principal     authenticated participant
     * @return result describing whether the item was accepted or rejected
     */
    @PostMapping("/game-sessions/{sessionId}/interactions/{interactionId}/use-item")
    public ItemInteractionResult useItem(
            @PathVariable final UUID sessionId,
            @PathVariable final String interactionId,
            @RequestParam final ItemType item,
            final Principal principal) {
        return useItemService.useItem(sessionId, principal.getName(), interactionId, item);
    }

    /**
     * Maps unknown session or interaction to 404 Not Found.
     *
     * @param exception thrown exception
     * @return error payload
     */
    @ExceptionHandler(NoSuchElementException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public Map<String, String> notFound(final NoSuchElementException exception) {
        return Map.of("error", exception.getMessage());
    }

    /**
     * Maps inactive session state to 409 Conflict.
     *
     * @param exception thrown exception
     * @return error payload
     */
    @ExceptionHandler(IllegalStateException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public Map<String, String> conflict(final IllegalStateException exception) {
        return Map.of("error", exception.getMessage());
    }

    /**
     * Maps invalid item parameters to 400 Bad Request.
     *
     * @param exception thrown exception
     * @return error payload
     */
    @ExceptionHandler({IllegalArgumentException.class, MethodArgumentTypeMismatchException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> badRequest(final Exception exception) {
        return Map.of("error", "Μη έγκυρο αντικείμενο αλληλεπίδρασης.");
    }

    /**
     * Player-facing projection of an interaction point.
     *
     * @param id          interaction identifier
     * @param description player-facing description
     * @param completed   whether the interaction has already been completed
     */
    public record InteractionView(String id, String description, boolean completed) {
    }
}