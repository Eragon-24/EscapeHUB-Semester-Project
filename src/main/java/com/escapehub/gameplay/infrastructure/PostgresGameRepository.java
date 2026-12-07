package com.escapehub.gameplay.infrastructure;

import com.escapehub.gameplay.application.GameRepository;
import com.escapehub.gameplay.domain.Game;
import com.escapehub.gameplay.domain.GameState;
import com.escapehub.gameplay.domain.GameStatus;
import com.escapehub.gameplay.domain.ItemType;
import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * PostgreSQL adapter for the game of each mission run (migration V7): every row of the game is keyed by
 * {@code mission_run_id}.
 */
@Repository
@Profile("postgres")
public class PostgresGameRepository implements GameRepository {

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;

    public PostgresGameRepository(
            final JdbcTemplate jdbcTemplate,
            final PlatformTransactionManager transactionManager) {
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Override
    public Game save(final Game game) {
        if (game == null) {
            throw new IllegalArgumentException("Game must not be null");
        }

        transactionTemplate.executeWithoutResult(status -> {
            final GameState snapshot = game.snapshot();
            final UUID runId = snapshot.missionRunId();

            jdbcTemplate.update(
                    """
                            INSERT INTO game_state (mission_run_id, status, version, exit_unlocked, completed_at)
                            VALUES (?, ?, ?, ?, ?)
                            ON CONFLICT (mission_run_id)
                            DO UPDATE SET status = EXCLUDED.status,
                                          version = EXCLUDED.version,
                                          exit_unlocked = EXCLUDED.exit_unlocked,
                                          completed_at = EXCLUDED.completed_at
                            """,
                    runId,
                    snapshot.status().name(),
                    snapshot.version(),
                    snapshot.exitUnlocked(),
                    snapshot.completedAt() == null ? null : Timestamp.from(snapshot.completedAt())
            );

            jdbcTemplate.update("DELETE FROM game_attribute WHERE mission_run_id = ?", runId);

            final Map<String, String> attributes = new java.util.HashMap<>(snapshot.attributes());
            attributes.put("game.currentRoomId", snapshot.currentRoomId());
            for (Map.Entry<String, String> entry : attributes.entrySet()) {
                jdbcTemplate.update(
                        """
                                INSERT INTO game_attribute
                                    (mission_run_id, attribute_key, attribute_value)
                                VALUES (?, ?, ?)
                                """,
                        runId,
                        entry.getKey(),
                        entry.getValue()
                );
            }
            saveProgress(runId, snapshot);
        });

        return game;
    }

    @Override
    public Optional<Game> findByMissionRunId(final UUID missionRunId) {
        final List<GameState> states = jdbcTemplate.query(
                """
                        SELECT mr.session_id, gs.status, gs.version, gs.exit_unlocked, gs.completed_at
                        FROM game_state gs
                        JOIN mission_run mr ON mr.id = gs.mission_run_id
                        WHERE gs.mission_run_id = ?
                        """,
                (rs, row) -> new GameState(
                        rs.getObject("session_id", UUID.class),
                        missionRunId,
                        Game.INITIAL_ROOM_ID,
                        GameStatus.valueOf(rs.getString("status")),
                        Map.of(),
                        completedPuzzles(missionRunId),
                        collectedItems(missionRunId),
                        rs.getBoolean("exit_unlocked"),
                        rs.getLong("version"),
                        activeStages(missionRunId),
                        Optional.ofNullable(rs.getObject("completed_at", OffsetDateTime.class))
                                .map(OffsetDateTime::toInstant).orElse(null)),
                missionRunId
        );

        if (states.isEmpty()) {
            return Optional.empty();
        }

        final Map<String, String> attributes = new java.util.HashMap<>();
        final List<Map<String, Object>> attributeRows = jdbcTemplate.queryForList(
                """
                        SELECT attribute_key, attribute_value
                        FROM game_attribute
                        WHERE mission_run_id = ?
                        """,
                missionRunId
        );
        for (Map<String, Object> row : attributeRows) {
            attributes.put(
                    (String) row.get("attribute_key"),
                    (String) row.get("attribute_value")
            );
        }

        final GameState state = states.get(0);
        final String roomId = attributes.getOrDefault("game.currentRoomId", Game.INITIAL_ROOM_ID);
        attributes.remove("game.currentRoomId");

        return Optional.of(Game.restore(new GameState(
                state.sessionId(),
                missionRunId,
                roomId,
                state.status(),
                attributes,
                state.completedPuzzleIds(),
                state.collectedItems(),
                state.exitUnlocked(),
                state.version(),
                state.activeStageIds(),
                state.completedAt())));
    }

    private void saveProgress(final UUID runId, final GameState snapshot) {
        jdbcTemplate.update("DELETE FROM game_completed_puzzle WHERE mission_run_id = ?", runId);
        for (final String puzzleId : snapshot.completedPuzzleIds()) {
            jdbcTemplate.update(
                    "INSERT INTO game_completed_puzzle (mission_run_id, puzzle_id) VALUES (?, ?)",
                    runId,
                    puzzleId);
        }
        jdbcTemplate.update("DELETE FROM game_collected_item WHERE mission_run_id = ?", runId);
        for (final ItemType item : snapshot.collectedItems()) {
            jdbcTemplate.update(
                    "INSERT INTO game_collected_item (mission_run_id, item_type) VALUES (?, ?)",
                    runId,
                    item.name());
        }
        jdbcTemplate.update("DELETE FROM game_active_stage WHERE mission_run_id = ?", runId);
        for (final String stageId : snapshot.activeStageIds()) {
            jdbcTemplate.update(
                    "INSERT INTO game_active_stage (mission_run_id, stage_id) VALUES (?, ?)",
                    runId,
                    stageId);
        }
    }

    private Set<String> activeStages(final UUID runId) {
        return Set.copyOf(jdbcTemplate.queryForList(
                "SELECT stage_id FROM game_active_stage WHERE mission_run_id = ?",
                String.class,
                runId));
    }

    private Set<String> completedPuzzles(final UUID runId) {
        return Set.copyOf(jdbcTemplate.queryForList(
                "SELECT puzzle_id FROM game_completed_puzzle WHERE mission_run_id = ?",
                String.class,
                runId));
    }

    private Set<ItemType> collectedItems(final UUID runId) {
        return jdbcTemplate.queryForList(
                        "SELECT item_type FROM game_collected_item WHERE mission_run_id = ?",
                        String.class,
                        runId)
                .stream()
                .map(ItemType::valueOf)
                .collect(Collectors.toUnmodifiableSet());
    }
}
