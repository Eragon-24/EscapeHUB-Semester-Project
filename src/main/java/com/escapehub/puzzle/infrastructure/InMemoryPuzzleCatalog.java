package com.escapehub.puzzle.infrastructure;

import com.escapehub.puzzle.application.PuzzleCatalog;
import com.escapehub.puzzle.domain.PuzzleDefinition;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** Puzzle definitions for the demo, including an ordered action puzzle. */
@Component
public class InMemoryPuzzleCatalog implements PuzzleCatalog {

    private static final List<PuzzleDefinition> PUZZLES = List.of(
            new PuzzleDefinition(
                    "chest",
                    "Σεντούκι",
                    "Το σεντούκι έχει κλειδαριά με εξαψήφιο κωδικό. Πληκτρολόγησε τον κωδικό.",
                    "483920"),
            new PuzzleDefinition(
                    "control-panel",
                    "Πίνακας ελέγχου εργαστηρίου",
                    "Επανέφερε την τροφοδοσία του εργαστηρίου εκτελώντας τις σωστές ενέργειες στη σειρά.",
                    List.of("switch-on", "turn-valve", "inspect"), 2));

    @Override
    public List<PuzzleDefinition> findAll() {
        return PUZZLES;
    }

    @Override
    public Optional<PuzzleDefinition> findById(final String id) {
        return PUZZLES.stream().filter(p -> p.id().equals(id)).findFirst();
    }
}
