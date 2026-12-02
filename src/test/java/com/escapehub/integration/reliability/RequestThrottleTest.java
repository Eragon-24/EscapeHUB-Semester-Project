package com.escapehub.integration.reliability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

/** AC-08: requests to a provider are spaced out, and a request that would wait too long is rejected. */
class RequestThrottleTest {

    private final AtomicLong clock = new AtomicLong();
    private final List<Duration> sleeps = new ArrayList<>();
    private final Sleeper sleeper = duration -> {
        sleeps.add(duration);
        clock.addAndGet(duration.toNanos());
    };

    private RequestThrottle throttle(final Duration interval, final Duration maxWait) {
        return new RequestThrottle(interval, maxWait, clock::get, sleeper);
    }

    @Test
    void theFirstRequestToAHostIsNotDelayed() throws Exception {
        throttle(Duration.ofSeconds(1), Duration.ofSeconds(2)).acquire("a.example");

        assertTrue(sleeps.isEmpty());
    }

    @Test
    void aSecondRequestWaitsForTheMinimumInterval() throws Exception {
        final RequestThrottle throttle = throttle(Duration.ofSeconds(1), Duration.ofSeconds(2));

        throttle.acquire("a.example");
        throttle.acquire("a.example");

        assertEquals(List.of(Duration.ofSeconds(1)), sleeps);
    }

    @Test
    void timePassingCountsTowardsTheInterval() throws Exception {
        final RequestThrottle throttle = throttle(Duration.ofSeconds(1), Duration.ofSeconds(2));

        throttle.acquire("a.example");
        clock.addAndGet(Duration.ofMillis(400).toNanos());
        throttle.acquire("a.example");

        assertEquals(List.of(Duration.ofMillis(600)), sleeps);
    }

    @Test
    void hostsAreThrottledIndependently() throws Exception {
        final RequestThrottle throttle = throttle(Duration.ofSeconds(1), Duration.ofSeconds(2));

        throttle.acquire("a.example");
        throttle.acquire("b.example");

        assertTrue(sleeps.isEmpty());
    }

    @Test
    void aCallerNeverWaitsLongerThanItsOwnDeadlineAllows() throws Exception {
        final RequestThrottle throttle = throttle(Duration.ofSeconds(1), Duration.ofSeconds(5));

        throttle.acquire("a.example", Duration.ofMillis(300));
        assertThrows(ThrottledException.class, () -> throttle.acquire("a.example", Duration.ofMillis(300)));
        assertThrows(ThrottledException.class, () -> throttle.acquire("a.example", Duration.ZERO));
        assertTrue(sleeps.isEmpty(), "a rejected caller must not wait at all");

        throttle.acquire("a.example", Duration.ofSeconds(2));
        assertEquals(List.of(Duration.ofSeconds(1)), sleeps);
    }

    @Test
    void aSleeperThatWakesUpEarlyDoesNotShortenTheInterval() throws Exception {
        final Sleeper wakesUpEarly = duration -> {
            sleeps.add(duration);
            clock.addAndGet(duration.toNanos() / 2 + 1);
        };
        final Duration interval = Duration.ofSeconds(1);
        final RequestThrottle throttle = new RequestThrottle(interval, Duration.ofSeconds(5), clock::get, wakesUpEarly);

        final long first = throttle.acquire("a.example");
        final long second = throttle.acquire("a.example");
        final long third = throttle.acquire("a.example");

        assertTrue(second - first >= interval.toNanos());
        assertTrue(third - second >= interval.toNanos());
    }

    @Test
    void manyThreadsNeverStartRequestsToTheSameHostCloserThanTheInterval() throws Exception {
        final Duration interval = Duration.ofMillis(40);
        final RequestThrottle throttle =
                new RequestThrottle(interval, Duration.ofSeconds(30), System::nanoTime, Sleeper.THREAD);
        final int threads = 8;
        final int callsPerThread = 4;
        final List<Long> grants = java.util.Collections.synchronizedList(new ArrayList<>());
        final java.util.concurrent.CountDownLatch go = new java.util.concurrent.CountDownLatch(1);
        final java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(threads);
        final long started = System.nanoTime();
        try {
            final List<java.util.concurrent.Future<?>> work = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                work.add(pool.submit(() -> {
                    go.await();
                    for (int i = 0; i < callsPerThread; i++) {
                        grants.add(throttle.acquire("a.example"));
                    }
                    return null;
                }));
            }
            go.countDown();
            for (final java.util.concurrent.Future<?> done : work) {
                done.get(30, java.util.concurrent.TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }
        final long elapsed = System.nanoTime() - started;

        final List<Long> sorted = new ArrayList<>(grants);
        java.util.Collections.sort(sorted);
        assertEquals(threads * callsPerThread, sorted.size());
        for (int i = 1; i < sorted.size(); i++) {
            assertTrue(sorted.get(i) - sorted.get(i - 1) >= interval.toNanos(),
                    "two requests were granted closer than the interval at position " + i);
        }
        assertTrue(elapsed >= (sorted.size() - 1) * interval.toNanos(),
                "all requests together must take at least (n-1) intervals");
    }

    @Test
    void aRequestThatWouldWaitTooLongIsRejectedAndDoesNotTakeASlot() throws Exception {
        final RequestThrottle throttle = throttle(Duration.ofSeconds(1), Duration.ofMillis(500));

        throttle.acquire("a.example");
        assertThrows(ThrottledException.class, () -> throttle.acquire("a.example"));
        assertThrows(ThrottledException.class, () -> throttle.acquire("a.example"));
        assertTrue(sleeps.isEmpty());

        clock.addAndGet(Duration.ofSeconds(1).toNanos());
        throttle.acquire("a.example");
        assertTrue(sleeps.isEmpty());
    }
}
