-- US-026: the stages of the mission that have been activated in each game.
CREATE TABLE game_active_stage (
    session_id UUID NOT NULL REFERENCES game_session(id) ON DELETE CASCADE,
    stage_id VARCHAR(32) NOT NULL,
    PRIMARY KEY (session_id, stage_id)
);

-- Games whose exit was already unlocked before stages existed have the exit stage active.
INSERT INTO game_active_stage (session_id, stage_id)
SELECT session_id, 'exit' FROM game_state WHERE exit_unlocked = TRUE;
