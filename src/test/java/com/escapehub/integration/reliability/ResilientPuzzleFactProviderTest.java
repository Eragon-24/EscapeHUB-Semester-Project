package com.escapehub.integration.reliability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.escapehub.puzzle.application.PuzzleFact;
import com.escapehub.puzzle.application.PuzzleFactProvider;
import com.escapehub.puzzle.application.PuzzleFactUnavailableException;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** AC-02, AC-04 and AC-05: whatever an adapter does wrong, the caller gets a fact or a controlled exception. */
class ResilientPuzzleFactProviderTest {

    private static ResilientPuzzleFactProvider around(final PuzzleFactProvider delegate) {
        return new ResilientPuzzleFactProvider(delegate);
    }

    @Test
    void aValidatedFactPassesThroughUnchanged() {
        final PuzzleFact fact = new PuzzleFact("Iron (Fe)", "26");

        assertEquals(Optional.of(fact), around(id -> Optional.of(fact)).findByPuzzleId("p"));
    }

    @Test
    void aPuzzleWithoutAnExternalSourceStaysEmpty() {
        assertFalse(around(id -> Optional.empty()).findByPuzzleId("chest").isPresent());
    }

    @Test
    void theControlledExceptionPassesThroughUnchanged() {
        final PuzzleFactUnavailableException original = new PuzzleFactUnavailableException();

        final PuzzleFactUnavailableException thrown = assertThrows(PuzzleFactUnavailableException.class,
                () -> around(id -> {
                    throw original;
                }).findByPuzzleId("p"));

        assertSame(original, thrown);
    }

    @Test
    void anyUnexpectedFailureBecomesTheControlledExceptionWithoutProviderDetail() {
        final RuntimeException unexpected = new IllegalStateException("https://internal.example/secret?key=abc");

        final PuzzleFactUnavailableException thrown = assertThrows(PuzzleFactUnavailableException.class,
                () -> around(id -> {
                    throw unexpected;
                }).findByPuzzleId("p"));

        assertSame(unexpected, thrown.getCause());
        assertNotNull(thrown.getMessage());
        assertFalse(thrown.getMessage().contains("secret"));
        assertFalse(thrown.getMessage().contains("internal.example"));
    }
}
