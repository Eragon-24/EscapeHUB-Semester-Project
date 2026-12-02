package com.escapehub.integration.reliability;

import com.escapehub.puzzle.application.PuzzleFact;
import com.escapehub.puzzle.application.PuzzleFactProvider;
import com.escapehub.puzzle.application.PuzzleFactUnavailableException;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * US-034: the safety net around all external fact providers. Whatever goes wrong inside an adapter, the caller
 * receives either a validated fact or {@link PuzzleFactUnavailableException}, never a raw provider error and never
 * an invented fallback value. A puzzle therefore cannot be solved, or any state changed, from unverified data.
 */
public class ResilientPuzzleFactProvider implements PuzzleFactProvider {

    private static final Logger LOG = LoggerFactory.getLogger(ResilientPuzzleFactProvider.class);

    private final PuzzleFactProvider delegate;

    /**
     * Wraps the provider.
     *
     * @param delegate the adapter or composite to protect
     */
    public ResilientPuzzleFactProvider(final PuzzleFactProvider delegate) {
        this.delegate = delegate;
    }

    @Override
    public Optional<PuzzleFact> findByPuzzleId(final String puzzleId) {
        try {
            return delegate.findByPuzzleId(puzzleId);
        } catch (final PuzzleFactUnavailableException exception) {
            LOG.warn("Dynamic puzzle has no verified fact: puzzleId={}", puzzleId);
            throw exception;
        } catch (final RuntimeException exception) {
            LOG.error("Unexpected failure of an external lookup: puzzleId={} kind={}",
                    puzzleId, exception.getClass().getSimpleName());
            throw new PuzzleFactUnavailableException(exception);
        }
    }
}
