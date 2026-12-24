package com.escapehub.puzzle.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.escapehub.puzzle.infrastructure.InMemoryPuzzleCatalog;
import org.junit.jupiter.api.Test;

class PuzzleDefinitionTest {

    @Test
    void validDefinitionKeepsItsFields() {
        final PuzzleDefinition puzzle = new PuzzleDefinition("chest", "Ερώτηση;", "42");

        assertEquals("chest", puzzle.id());
        assertEquals("Ερώτηση;", puzzle.prompt());
        assertEquals("42", puzzle.solution());
    }

    @Test
    void invalidDefinitionsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new PuzzleDefinition("Bad Id", "p", "s"));
        assertThrows(IllegalArgumentException.class, () -> new PuzzleDefinition(null, "p", "s"));
        assertThrows(IllegalArgumentException.class, () -> new PuzzleDefinition("ok", " ", "s"));
        assertThrows(IllegalArgumentException.class, () -> new PuzzleDefinition("ok", "p", ""));
    }

    @Test
    void catalogProvidesTheChestPuzzle() {
        final InMemoryPuzzleCatalog catalog = new InMemoryPuzzleCatalog();

        assertTrue(catalog.findById("chest").isPresent());
        assertTrue(catalog.findById("control-panel").orElseThrow().isActionSequencePuzzle());
        assertEquals(2, catalog.findById("control-panel").orElseThrow().requiredDistinctPlayers());
        assertEquals("1678", catalog.findById("element-sequence").orElseThrow().solution());
        assertEquals("8226", catalog.findById("historical-images").orElseThrow().solution());
        assertEquals("SECRET", catalog.findById("caesar-secret").orElseThrow().solution());
        assertEquals(
                java.util.List.of("switch-1", "switch-3", "switch-2", "switch-4"),
                catalog.findById("switch-sequence").orElseThrow().requiredActions());
        assertEquals(3, catalog.findById("triad-keys").orElseThrow().requiredDistinctPlayers());
        assertTrue(catalog.findById("nope").isEmpty());
    }

    @Test
    void actionSequenceMustContainValidActionIds() {
        assertThrows(IllegalArgumentException.class,
                () -> new PuzzleDefinition("panel", "Panel", "Prompt", java.util.List.of("turn valve")));
        assertThrows(IllegalArgumentException.class,
                () -> new PuzzleDefinition("panel", "Panel", "Prompt", java.util.List.of()));
    }

    @Test
    void puzzleAnswerModesCannotBeCombined() {
        assertThrows(IllegalArgumentException.class,
                () -> new PuzzleDefinition("panel", "Panel", "Prompt", "answer", java.util.List.of("inspect"), 1));
        assertThrows(IllegalArgumentException.class,
                () -> new PuzzleDefinition("dynamic", "Dynamic", "Prompt", "answer", java.util.List.of(), 1, true));
        assertThrows(IllegalArgumentException.class,
                () -> new PuzzleDefinition("dynamic", "Dynamic", "Prompt", "", java.util.List.of("inspect"), 1, true));
    }

    @Test
    void dynamicAnswerPuzzleIsExplicitlyMarked() {
        final PuzzleDefinition puzzle = PuzzleDefinition.dynamicAnswerPuzzle(
                "external-record", "External record", "Find its atomic number", 1);

        assertTrue(puzzle.usesDynamicAnswer());
        assertTrue(puzzle.solution().isEmpty());
    }

    @Test
    void oldConstructorsDefaultToOneRequiredPlayer() {
        final PuzzleDefinition puzzle = new PuzzleDefinition("chest", "Question", "42");

        assertEquals(1, puzzle.requiredDistinctPlayers());
    }

    @Test
    void cooperativePuzzleRequiresAtLeastOnePlayer() {
        assertThrows(IllegalArgumentException.class,
                () -> new PuzzleDefinition(
                        "panel", "Panel", "Prompt", java.util.List.of("inspect"), 0));
    }
}
