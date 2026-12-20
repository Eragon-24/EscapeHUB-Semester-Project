package com.escapehub.gameplay.domain.movement;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;

class RoomMovementValidatorTest {

    @Test
    void shouldBlockMovementThroughAllRoomObstacles() {
        final RoomMovementValidator validator = RoomMovementValidator.defaultLaboratory();

        final List<PlayerPosition> blockedPositions = List.of(
                new PlayerPosition(285, 235),    // Lab bench
                new PlayerPosition(750, 250),    // Chest
                new PlayerPosition(480, 117),    // Exit door
                new PlayerPosition(625, 116),    // Chemical shelf
                new PlayerPosition(797.5, 126),  // Fume hood
                new PlayerPosition(480, 365),    // Power console
                new PlayerPosition(265, 422.5),  // Lab table
                new PlayerPosition(787.5, 527.5), // Old computer
                new PlayerPosition(150, 525)     // Crates
        );

        blockedPositions.forEach(position ->
                assertThrows(
                        IllegalArgumentException.class,
                        () -> validator.validate(position)
                )
        );
    }

    @Test
    void shouldKeepRoomSpawnAndDoorEntriesWalkable() {
        final RoomMovementValidator validator = RoomMovementValidator.defaultLaboratory();

        final List<PlayerPosition> walkablePositions = List.of(
                new PlayerPosition(480, 490),
                new PlayerPosition(115, 420),
                new PlayerPosition(845, 420),
                new PlayerPosition(480, 175)
        );

        walkablePositions.forEach(position ->
                assertDoesNotThrow(() -> validator.validate(position))
        );
    }
}