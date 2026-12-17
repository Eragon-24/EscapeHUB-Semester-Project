package com.escapehub.gameplay.infrastructure;

import com.escapehub.gameplay.application.GameRepository;
import com.escapehub.gameplay.domain.Game;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

@Repository
@Profile("local")
public class InMemoryGameRepository implements GameRepository {

    private final Map<UUID, Game> gamesByRun = new HashMap<>();

    @Override
    public synchronized Game save(final Game game) {
        if (game == null) {
            throw new IllegalArgumentException("Game must not be null");
        }
        gamesByRun.put(game.getMissionRunId(), game);
        return game;
    }

    @Override
    public synchronized Optional<Game> findByMissionRunId(final UUID missionRunId) {
        return Optional.ofNullable(gamesByRun.get(missionRunId));
    }

    @Override
    public synchronized void discardByMissionRunId(final UUID missionRunId) {
        gamesByRun.remove(missionRunId);
    }
}
