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
