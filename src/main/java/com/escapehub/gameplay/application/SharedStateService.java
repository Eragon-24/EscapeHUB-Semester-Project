
package com.escapehub.gameplay.application;

import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.GameState;
import com.escapehub.gameplay.domain.MissionRun;
import com.escapehub.gameplay.domain.SharedStateUpdate;
import com.escapehub.mission.application.MissionCatalog;
import com.escapehub.mission.domain.MissionDefinition;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

/**
 * US-015: validates requested shared-state changes and delegates every mutation to the US-013
 * GameStateService, which publishes the resulting update to the session's subscribers.
 */
@Service
public class SharedStateService {

    /** Allowed state keys. */
    public static final Pattern KEY_PATTERN = Pattern.compile("[A-Za-z0-9._:-]{1,64}");

    /** Longest allowed value. */
    public static final int MAX_VALUE_LENGTH = 1000;

    /** Keys with this prefix carry puzzle progress and are published only by the server. */
    public static final String PROGRESS_KEY_PREFIX = "progress.";

    /** Keys with this prefix are the session inventory. */
    public static final String INVENTORY_KEY_PREFIX = "inventory.";

    /** Keys with this prefix record server-validated item interactions (US-029, US-041). */
    public static final String INTERACTIONS_KEY_PREFIX = "interactions.";

    /** Keys with this prefix record server-validated puzzle or room unlocks (US-029, US-041). */
    public static final String UNLOCKED_KEY_PREFIX = "unlocked.";

    private static final Set<String> RESERVED_KEYS = Set.of(
            "game.currentRoomId",
            "game.status",
            "game.exitUnlocked");

    private final GameSessionRepository sessions;
    private final SessionParticipantsRepository participants;
    private final GameStateService gameStates;
    private final List<StateChangeRule> rules;
    private final RoomItemCatalog itemCatalog;
    private final MissionRunRepository missionRuns;
    private final MissionCatalog missionCatalog;

    /**
     * Creates the service.
     *
     * @param sessions session metadata
     * @param participants session participants
     * @param gameStates the US-013 game state service
     * @param rules rules contributed by gameplay stories; may be empty
     * @param itemCatalog catalog of pickable room items
     */
    public SharedStateService(
            final GameSessionRepository sessions,
            final SessionParticipantsRepository participants,
            final GameStateService gameStates,
            final List<StateChangeRule> rules,
            final RoomItemCatalog itemCatalog) {
        this.sessions = sessions;
        this.participants = participants;
        this.gameStates = gameStates;
        this.rules = List.copyOf(rules);
        this.itemCatalog = itemCatalog;
        this.missionRuns = null;
        this.missionCatalog = null;
    }

    /**
     * Creates the service using configuration-based mission definitions.
     */
    @Autowired
    public SharedStateService(
            final GameSessionRepository sessions,
            final SessionParticipantsRepository participants,
            final GameStateService gameStates,
            final List<StateChangeRule> rules,
            final MissionRunRepository missionRuns,
            final MissionCatalog missionCatalog) {
        this.sessions = sessions;
        this.participants = participants;
        this.gameStates = gameStates;
        this.rules = List.copyOf(rules);
        this.itemCatalog = null;
        this.missionRuns = missionRuns;
        this.missionCatalog = missionCatalog;
    }

    /**
     * Checks that the user belongs to an existing, active session.
     */
    public void requireParticipant(final UUID sessionId, final String username) {
        final GameSession session = sessions.findById(sessionId)
                .orElseThrow(() -> new NoSuchElementException("Η συνεδρία δεν βρέθηκε."));

        final String user = username == null ? "" : username.trim();
        final var tracked = participants.findBySessionId(sessionId);

        final boolean joined = tracked
                .map(p -> p.getPlayers().stream()
                        .anyMatch(player -> player.equalsIgnoreCase(user)))
                .orElse(session.creatorUsername().equalsIgnoreCase(user));

        if (user.isEmpty() || !joined) {
            throw new AccessDeniedException("Δεν συμμετέχεις σε αυτή τη συνεδρία.");
        }

        if (tracked.map(p -> !p.isActive()).orElse(false)) {
            throw new IllegalStateException("Η συνεδρία δεν είναι πλέον ενεργή.");
        }
    }

    /**
     * Returns the current official game state. The game is initialized on first access.
     */
    public GameState snapshot(final UUID sessionId, final String username) {
        final GameSession session = sessions.findById(sessionId)
                .orElseThrow(() -> new NoSuchElementException("Η συνεδρία δεν βρέθηκε."));

        requireParticipant(sessionId, username);

        try {
            return gameStates.enterGame(session.joinCode(), username.trim());
        } catch (SecurityException e) {
            throw new AccessDeniedException(e.getMessage());
        }
    }

    /**
     * Validates and applies a participant's requested attribute change.
     */
    public SharedStateUpdate applyChange(
            final UUID sessionId,
            final String username,
            final String key,
            final String value) {

        requireParticipant(sessionId, username);
        if (key == null || !KEY_PATTERN.matcher(key).matches() || RESERVED_KEYS.contains(key)
                || key.startsWith(PROGRESS_KEY_PREFIX)
                || key.startsWith(INVENTORY_KEY_PREFIX)
                || key.startsWith(INTERACTIONS_KEY_PREFIX)
                || key.startsWith(UNLOCKED_KEY_PREFIX)) {
            throw new StateChangeRejectedException("Μη έγκυρο κλειδί κατάστασης.");
        }

        if (value == null || value.length() > MAX_VALUE_LENGTH) {
            throw new StateChangeRejectedException("Μη έγκυρη τιμή κατάστασης.");
        }

        final String author = username.trim();

        for (final StateChangeRule rule : rules) {
            rule.check(sessionId, author, key, value);
        }

        final GameSession session = sessions.findById(sessionId)
                .orElseThrow(() -> new NoSuchElementException("Η συνεδρία δεν βρέθηκε."));

        try {
            gameStates.enterGame(session.joinCode(), author);
            return gameStates.updateAttributeAndPublish(
                    session.joinCode(), author, key, value);
        } catch (SecurityException e) {
            throw new AccessDeniedException(e.getMessage());
        }
    }

    /**
     * Picks up a configured room item into the mission inventory exactly once.
     */
    public synchronized SharedStateUpdate interact(
            final UUID sessionId,
            final String username,
            final String objectId,
            final String action) {

        requireParticipant(sessionId, username);

        final GameSession session = sessions.findById(sessionId)
                .orElseThrow(() -> new NoSuchElementException("Session not found"));

        final String author = username.trim();

        try {
            final GameState current = gameStates.enterGame(session.joinCode(), author);

            if (!"pickup".equalsIgnoreCase(action)
                    && !"collect".equalsIgnoreCase(action)) {
                throw new StateChangeRejectedException("Unsupported item action");
            }

            final boolean itemExists;

            if (missionCatalog != null) {
                final MissionRun run = missionRuns.findById(current.missionRunId())
                        .orElseThrow(() -> new IllegalStateException("Mission run not found"));

                final MissionDefinition mission = missionCatalog.findById(run.missionId())
                        .orElseThrow(() -> new IllegalStateException(
                                "Mission not found: " + run.missionId()));

                final MissionDefinition.Room room = mission.rooms().stream()
                        .filter(candidate -> candidate.id().equals(current.currentRoomId()))
                        .findFirst()
                        .orElseThrow(() -> new IllegalStateException(
                                "Room not found in mission: " + current.currentRoomId()));

                itemExists = objectId != null && room.items().containsKey(objectId);
            } else {
                itemExists = objectId != null
                        && itemCatalog.contains(current.currentRoomId(), objectId);
            }

            if (!itemExists) {
                throw new StateChangeRejectedException("Object is not in the current room");
            }

            final String inventoryKey = INVENTORY_KEY_PREFIX + objectId;

            if (current.attributes().containsKey(inventoryKey)) {
                throw new StateChangeRejectedException("Item has already been picked up");
            }

            return gameStates.updateAttributeAndPublish(
                    session.joinCode(), author, inventoryKey, "true");

        } catch (SecurityException e) {
            throw new AccessDeniedException(e.getMessage());
        }
    }
}