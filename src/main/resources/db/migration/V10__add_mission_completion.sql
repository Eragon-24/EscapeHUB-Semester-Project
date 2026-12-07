-- US-038: a mission run records when its mission was completed.
-- The status of the mission stays in game_state.status (IN_PROGRESS or COMPLETED). The start time of the mission
-- is the start of its mission run (mission_run.started_at), so only the completion time is new.

ALTER TABLE game_state ADD COLUMN completed_at TIMESTAMPTZ;

-- Only the two known statuses are allowed, and a completed mission, and only a completed one, has a completion time.
ALTER TABLE game_state ADD CONSTRAINT game_state_status_check
    CHECK (status IN ('IN_PROGRESS', 'COMPLETED'));
ALTER TABLE game_state ADD CONSTRAINT game_state_completion_check
    CHECK ((status = 'COMPLETED') = (completed_at IS NOT NULL));
