package com.escapehub.puzzle.application;

import com.escapehub.puzzle.domain.PuzzleDefinition;
import org.springframework.stereotype.Service;

/** Resolves the player-facing prompt, including clues derived from validated external facts. */
@Service
public class PuzzlePromptService {

    private final PuzzleFactProvider facts;

    /** Creates the prompt resolver. */
    public PuzzlePromptService(final PuzzleFactProvider facts) {
        this.facts = facts;
    }

    /** Resolves a prompt without exposing the server-side answer. */
    public String promptFor(final PuzzleDefinition puzzle) {
        if (!puzzle.usesDynamicAnswer()) {
            return puzzle.prompt();
        }
        try {
            return facts.findByPuzzleId(puzzle.id())
                    .orElseThrow(PuzzleFactUnavailableException::new).prompt();
        } catch (final PuzzleFactUnavailableException exception) {
            return exception.getMessage();
        }
    }
}
