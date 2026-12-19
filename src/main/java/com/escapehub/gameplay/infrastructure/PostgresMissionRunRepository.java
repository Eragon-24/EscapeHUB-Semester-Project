
package com.escapehub.gameplay.infrastructure;

import com.escapehub.gameplay.application.MissionRunRepository;
import com.escapehub.gameplay.domain.MissionRun;
import com.escapehub.gameplay.domain.MissionRunStatus;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * PostgreSQL adapter for mission runs.
 * The database itself guarantees that a session has at most one active run.
 */
@Repository
@Profile("postgres")
public class PostgresMissionRunRepository implements MissionRunRepository {

    private static final String COLUMNS =
            "id, session_id, mission_id, run_number, status, started_at, ended_at";

    private static final RowMapper<MissionRun> RUN_MAPPER = (rs, row) -> new MissionRun(
            rs.getObject("id", UUID.class),
            rs.getObject("session_id", UUID.class),
            rs.getString("mission_id"),
            rs.getInt("run_number"),
            MissionRunStatus.valueOf(rs.getString("status")),
            rs.getObject("started_at", OffsetDateTime.class).toInstant(),
            Optional.ofNullable(rs.getObject("ended_at", OffsetDateTime.class))
                    .map(OffsetDateTime::toInstant).orElse(null));

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;

    /**
     * Creates the adapter.
     *
     * @param jdbcTemplate JDBC access
     * @param transactionManager transaction manager
     */
    public PostgresMissionRunRepository(
            final JdbcTemplate jdbcTemplate,
            final PlatformTransactionManager transactionManager) {
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Override
    public MissionRun save(final MissionRun run) {
        if (run == null) {
            throw new IllegalArgumentException("Run must not be null");
        }
        jdbcTemplate.update(
                """
                        INSERT INTO mission_run (
                            id, session_id, mission_id, run_number, status, started_at, ended_at
                        )
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT (id)
                        DO UPDATE SET status = EXCLUDED.status, ended_at = EXCLUDED.ended_at
                        """,
                run.id(),
                run.sessionId(),
                run.missionId(),
                run.number(),
                run.status().name(),
                Timestamp.from(run.startedAt()),
                run.endedAt() == null ? null : Timestamp.from(run.endedAt()));
        return run;
    }

    @Override
    public Optional<MissionRun> findById(final UUID id) {
        return jdbcTemplate.query(
                        "SELECT " + COLUMNS + " FROM mission_run WHERE id = ?",
                        RUN_MAPPER,
                        id)
                .stream().findFirst();
    }

    @Override
    public Optional<MissionRun> findActiveBySessionId(final UUID sessionId) {
        return jdbcTemplate.query(
                        "SELECT " + COLUMNS
                                + " FROM mission_run WHERE session_id = ? AND status = 'ACTIVE'",
                        RUN_MAPPER,
                        sessionId)
                .stream().findFirst();
    }

    @Override
    public List<MissionRun> findBySessionId(final UUID sessionId) {
        return jdbcTemplate.query(
                "SELECT " + COLUMNS
                        + " FROM mission_run WHERE session_id = ? ORDER BY run_number",
                RUN_MAPPER,
                sessionId);
    }

    @Override
    public Optional<MissionRun> startNext(
            final UUID sessionId,
            final UUID nextRunId,
            final Instant now) {
        return startNextInternal(sessionId, nextRunId, null, now);
    }

    @Override
    public Optional<MissionRun> startNext(
            final UUID sessionId,
            final UUID nextRunId,
            final String missionId,
            final Instant now) {
        if (missionId == null || missionId.isBlank()) {
            throw new IllegalArgumentException("Mission id must not be blank");
        }
        return startNextInternal(sessionId, nextRunId, missionId, now);
    }

    private Optional<MissionRun> startNextInternal(
            final UUID sessionId,
            final UUID nextRunId,
            final String missionId,
            final Instant now) {

        return transactionTemplate.execute(status -> {
            final Optional<MissionRun> active = jdbcTemplate.query(
                    "SELECT " + COLUMNS
                            + " FROM mission_run WHERE session_id = ? AND status = 'ACTIVE' FOR UPDATE",
                    RUN_MAPPER,
                    sessionId).stream().findFirst();

            if (active.isEmpty()) {
                return Optional.empty();
            }

            // Complete the old run first, so the unique index of active runs is never violated.
            save(active.get().complete(now));

            final MissionRun next = missionId == null
                    ? active.get().next(nextRunId, now)
                    : active.get().next(nextRunId, missionId, now);

            return Optional.of(save(next));
        });
    }

    @Override
    public boolean discardActive(final UUID runId) {
        return jdbcTemplate.update(
                "DELETE FROM mission_run WHERE id = ? AND status = 'ACTIVE'", runId) > 0;
    }
}
