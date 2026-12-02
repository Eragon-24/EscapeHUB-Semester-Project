package com.escapehub.puzzle.infrastructure;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Player-facing definitions for optional dynamic puzzles loaded from application configuration. */
@ConfigurationProperties(prefix = "escapehub.puzzles")
public record PuzzleCatalogProperties(List<DynamicPuzzle> dynamic) {

    /** Copies configured values and allows an omitted list. */
    public PuzzleCatalogProperties {
        dynamic = dynamic == null ? List.of() : List.copyOf(dynamic);
    }

    /** Stable player-facing identity for a puzzle whose answer is resolved through an application port. */
    public record DynamicPuzzle(String id, String title, String prompt) {

        /** Validates the definition; answer sources remain outside the puzzle catalog. */
        public DynamicPuzzle {
            if (id == null || id.isBlank() || title == null || title.isBlank()
                    || prompt == null || prompt.isBlank()) {
                throw new IllegalArgumentException("Dynamic puzzle id, title and prompt must not be blank");
            }
        }
    }
}
