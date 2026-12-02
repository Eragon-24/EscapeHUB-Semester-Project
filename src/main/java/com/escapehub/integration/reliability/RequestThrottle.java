package com.escapehub.integration.reliability;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.function.LongSupplier;

/**
 * Keeps a minimum interval between two requests to the same host, so that gameplay can never hammer an external
 * provider, also when many threads ask at the same time.
 *
 * <p>Two steps make the interval a real guarantee:
 * <ol>
 *   <li>Each caller reserves a place in the queue of its host. A caller whose place is further away than the
 *       allowed maximum is rejected at once instead of queued, so players get a controlled answer quickly.</li>
 *   <li>After waiting for its place, the caller is granted permission only if the last permission for the host is
 *       at least one interval old, and the grant time is recorded in the same locked step. Threads that wake up late
 *       or in a different order therefore still cannot start two requests closer together than the interval.</li>
 * </ol>
 */
public final class RequestThrottle {

    private final long intervalNanos;
    private final long maxWaitNanos;
    private final LongSupplier nanoClock;
    private final Sleeper sleeper;
    private final Map<String, Long> nextQueuePlace = new HashMap<>();
    private final Map<String, Long> lastGrant = new HashMap<>();

    /**
     * Creates a throttle.
     *
     * @param minInterval the minimum time between two requests to the same host
     * @param maxWait the longest time a request may wait for its place in the queue
     * @param nanoClock the monotonic clock, in nanoseconds
     * @param sleeper how to wait
     */
    public RequestThrottle(
            final Duration minInterval, final Duration maxWait, final LongSupplier nanoClock, final Sleeper sleeper) {
        this.intervalNanos = minInterval.toNanos();
        this.maxWaitNanos = maxWait.toNanos();
        this.nanoClock = nanoClock;
        this.sleeper = sleeper;
    }

    /**
     * Blocks until the host may be called again.
     *
     * @param host the provider host
     * @return the instant, on the throttle's clock, at which the request was granted; grants for the same host are
     *         always at least one interval apart
     * @throws ThrottledException when the place in the queue is further away than the allowed waiting time
     * @throws InterruptedException when the waiting thread is interrupted
     */
    public long acquire(final String host) throws ThrottledException, InterruptedException {
        final long place = reservePlace(host);
        long wait = place - nanoClock.getAsLong();
        while (wait > 0) {
            sleeper.sleep(Duration.ofNanos(wait));
            wait = place - nanoClock.getAsLong();
        }
        while (true) {
            synchronized (this) {
                final long now = nanoClock.getAsLong();
                final Long previous = lastGrant.get(host);
                wait = previous == null ? 0 : intervalNanos - (now - previous);
                if (wait <= 0) {
                    lastGrant.put(host, now);
                    return now;
                }
            }
            sleeper.sleep(Duration.ofNanos(wait));
        }
    }

    private synchronized long reservePlace(final String host) throws ThrottledException {
        final long now = nanoClock.getAsLong();
        final long next = nextQueuePlace.getOrDefault(host, now);
        final long place = next - now > 0 ? next : now;
        if (place - now > maxWaitNanos) {
            throw new ThrottledException();
        }
        nextQueuePlace.put(host, place + intervalNanos);
        return place;
    }
}
