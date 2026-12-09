
package com.escapehub.puzzle.application;

import com.escapehub.gameplay.application.MissionRunRepository;
import com.escapehub.gameplay.domain.GameState;
import com.escapehub.gameplay.domain.MissionRun;
import com.escapehub.mission.application.MissionCatalog;
import com.escapehub.mission.domain.MissionDefinition;
import com.escapehub.puzzle.domain.PuzzleDefinition;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Resolves the puzzles available in the current room of an active mission.
 */
@Component
public class RoomPuzzleResolver {

    private final MissionRunRepository missionRuns;
    private final MissionCatalog missions;
    private final PuzzleCatalog puzzles;

    public RoomPuzzleResolver(
            final MissionRunRepository missionRuns,
            final MissionCatalog missions,
            final PuzzleCatalog puzzles) {
        this.missionRuns = missionRuns;
        this.missions = missions;
        this.puzzles = puzzles;
    }

    /**
     * Returns only the puzzles configured for the current room.
     *
     * @param state the authoritative game state
     * @return the puzzles belonging to the current room
     */
    public List<PuzzleDefinition> findFor(final GameState state) {
        final MissionRun run = missionRuns.findById(state.missionRunId())
                .orElseThrow(() -> new IllegalStateException(
                        "Mission run not found: " + state.missionRunId()));

        final MissionDefinition mission = missions.findById(run.missionId())
                .orElseThrow(() -> new IllegalStateException(
                        "Mission not found: " + run.missionId()));

        final MissionDefinition.Room room = mission.rooms().stream()
                .filter(candidate -> candidate.id().equals(state.currentRoomId()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "Room not found in mission: " + state.currentRoomId()));

        return room.puzzleIds().stream()
                .map(id -> puzzles.findById(id)
                        .orElseThrow(() -> new IllegalStateException(
                                "Puzzle not found: " + id)))
                .toList();
    }
}
