-- Evidence belongs to one execution of a mission, while session_id remains the owning team.
ALTER TABLE collected_evidence
    ADD COLUMN mission_run_id UUID;

-- Existing evidence was session scoped. Preserve it in each session's first (migrated) run.
UPDATE collected_evidence evidence
SET mission_run_id = run.id
FROM mission_run run
WHERE run.session_id = evidence.session_id
  AND run.run_number = 1;

ALTER TABLE collected_evidence
    ALTER COLUMN mission_run_id SET NOT NULL,
    ADD CONSTRAINT fk_collected_evidence_mission_run
        FOREIGN KEY (mission_run_id) REFERENCES mission_run(id) ON DELETE CASCADE,
    DROP CONSTRAINT uq_collected_evidence_session_evidence_id,
    ADD CONSTRAINT uq_collected_evidence_run_evidence_id
        UNIQUE (mission_run_id, evidence_id);

CREATE INDEX idx_collected_evidence_mission_run
    ON collected_evidence (mission_run_id, discovered_at);
