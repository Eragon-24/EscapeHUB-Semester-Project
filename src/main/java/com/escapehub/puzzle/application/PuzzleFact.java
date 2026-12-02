package com.escapehub.puzzle.application;

/** Player-facing clue and server-only answer resolved from a mission fact. */
public record PuzzleFact(String prompt, String answer) {

    /** Validates the transformed fact before gameplay consumes it. */
    public PuzzleFact {
        if (prompt == null || prompt.isBlank()) {
            throw new IllegalArgumentException("Puzzle fact prompt must not be blank");
        }
        if (answer == null || answer.isBlank()) {
            throw new IllegalArgumentException("Puzzle fact answer must not be blank");
        }
        prompt = prompt.trim();
        answer = answer.trim();
    }
}
