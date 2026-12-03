-- US-035: puzzle-critical external values are immutable within a mission run.
CREATE TABLE puzzle_fact_snapshot (
                                      mission_run_id UUID NOT NULL REFERENCES mission_run(id) ON DELETE CASCADE,
                                      puzzle_id VARCHAR(32) NOT NULL,
                                      prompt VARCHAR(2000) NOT NULL,
                                      answer VARCHAR(500) NOT NULL,
                                      source VARCHAR(100) NOT NULL,
                                      captured_at TIMESTAMPTZ NOT NULL,
                                      PRIMARY KEY (mission_run_id, puzzle_id)
);