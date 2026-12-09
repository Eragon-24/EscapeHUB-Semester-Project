
package com.escapehub.puzzle.infrastructure;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;

/** Player-facing definitions for configured static and dynamic puzzles. */
@ConfigurationProperties(prefix = "escapehub.puzzles")
public record PuzzleCatalogProperties(List<StaticPuzzle> staticPuzzles, List<DynamicPuzzle> dynamic) {

    /** Copies configured values and allows omitted lists. */
    @ConstructorBinding
    public PuzzleCatalogProperties {
        staticPuzzles = staticPuzzles == null ? List.of() : List.copyOf(staticPuzzles);
        dynamic = dynamic == null ? List.of() : List.copyOf(dynamic);
    }

    /** Backward-compatible constructor for existing dynamic-puzzle configuration. */
    public PuzzleCatalogProperties(final List<DynamicPuzzle> dynamic) {
        this(List.of(), dynamic);
    }

    /** Stable player-facing identity for a puzzle with a configured static answer. */
    public record StaticPuzzle(String id, String title, String prompt, String solution) {

        /** Validates the definition; the puzzle domain performs the complete validation. */
        public StaticPuzzle {
            if (id == null || id.isBlank()
                    || title == null || title.isBlank()
                    || prompt == null || prompt.isBlank()
                    || solution == null || solution.isBlank()) {
                throw new IllegalArgumentException(
                        "Static puzzle id, title, prompt and solution must not be blank");
            }
        }
    }

    /** Stable player-facing identity for a puzzle whose answer is resolved through an application port. */
    public record DynamicPuzzle(String id, String title, String prompt) {

        /** Validates the definition; answer sources remain outside the puzzle catalog. */
        public DynamicPuzzle {
            if (id == null || id.isBlank() || title == null || title.isBlank()
                    || prompt == null || prompt.isBlank()) {
                throw new IllegalArgumentException(
                        "Dynamic puzzle id, title and prompt must not be blank");
            }
        }
    }
}
