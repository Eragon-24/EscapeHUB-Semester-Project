package com.escapehub.puzzle.infrastructure;

import com.escapehub.puzzle.application.PuzzleFact;
import com.escapehub.puzzle.application.PuzzleFactSnapshot;
import com.escapehub.puzzle.application.PuzzleFactSnapshotRepository;
import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** JDBC persistence adapter for puzzle snapshots, using the configured application database. */
@Repository
public class JdbcPuzzleFactSnapshotRepository implements PuzzleFactSnapshotRepository {

    private static final String COLUMNS = "mission_run_id, puzzle_id, prompt, answer, source, captured_at";

    private static final RowMapper<PuzzleFactSnapshot> SNAPSHOT_MAPPER = (rs, row) -> new PuzzleFactSnapshot(
            rs.getObject("mission_run_id", UUID.class),
            rs.getString("puzzle_id"),
            new PuzzleFact(rs.getString("prompt"), rs.getString("answer")),
            rs.getString("source"),
            rs.getObject("captured_at", OffsetDateTime.class).toInstant());

    private final JdbcTemplate jdbcTemplate;

    /** Creates the database adapter. */
    public JdbcPuzzleFactSnapshotRepository(final JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public Optional<PuzzleFactSnapshot> findByRunIdAndPuzzleId(final UUID missionRunId, final String puzzleId) {
        final List<PuzzleFactSnapshot> found = jdbcTemplate.query(
                "SELECT " + COLUMNS + " FROM puzzle_fact_snapshot WHERE mission_run_id = ? AND puzzle_id = ?",
                SNAPSHOT_MAPPER,
                missionRunId,
                puzzleId);
        return found.stream().findFirst();
    }

    @Override
    public PuzzleFactSnapshot saveIfAbsent(final PuzzleFactSnapshot snapshot) {
        try {
            jdbcTemplate.update(
                    "INSERT INTO puzzle_fact_snapshot (" + COLUMNS + ") VALUES (?, ?, ?, ?, ?, ?)",
                    snapshot.missionRunId(),
                    snapshot.puzzleId(),
                    snapshot.fact().prompt(),
                    snapshot.fact().answer(),
                    snapshot.source(),
                    Timestamp.from(snapshot.capturedAt()));
        } catch (final DuplicateKeyException duplicate) {
            return findByRunIdAndPuzzleId(snapshot.missionRunId(), snapshot.puzzleId()).orElseThrow(() -> duplicate);
        }
        return snapshot;
    }
}
