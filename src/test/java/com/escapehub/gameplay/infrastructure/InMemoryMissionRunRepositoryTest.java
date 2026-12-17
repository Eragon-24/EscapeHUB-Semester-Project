package com.escapehub.gameplay.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.escapehub.gameplay.domain.MissionRun;
import com.escapehub.gameplay.domain.MissionRunStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InMemoryMissionRunRepositoryTest {

    private static final Instant T0 = Instant.parse("2026-11-30T10:00:00Z");
    private static final Instant T1 = Instant.parse("2026-11-30T11:00:00Z");

    private final InMemoryMissionRunRepository repository = new InMemoryMissionRunRepository();
    private final UUID sessionId = UUID.randomUUID();

    @Test
    void startNextCompletesTheActiveRunAndCreatesTheNextOne() {
        final MissionRun first = repository.save(MissionRun.first(UUID.randomUUID(), sessionId, T0));
        final UUID nextId = UUID.randomUUID();

        final MissionRun next = repository.startNext(sessionId, nextId, T1).orElseThrow();

        assertEquals(nextId, next.id());
        assertEquals(2, next.number());
        assertEquals(MissionRunStatus.ACTIVE, next.status());
        assertEquals(next, repository.findActiveBySessionId(sessionId).orElseThrow());
        final MissionRun completed = repository.findById(first.id()).orElseThrow();
        assertEquals(MissionRunStatus.COMPLETED, completed.status());
        assertEquals(T1, completed.endedAt());
        assertEquals(List.of(first.id(), nextId), repository.findBySessionId(sessionId).stream()
                .map(MissionRun::id).toList());
    }

    @Test
    void startNextWithoutAnActiveRunReturnsNothing() {
        assertEquals(Optional.empty(), repository.startNext(sessionId, UUID.randomUUID(), T1));
    }

    @Test
    void aSessionCannotHaveTwoActiveRuns() {
        repository.save(MissionRun.first(UUID.randomUUID(), sessionId, T0));

        assertThrows(IllegalArgumentException.class,
                () -> repository.save(MissionRun.first(UUID.randomUUID(), sessionId, T1)));
    }

    @Test
    void runsOfDifferentSessionsAreIndependent() {
        final UUID other = UUID.randomUUID();
        repository.save(MissionRun.first(UUID.randomUUID(), sessionId, T0));
        repository.save(MissionRun.first(UUID.randomUUID(), other, T0));

        repository.startNext(sessionId, UUID.randomUUID(), T1);

        assertEquals(2, repository.findBySessionId(sessionId).size());
        assertEquals(1, repository.findBySessionId(other).size());
        assertEquals(1, repository.findActiveBySessionId(other).orElseThrow().number());
        assertTrue(repository.findActiveBySessionId(UUID.randomUUID()).isEmpty());
    }

    @Test
    void discardActiveRemovesOnlyAnActiveRun() {
        final MissionRun first = repository.save(MissionRun.first(UUID.randomUUID(), sessionId, T0));
        final MissionRun second = repository.startNext(sessionId, UUID.randomUUID(), T1).orElseThrow();

        assertFalse(repository.discardActive(first.id()), "a completed run is history and stays");
        assertTrue(repository.discardActive(second.id()));
        assertFalse(repository.discardActive(second.id()));
        assertEquals(1, repository.findBySessionId(sessionId).size());
        assertTrue(repository.findActiveBySessionId(sessionId).isEmpty());
    }
}
