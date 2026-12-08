package com.escapehub.puzzle.infrastructure;

import com.escapehub.puzzle.application.PuzzleCatalog;
import com.escapehub.puzzle.domain.PuzzleDefinition;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** Puzzle definitions for the demo, including an ordered action puzzle. */
@Component
public class InMemoryPuzzleCatalog implements PuzzleCatalog {

    private static final List<PuzzleDefinition> BASE_PUZZLES = List.of(
            new PuzzleDefinition(
                    "chest",
                    "Σεντούκι",
                    "Το σεντούκι έχει κλειδαριά με εξαψήφιο κωδικό. Πληκτρολόγησε τον κωδικό.",
                    "483920", List.of(), 1, false, "cabinet"),
            new PuzzleDefinition(
                    "control-panel",
                    "Πίνακας ελέγχου εργαστηρίου",
                    "Επανέφερε την τροφοδοσία του εργαστηρίου εκτελώντας τις σωστές ενέργειες στη σειρά.",
                    "", List.of("switch-on", "turn-valve", "inspect"), 2, false, "power"));

    private final List<PuzzleDefinition> puzzles;

    /** Creates the catalog used by focused tests without optional configured puzzles. */
    public InMemoryPuzzleCatalog() {
        this(new PuzzleCatalogProperties(List.of()));
    }

    /** Loads optional dynamic puzzles from configuration alongside the stable demo puzzles. */
    @Autowired
    public InMemoryPuzzleCatalog(final PuzzleCatalogProperties properties) {
        final List<PuzzleDefinition> definitions = new ArrayList<>(BASE_PUZZLES);
        for (final PuzzleCatalogProperties.DynamicPuzzle configured : properties.dynamic()) {
            if (definitions.stream().anyMatch(puzzle -> puzzle.id().equals(configured.id()))) {
                throw new IllegalArgumentException("Puzzle id is already configured: " + configured.id());
            }
            definitions.add(PuzzleDefinition.dynamicAnswerPuzzle(
                    configured.id(), configured.title(), configured.prompt(), 1));
        }
        puzzles = List.copyOf(definitions);
    }

    @Override
    public List<PuzzleDefinition> findAll() {
        return puzzles;
    }

    @Override
    public Optional<PuzzleDefinition> findById(final String id) {
        return puzzles.stream().filter(p -> p.id().equals(id)).findFirst();
    }
}
