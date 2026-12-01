package com.escapehub.gameplay.application;

import com.escapehub.gameplay.domain.Game;
import java.util.Optional;
import java.util.UUID;

/**
 * Storage of the shared game of each mission run (US-027): the run owns the game and all of its progress.
 */
public interface GameRepository {

    /**
     * Stores the game under the mission run that owns it. The run must already exist.
     *
     * @param game the game
     * @return the stored game
     */
    Game save(Game game);

    /**
     * Finds the game of a mission run.
     *
     * @param missionRunId the run
     * @return the game, if the run has one yet
     */
    Optional<Game> findByMissionRunId(UUID missionRunId);
}
