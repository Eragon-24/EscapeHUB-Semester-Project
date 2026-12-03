package com.escapehub.puzzle.application;

import com.escapehub.puzzle.domain.PuzzleDefinition;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Resolves the player-facing prompt, including clues derived from validated external facts.
 */
@Service
public class PuzzlePromptService {

    private final PuzzleFactSnapshotService snapshots;

    /**
     * Creates the prompt resolver.
     */
    public PuzzlePromptService(final PuzzleFactSnapshotService snapshots) {
        this.snapshots = snapshots;
    }

    /**
     * Resolves a prompt without exposing the server-side answer.
     */
    public String promptFor(final PuzzleDefinition puzzle, final UUID missionRunId) {
        if (!puzzle.usesDynamicAnswer()) {
            return puzzle.prompt();
        }
        try {
            return snapshots.snapshotFor(missionRunId, puzzle.id())
                    .map(PuzzleFactSnapshot::fact)
                    .orElseThrow(PuzzleFactUnavailableException::new)
                    .prompt();
        } catch (final PuzzleFactUnavailableException exception) {
            return exception.getMessage();
        }
    }
}