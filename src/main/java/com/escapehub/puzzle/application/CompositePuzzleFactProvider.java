package com.escapehub.puzzle.application;

import java.util.List;
import java.util.Optional;

/**
 * Delegates dynamic puzzle fact lookups across all configured providers.
 */
public class CompositePuzzleFactProvider implements PuzzleFactProvider {

    private final List<PuzzleFactProvider> providers;

    /** Creates a composite provider from an ordered list of delegates. */
    public CompositePuzzleFactProvider(final List<PuzzleFactProvider> providers) {
        this.providers = List.copyOf(providers);
    }

    @Override
    public Optional<PuzzleFact> findByPuzzleId(final String puzzleId) {
        for (final PuzzleFactProvider provider : providers) {
            final Optional<PuzzleFact> fact = provider.findByPuzzleId(puzzleId);
            if (fact.isPresent()) {
                return fact;
            }
        }
        return Optional.empty();
    }
}