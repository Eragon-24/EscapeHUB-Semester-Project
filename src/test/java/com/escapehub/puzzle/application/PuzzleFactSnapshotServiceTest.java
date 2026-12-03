package com.escapehub.puzzle.application;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

class PuzzleFactSnapshotServiceTest {

    private static final Instant CAPTURE_TIME = Instant.parse("2026-11-22T10:00:00Z");

    @Test
    void changingTheProviderDoesNotChangeTheSnapshotWithinAMissionRun() {
        final AtomicReference<PuzzleFact> liveFact =
                new AtomicReference<>(new PuzzleFact("First clue", "26"));
        final AtomicInteger providerCalls = new AtomicInteger();
        final PuzzleFactProvider provider = new PuzzleFactProvider() {
            @Override
            public Optional<PuzzleFact> findByPuzzleId(final String puzzleId) {
                providerCalls.incrementAndGet();
                return Optional.of(liveFact.get());
            }

            @Override
            public String sourceName() {
                return "test-provider";
            }
        };
        final PuzzleFactSnapshotRepository repository = SnapshotTestRepositoryFactory.create();
        final PuzzleFactSnapshotService snapshots = new PuzzleFactSnapshotService(
                provider, repository, Clock.fixed(CAPTURE_TIME, ZoneOffset.UTC));
        final UUID missionRunId = UUID.randomUUID();

        final PuzzleFactSnapshot captured = snapshots.snapshotFor(missionRunId, "element-record").orElseThrow();
        liveFact.set(new PuzzleFact("Changed clue", "27"));
        final PuzzleFactSnapshot reused = snapshots.snapshotFor(missionRunId, "element-record").orElseThrow();

        assertEquals(captured, reused);
        assertEquals("First clue", reused.fact().prompt());
        assertEquals("26", reused.fact().answer());
        assertEquals("test-provider", reused.source());
        assertEquals(CAPTURE_TIME, reused.capturedAt());
        assertEquals(1, providerCalls.get());
    }

    @Test
    void aDifferentMissionRunCapturesItsOwnCurrentFact() {
        final AtomicReference<PuzzleFact> liveFact =
                new AtomicReference<>(new PuzzleFact("First clue", "26"));
        final PuzzleFactSnapshotRepository repository = SnapshotTestRepositoryFactory.create();
        final Clock clock = Clock.fixed(CAPTURE_TIME, ZoneOffset.UTC);
        final PuzzleFactProvider provider = puzzleId -> Optional.of(liveFact.get());
        final UUID firstRunId = UUID.randomUUID();
        final UUID secondRunId = UUID.randomUUID();

        final PuzzleFactSnapshot firstRun = new PuzzleFactSnapshotService(provider, repository, clock)
                .snapshotFor(firstRunId, "element-record").orElseThrow();
        liveFact.set(new PuzzleFact("Changed clue", "27"));
        final PuzzleFactSnapshotService restartedService = new PuzzleFactSnapshotService(provider, repository, clock);
        final PuzzleFactSnapshot sameRunAgain = restartedService
                .snapshotFor(firstRunId, "element-record").orElseThrow();
        final PuzzleFactSnapshot secondRun = restartedService
                .snapshotFor(secondRunId, "element-record").orElseThrow();

        assertEquals("26", sameRunAgain.fact().answer());
        assertEquals("26", firstRun.fact().answer());
        assertEquals("27", secondRun.fact().answer());
        assertEquals(firstRunId, firstRun.missionRunId());
        assertEquals(secondRunId, secondRun.missionRunId());
    }
}
