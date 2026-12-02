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
 *   <li>Each caller reserves a place in the queue of its host. A caller whose place is further away than it may
 *       wait (the configured maximum, or less when its total deadline is closer) is rejected at once instead of
 *       queued, so players get a controlled answer quickly and nobody waits beyond their deadline.</li>
 *   <li>After waiting for its place, the caller is granted permission only if the last permission for the host is
 *       at least one interval old, and the grant time is recorded in the same locked step. Threads that wake up late
 *       or in a different order therefore still cannot be released closer together than the interval.</li>
 * </ol>
 * The permission is given immediately before the request is handed to the HTTP client.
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
     * Blocks until the host may be called again, for at most the configured maximum waiting time.
     *
     * @param host the provider host
     * @return the instant, on the throttle's clock, at which the request was granted
     * @throws ThrottledException when the request would have to wait longer than allowed
     * @throws InterruptedException when the waiting thread is interrupted
     */
    public long acquire(final String host) throws ThrottledException, InterruptedException {
        return acquire(host, Duration.ofNanos(maxWaitNanos));
    }

    /**
     * Blocks until the host may be called again, but never longer than the given time, which is how a caller keeps
     * the rate limit inside its own deadline.
     *
     * @param host the provider host
     * @param latest the longest this caller may wait; the configured maximum applies when it is smaller
     * @return the instant, on the throttle's clock, at which the request was granted; grants for the same host are
     *         always at least one interval apart
     * @throws ThrottledException when the request would have to wait longer than allowed
     * @throws InterruptedException when the waiting thread is interrupted
     */
    public long acquire(final String host, final Duration latest) throws ThrottledException, InterruptedException {
        final long mayWait = Math.min(maxWaitNanos, Math.max(0, latest.toNanos()));
        final long giveUpAt = nanoClock.getAsLong() + mayWait;
        final long place = reservePlace(host, mayWait);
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
                if (now + wait - giveUpAt > 0) {
                    throw new ThrottledException();
                }
            }
            sleeper.sleep(Duration.ofNanos(wait));
        }
    }

    private synchronized long reservePlace(final String host, final long mayWait) throws ThrottledException {
        final long now = nanoClock.getAsLong();
        final long next = nextQueuePlace.getOrDefault(host, now);
        final long place = next - now > 0 ? next : now;
        if (place - now > mayWait) {
            throw new ThrottledException();
        }
        nextQueuePlace.put(host, place + intervalNanos);
        return place;
    }
}
