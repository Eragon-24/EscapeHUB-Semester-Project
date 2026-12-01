package com.escapehub.puzzle.application;

/** Raised when a dynamic puzzle cannot safely obtain its required validated fact. */
public class PuzzleFactUnavailableException extends RuntimeException {

    /** Creates the exception with a player-safe message. */
    public PuzzleFactUnavailableException() {
        super("The external laboratory record is temporarily unavailable. Please try again.");
    }
}
