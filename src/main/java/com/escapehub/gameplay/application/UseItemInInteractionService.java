package com.escapehub.gameplay.application;

import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.ItemInteractionCatalog;
import com.escapehub.gameplay.domain.ItemInteractionResult;
import com.escapehub.gameplay.domain.ItemInteractionRule;
import com.escapehub.gameplay.domain.ItemType;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * US-029: coordinates using an inventory item on a session interaction point.
 */
@Service
public class UseItemInInteractionService {

    private final GameSessionRepository sessions;
    private final SharedStateService sharedState;
    private final GameStateService gameStates;

    /**
     * Creates the use case service.
     *
     * @param sessions    game session repository
     * @param sharedState shared state facade used for authorization and game initialization
     * @param gameStates  authoritative game state mutator
     */
    public UseItemInInteractionService(
            final GameSessionRepository sessions,
            final SharedStateService sharedState,
            final GameStateService gameStates) {
        this.sessions = sessions;
        this.sharedState = sharedState;
        this.gameStates = gameStates;
    }

    /**
     * Attempts to use an item from the session's inventory on the specified interaction.
     *
     * @param sessionId     current game session identifier
     * @param username      authenticated participant
     * @param interactionId target interaction identifier
     * @param item          item to use
     * @return outcome indicating acceptance or rejection reason
     */
    public ItemInteractionResult useItem(
            final UUID sessionId,
            final String username,
            final String interactionId,
            final ItemType item) {
        sharedState.requireParticipant(sessionId, username);
        if (item == null) {
            throw new IllegalArgumentException("Απαιτείται επιλογή αντικειμένου.");
        }
        final ItemInteractionRule rule = ItemInteractionCatalog.findById(interactionId)
                .orElseThrow(() -> new NoSuchElementException("Η αλληλεπίδραση δεν βρέθηκε."));
        sharedState.snapshot(sessionId, username);
        final GameSession session = sessions.findById(sessionId)
                .orElseThrow(() -> new NoSuchElementException("Η συνεδρία δεν βρέθηκε."));
        return gameStates.useItemInInteraction(
                session.joinCode(), username.trim(), rule, item);
    }
}