package com.escapehub.puzzle.application;

/** Raised when a dynamic puzzle cannot safely obtain its required validated fact. */
public class PuzzleFactUnavailableException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** Creates the exception with a player-safe message. */
    public PuzzleFactUnavailableException() {
        super("The external laboratory record is temporarily unavailable. Please try again.");
    }

    /**
     * Creates the exception with the same player-safe message and the internal cause for diagnostics. The cause is
     * only for logs; it is never shown to players.
     *
     * @param cause what went wrong while obtaining the fact
     */
    public PuzzleFactUnavailableException(final Throwable cause) {
        super("The external laboratory record is temporarily unavailable. Please try again.", cause);
    }
}
