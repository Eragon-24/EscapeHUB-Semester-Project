package com.escapehub.gameplay.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

/**
 * US-027: migration V7 applied on top of existing gameplay data. The schema is migrated to V6, filled with
 * games like the ones already stored in production, and then migrated to the latest version. No row may be
 * lost or changed, and every session must end up with exactly one active run. Runs in an isolated schema,
 * only when {@code DB_URL} is set, as in CI.
 */
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class MissionRunMigrationPostgresTest {

    private static final List<String> GAME_TABLES = List.of(
            "game_state", "game_attribute", "game_completed_puzzle", "game_collected_item", "game_active_stage");

    private final String schema = "migr_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    private final UUID fullSession = UUID.randomUUID();
    private final UUID quietSession = UUID.randomUUID();
    private final UUID emptySession = UUID.randomUUID();

    private String url;
    private String user;
    private String password;
    private SingleConnectionDataSource dataSource;
    private JdbcTemplate jdbc;

    @BeforeEach
    void connect() {
        url = System.getenv("DB_URL");
        user = System.getenv().getOrDefault("DB_USERNAME", "escapehub");
        password = System.getenv().getOrDefault("DB_PASSWORD", "change-this-local-password");
        dataSource = new SingleConnectionDataSource(url, user, password, true);
        jdbc = new JdbcTemplate(dataSource);
    }

    @AfterEach
    void dropSchema() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
        dataSource.destroy();
    }

    private Flyway flyway(final String target) {
        final FluentConfiguration configuration = Flyway.configure()
                .dataSource(url, user, password)
                .schemas(schema)
                .defaultSchema(schema)
                .locations("classpath:db/migration");
        if (target != null) {
            configuration.target(target);
        }
        return configuration.load();
    }

    private void insertExistingGameplayData() {
        jdbc.execute("SET search_path TO " + schema);
        final Long creator = jdbc.queryForObject(
                "INSERT INTO user_account (username, email, password_hash) VALUES ('mig_user', 'mig@example.com', 'x')"
                        + " RETURNING id", Long.class);
        for (final Object[] session : new Object[][] {
                {fullSession, "FULL01"}, {quietSession, "QUIET1"}, {emptySession, "EMPTY1"}}) {
            jdbc.update("INSERT INTO game_session (id, join_code, creator_user_id) VALUES (?, ?, ?)",
                    session[0], session[1], creator);
        }
        jdbc.update("INSERT INTO game_state (session_id, status, version, exit_unlocked) VALUES (?, 'IN_PROGRESS', 7, TRUE)",
                fullSession);
        for (final String[] attribute : new String[][] {
                {"inventory.lab-notebook", "true"}, {"game.currentRoomId", "vault"}, {"room.clue", "found"}}) {
            jdbc.update("INSERT INTO game_attribute VALUES (?, ?, ?)", fullSession, attribute[0], attribute[1]);
        }
        for (final String item : List.of("LAB_KEY", "STORAGE_KEY")) {
            jdbc.update("INSERT INTO game_collected_item VALUES (?, ?)", fullSession, item);
        }
        for (final String puzzle : List.of("chest", "door")) {
            jdbc.update("INSERT INTO game_completed_puzzle VALUES (?, ?)", fullSession, puzzle);
        }
        for (final String stage : List.of("exit", "vault")) {
            jdbc.update("INSERT INTO game_active_stage VALUES (?, ?)", fullSession, stage);
        }
        jdbc.update("INSERT INTO game_state (session_id, status, version, exit_unlocked) VALUES (?, 'IN_PROGRESS', 0, FALSE)",
                quietSession);
        jdbc.update("INSERT INTO session_participant (session_id, user_id) VALUES (?, ?)", fullSession, creator);
        jdbc.update("INSERT INTO session_player_positions (session_id, user_id, room_id, position_x, position_y) "
                + "VALUES (?, ?, 'vault', 10.5, 20.5)", fullSession, creator);
    }

    private int count(final String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }

    @Test
    void existingGameplayDataSurvivesAndEveryExistingSessionGetsItsFirstRun() {
        flyway("6").migrate();
        insertExistingGameplayData();
        final Map<String, Integer> before = GAME_TABLES.stream()
                .collect(Collectors.toMap(table -> table, this::count));
        final int participants = count("session_participant");
        final int positions = count("session_player_positions");

        flyway(null).migrate();

        // Nothing lost: every gameplay table has exactly the rows it had before.
        for (final String table : GAME_TABLES) {
            assertEquals(before.get(table), count(table), table);
            assertEquals(1, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = ? AND table_name = ?"
                            + " AND column_name = 'mission_run_id'", Integer.class, schema, table), table);
            assertEquals(0, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = ? AND table_name = ?"
                            + " AND column_name = 'session_id'", Integer.class, schema, table), table);
        }
        // Session-level data is untouched.
        assertEquals(participants, count("session_participant"));
        assertEquals(positions, count("session_player_positions"));

        // Every session has exactly one ACTIVE run: the first one, reusing the session id (migration only).
        assertEquals(3, count("mission_run"));
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM mission_run WHERE id <> session_id OR run_number <> 1 OR status <> 'ACTIVE'"
                        + " OR ended_at IS NOT NULL", Integer.class));
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM (SELECT session_id FROM mission_run WHERE status = 'ACTIVE'"
                        + " GROUP BY session_id HAVING COUNT(*) <> 1) x", Integer.class));

        // Values are intact and now belong to the run of the same session.
        final Map<String, Object> state = jdbc.queryForMap(
                "SELECT status, version, exit_unlocked FROM game_state WHERE mission_run_id = ?", fullSession);
        assertEquals("IN_PROGRESS", state.get("status"));
        assertEquals(7L, ((Number) state.get("version")).longValue());
        assertEquals(Boolean.TRUE, state.get("exit_unlocked"));
        assertEquals(Map.of("inventory.lab-notebook", "true", "game.currentRoomId", "vault", "room.clue", "found"),
                jdbc.queryForList("SELECT attribute_key, attribute_value FROM game_attribute WHERE mission_run_id = ?",
                                fullSession).stream()
                        .collect(Collectors.toMap(row -> (String) row.get("attribute_key"),
                                row -> (String) row.get("attribute_value"))));
        assertEquals(Set.of("LAB_KEY", "STORAGE_KEY"), Set.copyOf(jdbc.queryForList(
                "SELECT item_type FROM game_collected_item WHERE mission_run_id = ?", String.class, fullSession)));
        assertEquals(Set.of("chest", "door"), Set.copyOf(jdbc.queryForList(
                "SELECT puzzle_id FROM game_completed_puzzle WHERE mission_run_id = ?", String.class, fullSession)));
        assertEquals(Set.of("exit", "vault"), Set.copyOf(jdbc.queryForList(
                "SELECT stage_id FROM game_active_stage WHERE mission_run_id = ?", String.class, fullSession)));
        assertEquals(0L, jdbc.queryForObject(
                "SELECT version FROM game_state WHERE mission_run_id = ?", Long.class, quietSession));
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM game_state WHERE mission_run_id = ?", Integer.class, emptySession));
    }

    @Test
    void afterTheMigrationTheDatabaseEnforcesTheOwnershipRules() {
        flyway("6").migrate();
        insertExistingGameplayData();
        flyway(null).migrate();

        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "INSERT INTO mission_run (id, session_id, run_number, status) VALUES (?, ?, 2, 'ACTIVE')",
                UUID.randomUUID(), fullSession));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "INSERT INTO game_state (mission_run_id, status, version) VALUES (?, 'IN_PROGRESS', 0)",
                UUID.randomUUID()));

        jdbc.update("DELETE FROM game_session WHERE id = ?", fullSession);

        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM mission_run WHERE session_id = ?", Integer.class, fullSession));
        assertEquals(0, count("game_attribute"));
        assertTrue(count("game_state") == 1);
    }
}
