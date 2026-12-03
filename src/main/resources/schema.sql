-- Local (H2) schema for US-035 puzzle fact snapshots.
-- No foreign key to mission_run here because the local profile stores MissionRuns
-- in memory via InMemoryMissionRunRepository; PostgreSQL enforces the foreign key
-- with ON DELETE CASCADE in Flyway migration V8__create_puzzle_fact_snapshot.sql.
CREATE TABLE IF NOT EXISTS puzzle_fact_snapshot (
                                                    mission_run_id UUID NOT NULL,
                                                    puzzle_id VARCHAR(32) NOT NULL,
    prompt VARCHAR(2000) NOT NULL,
    answer VARCHAR(500) NOT NULL,
    source VARCHAR(100) NOT NULL,
    captured_at TIMESTAMP WITH TIME ZONE NOT NULL,
                              PRIMARY KEY (mission_run_id, puzzle_id)
    );