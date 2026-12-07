package com.escapehub.gameplay.domain;

/**
 * Status of the mission a {@link Game} belongs to (US-038).
 */
public enum GameStatus {
    /** The mission is being played. */
    IN_PROGRESS,
    /** The mission was completed; the completion time is recorded and cannot be recorded again. */
    COMPLETED
}
