-- Evidence belongs to one execution of a mission, while session_id remains the owning team.
ALTER TABLE collected_evidence
    ADD COLUMN mission_run_id UUID;

-- Older sessions could collect evidence after V7 without having entered gameplay, so they may not
-- have a MissionRun yet. Create the legacy first run for those sessions before assigning the rows.
INSERT INTO mission_run (id, session_id, run_number, status, started_at)
SELECT gs.id, gs.id, 1, 'ACTIVE', gs.created_at
FROM game_session gs
WHERE EXISTS (
    SELECT 1
    FROM collected_evidence evidence
    WHERE evidence.session_id = gs.id
)
  AND NOT EXISTS (
    SELECT 1
    FROM mission_run run
    WHERE run.session_id = gs.id
);

-- Existing evidence was session scoped. Keep it with the earliest run for its session.
UPDATE collected_evidence evidence
SET mission_run_id = (
    SELECT run.id
    FROM mission_run run
    WHERE run.session_id = evidence.session_id
    ORDER BY run.run_number
    LIMIT 1
)
WHERE evidence.mission_run_id IS NULL;

-- Fail with a useful migration error instead of a generic NOT NULL violation if the history is corrupt.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM collected_evidence WHERE mission_run_id IS NULL) THEN
        RAISE EXCEPTION 'V9 could not assign every collected_evidence row to a mission run';
    END IF;
END $$;

ALTER TABLE collected_evidence
    ALTER COLUMN mission_run_id SET NOT NULL,
    ADD CONSTRAINT fk_collected_evidence_mission_run
        FOREIGN KEY (mission_run_id) REFERENCES mission_run(id) ON DELETE CASCADE,
    DROP CONSTRAINT uq_collected_evidence_session_evidence_id,
    ADD CONSTRAINT uq_collected_evidence_run_evidence_id
        UNIQUE (mission_run_id, evidence_id);

CREATE INDEX idx_collected_evidence_mission_run
    ON collected_evidence (mission_run_id, discovered_at);
