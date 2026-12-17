
package com.escapehub.gameplay.infrastructure;

import com.escapehub.gameplay.application.MissionRunRepository;
import com.escapehub.gameplay.domain.MissionRun;
import com.escapehub.gameplay.domain.MissionRunStatus;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

/**
 * In-memory adapter for mission runs (default {@code local} profile); cleared on server restart.
 */
@Repository
@Profile("local")
public class InMemoryMissionRunRepository implements MissionRunRepository {

    private final Map<UUID, MissionRun> runs = new LinkedHashMap<>();

    @Override
    public synchronized MissionRun save(final MissionRun run) {
        if (run == null) {
            throw new IllegalArgumentException("Run must not be null");
        }
        if (run.status() == MissionRunStatus.ACTIVE) {
            findActiveBySessionId(run.sessionId())
                    .filter(active -> !active.id().equals(run.id()))
                    .ifPresent(active -> {
                        throw new IllegalArgumentException(
                                "A session can have only one active mission run");
                    });
        }
        runs.put(run.id(), run);
        return run;
    }

    @Override
    public synchronized Optional<MissionRun> findById(final UUID id) {
        return Optional.ofNullable(runs.get(id));
    }

    @Override
    public synchronized Optional<MissionRun> findActiveBySessionId(final UUID sessionId) {
        return runs.values().stream()
                .filter(run -> run.sessionId().equals(sessionId)
                        && run.status() == MissionRunStatus.ACTIVE)
                .findFirst();
    }

    @Override
    public synchronized List<MissionRun> findBySessionId(final UUID sessionId) {
        return runs.values().stream()
                .filter(run -> run.sessionId().equals(sessionId))
                .sorted(Comparator.comparingInt(MissionRun::number))
                .toList();
    }

    @Override
    public synchronized Optional<MissionRun> startNext(
            final UUID sessionId, final UUID nextRunId, final Instant now) {
        return startNextInternal(sessionId, nextRunId, null, now);
    }

    @Override
    public synchronized Optional<MissionRun> startNext(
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
        final Optional<MissionRun> active = findActiveBySessionId(sessionId);
        if (active.isEmpty()) {
            return Optional.empty();
        }

        runs.put(active.get().id(), active.get().complete(now));

        final MissionRun next = missionId == null
                ? active.get().next(nextRunId, now)
                : active.get().next(nextRunId, missionId, now);

        runs.put(next.id(), next);
        return Optional.of(next);
    }

    @Override
    public synchronized boolean discardActive(final UUID runId) {
        final MissionRun run = runs.get(runId);
        if (run == null || run.status() != MissionRunStatus.ACTIVE) {
            return false;
        }
        runs.remove(runId);
        return true;
    }
}
