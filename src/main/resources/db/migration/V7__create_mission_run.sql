-- US-027: gameplay progress belongs to a mission run, not directly to the game session.
-- A session keeps the multiplayer concerns (participants, authorization, communication) and has exactly one
-- ACTIVE run at a time. Starting the next run completes the previous one, which stays readable.

-- Row counts before the change, used by the safety checks at the end of this migration.
CREATE TEMPORARY TABLE v7_row_counts ON COMMIT DROP AS
SELECT
    (SELECT COUNT(*) FROM game_session) AS sessions,
    (SELECT COUNT(*) FROM game_state) AS states,
    (SELECT COUNT(*) FROM game_attribute) AS attributes,
    (SELECT COUNT(*) FROM game_completed_puzzle) AS puzzles,
    (SELECT COUNT(*) FROM game_collected_item) AS items,
    (SELECT COUNT(*) FROM game_active_stage) AS stages;

CREATE TABLE mission_run (
    id UUID PRIMARY KEY,
    session_id UUID NOT NULL REFERENCES game_session(id) ON DELETE CASCADE,
    run_number INTEGER NOT NULL CHECK (run_number >= 1),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'COMPLETED')),
    started_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ended_at TIMESTAMPTZ,
    UNIQUE (session_id, run_number),
    CHECK ((status = 'ACTIVE') = (ended_at IS NULL))
);

-- At most one active run per session.
CREATE UNIQUE INDEX uq_mission_run_one_active
    ON mission_run (session_id)
    WHERE status = 'ACTIVE';

CREATE INDEX idx_mission_run_session ON mission_run (session_id);

-- The first run of every existing session reuses the session id as its id. This is only a migration
-- convenience: it keeps every existing game row valid. Later runs get new random ids.
INSERT INTO mission_run (id, session_id, run_number, status, started_at)
SELECT id, id, 1, 'ACTIVE', created_at FROM game_session;

-- The five tables of the game now point at the run that owns them.
ALTER TABLE game_state DROP CONSTRAINT game_state_session_id_fkey;
ALTER TABLE game_state RENAME COLUMN session_id TO mission_run_id;
ALTER TABLE game_state ADD CONSTRAINT game_state_mission_run_id_fkey
    FOREIGN KEY (mission_run_id) REFERENCES mission_run(id) ON DELETE CASCADE;

ALTER TABLE game_attribute DROP CONSTRAINT game_attribute_session_id_fkey;
ALTER TABLE game_attribute RENAME COLUMN session_id TO mission_run_id;
ALTER TABLE game_attribute ADD CONSTRAINT game_attribute_mission_run_id_fkey
    FOREIGN KEY (mission_run_id) REFERENCES mission_run(id) ON DELETE CASCADE;

ALTER TABLE game_completed_puzzle DROP CONSTRAINT game_completed_puzzle_session_id_fkey;
ALTER TABLE game_completed_puzzle RENAME COLUMN session_id TO mission_run_id;
ALTER TABLE game_completed_puzzle ADD CONSTRAINT game_completed_puzzle_mission_run_id_fkey
    FOREIGN KEY (mission_run_id) REFERENCES mission_run(id) ON DELETE CASCADE;

ALTER TABLE game_collected_item DROP CONSTRAINT game_collected_item_session_id_fkey;
ALTER TABLE game_collected_item RENAME COLUMN session_id TO mission_run_id;
ALTER TABLE game_collected_item ADD CONSTRAINT game_collected_item_mission_run_id_fkey
    FOREIGN KEY (mission_run_id) REFERENCES mission_run(id) ON DELETE CASCADE;

ALTER TABLE game_active_stage DROP CONSTRAINT game_active_stage_session_id_fkey;
ALTER TABLE game_active_stage RENAME COLUMN session_id TO mission_run_id;
ALTER TABLE game_active_stage ADD CONSTRAINT game_active_stage_mission_run_id_fkey
    FOREIGN KEY (mission_run_id) REFERENCES mission_run(id) ON DELETE CASCADE;

-- Safety checks: no gameplay row may be lost or left without its run. A failure aborts the whole migration.
DO $$
DECLARE
    before_counts v7_row_counts%ROWTYPE;
BEGIN
    SELECT * INTO before_counts FROM v7_row_counts;
    IF before_counts.states <> (SELECT COUNT(*) FROM game_state)
            OR before_counts.attributes <> (SELECT COUNT(*) FROM game_attribute)
            OR before_counts.puzzles <> (SELECT COUNT(*) FROM game_completed_puzzle)
            OR before_counts.items <> (SELECT COUNT(*) FROM game_collected_item)
            OR before_counts.stages <> (SELECT COUNT(*) FROM game_active_stage) THEN
        RAISE EXCEPTION 'V7 changed the number of gameplay rows';
    END IF;
    IF before_counts.sessions <> (SELECT COUNT(*) FROM mission_run WHERE status = 'ACTIVE') THEN
        RAISE EXCEPTION 'V7: every session must have exactly one active mission run';
    END IF;
END $$;
