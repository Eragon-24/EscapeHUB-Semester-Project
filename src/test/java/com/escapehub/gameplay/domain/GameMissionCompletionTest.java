package com.escapehub.gameplay.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** US-038: the status and the completion time of the mission of a game. */
class GameMissionCompletionTest {

    private static final Instant AT = Instant.parse("2026-12-06T10:30:00Z");

    private final Game game = new Game(UUID.randomUUID(), UUID.randomUUID());

    @Test
    void aNewMissionIsInProgressWithoutACompletionTime() {
        assertEquals(GameStatus.IN_PROGRESS, game.snapshot().status());
        assertNull(game.snapshot().completedAt());
    }

    @Test
    void completingRecordsTheStatusTheTimeAndAdvancesTheVersion() {
        final long before = game.snapshot().version();

        game.completeMission(AT);

        assertEquals(GameStatus.COMPLETED, game.snapshot().status());
        assertEquals(AT, game.snapshot().completedAt());
        assertEquals(before + 1, game.snapshot().version());
    }

    @Test
    void aSecondCompletionIsRefusedAndKeepsTheFirstTime() {
        game.completeMission(AT);
        final long version = game.snapshot().version();

        assertThrows(IllegalStateException.class, () -> game.completeMission(AT.plusSeconds(60)));

        assertEquals(AT, game.snapshot().completedAt());
        assertEquals(version, game.snapshot().version());
    }

    @Test
    void aCompletionWithoutATimeIsRejected() {
        assertThrows(NullPointerException.class, () -> game.completeMission(null));
        assertEquals(GameStatus.IN_PROGRESS, game.snapshot().status());
    }

    @Test
    void aCompletedMissionSurvivesRestore() {
        game.completeMission(AT);

        final GameState restored = Game.restore(game.snapshot()).snapshot();

        assertEquals(game.snapshot(), restored);
        assertEquals(AT, restored.completedAt());
    }

    @Test
    void aStateMustMatchItsStatusAndItsCompletionTime() {
        final UUID id = UUID.randomUUID();
        assertThrows(IllegalArgumentException.class, () -> new GameState(
                id, id, "room", GameStatus.COMPLETED, Map.of(), Set.of(), Set.of(), false, 0, Set.of(), null));
        assertThrows(IllegalArgumentException.class, () -> new GameState(
                id, id, "room", GameStatus.IN_PROGRESS, Map.of(), Set.of(), Set.of(), false, 0, Set.of(), AT));
    }
}
