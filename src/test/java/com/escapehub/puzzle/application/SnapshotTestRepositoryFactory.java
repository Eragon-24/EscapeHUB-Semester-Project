package com.escapehub.puzzle.application;

import com.escapehub.puzzle.infrastructure.JdbcPuzzleFactSnapshotRepository;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** Creates isolated H2-backed snapshot repositories for tests. */
public final class SnapshotTestRepositoryFactory {

    private SnapshotTestRepositoryFactory() {
    }

    /** Creates a repository with an isolated in-memory H2 database. */
    public static PuzzleFactSnapshotRepository create() {
        final DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:snapshot_" + UUID.randomUUID().toString().replace("-", "")
                        + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
                "sa",
                "");
        final JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        jdbcTemplate.execute("""
                CREATE TABLE puzzle_fact_snapshot (
                    mission_run_id UUID NOT NULL,
                    puzzle_id VARCHAR(32) NOT NULL,
                    prompt VARCHAR(2000) NOT NULL,
                    answer VARCHAR(500) NOT NULL,
                    source VARCHAR(100) NOT NULL,
                    captured_at TIMESTAMP WITH TIME ZONE NOT NULL,
                    PRIMARY KEY (mission_run_id, puzzle_id)
                )
                """);
        return new JdbcPuzzleFactSnapshotRepository(jdbcTemplate);
    }
}
