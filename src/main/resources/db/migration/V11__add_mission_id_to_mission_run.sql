-- US-039: every mission run belongs to a configured mission.
-- Existing runs are assigned to the original laboratory mission.

ALTER TABLE mission_run
    ADD COLUMN mission_id VARCHAR(32) NOT NULL DEFAULT 'laboratory';