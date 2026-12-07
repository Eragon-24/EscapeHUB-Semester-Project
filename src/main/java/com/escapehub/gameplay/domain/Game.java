
package com.escapehub.gameplay.domain;

import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

public class Game {

    public static final String INITIAL_ROOM_ID = "abandoned-laboratory";

    private final UUID sessionId;
    private final UUID missionRunId;
    private String currentRoomId;
    private GameStatus status;
    private final Map<String, String> attributes = new HashMap<>();
    private final Set<String> completedPuzzleIds = new HashSet<>();
    private final Set<ItemType> collectedItems = new HashSet<>();
    private boolean exitUnlocked;
    private final Set<String> activeStageIds = new HashSet<>();
    private Instant completedAt;
    private long version;

    /**
     * Creates the game of one mission run using the original laboratory room.
     *
     * @param sessionId the session the run belongs to
     * @param missionRunId the run that owns this game and all of its progress
     */
    public Game(final UUID sessionId, final UUID missionRunId) {
        this(sessionId, missionRunId, INITIAL_ROOM_ID);
    }

    /**
     * Creates the game of one mission run using the configured initial room.
     *
     * @param sessionId the session the run belongs to
     * @param missionRunId the run that owns this game and all of its progress
     * @param initialRoomId the room where the mission starts
     */
    public Game(
            final UUID sessionId,
            final UUID missionRunId,
            final String initialRoomId) {

        this.sessionId = Objects.requireNonNull(sessionId, "Session id must not be null");
        this.missionRunId = Objects.requireNonNull(missionRunId, "Mission run id must not be null");

        if (initialRoomId == null || initialRoomId.isBlank()) {
            throw new IllegalArgumentException("Initial room id must not be blank");
        }

        this.currentRoomId = initialRoomId.trim();
        this.status = GameStatus.IN_PROGRESS;
    }

    /**
     * Rebuilds a game from its stored state, including the run that owns it.
     *
     * @param state the stored state
     * @return the restored game
     */
    public static Game restore(final GameState state) {
        Objects.requireNonNull(state, "Game state must not be null");
        final Game game = new Game(state.sessionId(), state.missionRunId());
        game.currentRoomId = state.currentRoomId();
        game.status = state.status();
        game.attributes.putAll(state.attributes());
        game.completedPuzzleIds.addAll(state.completedPuzzleIds());
        game.collectedItems.addAll(state.collectedItems());
        game.exitUnlocked = state.exitUnlocked();
        game.activeStageIds.addAll(state.activeStageIds());
        game.completedAt = state.completedAt();
        game.version = state.version();
        return game;
    }

    public UUID getSessionId() {
        return sessionId;
    }

    /**
     * Returns the mission run that owns this game.
     *
     * @return the run id
     */
    public UUID getMissionRunId() {
        return missionRunId;
    }

    public synchronized void changeRoom(final String roomId) {
        if (roomId == null || roomId.isBlank()) {
            throw new IllegalArgumentException("Room id must not be blank");
        }
        currentRoomId = roomId.trim();
        version++;
    }

    public synchronized void putAttribute(final String key, final String value) {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("Attribute key must not be blank");
        }
        if (value == null) {
            throw new IllegalArgumentException("Attribute value must not be null");
        }
        attributes.put(key.trim(), value);
        version++;
    }

    public synchronized boolean completePuzzle(final String puzzleId) {
        if (puzzleId == null || puzzleId.isBlank()) {
            throw new IllegalArgumentException("Puzzle id must not be blank");
        }
        final boolean changed = completedPuzzleIds.add(puzzleId.trim());
        if (changed) {
            version++;
        }
        return changed;
    }

    public synchronized boolean collectItem(final ItemType item) {
        if (item == null) {
            throw new IllegalArgumentException("Item must not be null");
        }
        final boolean changed = collectedItems.add(item);
        if (changed) {
            version++;
        }
        return changed;
    }

    public synchronized boolean hasItem(final ItemType item) {
        if (item == null) {
            return false;
        }
        return collectedItems.contains(item);
    }

    public synchronized boolean consumeItem(final ItemType item) {
        if (item == null) {
            throw new IllegalArgumentException("Item must not be null");
        }
        final boolean changed = collectedItems.remove(item);
        if (changed) {
            version++;
        }
        return changed;
    }

    public synchronized boolean unlockExit() {
        if (exitUnlocked) {
            return false;
        }
        exitUnlocked = true;
        version++;
        return true;
    }

    /**
     * US-026: activates a stage of the mission. A stage is activated only once.
     *
     * @param stageId the stage
     * @return true if this call activated it, false if it was already active (nothing changes)
     */
    public synchronized boolean activateStage(final String stageId) {
        if (stageId == null || stageId.isBlank()) {
            throw new IllegalArgumentException("Stage id must not be blank");
        }
        final boolean changed = activeStageIds.add(stageId.trim());
        if (changed) {
            version++;
        }
        return changed;
    }

    /**
     * US-038: records the completion of the mission. A mission is completed only once.
     *
     * @param at when the mission was completed
     * @throws IllegalStateException when the mission is already completed
     */
    public synchronized void completeMission(final Instant at) {
        Objects.requireNonNull(at, "Completion time must not be null");
        if (status == GameStatus.COMPLETED) {
            throw new IllegalStateException("Η αποστολή έχει ήδη ολοκληρωθεί.");
        }
        status = GameStatus.COMPLETED;
        completedAt = at;
        version++;
    }

    /**
     * Returns whether the mission of this game is completed (US-038).
     *
     * @return true once {@link #completeMission(Instant)} has been called
     */
    public synchronized boolean isMissionCompleted() {
        return status == GameStatus.COMPLETED;
    }

    public synchronized GameState snapshot() {
        return new GameState(
                sessionId,
                missionRunId,
                currentRoomId,
                status,
                attributes,
                completedPuzzleIds,
                collectedItems,
                exitUnlocked,
                version,
                activeStageIds,
                completedAt);
    }
}
